package com.hurry.voicechat

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.rememberAsyncImagePainter
import coil3.compose.AsyncImagePainter

/**
 * Normalize legacy image references before Coil loads them.
 * All persisted Zyora media now lives behind the active Render service.
 */
const val ZYORA_IMAGE_API_BASE = "https://zyora-server-emo9.onrender.com"
const val ZYORA_DEFAULT_AVATAR_URL = "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/file_00000000d0408211a5b096ee1cc2d12a.png"

internal fun resolveZyoraImageUrl(model: Any?): String {
    val source = model?.toString()?.trim().orEmpty()
    if (source.isBlank() || source.equals("null", true) || source.equals("undefined", true)) return ""
    if (source.startsWith("data:image/", true) || source.startsWith("data:video/", true)) return source
    if (source.startsWith("http://", true) || source.startsWith("https://", true)) {
        return source
            .replace(
                Regex("^https?://zyora-server(?:-[a-z0-9-]+)?\\.onrender\\.com", RegexOption.IGNORE_CASE),
                ZYORA_IMAGE_API_BASE
            )
            .replace(
                Regex("^(https?://raw\\.githubusercontent\\.com/khaiwilsan676-alt/)Hurry-Voice-Chat(/main/public/)", RegexOption.IGNORE_CASE),
                "$1Zyora-Voice-Chat$2"
            )
            .replace(
                Regex("^https?://zyora-voice-chat\\.vercel\\.app/", RegexOption.IGNORE_CASE),
                "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/"
            )
    }
    if (source.startsWith("/")) return "$ZYORA_IMAGE_API_BASE$source"
    if (source.startsWith("api/", true) || source.startsWith("uploads/", true)) return "$ZYORA_IMAGE_API_BASE/$source"
    // Older room/member APIs sometimes returned only the uploaded public asset filename.
    return "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/${source.removePrefix("/")}"
}

@Composable
fun FallbackAsyncImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val source = model?.toString()?.trim().orEmpty()
    val validSource = source.isNotEmpty() &&
        !source.equals("null", ignoreCase = true) &&
        !source.equals("undefined", ignoreCase = true) &&
        !source.equals("/default-avatar.png", ignoreCase = true) &&
        !source.equals("default-avatar.png", ignoreCase = true) &&
        !source.substringBefore("?").endsWith("/default-avatar.png", ignoreCase = true)

    // Normalize relative paths and old Render hosts consistently for every room DP.
    val resolvedSource = resolveZyoraImageUrl(model)
    val painter = rememberAsyncImagePainter(
        model = if (validSource) resolvedSource else ZYORA_DEFAULT_AVATAR_URL
    )
    val painterState by painter.state.collectAsState()
    val fallbackPainter = rememberAsyncImagePainter(model = ZYORA_DEFAULT_AVATAR_URL)
    val displayedPainter = if (!validSource || painterState is AsyncImagePainter.State.Error) fallbackPainter else painter
    Image(
        painter = displayedPainter,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale
    )
}
