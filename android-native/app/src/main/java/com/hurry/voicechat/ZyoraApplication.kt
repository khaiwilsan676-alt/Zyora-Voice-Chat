package com.hurry.voicechat

import android.app.Application
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.PlatformContext
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.request.CachePolicy
import okio.Path.Companion.toPath

/**
 * Shared image loader for the native app.
 * Reuses room avatars, banners and room backgrounds between screens and room re-entry,
 * reducing repeated network downloads, decode work and scrolling stutter.
 *
 * Disk cache capacity is 3 GiB total (the existing 1 GiB plus the requested
 * additional 2 GiB). Coil manages this as one LRU cache so it can evict old
 * entries when the total limit is reached.
 */
class ZyoraApplication : Application(), SingletonImageLoader.Factory {
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .networkCachePolicy(CachePolicy.ENABLED)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("zyora_image_cache").absolutePath.toPath())
                    .maxSizeBytes(3L * 1024L * 1024L * 1024L)
                    .build()
            }
            .build()
    }
}
