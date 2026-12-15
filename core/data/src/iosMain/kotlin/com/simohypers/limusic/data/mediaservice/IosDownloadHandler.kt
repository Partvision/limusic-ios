package com.simohypers.limusic.data.mediaservice

import com.simohypers.limusic.common.OFFLINE_FILE_LIMIT
import com.simohypers.limusic.common.OFFLINE_FREE_RESERVE
import com.simohypers.limusic.common.canReserveOffline
import com.simohypers.limusic.common.isCompleteTransfer
import com.simohypers.limusic.common.isSafeOfflineId
import com.simohypers.limusic.data.download.IosDownloads
import com.simohypers.limusic.domain.data.entities.DownloadState
import com.simohypers.limusic.domain.data.entities.SongEntity
import com.simohypers.limusic.domain.data.model.download.DownloadQueue
import com.simohypers.limusic.domain.data.player.PlaybackRefusals
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.mediaservice.handler.DownloadHandler
import com.simohypers.limusic.domain.repository.SongRepository
import com.simohypers.limusic.domain.repository.StreamRepository
import com.simohypers.limusic.logger.Logger
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.lastOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.readByteArray
import kotlin.concurrent.Volatile
import okio.FileSystem
import okio.HashingSink
import okio.Path.Companion.toPath
import okio.buffer
import okio.use

/**
 * Offline audio on iOS: resolve the same AAC stream the player uses, write it to
 * `Documents/downloads`, and mark the song row downloaded.
 *
 * The queue lives in this process. A track that was downloading when the app was killed comes back
 * as not downloaded at the next launch ([resumeLeftovers]); finished files are found again by
 * scanning the folder, so the database is never the only witness.
 */
internal class IosDownloadHandler(
    private val streamRepository: StreamRepository,
    private val songRepository: SongRepository,
    private val dataStoreManager: DataStoreManager,
) : DownloadHandler {
    private val _queue = MutableStateFlow(DownloadQueue())
    override val queue: StateFlow<DownloadQueue> = _queue.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val http = HttpClient(Darwin)
    private val mutex = Mutex()
    private val pending = ArrayDeque<SongEntity>()
    private var worker: Job? = null

    @Volatile private var paused = false
    @Volatile private var active = false

    /** [pending]`s size, readable without the lock; the queue counts it on every publish. */
    @Volatile private var queued = 0

    /** The track the worker is writing right now, so a removal leaves its open `.part` to the worker. */
    @Volatile private var activeId: String? = null

    /** Tracks removed while a download was running; the worker checks this before writing state. */
    private val cancelled = mutableSetOf<String>()

    override suspend fun downloadTracks(songs: List<SongEntity>): List<String> {
        if (songs.isEmpty()) return emptyList()
        // A playlist page may not have stored every song yet; the state lives on the row.
        songRepository.insertSongs(songs)
        val refused = mutableListOf<String>()
        val alreadyOnDisk = mutableListOf<String>()
        val wanted =
            songs
                .distinctBy { it.videoId }
                .filter { it.downloadState == DownloadState.STATE_NOT_DOWNLOADED }
                .filter { song ->
                    val reason = PlaybackRefusals.reasonFor(song.videoId)
                    when {
                        // The id becomes a file name; one that could escape the downloads folder is
                        // refused here rather than trusted by four different path builders.
                        !isSafeOfflineId(song.videoId) -> {
                            Logger.w("Download", "refusing unsafe id")
                            refused += song.videoId
                            false
                        }
                        song.videoId in PlaybackRefusals.refusedDownloads.value || reason != null -> {
                            refused += song.videoId
                            false
                        }
                        IosDownloads.fileFor(song.videoId) != null -> {
                            // The row missed the folder: repair it without fetching anything.
                            alreadyOnDisk += song.videoId
                            false
                        }
                        else -> true
                    }
                }
        if (alreadyOnDisk.isNotEmpty()) {
            songRepository.updateDownloadStates(alreadyOnDisk, DownloadState.STATE_DOWNLOADED)
        }
        if (wanted.isNotEmpty()) {
            songRepository.updateDownloadStates(wanted.map { it.videoId }, DownloadState.STATE_PREPARING)
            mutex.withLock {
                wanted.forEach { cancelled.remove(it.videoId) }
                pending.addAll(wanted)
                queued = pending.size
                if (worker == null) worker = scope.launch { runQueue() }
            }
            publishQueue()
        }
        return refused
    }

    override fun removeDownload(videoId: String) {
        scope.launch {
            mutex.withLock {
                cancelled += videoId
                pending.removeAll { it.videoId == videoId }
                queued = pending.size
                publishQueue()
            }
            IosDownloads.delete(videoId, includePartial = activeId != videoId)
            songRepository.updateDownloadState(videoId, DownloadState.STATE_NOT_DOWNLOADED)
        }
    }

    override suspend fun releaseDownloads(videoIds: List<String>) {
        if (videoIds.isEmpty()) return
        // The collection's own state must already be cleared: this is what keeps a shared track.
        val kept = songRepository.keptVideoIds()
        val released = videoIds.filterNot { it in kept }
        mutex.withLock {
            released.forEach { cancelled += it }
            pending.removeAll { it.videoId in released }
            queued = pending.size
            publishQueue()
        }
        released.forEach {
            IosDownloads.delete(it, includePartial = activeId != it)
            songRepository.updateDownloadState(it, DownloadState.STATE_NOT_DOWNLOADED)
        }
    }

    override fun removeAllDownloads() {
        scope.launch {
            mutex.withLock {
                pending.clear()
                queued = 0
                cancelled.clear()
                worker?.cancel()
                worker = null
                publishQueue()
            }
            IosDownloads.deleteAll()
            songRepository.forgetAllDownloads()
            _queue.value = DownloadQueue()
        }
    }

    override fun setPaused(paused: Boolean) {
        this.paused = paused
        _queue.update { it.copy(paused = paused) }
        if (!paused) {
            scope.launch {
                mutex.withLock {
                    if (worker == null && pending.isNotEmpty()) worker = scope.launch { runQueue() }
                }
            }
        }
    }

    override fun resumeLeftovers() {
        scope.launch {
            IosDownloads.cleanPartials()
            // Receipts are checked here and not on every play: a file that was truncated or
            // replaced is removed once, at launch, and its row goes back to not downloaded.
            val (completed, dropped) = IosDownloads.verifyAll()
            songRepository.reconcileDownloads(active = emptyList(), completed = completed)
            if (dropped.isNotEmpty()) {
                songRepository.updateDownloadStates(dropped, DownloadState.STATE_NOT_DOWNLOADED)
                Logger.w("Download", "${dropped.size} download(s) failed their receipt and were removed")
            }
            Logger.i("Download", "${completed.size} track(s) already on disk")
        }
    }

    private suspend fun runQueue() {
        while (true) {
            val song =
                mutex.withLock {
                    if (paused) {
                        worker = null
                        return@withLock null
                    }
                    val next = pending.removeFirstOrNull()
                    queued = pending.size
                    if (next == null) worker = null
                    next
                } ?: return
            downloadOne(song)
        }
    }

    private suspend fun downloadOne(song: SongEntity) {
        val videoId = song.videoId
        val wasCancelled = mutex.withLock { cancelled.remove(videoId) }
        if (wasCancelled) return

        activeId = videoId
        active = true
        publishQueue()
        songRepository.updateDownloadState(videoId, DownloadState.STATE_DOWNLOADING)
        try {
            val url =
                streamRepository
                    .getStream(dataStoreManager, videoId, isDownloading = true, isVideo = false)
                    .filterNotNull()
                    .lastOrNull()
            if (url == null) {
                throw IllegalStateException(PlaybackRefusals.reasonFor(videoId) ?: "no stream")
            }
            // getStream pins its URL to one byte window for ExoPlayer (`&range=0-<size>`, 10 MB when
            // the response carried no length). One GET has to read the whole track, so drop it.
            val downloadUrl = url.substringBefore("&range=")
            val part = IosDownloads.partPath(videoId).toPath()
            var received = 0L
            var digest = ""
            // Both numbers are read before writing: the library ceiling and the free-space
            // reserve have to be decided on, not discovered when the disk fills.
            val used = IosDownloads.totalBytes()
            val free = IosDownloads.freeBytes()
            if (free < OFFLINE_FREE_RESERVE) throw IllegalStateException("storage: less than the reserve is free")
            http
                .prepareGet(downloadUrl) {
                    header(HttpHeaders.UserAgent, DOWNLOAD_USER_AGENT)
                    header(HttpHeaders.Accept, "*/*")
                }.execute { response ->
                    if (!response.status.isSuccess()) {
                        throw IllegalStateException("HTTP ${response.status.value}")
                    }
                    val total = response.headers[HttpHeaders.ContentLength]?.toLongOrNull() ?: 0L
                    // A server that declares the size is held to it; a chunked response has no
                    // size to reserve against, so the per-track cap is enforced while streaming.
                    if (total > 0L && !canReserveOffline(total, used, free)) {
                        throw IllegalStateException("storage: $total bytes does not fit")
                    }
                    val channel = response.bodyAsChannel()
                    // Hashing as the bytes go past costs nothing and is what the receipt records.
                    val hashing = HashingSink.sha256(FileSystem.SYSTEM.sink(part))
                    val sink = hashing.buffer()
                    try {
                        while (!channel.isClosedForRead) {
                            val packet = channel.readRemaining(DOWNLOAD_BUFFER_BYTES)
                            while (!packet.exhausted()) {
                                val bytes = packet.readByteArray()
                                received += bytes.size
                                if (total > 0L) {
                                    if (received > total) throw IllegalStateException("stream longer than declared")
                                    _queue.update { it.copy(progress = (received.toFloat() / total).coerceIn(0f, 1f)) }
                                } else if (received > OFFLINE_FILE_LIMIT) {
                                    throw IllegalStateException("stream exceeds the per-track limit")
                                }
                                sink.write(bytes)
                            }
                        }
                        sink.flush()
                    } finally {
                        sink.close()
                    }
                    digest = hashing.hash.hex()
                    // A body that ends cleanly but early looks exactly like a finished download.
                    if (total > 0L && !isCompleteTransfer(total, received)) {
                        throw IllegalStateException("truncated: $received of $total bytes")
                    }
                }
            if (received <= 0L) throw IllegalStateException("empty stream")

            IosDownloads.finish(videoId, received, digest)
            if (mutex.withLock { cancelled.remove(videoId) }) {
                IosDownloads.delete(videoId)
                songRepository.updateDownloadState(videoId, DownloadState.STATE_NOT_DOWNLOADED)
                return
            }
            songRepository.updateDownloadState(videoId, DownloadState.STATE_DOWNLOADED)
            _queue.update { it.copy(done = it.done + 1, progress = 0f) }
            Logger.i("Download", "saved $videoId, ${received / 1024} KB, sha256 ${digest.take(12)}")
        } catch (c: CancellationException) {
            runCatching { FileSystem.SYSTEM.delete(IosDownloads.partPath(videoId).toPath(), mustExist = false) }
            throw c
        } catch (t: Throwable) {
            IosDownloads.delete(videoId)
            songRepository.updateDownloadState(videoId, DownloadState.STATE_NOT_DOWNLOADED)
            val reason = PlaybackRefusals.reasonFor(videoId)
            if (reason != null) PlaybackRefusals.rememberDownloadRefusals(listOf(videoId))
            _queue.update { it.copy(failed = it.failed + 1, progress = 0f) }
            Logger.e("Download", "failed for $videoId: ${t.message}")
        } finally {
            activeId = null
            active = false
            publishQueue()
        }
    }

    private fun publishQueue() {
        _queue.update {
            it.copy(
                remaining = queued + if (active) 1 else 0,
                paused = paused,
            )
        }
    }

    private companion object {
        const val DOWNLOAD_BUFFER_BYTES = 64L * 1024L
        const val DOWNLOAD_USER_AGENT =
            "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) " +
                "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1"
    }
}
