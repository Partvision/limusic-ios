package com.simohypers.limusic.data.mediaservice

import com.simohypers.limusic.domain.data.entities.SongEntity
import com.simohypers.limusic.domain.data.model.download.DownloadQueue
import com.simohypers.limusic.domain.mediaservice.handler.DownloadHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Downloads are an Android feature for now: they go through ExoPlayer's download cache and the
 * bundled ffmpeg, neither of which exists on iOS. The queue stays empty and every request is
 * reported as refused, which is how the UI already tells the user YouTube would not give it the
 * file. The binding exists so the screens that inject this handler do not take the app down.
 */
internal class IosDownloadHandler : DownloadHandler {
    private val _queue = MutableStateFlow(DownloadQueue())

    override val queue: StateFlow<DownloadQueue> = _queue.asStateFlow()

    override suspend fun downloadTracks(songs: List<SongEntity>): List<String> = songs.map { it.videoId }

    override fun removeDownload(videoId: String) = Unit

    override suspend fun releaseDownloads(videoIds: List<String>) = Unit

    override fun removeAllDownloads() = Unit

    override fun setPaused(paused: Boolean) = Unit

    override fun resumeLeftovers() = Unit
}
