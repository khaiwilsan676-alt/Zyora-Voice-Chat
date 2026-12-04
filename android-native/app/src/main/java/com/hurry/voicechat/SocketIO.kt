package com.hurry.voicechat

import com.google.firebase.auth.FirebaseAuth
import io.socket.client.IO
import io.socket.client.Socket
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Single source of truth for the native Android Socket.IO server URL.
 * Keep Socket.IO namespaces (for example /game) as suffixes at call sites.
 */
object SocketIOConfig {
    const val BASE_URL = "https://zyora-server-emo9.onrender.com"
    const val GAME_URL = "${BASE_URL}/game"

    suspend fun getFirebaseIdToken(): String? {
        val user = FirebaseAuth.getInstance().currentUser ?: return null
        return runCatching {
            suspendCancellableCoroutine<String?> { continuation ->
                user.getIdToken(false)
                    .addOnSuccessListener { result ->
                        if (continuation.isActive) continuation.resume(result.token)
                    }
                    .addOnFailureListener { error ->
                        if (continuation.isActive) continuation.resumeWithException(error)
                    }
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    suspend fun createAuthenticatedGameSocket(): Socket? {
        val token = getFirebaseIdToken() ?: return null

        return runCatching {
            IO.socket(GAME_URL, IO.Options().apply {
                transports = arrayOf("websocket")
                reconnection = true
                reconnectionAttempts = Int.MAX_VALUE
                reconnectionDelay = 1000
                reconnectionDelayMax = 5000
                extraHeaders = mapOf("Authorization" to listOf("Bearer $token"))
            })
        }.getOrNull()
    }
}
