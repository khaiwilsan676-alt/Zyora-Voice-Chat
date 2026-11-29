package com.hurry.voicechat

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.media.AudioFormat
import android.os.Handler
import android.os.Looper
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.socket.client.Socket
import io.socket.emitter.Emitter
import org.json.JSONObject
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

private const val ROOM_VOICE_SAMPLE_RATE = 16000
private const val ROOM_VOICE_FRAME_BYTES = 640 // 20 ms, mono, 16-bit PCM
private const val ROOM_MUSIC_SAMPLE_RATE = 16000
private const val ROOM_MUSIC_FRAME_BYTES = 640 // 20 ms, mono, 16-bit PCM

/** Room-only live audio relay over Zyora's existing authenticated room Socket.IO connection. */
@Composable
fun JitsiRoomAudio(
    roomId: String,
    userName: String,
    localAccountId: String = "",
    canSpeak: Boolean,
    canShareMusic: Boolean = canSpeak,
    playbackVoiceEnabled: Boolean = true,
    roomSocket: Socket?,
    musicUri: String? = null,
    musicPlaying: Boolean = false,
    onSpeakingChanged: (Boolean) -> Unit = {},
    onMusicActivityChanged: (String, Boolean) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val latestMusicUri by rememberUpdatedState(musicUri)
    val latestCanSpeak by rememberUpdatedState(canSpeak)
    val latestCanShareMusic by rememberUpdatedState(canShareMusic)
    val latestPlaybackVoiceEnabled by rememberUpdatedState(playbackVoiceEnabled)
    val latestMusicPlaying by rememberUpdatedState(musicPlaying)
    val latestOnMusicActivityChanged by rememberUpdatedState(onMusicActivityChanged)
    var hasMicPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMicPermission = granted || ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    LaunchedEffect(canSpeak, hasMicPermission) {
        if (canSpeak && !hasMicPermission) {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    DisposableEffect(context, roomId, roomSocket, hasMicPermission) {
        if (roomSocket == null) return@DisposableEffect onDispose { }
        // Room playback is media audio, not a phone call. Do not force SCO or
        // the built-in speaker: those communication routes bypass classic A2DP
        // earbuds and switch volume to the call stream. Android routes the
        // USAGE_MEDIA AudioTrack to the user's selected speaker/Bluetooth device.
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val previousAudioMode = audioManager.mode
        audioManager.mode = AudioManager.MODE_NORMAL

        val alive = AtomicBoolean(true)
        val recording = AtomicBoolean(false)
        val voiceAllowed = AtomicBoolean(false)
        val retryPending = AtomicBoolean(false)
        val voicePermissionRetries = AtomicInteger(0)
        val retryHandler = Handler(Looper.getMainLooper())
        lateinit var requestVoicePermission: () -> Unit
        fun scheduleVoiceRetry(delayMs: Long = 700L) {
            // A denied seat/mute permission is not a transient error. Limit retries
            // so a stale canSpeak flag cannot spam the server every 500 ms forever.
            if (!alive.get() || !latestCanSpeak ||
                !retryPending.compareAndSet(false, true)
            ) return
            retryHandler.postDelayed({
                retryPending.set(false)
                if (alive.get() && latestCanSpeak && !voiceAllowed.get()) {
                    voicePermissionRetries.incrementAndGet()
                    requestVoicePermission()
                }
            }, delayMs)
        }
        requestVoicePermission = {
            if (alive.get() && latestCanSpeak && roomSocket.connected()) {
                roomSocket.emit("room_voice_start", JSONObject().put("roomId", roomId))
                // room_join and seat state can arrive just after Socket.IO connects.
                // The server may silently ignore an early start; retry until it replies.
                scheduleVoiceRetry(1000L)
            }
        }
        var recorder: AudioRecord? = null
        var echoCanceler: AcousticEchoCanceler? = null
        var noiseSuppressor: NoiseSuppressor? = null
        var automaticGainControl: AutomaticGainControl? = null
        var voicePlayer: AudioTrack? = null
        var musicPlayer: AudioTrack? = null
        val playerLock = Any()
        var voicePlaybackThread: Thread? = null
        var musicPlaybackThread: Thread? = null
        // Short jitter buffers absorb brief Socket.IO/device scheduling delays.
        // Independent per-speaker queues prevent concurrent voices being concatenated.
        val voiceSpeakerQueues = ConcurrentHashMap<String, ArrayBlockingQueue<ByteArray>>()
        val musicPlaybackQueue = ArrayBlockingQueue<ByteArray>(20)
        val musicActivityHandler = Handler(Looper.getMainLooper())
        val musicActivityTimeouts = ConcurrentHashMap<String, Runnable>()
        val activeMusicPublishers = ConcurrentHashMap.newKeySet<String>()
        fun clearMusicPublisherActivity() {
            musicActivityTimeouts.values.forEach { musicActivityHandler.removeCallbacks(it) }
            musicActivityTimeouts.clear()
            val publishers = activeMusicPublishers.toList()
            activeMusicPublishers.clear()
            publishers.forEach { publisherId -> musicActivityHandler.post { latestOnMusicActivityChanged(publisherId, false) } }
        }
        var captureThread: Thread? = null
        var musicRelayThread: Thread? = null
        var musicWatcherThread: Thread? = null
        val musicRelayRunning = AtomicBoolean(false)
        var activeMusicUri: String? = null
        var finishedMusicUri: String? = null

        fun stopMusicRelay() {
            musicRelayRunning.set(false)
            musicRelayThread?.interrupt()
            musicRelayThread?.join(300)
            musicRelayThread = null
            activeMusicUri = null
        }

        fun startMusicRelay(uri: String) {
            if (!alive.get() || !latestCanShareMusic || !roomSocket.connected() || uri.isBlank() || musicRelayRunning.get()) return
            musicRelayRunning.set(true)
            activeMusicUri = uri
            musicRelayThread = thread(name = "ZyoraRoomMusicRelay", isDaemon = true) {
                try {
                    relayDecodedMusic(context, uri, roomSocket, roomId, musicRelayRunning)
                } finally {
                    // Mark a track finished only after natural completion. A socket
                    // reconnect, pause, or route interruption cancels the relay and
                    // must allow the same selected track to resume when transport returns.
                    if (musicRelayRunning.get()) finishedMusicUri = uri
                    musicRelayRunning.set(false)
                    activeMusicUri = null
                }
            }
        }

        fun stopCapture() {
            recording.set(false)
            runCatching { recorder?.stop() }
            captureThread?.join(350)
            captureThread = null
            runCatching { echoCanceler?.release() }
            echoCanceler = null
            runCatching { noiseSuppressor?.release() }
            noiseSuppressor = null
            runCatching { automaticGainControl?.release() }
            automaticGainControl = null
            runCatching { recorder?.release() }
            recorder = null
            onSpeakingChanged(false)
        }

        fun failCaptureStart() {
            recording.set(false)
            voiceAllowed.set(false)
            onSpeakingChanged(false)
            if (roomSocket.connected()) {
                roomSocket.emit("room_voice_stop", JSONObject().put("roomId", roomId))
            }
            // Recover from transient AudioRecord initialization/route failures.
            scheduleVoiceRetry(900L)
        }

        fun startCapture() {
            if (!alive.get() || !hasMicPermission || !latestCanSpeak || recording.get()) return
            val minBuffer = AudioRecord.getMinBufferSize(
                ROOM_VOICE_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuffer <= 0) {
                failCaptureStart()
                return
            }
            val recordBufferSize = maxOf(minBuffer * 2, ROOM_VOICE_FRAME_BYTES * 4)
            // Keep the existing voice-optimized source as the primary path. Some
            // devices intermittently fail to initialize VOICE_COMMUNICATION; fall
            // back to the normal mic source only in that case so capture can recover.
            val communicationRecorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    ROOM_VOICE_SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    recordBufferSize
                )
            }.getOrNull()?.takeIf { it.state == AudioRecord.STATE_INITIALIZED }
            val created = communicationRecorder ?: run {
                runCatching {
                    AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        ROOM_VOICE_SAMPLE_RATE,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        recordBufferSize
                    )
                }.getOrNull()?.takeIf { it.state == AudioRecord.STATE_INITIALIZED }
            } ?: run {
                failCaptureStart()
                return
            }
            if (communicationRecorder == null) {
                // The fallback is deliberately limited to recorder initialization;
                // Bluetooth device selection below remains exactly as before.
            }
            recorder = created
            // Prefer a connected Bluetooth headset microphone when Android exposes
            // one as an input device. Do not force SCO/communication mode: room
            // playback remains USAGE_MEDIA so A2DP/LE media output stays available.
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                val bluetoothInput = runCatching {
                    audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { device ->
                        device.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            (android.os.Build.VERSION.SDK_INT >= 31 &&
                                device.type == android.media.AudioDeviceInfo.TYPE_BLE_HEADSET)
                    }
                }.getOrNull()
                if (bluetoothInput != null) {
                    runCatching { created.setPreferredDevice(bluetoothInput) }
                }
            }
            // Use Android's hardware/DSP voice-processing effects on the same
            // AudioRecord session. This keeps Socket.IO PCM transport intact while
            // reducing speaker-to-mic echo, room noise and level differences.
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = runCatching {
                    AcousticEchoCanceler.create(created.audioSessionId)?.also { it.enabled = true }
                }.getOrNull()
            }
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = runCatching {
                    NoiseSuppressor.create(created.audioSessionId)?.also { it.enabled = true }
                }.getOrNull()
            }
            if (AutomaticGainControl.isAvailable()) {
                automaticGainControl = runCatching {
                    AutomaticGainControl.create(created.audioSessionId)?.also { it.enabled = true }
                }.getOrNull()
            }
            recording.set(true)
            runCatching { created.startRecording() }.onFailure {
                recording.set(false)
                created.release()
                recorder = null
                failCaptureStart()
                return
            }
            onSpeakingChanged(false)
            captureThread = thread(name = "ZyoraRoomMic", isDaemon = true) {
                val frame = ByteArray(ROOM_VOICE_FRAME_BYTES)
                var filled = 0
                var speechFrames = 0
                var silenceFrames = 0
                var voiceActive = false
                while (alive.get() && recording.get()) {
                    val count = runCatching { created.read(frame, filled, frame.size - filled) }.getOrDefault(-1)
                    if (count > 0) {
                        filled += count
                        if (filled == frame.size) {
                            if (recording.get()) {
                                var squareSum = 0L
                                var sampleIndex = 0
                                while (sampleIndex < frame.size) {
                                    val sample = ((frame[sampleIndex + 1].toInt() shl 8) or
                                        (frame[sampleIndex].toInt() and 0xFF)).toShort().toInt()
                                    squareSum += sample.toLong() * sample.toLong()
                                    sampleIndex += 2
                                }
                                val meanSquare = squareSum / (frame.size / 2)
                                val voiceDetected = meanSquare > 400L * 400L
                                if (voiceDetected) {
                                    speechFrames += 1
                                    silenceFrames = 0
                                    if (!voiceActive && speechFrames >= 1) {
                                        voiceActive = true
                                        if (roomSocket.connected()) {
                                            roomSocket.emit("room_voice_activity", JSONObject().put("roomId", roomId).put("speaking", true))
                                        }
                                        Handler(Looper.getMainLooper()).post { onSpeakingChanged(true) }
                                    }
                                } else {
                                    speechFrames = 0
                                    if (voiceActive) {
                                        silenceFrames += 1
                                        if (silenceFrames >= 12) {
                                            voiceActive = false
                                            silenceFrames = 0
                                            if (roomSocket.connected()) {
                                                roomSocket.emit("room_voice_activity", JSONObject().put("roomId", roomId).put("speaking", false))
                                            }
                                            Handler(Looper.getMainLooper()).post { onSpeakingChanged(false) }
                                        }
                                    }
                                }
                                if (roomSocket.connected()) {
                                    runCatching {
                                        roomSocket.emit(
                                            "room_voice_chunk",
                                            JSONObject().put("roomId", roomId),
                                            frame.copyOf()
                                        )
                                    }
                                }
                            }
                            filled = 0
                        }
                    } else if (count < 0) {
                        if (recording.compareAndSet(true, false)) {
                            // AudioRecord died. The stop event also revokes the server-side
                            // publisher session, so a local capture restart alone is invalid.
                            voiceAllowed.set(false)
                            if (roomSocket.connected()) {
                                roomSocket.emit("room_voice_stop", JSONObject().put("roomId", roomId))
                            }
                            Handler(Looper.getMainLooper()).post { onSpeakingChanged(false) }
                            runCatching { created.stop() }
                            runCatching { created.release() }
                            if (recorder === created) recorder = null
                            runCatching { echoCanceler?.release() }
                            echoCanceler = null
                            runCatching { noiseSuppressor?.release() }
                            noiseSuppressor = null
                            runCatching { automaticGainControl?.release() }
                            automaticGainControl = null
                            // Re-authorize with the server first; permissionListener starts
                            // AudioRecord only after room_voice_permission(allowed=true).
                            Handler(Looper.getMainLooper()).postDelayed({
                                if (alive.get() && latestCanSpeak && hasMicPermission &&
                                    !recording.get() && roomSocket.connected()
                                ) requestVoicePermission()
                            }, 1000)
                        }
                        break
                    } else {
                        // AudioRecord can briefly return 0 while the input route settles.
                        // Yielding alone can spin this dedicated thread at full CPU; a tiny
                        // backoff avoids idle CPU churn without changing the 20 ms frame format.
                        try { Thread.sleep(2) } catch (_: InterruptedException) {
                            if (!alive.get() || !recording.get()) break
                        }
                    }
                }
            }
        }

        val moderationMuteListener = Emitter.Listener { args ->
            val data = args.firstOrNull() as? JSONObject ?: return@Listener
            if (data.optString("roomId") != roomId) return@Listener
            if (data.optBoolean("muted", false)) {
                voiceAllowed.set(false)
                stopCapture()
                if (roomSocket.connected()) roomSocket.emit("room_voice_stop", JSONObject().put("roomId", roomId))
            }
        }

        val permissionListener = Emitter.Listener { args ->
            val data = args.firstOrNull() as? JSONObject ?: return@Listener
            if (data.optString("roomId") != roomId) return@Listener
            val allowed = data.optBoolean("allowed", false) && latestCanSpeak
            retryPending.set(false)
            retryHandler.removeCallbacksAndMessages(null)
            voiceAllowed.set(allowed)
            if (allowed) {
                voicePermissionRetries.set(0)
                startCapture()
            } else {
                stopCapture()
                // Permanent denials must not create a request loop. Retry only
                // unclassified/transient responses while the local seat is enabled.
                val reason = data.optString("reason")
                if (reason.isBlank() && latestCanSpeak) scheduleVoiceRetry(1000L)
            }
        }
        fun createOutputTrack(isVoicePacket: Boolean): AudioTrack? {
            val sampleRate = if (isVoicePacket) ROOM_VOICE_SAMPLE_RATE else ROOM_MUSIC_SAMPLE_RATE
            val channelMask = AudioFormat.CHANNEL_OUT_MONO
            val frameBytes = if (isVoicePacket) ROOM_VOICE_FRAME_BYTES else ROOM_MUSIC_FRAME_BYTES
            val minOut = AudioTrack.getMinBufferSize(sampleRate, channelMask, AudioFormat.ENCODING_PCM_16BIT)
            if (minOut <= 0) return null
            return runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(sampleRate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(channelMask).build())
                    .setBufferSizeInBytes(maxOf(minOut, frameBytes * 4))
                    .setTransferMode(AudioTrack.MODE_STREAM).build()
                    .takeIf { it.state == AudioTrack.STATE_INITIALIZED }
            }.getOrNull()
        }

        fun ensurePlaybackWorker(isVoicePacket: Boolean) {
            synchronized(playerLock) {
                val current = if (isVoicePacket) voicePlaybackThread else musicPlaybackThread
                if (current?.isAlive == true) return
                val worker = thread(name = if (isVoicePacket) "ZyoraRoomVoicePlayback" else "ZyoraRoomMusicPlayback", isDaemon = true) {
                    // Prime voice with two 20 ms frames once, absorbing initial
                    // Socket.IO scheduling jitter without adding recurring latency.
                    var voicePlaybackPrimed = false
                    // Reuse the PCM mixing buffers for every 20 ms frame. This
                    // removes two recurring allocations per frame without changing
                    // the audio mix, queue timing, gain, or AudioTrack write cadence.
                    val mixedBuffer = if (isVoicePacket) LongArray(ROOM_VOICE_FRAME_BYTES / 2) else null
                    val voiceOutputBuffer = if (isVoicePacket) ByteArray(ROOM_VOICE_FRAME_BYTES) else null
                    while (alive.get()) {
                        val packet = if (isVoicePacket) {
                            if (!latestPlaybackVoiceEnabled) {
                                voiceSpeakerQueues.values.forEach { it.clear() }
                                try { Thread.sleep(20) } catch (_: InterruptedException) { if (!alive.get()) break }
                                continue
                            }
                            // Mix the next available frame immediately; keep the original
                            // real-time playback cadence and avoid adding an extra wait.
                            val mixed = mixedBuffer ?: break
                            mixed.fill(0L)
                            var activeSpeakers = 0
                            val speakerQueues = voiceSpeakerQueues.values.toList()
                            // Drain packets already ready from every speaker first. If the
                            // network is briefly late, wait one frame interval for the next
                            // packet instead of spinning or starving AudioTrack.
                            val readyFrames = ArrayList<ByteArray>(speakerQueues.size)
                            speakerQueues.forEach { speakerQueue ->
                                speakerQueue.poll()?.let { readyFrames.add(it) }
                            }
                            if (readyFrames.isEmpty() && speakerQueues.isNotEmpty()) {
                                // Never block on just the first speaker: that queue may
                                // belong to a silent/stopped member while another member
                                // is actively sending. Check every speaker queue during
                                // the jitter window so one idle queue cannot mute the room.
                                val waitDeadline = System.nanoTime() + 20_000_000L
                                while (readyFrames.isEmpty() && alive.get() &&
                                    System.nanoTime() < waitDeadline
                                ) {
                                    speakerQueues.forEach { speakerQueue ->
                                        speakerQueue.poll()?.let { readyFrames.add(it) }
                                    }
                                    if (readyFrames.isEmpty()) {
                                        try { Thread.sleep(2) } catch (_: InterruptedException) {
                                            if (!alive.get()) break
                                        }
                                    }
                                }
                            }
                            readyFrames.forEach { frame ->
                                if (frame.size != ROOM_VOICE_FRAME_BYTES) return@forEach
                                activeSpeakers++
                                var i = 0
                                while (i + 1 < ROOM_VOICE_FRAME_BYTES) {
                                    val sample = ((frame[i + 1].toInt() shl 8) or (frame[i].toInt() and 0xFF)).toShort().toInt()
                                    mixed[i / 2] += sample.toLong()
                                    i += 2
                                }
                            }
                            // Always write one 20 ms frame, including digital silence
                            // during a short packet gap, so AudioTrack does not underrun.
                            // Keep the intelligibility gain for multiple speakers,
                            // but scale the entire mixed frame before PCM conversion.
                            // Per-sample clipping creates harsh crackle on overlapping peaks.
                            val baseGain = if (activeSpeakers == 0) 0.0 else 1.0 / kotlin.math.sqrt(activeSpeakers.toDouble())
                            val peak = mixed.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1L).toDouble()
                            val peakGuard = minOf(1.0, 32700.0 / (peak * baseGain.coerceAtLeast(0.000001)))
                            val gain = baseGain * peakGuard
                            (voiceOutputBuffer ?: break).also { output ->
                                mixed.forEachIndexed { index, sum ->
                                    val sample = (sum * gain).toInt()
                                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                    output[index * 2] = (sample and 0xFF).toByte()
                                    output[index * 2 + 1] = ((sample shr 8) and 0xFF).toByte()
                                }
                            }
                        } else {
                            if (!latestPlaybackVoiceEnabled) {
                                musicPlaybackQueue.clear()
                                try { Thread.sleep(20) } catch (_: InterruptedException) { if (!alive.get()) break }
                                continue
                            }
                            try { musicPlaybackQueue.poll(100, TimeUnit.MILLISECONDS) }
                            catch (_: InterruptedException) { if (!alive.get()) break else null } ?: continue
                        }
                        if (!latestPlaybackVoiceEnabled) continue
                        // Music arrives over Socket.IO in 20 ms packets. A short
                        // music-only prebuffer absorbs normal network scheduling jitter
                        // before AudioTrack starts consuming the stream; voice latency is untouched.
                        if (!isVoicePacket && musicPlaybackQueue.size < 3) {
                            val deadline = System.nanoTime() + 80_000_000L
                            while (alive.get() && latestPlaybackVoiceEnabled &&
                                musicPlaybackQueue.size < 3 && System.nanoTime() < deadline
                            ) {
                                try { Thread.sleep(4) } catch (_: InterruptedException) {
                                    if (!alive.get()) break
                                }
                            }
                        }
                        if (isVoicePacket && !voicePlaybackPrimed) {
                            val deadline = System.nanoTime() + 60_000_000L
                            while (alive.get() && latestPlaybackVoiceEnabled &&
                                voiceSpeakerQueues.values.sumOf { it.size } < 2 &&
                                System.nanoTime() < deadline
                            ) {
                                try { Thread.sleep(3) } catch (_: InterruptedException) {
                                    if (!alive.get()) break
                                }
                            }
                            voicePlaybackPrimed = true
                        }
                        val track = synchronized(playerLock) { if (isVoicePacket) voicePlayer else musicPlayer } ?: continue
                        var offset = 0
                        var failed = false
                        try {
                            if (track.playState != AudioTrack.PLAYSTATE_PLAYING) track.play()
                            while (offset < packet.size && alive.get() && latestPlaybackVoiceEnabled) {
                                val written = track.write(packet, offset, packet.size - offset, AudioTrack.WRITE_BLOCKING)
                                if (written <= 0) { failed = true; break }
                                offset += written
                            }
                        } catch (_: Throwable) { failed = true }
                        if (failed) synchronized(playerLock) {
                            if (isVoicePacket && voicePlayer === track) {
                                voicePlayer = null
                                runCatching { track.pause(); track.flush(); track.stop(); track.release() }
                            } else if (!isVoicePacket && musicPlayer === track) {
                                musicPlayer = null
                                runCatching { track.pause(); track.flush(); track.stop(); track.release() }
                            }
                            if (isVoicePacket) voiceSpeakerQueues.values.forEach { it.clear() } else musicPlaybackQueue.clear()
                        }
                    }
                }
                if (isVoicePacket) voicePlaybackThread = worker else musicPlaybackThread = worker
            }
        }

        fun createChunkListener(isVoicePacket: Boolean) = Emitter.Listener { args ->
            val data = args.firstOrNull() as? JSONObject ?: return@Listener
            if (data.optString("roomId") != roomId || !alive.get()) return@Listener
            if (localAccountId.isNotBlank()) {
                val packetOwners = listOf(data.optString("userId"), data.optString("accountId"), data.optString("senderId"), data.optString("senderAccountId"), data.optString("publisherId"))
                if (packetOwners.any { it.isNotBlank() && it == localAccountId }) return@Listener
            }
            val rawAudio = args.getOrNull(1) ?: data.opt("audio")
            val bytes = when (rawAudio) {
                is ByteArray -> rawAudio
                is org.json.JSONArray -> ByteArray(rawAudio.length()) { index -> rawAudio.optInt(index, 0).coerceIn(0, 255).toByte() }
                else -> return@Listener
            }
            if (bytes.isEmpty() || bytes.size > 4096 || bytes.size % 2 != 0) return@Listener
            val ready = synchronized(playerLock) {
                if (isVoicePacket) {
                    if (voicePlayer?.state != AudioTrack.STATE_INITIALIZED) {
                        runCatching { voicePlayer?.release() }
                        voicePlayer = createOutputTrack(true)
                    }
                    voicePlayer != null
                } else {
                    if (musicPlayer?.state != AudioTrack.STATE_INITIALIZED) {
                        runCatching { musicPlayer?.release() }
                        musicPlayer = createOutputTrack(false)
                    }
                    musicPlayer != null
                }
            }
            if (!ready) return@Listener
            ensurePlaybackWorker(isVoicePacket)
            if (isVoicePacket) {
                // Zyora-Server mixes all remote microphones separately for each
                // recipient and intentionally emits only { roomId } (no single
                // publisher ID). Treat that recipient-specific mix as one stream;
                // otherwise every mixed voice packet is discarded here.
                val speakerId = sequenceOf("userId", "accountId", "senderId", "senderAccountId", "publisherId")
                    .map { data.optString(it).trim() }
                    .firstOrNull { it.isNotBlank() }
                    ?: if (isVoicePacket) "room-mix" else return@Listener
                if (speakerId == localAccountId) return@Listener
                // Server voice frames are fixed 20 ms / 640-byte PCM packets.
                if (bytes.size != ROOM_VOICE_FRAME_BYTES) return@Listener
                val queue = voiceSpeakerQueues.computeIfAbsent(speakerId) { ArrayBlockingQueue(8) }
                if (!queue.offer(bytes.copyOf())) { queue.poll(); queue.offer(bytes.copyOf()) }
            } else {
                if (!musicPlaybackQueue.offer(bytes.copyOf())) { musicPlaybackQueue.poll(); musicPlaybackQueue.offer(bytes.copyOf()) }
            }
        }

        val voiceChunkListener = createChunkListener(true)
        val musicChunkListener = createChunkListener(false)
        // Music packets carry the publishing accountId. Keep that user's avatar wave
        // active while packets arrive, then clear it shortly after the stream stops.
        val musicActivityListener = Emitter.Listener { args ->
            val payload = args.firstOrNull() as? JSONObject ?: return@Listener
            if (payload.optString("roomId") != roomId || !alive.get()) return@Listener
            val publisherId = sequenceOf("userId", "accountId", "senderId", "senderAccountId", "publisherId")
                .map { payload.optString(it).trim() }
                .firstOrNull { it.isNotBlank() } ?: return@Listener
            if (publisherId == localAccountId) return@Listener
            if (activeMusicPublishers.add(publisherId)) {
                musicActivityHandler.post { if (alive.get()) latestOnMusicActivityChanged(publisherId, true) }
            }
            val timeout = Runnable {
                musicActivityTimeouts.remove(publisherId)
                if (activeMusicPublishers.remove(publisherId) && alive.get()) {
                    latestOnMusicActivityChanged(publisherId, false)
                }
            }
            musicActivityTimeouts.put(publisherId, timeout)?.let(musicActivityHandler::removeCallbacks)
            musicActivityHandler.postDelayed(timeout, 600L)
        }
        roomSocket.on("room_moderation_mute", moderationMuteListener)
        roomSocket.on("room_voice_permission", permissionListener)
        roomSocket.on("room_voice_chunk", voiceChunkListener)
        roomSocket.on("room_music_chunk", musicChunkListener)
        roomSocket.on("room_music_chunk", musicActivityListener)
        val disconnectListener = Emitter.Listener {
            clearMusicPublisherActivity()
            voiceAllowed.set(false)
            stopMusicRelay()
            stopCapture()
            voiceSpeakerQueues.values.forEach { it.clear() }
            runCatching { voicePlayer?.pause(); voicePlayer?.flush() }
            runCatching { musicPlayer?.pause(); musicPlayer?.flush() }
        }
        roomSocket.on(Socket.EVENT_DISCONNECT, disconnectListener)

        var lastPlaybackVoiceEnabled = latestPlaybackVoiceEnabled
        val playbackVoiceMuteWatcherThread = thread(name = "ZyoraRoomSpeakerWatch", isDaemon = true) {
            while (alive.get()) {
                val voicePlaybackEnabled = latestPlaybackVoiceEnabled
                if (!voicePlaybackEnabled) {
                    voiceSpeakerQueues.values.forEach { it.clear() }
                    musicPlaybackQueue.clear()
                    // This switch controls all incoming room sound on this device only.
                    // It never stops another member's microphone or music publisher.
                    if (lastPlaybackVoiceEnabled) {
                        synchronized(playerLock) {
                            runCatching { voicePlayer?.pause(); voicePlayer?.flush() }
                            runCatching { musicPlayer?.pause(); musicPlayer?.flush() }
                        }
                    }
                }
                lastPlaybackVoiceEnabled = voicePlaybackEnabled
                try { Thread.sleep(50) } catch (_: InterruptedException) { }
            }
        }

        val connectListener = Emitter.Listener {
            // Server authorization is seat-based. Do not gate the room audio session
            // on RECORD_AUDIO: local music sharing must still work if mic permission
            // is denied; startCapture() independently checks that permission.
            if (latestCanSpeak && alive.get()) {
                requestVoicePermission()
            }
        }
        roomSocket.on(Socket.EVENT_CONNECT, connectListener)

        // Keep the room audio session and Socket.IO listeners alive across mute toggles.
        // Only stop publishing mic frames while muted; request permission again on unmute.
        var lastMicEnabled = latestCanSpeak
        val micMuteWatcherThread = thread(name = "ZyoraRoomMicMuteWatch", isDaemon = true) {
            while (alive.get()) {
                val micEnabled = latestCanSpeak
                if (micEnabled != lastMicEnabled) {
                    lastMicEnabled = micEnabled
                    if (!micEnabled) {
                        voicePermissionRetries.set(0)
                        retryPending.set(false)
                        retryHandler.removeCallbacksAndMessages(null)
                        voiceAllowed.set(false)
                        stopCapture()
                        if (roomSocket.connected()) {
                            roomSocket.emit("room_voice_stop", JSONObject().put("roomId", roomId))
                        }
                    } else if (roomSocket.connected()) {
                        voicePermissionRetries.set(0)
                        requestVoicePermission()
                    }
                }
                try { Thread.sleep(50) } catch (_: InterruptedException) { }
            }
        }

        musicWatcherThread = thread(name = "ZyoraRoomMusicWatch", isDaemon = true) {
            while (alive.get()) {
                val uri = latestMusicUri?.takeIf { it.isNotBlank() }
                val shouldRelay = latestCanShareMusic && roomSocket.connected() && latestMusicPlaying && uri != null
                if (!shouldRelay) {
                    if (musicRelayRunning.get()) stopMusicRelay()
                    if (!latestMusicPlaying || uri == null) finishedMusicUri = null
                } else if (uri != activeMusicUri && uri != finishedMusicUri) {
                    if (musicRelayRunning.get()) stopMusicRelay()
                    startMusicRelay(uri!!)
                }
                try { Thread.sleep(100) } catch (_: InterruptedException) { }
            }
            stopMusicRelay()
        }
        requestVoicePermission()

        onDispose {
            // Detach listeners and stop producers immediately, but never join audio
            // workers on Compose's main thread. The old synchronous joins could block
            // navigation/room exit for more than a second on slower devices.
            alive.set(false)
            voiceAllowed.set(false)
            recording.set(false)
            musicRelayRunning.set(false)
            retryHandler.removeCallbacksAndMessages(null)
            retryPending.set(false)
            voicePermissionRetries.set(0)
            micMuteWatcherThread.interrupt()
            playbackVoiceMuteWatcherThread.interrupt()
            musicWatcherThread?.interrupt()
            voiceSpeakerQueues.values.forEach { it.clear() }
            voiceSpeakerQueues.clear()
            musicPlaybackQueue.clear()
            voicePlaybackThread?.interrupt()
            musicPlaybackThread?.interrupt()
            runCatching { recorder?.stop() }
            captureThread?.interrupt()
            roomSocket.emit("room_voice_stop", JSONObject().put("roomId", roomId))
            roomSocket.off("room_moderation_mute", moderationMuteListener)
            roomSocket.off("room_voice_permission", permissionListener)
            roomSocket.off("room_voice_chunk", voiceChunkListener)
            roomSocket.off("room_music_chunk", musicChunkListener)
            roomSocket.off("room_music_chunk", musicActivityListener)
            clearMusicPublisherActivity()
            roomSocket.off(Socket.EVENT_DISCONNECT, disconnectListener)
            roomSocket.off(Socket.EVENT_CONNECT, connectListener)
            onSpeakingChanged(false)

            val cleanupRecorder = recorder
            val cleanupEchoCanceler = echoCanceler
            recorder = null
            echoCanceler = null
            val cleanupVoicePlayerThread = voicePlaybackThread
            val cleanupMusicPlayerThread = musicPlaybackThread
            voicePlaybackThread = null
            musicPlaybackThread = null
            val cleanupMusicThread = musicRelayThread
            val cleanupMusicWatcher = musicWatcherThread
            thread(name = "ZyoraRoomAudioCleanup", isDaemon = true) {
                runCatching { micMuteWatcherThread.join(350) }
                runCatching { playbackVoiceMuteWatcherThread.join(350) }
                runCatching { cleanupMusicWatcher?.join(350) }
                runCatching { cleanupMusicThread?.interrupt(); cleanupMusicThread?.join(350) }
                runCatching { captureThread?.join(350) }
                runCatching { cleanupRecorder?.release() }
                runCatching { cleanupEchoCanceler?.release() }
                runCatching { cleanupVoicePlayerThread?.join(500) }
                runCatching { cleanupMusicPlayerThread?.join(500) }
                synchronized(playerLock) {
                    runCatching { voicePlayer?.pause(); voicePlayer?.flush(); voicePlayer?.stop(); voicePlayer?.release() }
                    runCatching { musicPlayer?.pause(); musicPlayer?.flush(); musicPlayer?.stop(); musicPlayer?.release() }
                    voicePlayer = null
                    musicPlayer = null
                }
                runCatching {
                    // Restore only the global mode changed by this room session.
                    audioManager.mode = previousAudioMode
                }
            }
        }
    }

}

/** Decode selected music to clean 16 kHz mono PCM.
 * Voice capture and voice packet logic remain unchanged.
 */
private fun relayDecodedMusic(
    context: Context,
    uri: String,
    socket: Socket,
    roomId: String,
    running: AtomicBoolean
) {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        extractor.setDataSource(context, Uri.parse(uri), null)
        var trackIndex = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val candidate = extractor.getTrackFormat(i)
            if (candidate.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                trackIndex = i
                format = candidate
                break
            }
        }
        if (trackIndex < 0 || format == null) return
        extractor.selectTrack(trackIndex)
        // Request 16-bit PCM explicitly; music uses its own 16 kHz mono packet format.
        format.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
        codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()

        var inputDone = false
        var outputDone = false
        var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
        val packet = ByteArray(ROOM_MUSIC_FRAME_BYTES)
        var packetSize = 0
        var resamplePosition = 0.0
                var nextFrameAt = System.nanoTime()

        while (running.get() && !outputDone) {
            if (!inputDone) {
                val inputIndex = codec.dequeueInputBuffer(10_000)
                if (inputIndex >= 0) {
                    val input = codec.getInputBuffer(inputIndex) ?: continue
                    val sampleSize = extractor.readSampleData(input, 0)
                    if (sampleSize < 0) {
                        codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(inputIndex, 0, sampleSize, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }

            val info = MediaCodec.BufferInfo()
            val outputIndex = codec.dequeueOutputBuffer(info, 10_000)
            if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val outputFormat = codec.outputFormat
                sampleRate = outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                channels = outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else if (outputIndex >= 0) {
                val output = codec.getOutputBuffer(outputIndex)
                if (output != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    output.position(info.offset)
                    output.limit(info.offset + info.size)
                    output.order(ByteOrder.LITTLE_ENDIAN)
                    val sourceFrames = info.size / (channels * 2)
                    val step = sampleRate.coerceAtLeast(1).toDouble() / ROOM_MUSIC_SAMPLE_RATE.toDouble()
                    while (resamplePosition < sourceFrames && running.get()) {
                        // Downmix stereo to mono at 16 kHz without bass enhancement.
                        // Boosting low frequencies here can hard-clip sustained guitar/bass
                        // transients and create the crackling distortion heard by listeners.
                        val intervalEnd = minOf(resamplePosition + step, sourceFrames.toDouble())
                        var cursor = resamplePosition
                        var monoSum = 0.0
                        var totalWeight = 0.0
                        while (cursor < intervalEnd) {
                            val sourceFrame = cursor.toInt().coerceIn(0, sourceFrames - 1)
                            val nextBoundary = minOf(sourceFrame + 1.0, intervalEnd)
                            val weight = nextBoundary - cursor
                            val base = info.offset + sourceFrame * channels * 2
                            val left = output.getShort(base).toInt()
                            val right = if (channels == 1) left else output.getShort(base + 2).toInt()
                            monoSum += ((left + right) * 0.5) * weight
                            totalWeight += weight
                            cursor = nextBoundary
                        }
                        val mono = if (totalWeight > 0.0) monoSum / totalWeight else 0.0
                        val cleanSample = mono.toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        packet[packetSize++] = (cleanSample and 0xFF).toByte()
                        packet[packetSize++] = ((cleanSample shr 8) and 0xFF).toByte()
                        resamplePosition += step
                        if (packetSize == packet.size) {
                            if (socket.connected() && running.get()) {
                                socket.emit("room_music_chunk", JSONObject().put("roomId", roomId), packet.copyOf())
                            }
                            nextFrameAt += 20_000_000L
                            val waitNanos = nextFrameAt - System.nanoTime()
                            if (waitNanos > 0) {
                                try { Thread.sleep(waitNanos / 1_000_000L, (waitNanos % 1_000_000L).toInt()) }
                                catch (_: InterruptedException) { }
                            } else nextFrameAt = System.nanoTime()
                            packetSize = 0
                        }
                    }
                    // Carry fractional resampling position into the next decoded buffer
                    // to prevent gradual timing drift on 44.1/48 kHz source tracks.
                    resamplePosition -= sourceFrames
                }
                outputDone = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                codec.releaseOutputBuffer(outputIndex, false)
            }
        }
    } catch (_: Exception) {
        // Local playback is unaffected if this device cannot decode/share the selected file.
    } finally {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { extractor.release() }
    }
}
