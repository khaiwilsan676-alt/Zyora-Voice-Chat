package com.hurry.voicechat

/**
 * Single source of truth for the native Android Socket.IO server URL.
 * Keep Socket.IO namespaces (for example /game) as suffixes at call sites.
 */
object SocketIOConfig {
    const val BASE_URL = "https://zyora-server-emo9.onrender.com"
    const val GAME_URL = "$" + "{BASE_URL}/game"
}
