package com.simohypers.limusic.domain.repository

import com.simohypers.limusic.domain.data.entities.NewFormatEntity
import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.utils.Resource
import kotlinx.coroutines.flow.Flow

interface StreamRepository {
    suspend fun insertNewFormat(newFormat: NewFormatEntity)

    fun getNewFormat(videoId: String): Flow<NewFormatEntity?>

    suspend fun getFormatFlow(videoId: String): Flow<NewFormatEntity?>

    fun getStream(
        dataStoreManager: DataStoreManager,
        videoId: String,
        isDownloading: Boolean,
        isVideo: Boolean,
        muxed: Boolean = false, // m3u8 or mp4 (both contain audio and video)
    ): Flow<String?>

    /**
     * The watch-history ping for a play; emits the HTTP status, 0 on failure. With [params] it is
     * a watch-time report to the play's watch-time URL ([com.simohypers.limusic.domain.mediaservice.WatchTime]).
     */
    fun initPlayback(
        playback: String,
        cpn: String,
        playlistId: String?,
        params: Map<String, String>? = null,
    ): Flow<Int>

    /**
     * The tracking block for a play of [videoId], used once (desktop #764): the stream's own, taken
     * off its format row, else a fresh one when an earlier play spent it or it expired. Null when
     * YouTube gave none.
     */
    suspend fun takePlaybackPing(videoId: String): PlaybackPing?


    fun getFullMetadata(videoId: String): Flow<Resource<Track>>

    fun is403Url(url: String): Flow<Boolean>

    suspend fun invalidateFormat(videoId: String)

    /**
     * Drops the cached URL of [videoId] without blaming the client that served it.
     *
     * [invalidateFormat] means "this stream died in the player": it also keeps the extractor away
     * from that video for half an hour. An item that never produced a single sample is not that
     * case — a slow start or a stale URL is not proof the client is broken — so the retry asks the
     * same client again with a freshly signed URL instead of banning it.
     */
    suspend fun expireFormat(videoId: String)

    /**
     * Which client produced this video's stream, for the info sheet: this run's resolve, else what
     * [streamUrl] (the saved URL it plays from) names. Null when neither says.
     */
    fun getExtractSource(
        videoId: String,
        streamUrl: String?,
    ): String?
}
/** Where a play registers in watch history ([url]) and reports its watch time, and its cpn. */
data class PlaybackPing(
    val url: String,
    val watchtimeUrl: String?,
    val cpn: String,
)
