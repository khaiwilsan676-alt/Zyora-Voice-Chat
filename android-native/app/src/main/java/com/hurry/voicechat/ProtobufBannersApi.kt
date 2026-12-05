package com.hurry.voicechat

import com.hurry.voicechat.transport.GetBannersResponse
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Binary Protobuf transport for the public banner read endpoint.
 *
 * This client is intentionally not wired into startup until the backend
 * deployment exposes the matching endpoint; existing JSON behavior remains
 * the compatibility path during the staged rollout.
 */
object ProtobufBannersApi {
    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(7, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    fun fetch(): List<HomeBanner>? {
        val request = Request.Builder()
            .url("${SocketIOConfig.BASE_URL}/api/protobuf/v1/banners")
            .header("Accept", "application/x-protobuf")
            .get()
            .build()

        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val bytes = response.body?.bytes() ?: return emptyList()
                val decoded = GetBannersResponse.parseFrom(bytes)
                if (decoded.error.isNotBlank()) return null
                decoded.bannersList.mapNotNull { banner ->
                    val image = banner.imageUrl.trim()
                    if (!image.startsWith("https://")) null
                    else HomeBanner(image, banner.link.trim())
                }
            }
        }.getOrNull()
    }
}
