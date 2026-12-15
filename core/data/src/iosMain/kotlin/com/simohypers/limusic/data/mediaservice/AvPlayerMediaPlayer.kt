package com.simohypers.limusic.data.mediaservice

import com.simohypers.limusic.common.MERGING_DATA_TYPE
import com.simohypers.limusic.data.download.IosDownloads
import com.simohypers.limusic.domain.data.entities.NewFormatEntity
import com.simohypers.limusic.domain.data.player.GenericCastState
import com.simohypers.limusic.domain.data.player.GenericMediaItem
import com.simohypers.limusic.domain.data.player.GenericPlaybackParameters
import com.simohypers.limusic.domain.data.player.PlayerConstants
import com.simohypers.limusic.domain.data.player.PlayerError
import com.simohypers.limusic.domain.extension.now
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.mediaservice.player.MediaPlayerInterface
import com.simohypers.limusic.domain.mediaservice.player.MediaPlayerListener
import com.simohypers.limusic.domain.repository.StreamRepository
import com.simohypers.limusic.logger.Logger
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.lastOrNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemFailedToPlayToEndTimeErrorKey
import platform.AVFoundation.AVPlayerItemFailedToPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemPlaybackStalledNotification
import platform.AVFoundation.AVPlayerItemStatusFailed
import platform.AVFoundation.AVPlayerItemStatusReadyToPlay
import platform.AVFoundation.AVPlayerTimeControlStatusPaused
import platform.AVFoundation.AVPlayerTimeControlStatusPlaying
import platform.AVFoundation.AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.CMTimeRangeValue
import platform.AVFoundation.addPeriodicTimeObserverForInterval
import platform.AVFoundation.automaticallyWaitsToMinimizeStalling
import platform.AVFoundation.currentItem
import platform.AVFoundation.currentTime
import platform.AVFoundation.duration
import platform.AVFoundation.error
import platform.AVFoundation.loadedTimeRanges
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVFoundation.preventsDisplaySleepDuringVideoPlayback
import platform.AVFoundation.rate
import platform.AVFoundation.removeTimeObserver
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.seekToTime
import platform.AVFoundation.status
import platform.AVFoundation.timeControlStatus
import platform.AVFoundation.volume
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.CoreMedia.CMTimeRangeGetEnd
import platform.Foundation.NSNotificationCenter
import platform.UIKit.UIBackgroundTaskIdentifier
import platform.UIKit.UIApplication
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSError
import platform.Foundation.NSURL
import platform.Foundation.NSValue
import platform.darwin.NSObjectProtocol
import kotlin.math.roundToLong

/**
 * How many queue entries [AvPlayerMediaPlayer.preResolveNext] warms. Two, so a skip lands on a
 * track that is already resolved as well as the one that would have played next.
 */
private const val PRE_RESOLVE_AHEAD = 2

/**
 * A playing item whose clock stops without a command is a stall. AVPlayer reports it as
 * `WaitingToPlayAtSpecifiedRate` and is supposed to resume by itself; in practice a connection
 * that dies mid-track can leave it waiting forever (the reported "song stops halfway" symptom).
 * The periodic time observer cannot detect it, because AVPlayer stops calling it once the clock
 * stops. A watchdog on its own clock calls [AvPlayerMediaPlayer.tick] every 500 ms, and a track
 * that has not moved for [STALL_AFTER_MS] is reloaded at the same position with a fresh URL.
 */
private const val WATCHDOG_INTERVAL_MS = 500L
private const val STALL_AFTER_MS = 4_000L

/**
 * How long an item that has never produced a sample may sit at 0 ms before it counts as stalled.
 *
 * A freshly created `AVPlayerItem` takes a variable time to answer: the URL round trip, the first
 * moov atom, the first samples. On a phone that can take several seconds, and AVPlayer usually
 * posts a playback-stalled notification meanwhile. Flagging that as a dead stream reloaded the
 * track five seconds in, then blamed the extractor for the stream that had never failed.
 */
private const val STARTUP_STALL_AFTER_MS = 12_000L

/** Uninterrupted sound for this long clears the retry budget from an earlier recovery. */
private const val HEALTHY_AFTER_MS = 10_000L

/** Reloads after a stall before giving up, so a dead network cannot reload forever. */
private const val MAX_STALL_RECOVERIES = 3

/**
 * How close to the end counts as "finished", not "stalled": inside that window AVPlayer may sit
 * in `waiting` for a moment before delivering the end notification, and a reload there would
 * replay the last second instead of moving on.
 */
private const val STALL_MIN_REMAINING_MS = 2_000L

/**
 * How far the item's declared duration may exceed the catalog length before the catalog wins.
 *
 * AVFoundation reads some googlevideo AAC files as twice their real length: on 0.1.1 a 3:44 song
 * reported 7:28, kept `playing` with no sound past 3:44, and the seek bar put "half" at the end
 * of the audio. The track's own length (YouTube's `lengthSeconds`, stored with the format row) is
 * the authoritative one; the item's value is only kept when the two roughly agree.
 */
private const val DURATION_SLACK_MS = 3_000L

/**
 * A playable URL and the length the catalog gives for it (0 when unknown).
 *
 * The length travels with the URL because it is known at resolution time — the format row stores
 * YouTube's `lengthSeconds` — and [AvPlayerMediaPlayer.tick] needs it to sanity-check the item.
 */
private data class ResolvedStream(
    val url: String,
    val durationMs: Long,
)

/**
 * AVPlayer backend for [MediaPlayerInterface].
 *
 * The queue, the shuffle order and the repeat policy are owned by the common playback handler;
 * this class mirrors them and plays one item at a time. It deliberately starts from a single
 * AVPlayer rather than AVQueuePlayer: the handler replaces the whole queue often, and one item
 * makes a replacement an explicit, observable event.
 */
@OptIn(ExperimentalForeignApi::class)
internal class AvPlayerMediaPlayer(
    private val streamRepository: StreamRepository,
    private val dataStoreManager: DataStoreManager,
) : MediaPlayerInterface {
    private val player = AVPlayer().apply {
        automaticallyWaitsToMinimizeStalling = true
        preventsDisplaySleepDuringVideoPlayback = false
    }
    private val listeners = mutableListOf<MediaPlayerListener>()

    // The handler calls into the player from the main thread and AVPlayer wants its item swapped
    // there too; stream resolution is the only thing that leaves it.
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var resolveJob: Job? = null
    private var preResolveJob: Job? = null

    private var items = emptyList<GenericMediaItem>()
    private var index = -1
    private var playerItem: AVPlayerItem? = null
    private var endObserver: NSObjectProtocol? = null
    private var failureObserver: NSObjectProtocol? = null
    private var stallObserver: NSObjectProtocol? = null
    private var timeObserver: Any? = null
    private var watchdogJob: Job? = null

    private var currentState = PlayerConstants.STATE_IDLE
    private var lastIsPlaying = false
    private var lastLoading = false
    private var lastBufferedPosition = 0L
    private var lastDuration = 0L

    /** The catalog length of the current track, or 0 when it is unknown. */
    private var expectedDurationMs = 0L

    /** Guards [onEnded] against firing twice on the same item. */
    private var endHandled = false

    /** Whether the duration mismatch has been logged for the current item. */
    private var durationMismatchLogged = false

    private var stopped = false
    private var reportedFailure = false

    /** Reloads already tried for the current item, and whether the last one was reported. */
    private var recoveryAttempts = 0
    private var stallReported = false
    private var lastTimeControlStatus: Long = -1L

    /** Last position the clock actually reached, with the wall-clock mark when it did. */
    private var progressPositionMs = 0L
    private var progressMark = TimeSource.Monotonic.markNow()
    private var healthyMark: TimeMark? = null

    /**
     * Whether the current item has produced sound at all. A new item starts at 0 ms and stays
     * there while it buffers, which is not a stall; only an item that played and then stopped is.
     */
    private var itemHasPlayed = false

    /** Where the track should start once its URL is resolved; also holds a seek made meanwhile. */
    private var pendingPositionMs = 0L

    /**
     * The furthest second actually heard. AVPlayer can reset `currentTime` to 0 when an item fails;
     * a retry should resume where the sound stopped, not at the start of the song.
     */
    private var lastKnownPositionMs = 0L

    private var _playWhenReady = false
    private var _volume = 1f
    private var _playbackParameters = GenericPlaybackParameters.DEFAULT

    init {
        // Playback, not ambient: otherwise the silent switch mutes the app, like Media3 does not.
        AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryPlayback, error = null)
        AVAudioSession.sharedInstance().setActive(true, error = null)
        timeObserver =
            player.addPeriodicTimeObserverForInterval(CMTimeMakeWithSeconds(0.5, 600), null) {
                tick()
            }
        // AVPlayer's time observer stops firing when the time stops moving: exactly the state
        // the stall detector is looking for. Keep a timer that does not depend on playback.
        watchdogJob =
            scope.launch {
                while (isActive) {
                    delay(WATCHDOG_INTERVAL_MS)
                    tick()
                }
            }
        IosPlayback.player = player
    }

    // ---------------------------------------------------------------- playback control

    override fun play() {
        _playWhenReady = true
        stopped = false
        recoveryAttempts = 0
        stallReported = false
        endHandled = false
        progressPositionMs = currentPosition
        progressMark = TimeSource.Monotonic.markNow()
        healthyMark = null
        Logger.i("AvPlayer", "play at ${currentPosition}ms")
        player.play()
        applyRate()
        tick()
    }

    override fun pause() {
        _playWhenReady = false
        Logger.i("AvPlayer", "pause at ${currentPosition}ms")
        player.pause()
        tick()
    }

    override fun stop() {
        _playWhenReady = false
        stopped = true
        pendingPositionMs = 0L
        resolveJob?.cancel()
        IosEqualizer.detach(playerItem)
        playerItem = null
        detachItemObserver()
        player.replaceCurrentItemWithPlayerItem(null)
        player.pause()
        player.seekToTime(CMTimeMakeWithSeconds(0.0, 600))
        setState(PlayerConstants.STATE_IDLE)
        notifyIsPlaying(false)
        notifyLoading(false)
    }

    override fun seekTo(positionMs: Long) {
        // A seek is deliberate progress, not a stall: restart the watchdog window from here.
        // Never land past the catalog end, even if the caller used the item's inflated length.
        val target = if (expectedDurationMs > 0L) positionMs.coerceIn(0L, expectedDurationMs) else positionMs
        progressPositionMs = target
        progressMark = TimeSource.Monotonic.markNow()
        stallReported = false
        endHandled = false
        healthyMark = null
        if (playerItem == null) {
            // Still resolving: remember it, playResolved starts there.
            pendingPositionMs = target
            lastKnownPositionMs = target
            notifySeeked(target)
            return
        }
        player.seekToTime(
            CMTimeMakeWithSeconds(target / 1000.0, 600),
            toleranceBefore = CMTimeMakeWithSeconds(0.0, 600),
            toleranceAfter = CMTimeMakeWithSeconds(0.0, 600),
        )
        pendingPositionMs = positionMs
        lastKnownPositionMs = positionMs
        notifySeeked(positionMs)
    }

    override fun seekTo(
        mediaItemIndex: Int,
        positionMs: Long,
    ) {
        if (mediaItemIndex !in items.indices) return
        load(mediaItemIndex, positionMs, _playWhenReady, PlayerConstants.MEDIA_ITEM_TRANSITION_REASON_SEEK)
    }

    override fun seekBack() = seekTo((currentPosition - SEEK_STEP_MS).coerceAtLeast(0L))

    override fun seekForward() = seekTo(currentPosition + SEEK_STEP_MS)

    override fun seekToNext() {
        if (hasNextMediaItem()) {
            load(index + 1, 0L, _playWhenReady, PlayerConstants.MEDIA_ITEM_TRANSITION_REASON_AUTO)
        }
    }

    override fun seekToPrevious() {
        if (currentPosition > PREV_REWIND_MS) {
            seekTo(0L)
        } else {
            seekToPreviousMediaItem()
        }
    }

    override fun seekToPreviousMediaItem() {
        if (hasPreviousMediaItem()) {
            load(index - 1, 0L, _playWhenReady, PlayerConstants.MEDIA_ITEM_TRANSITION_REASON_AUTO)
        }
    }

    override fun prepare() = Unit

    // ---------------------------------------------------------------- queue

    override fun setMediaItem(mediaItem: GenericMediaItem) {
        items = listOf(mediaItem)
        index = -1
        notifyTimeline()
        load(0, 0L, _playWhenReady, PlayerConstants.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED)
    }

    override fun addMediaItem(mediaItem: GenericMediaItem) {
        items = items + mediaItem
        notifyTimeline()
    }

    override fun addMediaItem(
        index: Int,
        mediaItem: GenericMediaItem,
    ) {
        val at = index.coerceIn(0, items.size)
        items = items.toMutableList().apply { add(at, mediaItem) }
        if (at <= this.index) this.index++
        notifyTimeline()
    }

    override fun removeMediaItem(index: Int) {
        if (index !in items.indices) return
        val wasCurrent = index == this.index
        items = items.toMutableList().apply { removeAt(index) }
        when {
            wasCurrent -> {
                if (items.isEmpty()) clearMediaItems()
                else load(this.index.coerceAtMost(items.lastIndex), 0L, _playWhenReady, PlayerConstants.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED)
            }
            index < this.index -> this.index--
        }
        notifyTimeline()
    }

    override fun moveMediaItem(
        fromIndex: Int,
        toIndex: Int,
    ) {
        if (fromIndex !in items.indices || toIndex !in items.indices) return
        val list = items.toMutableList()
        val moved = list.removeAt(fromIndex)
        list.add(toIndex, moved)
        items = list
        index =
            when {
                fromIndex == index -> toIndex
                fromIndex < index && toIndex >= index -> index - 1
                fromIndex > index && toIndex <= index -> index + 1
                else -> index
            }
        notifyTimeline()
    }

    override fun clearMediaItems() {
        resolveJob?.cancel()
        pendingPositionMs = 0L
        items = emptyList()
        index = -1
        playerItem = null
        detachItemObserver()
        player.replaceCurrentItemWithPlayerItem(null)
        setState(PlayerConstants.STATE_IDLE)
        notifyTimeline()
    }

    override fun setQueue(
        items: List<GenericMediaItem>,
        currentIndex: Int,
        startPositionMs: Long,
        reload: Boolean,
        playWhenReady: Boolean?,
    ) {
        val target = currentIndex.coerceIn(0, items.lastIndex.coerceAtLeast(0))
        val same = !reload && items.getOrNull(target)?.mediaId == currentMediaItem?.mediaId
        this.items = items
        index = target
        playWhenReady?.let { _playWhenReady = it }
        if (items.isEmpty()) {
            clearMediaItems()
            return
        }
        if (same) {
            // The playing item stays; only the order around it changed.
            if (playWhenReady != null) {
                if (playWhenReady) player.play() else player.pause()
            }
            notifyTimeline()
        } else {
            load(target, startPositionMs, _playWhenReady, PlayerConstants.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED)
        }
    }

    override fun replaceMediaItem(
        index: Int,
        mediaItem: GenericMediaItem,
    ) {
        if (index !in items.indices) return
        items = items.toMutableList().apply { this[index] = mediaItem }
        if (index == this.index) {
            load(index, currentPosition, _playWhenReady, PlayerConstants.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED)
        }
        notifyTimeline()
    }

    override fun getMediaItemAt(index: Int): GenericMediaItem? = items.getOrNull(index)

    override fun getCurrentMediaTimeLine(): List<GenericMediaItem> = items

    /** The handler owns shuffle order; the player's own timeline is never shuffled. */
    override fun getUnshuffledIndex(shuffledIndex: Int): Int = shuffledIndex

    // ---------------------------------------------------------------- state

    override val isPlaying: Boolean
        get() = player.timeControlStatus == AVPlayerTimeControlStatusPlaying

    override val currentPosition: Long
        get() {
            val seconds = CMTimeGetSeconds(player.currentTime())
            val position = if (seconds.isFinite() && seconds >= 0.0) (seconds * 1000).roundToLong() else 0L
            // Past the real end the clock of a mis-declared item keeps running; never report a
            // position the track cannot have.
            return if (expectedDurationMs > 0L) position.coerceAtMost(expectedDurationMs) else position
        }

    override val duration: Long
        get() = lastDuration

    override val bufferedPosition: Long
        get() = lastBufferedPosition

    override val bufferedPercentage: Int
        get() = if (lastDuration <= 0L) 0 else (lastBufferedPosition * 100 / lastDuration).toInt().coerceIn(0, 100)

    override val currentMediaItem: GenericMediaItem?
        get() = items.getOrNull(index)

    override val currentMediaItemIndex: Int
        get() = index

    override val mediaItemCount: Int
        get() = items.size

    override val contentPosition: Long
        get() = currentPosition

    override val playbackState: Int
        get() = currentState

    override fun hasNextMediaItem(): Boolean =
        index + 1 < items.size || (repeatMode == PlayerConstants.REPEAT_MODE_ALL && items.size > 1)

    override fun hasPreviousMediaItem(): Boolean =
        index > 0 || (repeatMode == PlayerConstants.REPEAT_MODE_ALL && items.size > 1)

    override var shuffleModeEnabled: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            listeners.toList().forEach { it.onShuffleModeEnabledChanged(value, items) }
        }

    override var repeatMode: Int = PlayerConstants.REPEAT_MODE_OFF
        set(value) {
            if (field == value) return
            field = value
            listeners.toList().forEach { it.onRepeatModeChanged(value) }
        }

    override var playWhenReady: Boolean
        get() = _playWhenReady
        set(value) {
            _playWhenReady = value
            if (value) play() else pause()
        }

    override var playbackParameters: GenericPlaybackParameters
        get() = _playbackParameters
        set(value) {
            _playbackParameters = value
            applyRate()
        }

    override val audioSessionId: Int
        get() = PlayerConstants.AUDIO_SESSION_ID_UNSET

    override var volume: Float
        get() = _volume
        set(value) {
            _volume = value.coerceIn(0f, 1f)
            applyVolume()
            listeners.toList().forEach { it.onVolumeChanged(_volume) }
        }

    override var sleepFadeFactor: Float = 1f
        set(value) {
            field = value.coerceIn(0f, 1f)
            applyVolume()
        }

    override var crossfadeSuppressed: Boolean = false
    override var albumTrackIds: Set<String> = emptySet()
    override var skipSilenceEnabled: Boolean = false

    override fun setEqualizer(
        bandsDb: List<Float>,
        preampDb: Float,
    ) {
        IosEqualizer.settings(bandsDb, preampDb)
        // The handler emits the stored curve at startup and on every change, including while a
        // track plays: re-attaching is what makes the slider audible without a restart.
        IosEqualizer.applyTo(playerItem)
    }

    // ---------------------------------------------------------------- listeners

    override fun addListener(listener: MediaPlayerListener) {
        listeners += listener
    }

    override fun removeListener(listener: MediaPlayerListener) {
        listeners -= listener
    }

    override fun release() {
        detachItemObserver()
        IosEqualizer.detach(playerItem)
        playerItem = null
        resolveJob?.cancel()
        preResolveJob?.cancel()
        watchdogJob?.cancel()
        watchdogJob = null
        timeObserver?.let {
            player.removeTimeObserver(it)
            timeObserver = null
        }
        player.pause()
        player.replaceCurrentItemWithPlayerItem(null)
        if (IosPlayback.player === player) IosPlayback.player = null
        items = emptyList()
        index = -1
        listeners.clear()
        scope.cancel()
    }

    // ---------------------------------------------------------------- internals

    private fun load(
        newIndex: Int,
        positionMs: Long,
        play: Boolean,
        reason: Int,
    ) {
        val item = items.getOrNull(newIndex) ?: return
        index = newIndex
        stopped = false
        reportedFailure = false
        recoveryAttempts = 0
        stallReported = false
        endHandled = false
        expectedDurationMs = 0L
        durationMismatchLogged = false
        lastDuration = 0L
        progressPositionMs = positionMs
        progressMark = TimeSource.Monotonic.markNow()
        healthyMark = null
        _playWhenReady = play
        pendingPositionMs = positionMs
        lastKnownPositionMs = positionMs
        resolveJob?.cancel()
        detachItemObserver()
        playerItem = null
        player.replaceCurrentItemWithPlayerItem(null)

        setState(PlayerConstants.STATE_BUFFERING)
        notifyLoading(true)
        listeners.toList().forEach { it.onMediaItemTransition(item, reason) }
        notifyTimeline()
        Logger.d("AvPlayer", "load $newIndex ${item.mediaId} at ${positionMs}ms (play=$play)")

        // The queue only carries video ids; turning one into a playable URL is a network round
        // trip (AVPlayer cannot read youtube.com itself), so it happens off this call.
        resolveJob =
            scope.launch {
                val resolved =
                    try {
                        resolveUri(item)
                    } catch (c: CancellationException) {
                        throw c
                    } catch (t: Throwable) {
                        Logger.e("AvPlayer", "resolve failed for ${item.mediaId}: ${t.message}")
                        null
                    }
                if (resolved == null) {
                    failLoad(item, "Aucun flux lisible pour ${item.mediaId}")
                } else {
                    playResolved(newIndex, item, resolved)
                }
            }

        preResolveNext(newIndex)
    }

    /**
     * Warms the formats of the next queue entries while the current one plays.
     *
     * A cold resolve is a YouTube round trip (`getStream`), measured on device at 0.6–2.5 s, and
     * it is the gap between two songs; a fresh format row already in the database costs one read.
     * Resolving writes that row, so the next [load] finds it warm and starts almost at once. The
     * job is cancelled whenever the queue moves, and its failures are logged quietly because a
     * stream YouTube refuses here will be resolved (and reported) properly when it is reached.
     */
    private fun preResolveNext(from: Int) {
        preResolveJob?.cancel()
        val upcoming = (from + 1..from + PRE_RESOLVE_AHEAD).mapNotNull { items.getOrNull(it) }
        if (upcoming.isEmpty()) return
        preResolveJob =
            scope.launch {
                for (item in upcoming) {
                    try {
                        resolveUri(item)
                    } catch (c: CancellationException) {
                        throw c
                    } catch (t: Throwable) {
                        Logger.w("AvPlayer", "pre-resolve failed for ${item.mediaId}: ${t.message}")
                    }
                }
            }
    }

    /**
     * Turns a queue entry into something AVPlayer can open.
     *
     * Queue entries are video ids (the Android player resolves them inside its MediaSource), plain
     * sandbox paths for files, or already-resolved http(s)/HLS URLs. Only the first kind needs a
     * lookup: the format row is reused until it expires, then YouTube is asked again.
     */
    private suspend fun resolveUri(item: GenericMediaItem): ResolvedStream? {
        val raw = item.uri?.takeIf { it.isNotBlank() } ?: item.mediaId
        if (raw.startsWith("http://") || raw.startsWith("https://") || raw.startsWith("file://")) {
            return ResolvedStream(raw, 0L)
        }

        val isVideo = raw.startsWith(MERGING_DATA_TYPE.VIDEO)
        val videoId = raw.removePrefix(MERGING_DATA_TYPE.VIDEO)
        val cacheKey = if (isVideo) "${MERGING_DATA_TYPE.VIDEO}$videoId" else videoId
        val cached = streamRepository.getNewFormat(cacheKey).firstOrNull()

        // A downloaded track never touches the network, even when its format row has expired.
        if (!isVideo) {
            val local = IosDownloads.fileFor(videoId)
            if (local != null) {
                Logger.i("AvPlayer", "local file for $videoId")
                return ResolvedStream(local, cached?.durationMs() ?: 0L)
            }
        }

        val cachedUrl = if (isVideo) cached?.videoUrl else cached?.audioUrl
        if (cached != null && cachedUrl != null && cached.expiredTime > now()) {
            Logger.d("AvPlayer", "cached stream for $videoId (itag ${cached.itag})")
            return ResolvedStream(cachedUrl, cached.durationMs())
        }

        val fresh =
            streamRepository
                .getStream(dataStoreManager, videoId, isDownloading = false, isVideo = isVideo)
                .filterNotNull()
                .lastOrNull()
        if (fresh == null) {
            Logger.e("AvPlayer", "no stream URL for $videoId")
            return null
        }
        // getStream writes the format row (length included) before it emits the URL, so a fresh
        // row holds the catalog length for the stream we just got. A live stream writes none, and
        // a row left by an earlier play is expired: neither may cap anything.
        val row = streamRepository.getNewFormat(cacheKey).firstOrNull()?.takeIf { it.expiredTime > now() }
        return ResolvedStream(withoutRange(fresh), row?.durationMs() ?: 0L)
    }

    /** The catalog length of a format row, in milliseconds, or 0 when YouTube did not give one. */
    private fun NewFormatEntity.durationMs(): Long {
        val seconds = lengthSeconds ?: 0
        if (seconds > 0) return seconds * 1000L
        // No length in the response: bytes over average bitrate is the same track to within a
        // percent, which is all the sanity check above needs.
        val bytes = contentLength ?: 0L
        val bitsPerSecond = bitrate ?: 0
        return if (bytes > 0L && bitsPerSecond > 0) bytes * 8000L / bitsPerSecond else 0L
    }

    /**
     * `getStream` tailors its URL to ExoPlayer: a fixed `range=0-<size>` query keeps the byte
     * window deterministic there. AVPlayer negotiates ranges through HTTP headers itself and the
     * same query would pin it to that one window, so hand it the plain URL.
     */
    private fun withoutRange(url: String): String = url.substringBefore("&range=")

    /**
     * The row [resolveUri] caches a stream under: the id itself, video prefix included. Null for
     * entries that already carry their own URL (`http(s)://`, `file://`), which have no row to
     * invalidate and whose string must never be fed to the stream failure tracker.
     */
    private fun formatCacheKey(item: GenericMediaItem?): String? {
        val raw = item?.uri?.takeIf { it.isNotBlank() } ?: item?.mediaId ?: return null
        if (raw.startsWith("http://") || raw.startsWith("https://") || raw.startsWith("file://")) return null
        return raw
    }

    private fun playResolved(
        targetIndex: Int,
        item: GenericMediaItem,
        stream: ResolvedStream,
    ) {
        if (stopped || index != targetIndex || items.getOrNull(targetIndex)?.mediaId != item.mediaId) return
        val url = stream.url
        val nsUrl =
            if (url.startsWith("http://") || url.startsWith("https://")) {
                NSURL.URLWithString(url)
            } else {
                NSURL.fileURLWithPath(url)
            } ?: return

        expectedDurationMs =
            if (stream.durationMs > 0L) stream.durationMs else expectedDurationMs
        endHandled = false

        detachItemObserver()
        val asset = AVURLAsset(uRL = nsUrl, options = null)
        val newItem = AVPlayerItem(asset = asset)
        IosEqualizer.detach(playerItem)
        playerItem = newItem
        player.replaceCurrentItemWithPlayerItem(newItem)
        attachItemObserver(newItem)
        IosEqualizer.applyTo(newItem)
        // A reload starts a fresh watch window: the stall report belongs to the item we just left.
        // recoveryAttempts is deliberately kept so a track that keeps dying still stops after 3 tries.
        stallReported = false
        progressPositionMs = pendingPositionMs
        progressMark = TimeSource.Monotonic.markNow()
        healthyMark = null
        itemHasPlayed = false
        reportedFailure = false

        // A position saved while the item declared twice its length can sit past the real end.
        // Clamp it to the catalog length, and restart at 0 when it lands in the last seconds.
        val startMs =
            if (expectedDurationMs > 0L && pendingPositionMs >= expectedDurationMs - 2_000L) {
                if (pendingPositionMs > 2_000L) 0L else pendingPositionMs
            } else {
                pendingPositionMs
            }
        if (startMs != pendingPositionMs) {
            Logger.i("AvPlayer", "resume at ${pendingPositionMs}ms is past ${expectedDurationMs}ms, starting at ${startMs}ms")
            pendingPositionMs = startMs
            lastKnownPositionMs = startMs
        }
        if (startMs > 0L) {
            player.seekToTime(
                CMTimeMakeWithSeconds(startMs / 1000.0, 600),
                toleranceBefore = CMTimeMakeWithSeconds(0.0, 600),
                toleranceAfter = CMTimeMakeWithSeconds(0.0, 600),
            )
            lastKnownPositionMs = startMs
        }
        if (_playWhenReady) {
            player.play()
            applyRate()
        } else {
            player.pause()
        }
    }

    private fun failLoad(
        item: GenericMediaItem,
        message: String,
    ) {
        setState(PlayerConstants.STATE_IDLE)
        notifyIsPlaying(false)
        notifyLoading(false)
        Logger.e("AvPlayer", "load failed for ${item.mediaId}: $message")
        listeners.toList().forEach {
            it.onPlayerError(
                PlayerError(
                    errorCode = 0,
                    errorCodeName = "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED",
                    message = message,
                ),
            )
        }
    }

    private fun attachItemObserver(item: AVPlayerItem) {
        endObserver =
            NSNotificationCenter.defaultCenter.addObserverForName(
                name = AVPlayerItemDidPlayToEndTimeNotification,
                `object` = item,
                queue = NSOperationQueue.mainQueue,
            ) {
                if (playerItem === item) onEnded()
            }
        // The other way an item stops: not an error status, just no more sound leaving the player.
        // AVFoundation posts this when the connection dies past the buffered part, and the item
        // stays READY, so without this listener the stop had no explanation in the log.
        failureObserver =
            NSNotificationCenter.defaultCenter.addObserverForName(
                name = AVPlayerItemFailedToPlayToEndTimeNotification,
                `object` = item,
                queue = NSOperationQueue.mainQueue,
            ) { notification ->
                if (playerItem !== item) return@addObserverForName
                val error = notification?.userInfo?.get(AVPlayerItemFailedToPlayToEndTimeErrorKey) as? NSError
                Logger.e(
                    "AvPlayer",
                    "failed to play to end at ${currentPosition}ms: code=${error?.code} '${error?.localizedDescription}'",
                )
                onFailedToPlayToEnd()
            }
        // AVFoundation tells us itself when the bytes stop arriving, which is faster than the
        // watchdog and also covers the background case where timers may be throttled.
        stallObserver =
            NSNotificationCenter.defaultCenter.addObserverForName(
                name = AVPlayerItemPlaybackStalledNotification,
                `object` = item,
                queue = NSOperationQueue.mainQueue,
            ) {
                if (playerItem !== item || stopped || !_playWhenReady) return@addObserverForName
                Logger.w("AvPlayer", "AVFoundation reports a stall at ${currentPosition}ms")
                // Early in an item's life AVPlayer posts this while it buffers the first samples.
                // That is not a dead stream: the watchdog owns the startup window.
                if (!itemHasPlayed) return@addObserverForName
                if (progressMark.elapsedNow() >= 1.seconds) tryRecover("stalled")
            }
    }

    private fun detachItemObserver() {
        endObserver?.let {
            NSNotificationCenter.defaultCenter.removeObserver(it)
            endObserver = null
        }
        failureObserver?.let {
            NSNotificationCenter.defaultCenter.removeObserver(it)
            failureObserver = null
        }
        stallObserver?.let {
            NSNotificationCenter.defaultCenter.removeObserver(it)
            stallObserver = null
        }
    }

    private fun onEnded() {
        Logger.i("AvPlayer", "ended at ${currentPosition}ms of ${lastDuration}ms")
        if (repeatMode == PlayerConstants.REPEAT_MODE_ONE) {
            player.seekToTime(CMTimeMakeWithSeconds(0.0, 600))
            // A fresh pass deserves its own end detection.
            endHandled = false
            progressPositionMs = 0L
            progressMark = TimeSource.Monotonic.markNow()
            lastKnownPositionMs = 0L
            if (_playWhenReady) player.play()
            return
        }
        val next =
            when {
                index + 1 < items.size -> index + 1
                repeatMode == PlayerConstants.REPEAT_MODE_ALL && items.isNotEmpty() -> 0
                else -> -1
            }
        if (next >= 0) {
            load(next, 0L, _playWhenReady, PlayerConstants.MEDIA_ITEM_TRANSITION_REASON_AUTO)
        } else {
            setState(PlayerConstants.STATE_ENDED)
            notifyIsPlaying(false)
            notifyLoading(false)
        }
    }

    private fun tick() {
        val item = playerItem ?: return
        if (stopped) return
        if (item.status == AVPlayerItemStatusFailed) {
            if (!reportedFailure) {
                reportedFailure = true
                val error = item.error
                Logger.e(
                    "AvPlayer",
                    "item failed at ${currentPosition}ms: code=${error?.code} '${error?.localizedDescription}' userInfo=${error?.userInfo}",
                )
                // The URL may have expired between the format row being written and this play;
                // mark it stale so the retry resolves a fresh one.
                if (!tryRecover("item failed")) {
                    invalidateCurrentFormat()
                    reportFailure(error)
                }
            }
            return
        }
        val seconds = CMTimeGetSeconds(item.duration)
        val itemDurationMs = if (seconds.isFinite() && seconds > 0.0) (seconds * 1000).roundToLong() else 0L
        // See [DURATION_SLACK_MS]: AVFoundation can read a googlevideo AAC as twice its length.
        val capped = expectedDurationMs > 0L && itemDurationMs > expectedDurationMs + DURATION_SLACK_MS
        lastDuration = if (capped) expectedDurationMs else itemDurationMs
        if (capped && !durationMismatchLogged) {
            durationMismatchLogged = true
            Logger.w(
                "AvPlayer",
                "item says ${itemDurationMs}ms but the catalog says ${expectedDurationMs}ms, using the catalog",
            )
        }
        lastBufferedPosition = bufferedEndMs(item)

        val control = player.timeControlStatus
        val playing = control == AVPlayerTimeControlStatusPlaying
        val position = currentPosition
        if (playing) lastKnownPositionMs = position
        if (position > 0L) itemHasPlayed = true
        if (control != lastTimeControlStatus) {
            lastTimeControlStatus = control
            // Every commanded and uncommanded stop passes through here: an item that ends early,
            // a stall and a pause all show up as one line with the position it happened at.
            Logger.i(
                "AvPlayer",
                "time control ${timeControlName(control)} at ${position}ms/${lastDuration}ms " +
                    "(playWhenReady=$_playWhenReady, itemStatus=${item.status})",
            )
        }

        // The item keeps its clock running past the real end of a mis-declared stream, with no
        // samples left to play: nothing would ever notify the end. Move the queue on at the end
        // the catalog gives, once the item has clearly outlived it.
        if (
            _playWhenReady &&
            !endHandled &&
            expectedDurationMs > 0L &&
            itemDurationMs > expectedDurationMs + DURATION_SLACK_MS &&
            position >= expectedDurationMs
        ) {
            endHandled = true
            Logger.i(
                "AvPlayer",
                "catalog end at ${position}ms of ${expectedDurationMs}ms (item says ${itemDurationMs}ms)",
            )
            onEnded()
            return
        }

        // Wall-clock progress, not tick counts: the time observer and the watchdog fire at
        // different rates, and a frozen clock may still claim `playing`. Any forward move, or a
        // large jump (seek), starts a fresh window.
        if (position > progressPositionMs + 250 || position < progressPositionMs - 1_500) {
            progressPositionMs = position
            progressMark = TimeSource.Monotonic.markNow()
        }
        val sinceProgressMs = progressMark.elapsedNow().inWholeMilliseconds
        val stallWindowMs = if (itemHasPlayed) STALL_AFTER_MS else STARTUP_STALL_AFTER_MS

        // Sound is wanted, the item is loaded, and the clock has stopped short of the end: that
        // is the "song stops halfway" state. AVPlayer waits instead of failing, so reload the
        // item at the same second with a freshly signed URL. An item that never started gets the
        // longer [STARTUP_STALL_AFTER_MS] window: buffering is not a dead stream.
        val stalled =
            _playWhenReady &&
                item.status == AVPlayerItemStatusReadyToPlay &&
                lastDuration > 0L &&
                position < lastDuration - STALL_MIN_REMAINING_MS &&
                sinceProgressMs >= stallWindowMs
        if (stalled) {
            healthyMark = null
            if (recoveryAttempts < MAX_STALL_RECOVERIES) {
                if (resolveJob?.isActive != true) tryRecover(if (itemHasPlayed) "stalled" else "never started")
            } else if (!stallReported) {
                // Out of retries and the clock still is not moving: report it so the queue moves on.
                stallReported = true
                Logger.e("AvPlayer", "still stalled at ${position}ms after $recoveryAttempts retries")
                invalidateCurrentFormat()
                reportFailure(null)
            }
        } else if (playing && sinceProgressMs < 1_000) {
            val mark = healthyMark ?: TimeSource.Monotonic.markNow().also { healthyMark = it }
            // Ten seconds of uninterrupted sound: the previous stall is behind us.
            if (mark.elapsedNow().inWholeMilliseconds >= HEALTHY_AFTER_MS) recoveryAttempts = 0
        } else if (!playing) {
            healthyMark = null
        }

        val state =
            when (item.status) {
                AVPlayerItemStatusReadyToPlay -> PlayerConstants.STATE_READY
                else -> PlayerConstants.STATE_BUFFERING
            }
        setState(state)
        notifyIsPlaying(playing)
        notifyLoading(_playWhenReady && state == PlayerConstants.STATE_BUFFERING)
    }

    /**
     * Puts the same track back on at the second it stopped, asking YouTube for a fresh URL first:
     * a stream that dies mid-play is usually a connection the CDN dropped, not a bad song. Used by
     * both the stall detector (the clock stopped on a READY item) and the failed-to-play-to-end
     * notification (the item is fine, the bytes are not), so the two report the same way.
     *
     * Returns false when the caller should give up and report the error: paused, stopping, another
     * resolve already running, already at the end, or [MAX_STALL_RECOVERIES] retries spent.
     */
    private fun tryRecover(reason: String): Boolean {
        if (stopped || !_playWhenReady) return false
        if (resolveJob?.isActive == true) return false
        if (recoveryAttempts >= MAX_STALL_RECOVERIES) return false
        val at = maxOf(currentPosition, lastKnownPositionMs)
        if (lastDuration > 0L && at >= lastDuration - STALL_MIN_REMAINING_MS) return false
        val item = currentMediaItem ?: return false
        // Nothing was ever heard: the URL may simply be stale, and its client has not failed yet.
        val neverPlayed = !itemHasPlayed && at <= 0L
        recoveryAttempts++
        pendingPositionMs = at
        progressPositionMs = at
        progressMark = TimeSource.Monotonic.markNow()
        healthyMark = null
        Logger.i(
            "AvPlayer",
            "$reason at ${at}ms/${lastDuration}ms, reloading ${item.mediaId} (attempt $recoveryAttempts)",
        )
        // The lock screen is where a stall is most common, and iOS may suspend an app that has
        // stopped producing audio before the round trip finishes. Ask for the ~30 s a background
        // task guarantees, so the fresh URL can be resolved and playback restarted.
        val app = UIApplication.sharedApplication
        var backgroundTask: UIBackgroundTaskIdentifier? = null
        backgroundTask =
            app.beginBackgroundTaskWithExpirationHandler {
                backgroundTask?.let { app.endBackgroundTask(it) }
                backgroundTask = null
            }
        resolveJob =
            scope.launch {
                try {
                    // Invalidate (and await it) before resolving: otherwise the cached row is still
                    // fresh and resolveUri hands back the very URL that just died. A stream that
                    // never produced a sample only loses its URL: banning its client on the first
                    // retry would leave the next resolve with fewer clients, or none.
                    formatCacheKey(item)?.let { key ->
                        runCatching {
                            if (neverPlayed && recoveryAttempts == 1) {
                                streamRepository.expireFormat(key)
                            } else {
                                streamRepository.invalidateFormat(key)
                            }
                        }
                    }
                    val resolved =
                        try {
                            resolveUri(item)
                        } catch (c: CancellationException) {
                            throw c
                        } catch (t: Throwable) {
                            Logger.e("AvPlayer", "recovery failed to resolve ${item.mediaId}: ${t.message}")
                            null
                        }
                    if (resolved == null) {
                        failLoad(item, "Aucun flux lisible pour ${item.mediaId}")
                    } else {
                        playResolved(index, item, resolved)
                    }
                } finally {
                    val task = backgroundTask
                    backgroundTask = null
                    if (task != null) app.endBackgroundTask(task)
                }
            }
        return true
    }

    /** Tells the queue an item died early and that no retry is left; the handler pauses or skips. */
    private fun reportFailure(error: NSError?) {
        setState(PlayerConstants.STATE_IDLE)
        notifyIsPlaying(false)
        notifyLoading(false)
        listeners.toList().forEach {
            it.onPlayerError(
                PlayerError(
                    errorCode = (error?.code ?: 0L).toInt(),
                    errorCodeName = "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED",
                    message = error?.localizedDescription ?: "Playback stopped before the end of the track",
                ),
            )
        }
    }

    /** AVFoundation gave up on the stream mid-track; recover, or report it once retries run out. */
    private fun onFailedToPlayToEnd() {
        if (tryRecover("failed to play to end")) return
        if (stopped || !_playWhenReady) return
        Logger.e("AvPlayer", "gave up after $recoveryAttempts retries for ${currentMediaItem?.mediaId}")
        invalidateCurrentFormat()
        reportFailure(null)
    }

    private fun invalidateCurrentFormat() {
        val key = formatCacheKey(currentMediaItem) ?: return
        scope.launch { runCatching { streamRepository.invalidateFormat(key) } }
    }

    private fun timeControlName(status: Long): String =
        when (status) {
            AVPlayerTimeControlStatusPaused -> "paused"
            AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate -> "waiting"
            AVPlayerTimeControlStatusPlaying -> "playing"
            else -> "status$status"
        }

    private fun bufferedEndMs(item: AVPlayerItem): Long {
        val range = (item.loadedTimeRanges.lastOrNull() as? NSValue)?.CMTimeRangeValue ?: return currentPosition
        val end = CMTimeGetSeconds(CMTimeRangeGetEnd(range))
        return if (end.isFinite() && end >= 0.0) (end * 1000).roundToLong() else currentPosition
    }

    private fun setState(state: Int) {
        if (state == currentState) return
        currentState = state
        listeners.toList().forEach { it.onPlaybackStateChanged(state) }
        if (state == PlayerConstants.STATE_ENDED) notifyIsPlaying(false)
    }

    private fun notifyIsPlaying(playing: Boolean) {
        if (playing == lastIsPlaying) return
        lastIsPlaying = playing
        listeners.toList().forEach { it.onIsPlayingChanged(playing) }
    }

    private fun notifyLoading(loading: Boolean) {
        if (loading == lastLoading) return
        lastLoading = loading
        listeners.toList().forEach { it.onIsLoadingChanged(loading) }
    }

    private fun notifyTimeline() {
        listeners.toList().forEach { it.onTimelineChanged(items, "avplayer") }
    }

    private fun notifySeeked(positionMs: Long) {
        listeners.toList().forEach { it.onSeeked(positionMs) }
    }

    private fun applyRate() {
        val speed = _playbackParameters.speed.coerceIn(0.25f, 4f)
        if (player.timeControlStatus == AVPlayerTimeControlStatusPlaying || _playWhenReady) {
            player.rate = speed
        }
    }

    private fun applyVolume() {
        player.volume = (_volume * sleepFadeFactor).coerceIn(0f, 1f)
    }

    private companion object {
        const val SEEK_STEP_MS = 10_000L
        const val PREV_REWIND_MS = 3_000L
    }
}
