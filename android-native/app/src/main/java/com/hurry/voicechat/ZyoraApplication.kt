package com.hurry.voicechat

import android.app.Application
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.PlatformContext
import coil3.request.CachePolicy
import java.io.File

/**
 * Zyora does not retain local snapshots or disk caches between launches.
 * Only cache-only preferences are cleared; authentication and user data stores
 * are deliberately left untouched.
 */
class ZyoraApplication : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        clearLocalCaches()
    }

    private fun clearLocalCaches() {
        // Remove downloaded images, stickers, temporary audio/video and other cache files.
        runCatching {
            cacheDir.listFiles()?.forEach { file ->
                if (file.isDirectory) file.deleteRecursively() else file.delete()
            }
            externalCacheDir?.listFiles()?.forEach { file ->
                if (file.isDirectory) file.deleteRecursively() else file.delete()
            }
        }

        // These preference files contain disposable cached snapshots only.
        listOf(
            "active_users_country_cache",
            "zyora_family_cache",
            "zyora_wallet_cache",
            "zyora_wallet_agent_cache"
        ).forEach { name ->
            runCatching { getSharedPreferences(name, MODE_PRIVATE).edit().clear().commit() }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.DISABLED)
            .networkCachePolicy(CachePolicy.DISABLED)
            .build()
    }
}
