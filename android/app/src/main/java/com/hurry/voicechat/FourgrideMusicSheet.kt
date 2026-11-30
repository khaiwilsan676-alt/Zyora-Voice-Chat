package com.hurry.voicechat

import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.Locale

private data class LocalMusicTrack(
    val uri: Uri,
    val title: String,
    val durationText: String,
    val artist: String
)

@Composable
fun FourgrideMusicSheet(onClose: () -> Unit) {
    val context = LocalContext.current

    // Image wala exact dark greenish-charcoal background (black hatakar)
    val sheetBgColor = Color(0xFF121A17)
    val closeBadgeBg = Color(0xFF232D29)
    val subtitleColor = Color(0xFF8E9994)
    val activePauseColor = Color(0xFF149B65)
    // Blue button color unchanged
    val blueButtonColor = Color(0xFF1E88E5)

    val musicList = remember { mutableStateListOf<LocalMusicTrack>() }
    var playingUri by remember { mutableStateOf<Uri?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    // Sheet band hone par player safely release hoga
    DisposableEffect(Unit) {
        onDispose {
            try {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            } catch (_: Exception) {
            }
            mediaPlayer = null
        }
    }

    // Phone se multiple audio files pick karne ka launcher
    val pickMusicLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        uris.forEach { uri ->
            // Duplicate track dobara add na ho
            if (musicList.none { it.uri == uri }) {
                val validTrack = extractValidMusicTrack(context, uri)
                // Sirf valid (> 00:00) music hi add hoga, faltu 00:00 files ignore hongi
                if (validTrack != null) {
                    musicList.add(validTrack)
                }
            }
        }
    }

    fun togglePlayPause(track: LocalMusicTrack) {
        if (playingUri == track.uri) {
            if (isPlaying) {
                mediaPlayer?.pause()
                isPlaying = false
            } else {
                mediaPlayer?.start()
                isPlaying = true
            }
        } else {
            try {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            } catch (_: Exception) {
            }

            try {
                val player = MediaPlayer().apply {
                    setDataSource(context, track.uri)
                    prepare()
                    start()
                    setOnCompletionListener {
                        isPlaying = false
                        playingUri = null
                    }
                }
                mediaPlayer = player
                playingUri = track.uri
                isPlaying = true
            } catch (_: Exception) {
                mediaPlayer = null
                playingUri = null
                isPlaying = false
            }
        }
    }

    fun removeTrack(track: LocalMusicTrack) {
        if (playingUri == track.uri) {
            try {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            } catch (_: Exception) {
            }
            mediaPlayer = null
            playingUri = null
            isPlaying = false
        }
        musicList.remove(track)
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = sheetBgColor
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(sheetBgColor)
                    .statusBarsPadding()
            ) {
                // Top Bar: Back Arrow + Centered "Music" title
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.align(Alignment.CenterStart)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Text(
                        text = "Music",
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                // Music List Area
                if (musicList.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No music added yet",
                            color = subtitleColor,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        items(
                            items = musicList,
                            key = { it.uri.toString() }
                        ) { track ->
                            val isCurrentPlaying = playingUri == track.uri && isPlaying

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { togglePlayPause(track) },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Left: Title + "02:03 | <unknown>"
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp)
                                ) {
                                    Text(
                                        text = track.title,
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Text(
                                        text = "${track.durationText}  |  ${track.artist}",
                                        color = subtitleColor,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Right 1: Circular X button (Remove track)
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(closeBadgeBg)
                                        .clickable { removeTrack(track) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(18.dp))

                                // Right 2: Play / Pause button
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clickable { togglePlayPause(track) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isCurrentPlaying) {
                                        // Screenshot jaisa Pause icon (||)
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(4.dp)
                                                    .height(15.dp)
                                                    .clip(RoundedCornerShape(1.dp))
                                                    .background(activePauseColor)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .width(4.dp)
                                                    .height(15.dp)
                                                    .clip(RoundedCornerShape(1.dp))
                                                    .background(activePauseColor)
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Play",
                                            tint = Color.White,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Blue Button: "+ Add music from phone"
                Button(
                    onClick = { pickMusicLauncher.launch(arrayOf("audio/*")) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = blueButtonColor,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Add music from phone",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

/**
 * Sirf valid audio files return karega.
 * Agar file 00:00 duration ki hai ya .vm / corrupt file hai to null return karega.
 */
private fun extractValidMusicTrack(context: Context, uri: Uri): LocalMusicTrack? {
    val rawFileName = getDisplayName(context, uri) ?: return null

    // .vm ya temp files ko reject karo
    if (rawFileName.endsWith(".vm", ignoreCase = true) ||
        rawFileName.endsWith(".tmp", ignoreCase = true)
    ) {
        return null
    }

    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)

        val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
        val durationMs = durationStr?.toLongOrNull() ?: 0L

        // Jo music 00:00 (1 second se kam) hai usko reject karo
        if (durationMs < 1000L) {
            return null
        }

        val totalSeconds = durationMs / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        val formattedDuration = String.format(Locale.US, "%02d:%02d", minutes, seconds)

        // Agar kisi reason se 00:00 bana to bhi reject
        if (formattedDuration == "00:00") {
            return null
        }

        val artistMeta = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
        val artist = if (artistMeta.isNullOrBlank()) "<unknown>" else artistMeta.trim()

        // Extension hatakar clean song name banao (e.g. Essa_Botada(128k).mp3 -> Essa_Botada(128k))
        val cleanTitle = rawFileName.substringBeforeLast('.').ifBlank { rawFileName }

        LocalMusicTrack(
            uri = uri,
            title = cleanTitle,
            durationText = formattedDuration,
            artist = artist
        )
    } catch (_: Exception) {
        null
    } finally {
        try {
            retriever.release()
        } catch (_: Exception) {
        }
    }
}

private fun getDisplayName(context: Context, uri: Uri): String? {
    var name: String? = null
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (nameIndex != -1 && cursor.moveToFirst()) {
            name = cursor.getString(nameIndex)
        }
    }
    return name ?: uri.lastPathSegment
}
