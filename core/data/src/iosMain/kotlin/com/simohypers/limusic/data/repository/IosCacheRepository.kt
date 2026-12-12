package com.simohypers.limusic.data.repository

import com.simohypers.limusic.domain.repository.CacheRepository

/**
 * iOS has no ExoPlayer cache to measure or clear: AVPlayer buffers on its own and keeps nothing
 * the app can enumerate, and downloads are not implemented yet. The settings screen still asks for
 * this repository, so it answers zero rather than failing the Koin graph on the first composition
 * (a missing binding aborts the app at launch).
 */
internal class IosCacheRepository : CacheRepository {
    override suspend fun getCacheSize(cacheName: String): Long = 0L

    override fun clearCache(cacheName: String) = Unit

    override suspend fun getAllCacheKeys(cacheName: String): List<String> = emptyList()
}
