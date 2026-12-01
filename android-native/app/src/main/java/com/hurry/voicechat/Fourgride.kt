package com.hurry.voicechat

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.VolumeMute
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// ✅ GLOBAL STATE
object MusicPlaybackState {
    var currentPlayingUri: String? by mutableStateOf(null)
    var isPlaying: Boolean by mutableStateOf(false)
    var currentTrack: NativeMusicTrack? by mutableStateOf(null) 
    var isMusicPageOpen: Boolean by mutableStateOf(false) 
    var wasPlayedOnMusicPage: Boolean by mutableStateOf(false)
    var musicPageBackPressed: Boolean by mutableStateOf(false)
    var playlist: List<NativeMusicTrack> by mutableStateOf(emptyList())
    var repeatOne: Boolean by mutableStateOf(false)
}

data class NativeMusicTrack(val id: String, val name: String, val url: String, val duration: Long = 0L)
data class DeviceMusicItem(val id: String, val name: String, val uri: String, val duration: Long)

private fun formatMusicDuration(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val min = totalSec / 60
    val sec = totalSec % 60
    return "%02d:%02d".format(min, sec)
}

private fun saveTracksToPrefs(
    prefs: android.content.SharedPreferences,
    tracks: List<NativeMusicTrack>
) {
    val jsonArray = JSONArray()
    tracks.forEach { track ->
        val obj = JSONObject().apply {
            put("id", track.id)
            put("name", track.name)
            put("url", track.url)
            put("duration", track.duration)
        }
        jsonArray.put(obj)
    }
    prefs.edit()
        .putString("tracks_cache", jsonArray.toString())
        .putStringSet("uris", tracks.map { it.id }.toSet())
        .apply()
}

private fun loadCachedTracks(prefs: android.content.SharedPreferences): List<NativeMusicTrack> {
    val cachedJson = prefs.getString("tracks_cache", null) ?: return emptyList()
    return runCatching {
        val arr = JSONArray(cachedJson)
        val list = ArrayList<NativeMusicTrack>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            val name = obj.optString("name")
            val url = obj.optString("url")
            val duration = obj.optLong("duration", 0L)
            if (id.isNotBlank() && url.isNotBlank() && duration >= 1000L) {
                list.add(NativeMusicTrack(id, name.ifBlank { "Music" }, url, duration))
            }
        }
        list
    }.getOrDefault(emptyList())
}

private fun queryDeviceMusic(context: android.content.Context): List<DeviceMusicItem> {
    val list = mutableListOf<DeviceMusicItem>()
    val projection = arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.DISPLAY_NAME,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.DURATION
    )
    val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
    val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"
    runCatching {
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            null,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val rawName = cursor.getString(nameCol).orEmpty()
                val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                    ?: rawName.takeIf { it.isNotBlank() }
                    ?: "Music"
                val duration = cursor.getLong(durationCol)

                // 00:00 (1 second se kam) aur .vm / .tmp faltu files ko skip karo
                if (duration < 1000L) continue
                if (rawName.endsWith(".vm", ignoreCase = true) ||
                    rawName.endsWith(".tmp", ignoreCase = true) ||
                    title.endsWith(".vm", ignoreCase = true) ||
                    title.endsWith(".tmp", ignoreCase = true)
                ) continue

                val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                list.add(DeviceMusicItem(id.toString(), title, uri.toString(), duration))
            }
        }
    }
    return list
}

private enum class TopToolType {
    CLEAR_CHAT, PUBLIC_MSG, ENTRY_EFFECT, GIFT_EFFECT, MUSIC, SPEAKER, STORE, MY_ITEM
}

private enum class PlayToolType {
    LUCKY_BAG, PK_BATTLE
}

@Composable
fun Fourgride(
    onClose: () -> Unit,
    onClearChat: () -> Unit,
    publicMsgOff: Boolean,
    onTogglePublicMsg: () -> Unit,
    speaker: Boolean,
    onToggleSpeaker: () -> Unit,
    entryEffect: Boolean,
    giftEffect: Boolean,
    onToggleEntryEffect: () -> Unit,
    onToggleGiftEffect: () -> Unit,
    onMusicPlay: ((NativeMusicTrack) -> Unit)? = null,
    onMusicPlaybackChanged: ((NativeMusicTrack, Boolean) -> Unit)? = null,
    onMusicMinimize: ((NativeMusicTrack?) -> Unit)? = null,
    onMusicPlaylistChanged: ((List<NativeMusicTrack>) -> Unit)? = null,
    openMusicPageRequest: Boolean = false,
    onOpenStore: ((String) -> Unit)? = null,
    luckyBagSenderId: String = "",
    luckyBagSenderName: String = "User",
    luckyBagSenderImage: String = "",
    luckyBagRoomId: String = "",
    luckyBagRoomName: String = "Room",
    onLuckyBagSent: ((String, String, Long, Int, String, Long) -> Unit)? = null,
    isRoomOwner: Boolean = false,
    roomId: String = "",
    onOpenPk: () -> Unit = {}
) {
    val context = LocalContext.current
    val musicPrefs = remember { context.getSharedPreferences("zyora_phone_music", android.content.Context.MODE_PRIVATE) }
    var musicTracks by remember {
        mutableStateOf(
            MusicPlaybackState.playlist.ifEmpty { loadCachedTracks(musicPrefs) }
        )
    }

    // Bottom sheet black with same transparency, Music page solid black (no transparent)
    val sheetBgColor = Color(0xF5000000)
    val musicPageBgColor = Color.Black
    val closeBadgeBg = Color.White.copy(alpha = 0.10f)
    val subtitleColor = Color(0xFF8E9994)
    val activePauseColor = Color.White

    LaunchedEffect(Unit) {
        val cached = loadCachedTracks(musicPrefs)
        val savedUris = musicPrefs.getStringSet("uris", emptySet()).orEmpty()
        if (savedUris.isEmpty()) {
            if (musicTracks.isNotEmpty()) musicTracks = emptyList()
            return@LaunchedEffect
        }
        val cachedById = cached.associateBy { it.id }
        val missingUris = savedUris.filter { it !in cachedById }
        if (missingUris.isEmpty()) {
            val ordered = cached.filter { it.id in savedUris }
            if (musicTracks != ordered) musicTracks = ordered
            return@LaunchedEffect
        }
        musicTracks = withContext(Dispatchers.IO) {
            val deviceMap = queryDeviceMusic(context).associateBy { it.uri }
            val result = mutableListOf<NativeMusicTrack>()
            cached.filter { it.id in savedUris }.forEach { result.add(it) }
            missingUris.forEach { raw ->
                val fromMediaStore = deviceMap[raw]
                if (fromMediaStore != null) {
                    result.add(NativeMusicTrack(raw, fromMediaStore.name, raw, fromMediaStore.duration))
                } else {
                    runCatching {
                        val uri = Uri.parse(raw)
                        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                            if (cursor.moveToFirst()) cursor.getString(0) else null
                        } ?: uri.lastPathSegment ?: "Music"

                        if (name.endsWith(".vm", ignoreCase = true) || name.endsWith(".tmp", ignoreCase = true)) {
                            return@runCatching null
                        }

                        val dur = runCatching {
                            val mmr = MediaMetadataRetriever()
                            try {
                                mmr.setDataSource(context, uri)
                                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                            } finally {
                                runCatching { mmr.release() }
                            }
                        }.getOrDefault(0L)

                        if (dur < 1000L) return@runCatching null

                        val cleanName = name.substringBeforeLast('.').ifBlank { name }
                        NativeMusicTrack(raw, cleanName, raw, dur)
                    }.getOrNull()?.let { result.add(it) }
                }
            }
            val finalTracks = result.distinctBy { it.id }
            saveTracksToPrefs(musicPrefs, finalTracks)
            finalTracks
        }
    }
    var showMusic by remember { mutableStateOf(false) }
    var showLuckyBag by remember { mutableStateOf(false) }
    var hideToolsAfterLucky by remember { mutableStateOf(false) }

    var showDeviceMusic by remember { mutableStateOf(false) }
    var deviceMusicTracks by remember { mutableStateOf<List<DeviceMusicItem>>(emptyList()) }
    var addedDeviceIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var deviceMusicLoading by remember { mutableStateOf(false) }
    var musicDurations by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }

    val audioPermission = if (Build.VERSION.SDK_INT >= 33)
        Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) showDeviceMusic = true
    }
    
    LaunchedEffect(showMusic) {
        MusicPlaybackState.isMusicPageOpen = showMusic
    }

    LaunchedEffect(openMusicPageRequest) {
        if (openMusicPageRequest) showMusic = true
    }

    LaunchedEffect(musicTracks) {
        MusicPlaybackState.playlist = musicTracks
        onMusicPlaylistChanged?.invoke(musicTracks)
    }

    LaunchedEffect(showMusic, musicTracks.size) {
        if (showMusic && musicTracks.isNotEmpty()) {
            val missingDuration = musicTracks.any { it.duration <= 0L }
            if (!missingDuration) {
                musicDurations = musicTracks.associate { it.id to it.duration }
            } else {
                val durations = withContext(Dispatchers.IO) {
                    musicTracks.associate { track ->
                        val existing = track.duration
                        val dur = if (existing > 0L) existing else runCatching {
                            val mmr = MediaMetadataRetriever()
                            try {
                                mmr.setDataSource(context, Uri.parse(track.url))
                                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                            } finally {
                                runCatching { mmr.release() }
                            }
                        }.getOrDefault(0L)
                        track.id to dur
                    }
                }
                musicDurations = durations
            }
        }
    }

    LaunchedEffect(showDeviceMusic) {
        if (showDeviceMusic) {
            deviceMusicLoading = true
            deviceMusicTracks = withContext(Dispatchers.IO) { queryDeviceMusic(context) }
            val existingUris = musicTracks.map { it.url }.toSet()
            addedDeviceIds = deviceMusicTracks.filter { it.uri in existingUris }.map { it.id }.toSet()
            deviceMusicLoading = false
        }
    }

    val base = "https://raw.githubusercontent.com/khaiwilsan676-alt/Hurry-Voice-Chat/main/public/"

    // Logic for Top Tools arrangement strictly in 4-column layout
    val topTools = mutableListOf<TopToolType>()
    
    // Owner specific tools
    if (isRoomOwner) {
        topTools.add(TopToolType.CLEAR_CHAT)
        topTools.add(TopToolType.PUBLIC_MSG)
    }
    
    // Everyone sees these
    topTools.add(TopToolType.ENTRY_EFFECT)
    topTools.add(TopToolType.GIFT_EFFECT)
    
    if (isRoomOwner) {
        topTools.add(TopToolType.MUSIC)
    }
    
    topTools.add(TopToolType.SPEAKER)
    topTools.add(TopToolType.STORE)
    topTools.add(TopToolType.MY_ITEM)

    // Logic for Play Tools arrangement strictly in 4-column layout
    val playTools = mutableListOf<PlayToolType>()
    playTools.add(PlayToolType.LUCKY_BAG)
    if (isRoomOwner) {
        playTools.add(PlayToolType.PK_BATTLE)
    }

    if (!hideToolsAfterLucky) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.fillMaxSize().clickable { onClose() })
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .background(sheetBgColor)
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp)
                    .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.70f)
            ) {
                Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Tools", modifier = Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }

                // Render Top Tools strictly 4 in a row
                topTools.chunked(4).forEach { rowItems ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        rowItems.forEach { type ->
                            val cellModifier = Modifier.weight(1f)
                            when (type) {
                                TopToolType.CLEAR_CHAT -> ToolCell(cellModifier, "Clear-Chat", base + "IMG_20261028_182124.png", onClick = onClearChat)
                                TopToolType.PUBLIC_MSG -> ToolCell(cellModifier, "Public msg", base + "IMG_20261028_182153.png", toggle = !publicMsgOff, onClick = onTogglePublicMsg)
                                TopToolType.ENTRY_EFFECT -> ToolCell(cellModifier, "Entry Effect", base + "IMG_20261028_182218.png", toggle = entryEffect, onClick = onToggleEntryEffect)
                                TopToolType.GIFT_EFFECT -> ToolCell(cellModifier, "Gift Effect", base + "IMG_20261028_182239.png", toggle = giftEffect, onClick = onToggleGiftEffect)
                                TopToolType.MUSIC -> ToolCell(cellModifier, "Music", base + "IMG_20261028_182305.png", wholeCellClickable = true, onClick = {
                                    val previousTrack = MusicPlaybackState.currentTrack
                                        ?: musicTracks.firstOrNull { it.url == MusicPlaybackState.currentPlayingUri }
                                    if (previousTrack != null) {
                                        MusicPlaybackState.wasPlayedOnMusicPage = false
                                        MusicPlaybackState.musicPageBackPressed = false
                                        onMusicMinimize?.invoke(previousTrack)
                                        onClose()
                                    } else {
                                        MusicPlaybackState.wasPlayedOnMusicPage = false
                                        MusicPlaybackState.musicPageBackPressed = false
                                        showMusic = true
                                    }
                                })
                                TopToolType.SPEAKER -> {
                                    Column(cellModifier, horizontalAlignment = Alignment.CenterHorizontally) {
                                        AsyncImage(model = base + "IMG_20261028_182329.png", contentDescription = "Speaker", modifier = Modifier.size(48.dp), contentScale = ContentScale.Fit)
                                        Row(Modifier.padding(top = 4.dp).clickable { onToggleSpeaker() }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("Speaker", fontSize = 10.sp, color = Color.White.copy(alpha = 0.9f), maxLines = 1, softWrap = false)
                                            ToolToggle(speaker)
                                        }
                                    }
                                }
                                TopToolType.STORE -> ToolCell(cellModifier, "Store", base + "IMG_20261028_234208.png", onClick = { onOpenStore?.invoke("store") })
                                TopToolType.MY_ITEM -> ToolCell(cellModifier, "My-Iteam", base + "IMG_20261028_182358.png", onClick = { onOpenStore?.invoke("bag") })
                            }
                        }
                        repeat(4 - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }

                Text("Play Tools", modifier = Modifier.padding(top = 8.dp, bottom = 8.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                
                // Render Play Tools strictly 4 in a row
                playTools.chunked(4).forEach { rowItems ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        rowItems.forEach { type ->
                            val cellModifier = Modifier.weight(1f)
                            when (type) {
                                PlayToolType.LUCKY_BAG -> ToolCell(cellModifier, "Lucky bag", base + "IMG_20261028_182446.png", onClick = { hideToolsAfterLucky = true; showLuckyBag = true })
                                PlayToolType.PK_BATTLE -> ToolCell(cellModifier, "Pk Battle", base + "IMG_20261126_214316.png", onClick = { onClose(); onOpenPk() })
                            }
                        }
                        repeat(4 - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (showMusic) {
        BackHandler(enabled = true) {
            val currentTrack = musicTracks.firstOrNull { it.url == MusicPlaybackState.currentPlayingUri } ?: MusicPlaybackState.currentTrack
            if (MusicPlaybackState.currentPlayingUri != null && currentTrack != null) {
                MusicPlaybackState.musicPageBackPressed = MusicPlaybackState.wasPlayedOnMusicPage && MusicPlaybackState.isPlaying
                onMusicMinimize?.invoke(currentTrack) 
            } else {
                MusicPlaybackState.musicPageBackPressed = false
                onMusicMinimize?.invoke(null) 
            }
            showMusic = false
            MusicPlaybackState.isMusicPageOpen = false
            onClose()
        }
        Box(Modifier.fillMaxSize().background(musicPageBgColor)) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Box(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
                    IconButton(
                        onClick = {
                            val currentTrack = musicTracks.firstOrNull { it.url == MusicPlaybackState.currentPlayingUri } ?: MusicPlaybackState.currentTrack
                            if (MusicPlaybackState.currentPlayingUri != null && currentTrack != null) {
                                MusicPlaybackState.musicPageBackPressed = MusicPlaybackState.wasPlayedOnMusicPage && MusicPlaybackState.isPlaying
                                onMusicMinimize?.invoke(currentTrack)
                            } else {
                                MusicPlaybackState.musicPageBackPressed = false
                                onMusicMinimize?.invoke(null)
                            }
                            showMusic = false
                            MusicPlaybackState.isMusicPageOpen = false
                            onClose()
                        },
                        modifier = Modifier.align(Alignment.CenterStart)
                    ) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Text("Music", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                if (musicTracks.isEmpty()) {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        AsyncImage(
                            model = base + "IMG_20261101_193716.png",
                            contentDescription = "No Music",
                            modifier = Modifier.size(100.dp),
                            contentScale = ContentScale.Fit
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("You have no music now", color = subtitleColor, fontSize = 13.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        items(musicTracks, key = { it.id }) { track ->
                            val isCurrentPlaying = MusicPlaybackState.currentPlayingUri == track.url && MusicPlaybackState.isPlaying

                            fun toggleTrackPlayback() {
                                if (isCurrentPlaying) {
                                    context.startService(Intent(context, RoomMusicService::class.java).setAction(RoomMusicService.ACTION_PAUSE))
                                    MusicPlaybackState.isPlaying = false
                                    MusicPlaybackState.currentTrack = track
                                    onMusicPlaybackChanged?.invoke(track, false)
                                } else {
                                    val playIntent = Intent(context, RoomMusicService::class.java)
                                        .setAction(RoomMusicService.ACTION_PLAY)
                                        .putExtra(RoomMusicService.EXTRA_URI, track.url)
                                        .putExtra(RoomMusicService.EXTRA_TITLE, track.name)
                                    ContextCompat.startForegroundService(context, playIntent)
                                    MusicPlaybackState.currentPlayingUri = track.url
                                    MusicPlaybackState.isPlaying = true
                                    MusicPlaybackState.currentTrack = track
                                    onMusicPlay?.invoke(track)
                                    onMusicPlaybackChanged?.invoke(track, true)
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { toggleTrackPlayback() },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Left: Title + "02:03 | <unknown>" (image jaisa exact)
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp)
                                ) {
                                    Text(
                                        text = track.name,
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${formatMusicDuration(musicDurations[track.id] ?: track.duration)}  |  <unknown>",
                                        color = subtitleColor,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Right 1: Circular Cross (×) button (white/10 circle)
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(closeBadgeBg)
                                        .clickable {
                                            if (MusicPlaybackState.currentPlayingUri == track.url) {
                                                context.startService(Intent(context, RoomMusicService::class.java).setAction(RoomMusicService.ACTION_STOP))
                                                MusicPlaybackState.currentPlayingUri = null
                                                MusicPlaybackState.isPlaying = false
                                                MusicPlaybackState.currentTrack = null
                                            }
                                            val updated = musicTracks.filterNot { it.id == track.id }
                                            musicTracks = updated
                                            saveTracksToPrefs(musicPrefs, updated)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove music",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(18.dp))

                                // Right 2: Play / Pause button (white)
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clickable { toggleTrackPlayback() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isCurrentPlaying) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(4.dp)
                                                    .height(15.dp)
                                                    .clip(RoundedCornerShape(1.5.dp))
                                                    .background(activePauseColor)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .width(4.dp)
                                                    .height(15.dp)
                                                    .clip(RoundedCornerShape(1.5.dp))
                                                    .background(activePauseColor)
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Play music",
                                            tint = Color.White,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = {
                        if (ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED) {
                            showDeviceMusic = true
                        } else {
                            permissionLauncher.launch(audioPermission)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp).height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B82F6))
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("Add Music From Phone", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showDeviceMusic) {
        BackHandler(enabled = true) { showDeviceMusic = false }
        Box(Modifier.fillMaxSize().background(musicPageBgColor)) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Box(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
                    IconButton(onClick = { showDeviceMusic = false }, modifier = Modifier.align(Alignment.CenterStart)) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Text("Add Music", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }

                if (deviceMusicLoading) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color(0xFF3B82F6))
                    }
                } else if (deviceMusicTracks.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                        Text("No music found on device.", color = subtitleColor, fontSize = 13.sp)
                    }
                } else {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp)) {
                        items(deviceMusicTracks, key = { it.id }) { device ->
                            val isAdded = device.id in addedDeviceIds
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(device.name, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        "${formatMusicDuration(device.duration)}  |  <unknown>",
                                        color = subtitleColor,
                                        fontSize = 12.sp
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                ThreeDMusicAddButton(
                                    isAdded = isAdded,
                                    onClick = {
                                        if (!isAdded) {
                                            val newTrack = NativeMusicTrack(device.uri, device.name, device.uri, device.duration)
                                            val updated = (musicTracks + newTrack).distinctBy { it.id }
                                            musicTracks = updated
                                            saveTracksToPrefs(musicPrefs, updated)
                                            addedDeviceIds = addedDeviceIds + device.id
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                val allAdded = deviceMusicTracks.isNotEmpty() && deviceMusicTracks.all { it.id in addedDeviceIds }
                Button(
                    onClick = {
                        val toAddDevices = deviceMusicTracks.filter { it.id !in addedDeviceIds }
                        val newTracks = toAddDevices.map {
                            NativeMusicTrack(it.uri, it.name, it.uri, it.duration)
                        }
                        if (newTracks.isNotEmpty()) {
                            val updated = (musicTracks + newTracks).distinctBy { it.id }
                            musicTracks = updated
                            saveTracksToPrefs(musicPrefs, updated)
                            addedDeviceIds = addedDeviceIds + toAddDevices.map { it.id }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp).height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = if (allAdded) BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)) else null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF3B82F6),
                        contentColor = Color.White,
                        disabledContainerColor = Color(0xFF22302B),
                        disabledContentColor = Color(0xFFD1D5DB)
                    ),
                    enabled = !allAdded
                ) {
                    Text(if (allAdded) "All Added" else "Add All", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showLuckyBag) {
        LuckyBag(senderId = luckyBagSenderId, senderName = luckyBagSenderName, senderImage = luckyBagSenderImage, roomId = luckyBagRoomId, roomName = luckyBagRoomName, onClose = { showLuckyBag = false; onClose() }, onSent = { name, image, amount, recipients, bagId, expiresAt -> onLuckyBagSent?.invoke(name, image, amount, recipients, bagId, expiresAt) })
    }
}

@Composable
private fun ThreeDMusicAddButton(
    isAdded: Boolean,
    onClick: () -> Unit
) {
    val pillShape = RoundedCornerShape(50)
    val baseLipColor = if (isAdded) Color(0xFF0E1512) else Color(0xFF1D4ED8)
    val topBrush = if (isAdded) {
        Brush.verticalGradient(
            colors = listOf(Color(0xFF2B3A34), Color(0xFF1F2B27))
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(Color(0xFF60A5FA), Color(0xFF3B82F6), Color(0xFF2563EB))
        )
    }
    val borderColor = if (isAdded) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.35f)
    val labelColor = if (isAdded) Color(0xFFD1D5DB) else Color.White

    Box(
        modifier = Modifier
            .shadow(elevation = if (isAdded) 2.dp else 6.dp, shape = pillShape)
            .clip(pillShape)
            .background(baseLipColor)
            .then(
                if (!isAdded) Modifier.clickable(onClick = onClick) else Modifier
            )
            .padding(bottom = 3.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(pillShape)
                .background(topBrush)
                .border(width = 1.dp, color = borderColor, shape = pillShape)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isAdded) "Added" else "Add",
                color = labelColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ToolToggle(enabled: Boolean) {
    Box(
        Modifier.padding(1.dp).size(width = 24.dp, height = 16.dp)
            .clip(RoundedCornerShape(50)).background(if (enabled) Color(0xFF3B82F6) else Color(0xFFD1D5DB))
            .padding(2.dp),
        contentAlignment = if (enabled) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(Modifier.size(12.dp).clip(RoundedCornerShape(50)).background(Color.White))
    }
}

@Composable
private fun ToolCell(
    modifier: Modifier,
    title: String,
    imageUrl: String,
    toggle: Boolean? = null,
    wholeCellClickable: Boolean = false,
    onClick: () -> Unit
) {
    val cellClickModifier = if (wholeCellClickable) Modifier.clickable(onClick = onClick) else Modifier
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier.then(cellClickModifier)) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            AsyncImage(model = imageUrl, contentDescription = title, modifier = Modifier.fillMaxSize().then(if (toggle == null && !wholeCellClickable) Modifier.clickable(onClick = onClick) else Modifier), contentScale = ContentScale.Fit)
            if (toggle != null) Box(Modifier.align(Alignment.BottomEnd).clickable(onClick = onClick)) { ToolToggle(toggle) }
        }
        Text(title, modifier = Modifier.padding(top = 4.dp), fontSize = 10.sp, color = Color.White.copy(alpha = 0.9f), maxLines = 1, softWrap = false)
    }
}


@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MiniMusicControllerCard(
    modifier: Modifier = Modifier,
    onOpenMusicPage: () -> Unit = {} 
) {
    val context = LocalContext.current
    val playingUri = MusicPlaybackState.currentPlayingUri
    val isPlaying = MusicPlaybackState.isPlaying
    val track = MusicPlaybackState.currentTrack
    val isMusicPageOpen = MusicPlaybackState.isMusicPageOpen

    var showVolumeView by remember { mutableStateOf(false) }
    var volumeLevel by remember { mutableFloatStateOf(0.5f) } 

    if (!isMusicPageOpen && playingUri != null && track != null) {
        Card(
            modifier = modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 90.dp)
                .height(160.dp),
            shape = RoundedCornerShape(10.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xF5121824)),
            elevation = CardDefaults.cardElevation(8.dp)
        ) {
            if (showVolumeView) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        IconButton(
                            onClick = { showVolumeView = false },
                            modifier = Modifier.align(Alignment.CenterStart)
                        ) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        Text(
                            text = "Volume",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Normal
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.VolumeMute, contentDescription = "Low Volume", tint = Color.White)
                        Spacer(modifier = Modifier.width(16.dp))
                        
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.Gray.copy(alpha = 0.5f)) 
                                .pointerInput(Unit) {
                                    detectDragGestures { change, _ ->
                                        volumeLevel = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    }
                                }
                                .pointerInput(Unit) {
                                    detectTapGestures { offset ->
                                        volumeLevel = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    }
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fraction = volumeLevel.coerceAtLeast(0.001f))
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White)
                            )
                        }
                        
                        Spacer(modifier = Modifier.width(16.dp))
                        Icon(Icons.Default.VolumeUp, contentDescription = "High Volume", tint = Color.White)
                    }
                    
                    Spacer(modifier = Modifier.height(12.dp))
                }
            } 
            else {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                MusicPlaybackState.isMusicPageOpen = true
                                onOpenMusicPage()
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.CloseFullscreen, contentDescription = "Minimize", tint = Color.White)
                        }
                        IconButton(
                            onClick = {
                                context.startService(Intent(context, RoomMusicService::class.java).setAction(RoomMusicService.ACTION_STOP))
                                MusicPlaybackState.currentPlayingUri = null
                                MusicPlaybackState.isPlaying = false
                                MusicPlaybackState.currentTrack = null
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.PowerSettingsNew, contentDescription = "Stop", tint = Color.White)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = track.name,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .basicMarquee(iterations = Int.MAX_VALUE), 
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "00:00", 
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 12.sp
                        )
                        Slider(
                            value = 0f, 
                            onValueChange = {},
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp)
                                .height(24.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White,
                                inactiveTrackColor = Color.Gray
                            )
                        )
                        Text(
                            text = formatMusicDuration(track.duration), 
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 12.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.QueueMusic,
                            contentDescription = "Open music page",
                            tint = Color.White,
                            modifier = Modifier
                                .clickable {
                                    MusicPlaybackState.isMusicPageOpen = true
                                    onOpenMusicPage()
                                }
                                .padding(4.dp)
                        )

                        Spacer(modifier = Modifier.weight(1f))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(0.2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipPrevious,
                                contentDescription = "Previous",
                                tint = Color.White,
                                modifier = Modifier.clickable {
                                    val playlist = MusicPlaybackState.playlist
                                    val currentIndex = playlist.indexOfFirst { it.url == track.url }
                                    if (currentIndex > 0) {
                                        val prevTrack = playlist[currentIndex - 1]
                                        val playIntent = Intent(context, RoomMusicService::class.java)
                                            .setAction(RoomMusicService.ACTION_PLAY)
                                            .putExtra(RoomMusicService.EXTRA_URI, prevTrack.url)
                                            .putExtra(RoomMusicService.EXTRA_TITLE, prevTrack.name)
                                        ContextCompat.startForegroundService(context, playIntent)
                                        MusicPlaybackState.currentPlayingUri = prevTrack.url
                                        MusicPlaybackState.isPlaying = true
                                        MusicPlaybackState.currentTrack = prevTrack
                                    }
                                }.size(24.dp)
                            )

                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .clickable {
                                        if (isPlaying) {
                                            context.startService(Intent(context, RoomMusicService::class.java).setAction(RoomMusicService.ACTION_PAUSE))
                                            MusicPlaybackState.isPlaying = false
                                        } else {
                                            val playIntent = Intent(context, RoomMusicService::class.java)
                                                .setAction(RoomMusicService.ACTION_PLAY)
                                                .putExtra(RoomMusicService.EXTRA_URI, track.url)
                                                .putExtra(RoomMusicService.EXTRA_TITLE, track.name)
                                            ContextCompat.startForegroundService(context, playIntent)
                                            MusicPlaybackState.isPlaying = true
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = Color.Black,
                                    modifier = Modifier.size(32.dp)
                                )
                            }

                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = "Next",
                                tint = Color.White,
                                modifier = Modifier.clickable {
                                    val playlist = MusicPlaybackState.playlist
                                    val currentIndex = playlist.indexOfFirst { it.url == track.url }
                                    if (currentIndex != -1 && currentIndex < playlist.size - 1) {
                                        val nextTrack = playlist[currentIndex + 1]
                                        val playIntent = Intent(context, RoomMusicService::class.java)
                                            .setAction(RoomMusicService.ACTION_PLAY)
                                            .putExtra(RoomMusicService.EXTRA_URI, nextTrack.url)
                                            .putExtra(RoomMusicService.EXTRA_TITLE, nextTrack.name)
                                        ContextCompat.startForegroundService(context, playIntent)
                                        MusicPlaybackState.currentPlayingUri = nextTrack.url
                                        MusicPlaybackState.isPlaying = true
                                        MusicPlaybackState.currentTrack = nextTrack
                                    }
                                }.size(24.dp)
                            )

                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clickable {
                                        val enabled = !MusicPlaybackState.repeatOne
                                        MusicPlaybackState.repeatOne = enabled
                                        context.startService(
                                            Intent(context, RoomMusicService::class.java)
                                                .setAction(RoomMusicService.ACTION_REPEAT_ONE)
                                                .putExtra(RoomMusicService.EXTRA_REPEAT_ONE, enabled)
                                        )
                                        if (enabled) {
                                            context.startService(
                                                Intent(context, RoomMusicService::class.java)
                                                    .setAction(RoomMusicService.ACTION_SEEK)
                                                    .putExtra(RoomMusicService.EXTRA_POSITION_MS, 0)
                                            )
                                            if (!MusicPlaybackState.isPlaying) {
                                                ContextCompat.startForegroundService(
                                                    context,
                                                    Intent(context, RoomMusicService::class.java)
                                                        .setAction(RoomMusicService.ACTION_PLAY)
                                                        .putExtra(RoomMusicService.EXTRA_URI, track.url)
                                                        .putExtra(RoomMusicService.EXTRA_TITLE, track.name)
                                                )
                                                MusicPlaybackState.isPlaying = true
                                            }
                                        }
                                    }
                                    .size(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Repeat,
                                    contentDescription = "Repeat one",
                                    tint = if (MusicPlaybackState.repeatOne) Color(0xFF3B82F6) else Color.White
                                )
                                if (MusicPlaybackState.repeatOne) {
                                    Text(
                                        text = "1",
                                        color = Color(0xFF3B82F6),
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.align(Alignment.BottomEnd)
                                    )
                                }
                            }

                            Icon(
                                imageVector = Icons.Default.VolumeUp,
                                contentDescription = "Volume",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp).clickable { showVolumeView = true }
                            )
                        }
                    }
                }
            }
        }
    }
}
