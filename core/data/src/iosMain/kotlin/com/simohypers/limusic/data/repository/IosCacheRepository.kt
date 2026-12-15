package com.simohypers.limusic.data.repository

import com.simohypers.limusic.common.Config
import com.simohypers.limusic.data.download.IosDownloads
import com.simohypers.limusic.domain.repository.CacheRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/**
 * iOS has no ExoPlayer cache to measure or clear: AVPlayer buffers on its own and keeps nothing the
 * app can enumerate. Downloads are the app's own files, so the download cache answers with them:
 * the launch check in `SharedViewModel.checkIsRestoring` reads these keys to notice a row whose
 * file went away, and the library screen reads the size.
 *
 * Clearing is a no-op on purpose: downloads are removed through the download handler, which also
 * resets the song rows; deleting the files behind its back would leave rows claiming a copy.
 */
internal class IosCacheRepository : CacheRepository {
    override suspend fun getCacheSize(cacheName: String): Long =
        withContext(Dispatchers.IO) {
            if (cacheName == Config.DOWNLOAD_CACHE) IosDownloads.totalBytes() else 0L
        }

    override fun clearCache(cacheName: String) = Unit

    override suspend fun getAllCacheKeys(cacheName: String): List<String> =
        withContext(Dispatchers.IO) {
            if (cacheName == Config.DOWNLOAD_CACHE) IosDownloads.completedIds() else emptyList()
        }
}
