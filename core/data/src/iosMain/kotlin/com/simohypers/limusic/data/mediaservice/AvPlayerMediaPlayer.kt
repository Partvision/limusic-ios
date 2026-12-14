package com.simohypers.limusic.data.mediaservice

import com.simohypers.limusic.common.MERGING_DATA_TYPE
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
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.lastOrNull
import kotlinx.coroutines.launch
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemFailedToPlayToEndTimeErrorKey
import platform.AVFoundation.AVPlayerItemFailedToPlayToEndTimeNotification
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
 * After [STALL_TICKS] ticks of 0.5 s the item is reloaded at the same position with a fresh URL.
 */
private const val STALL_TICKS = 12

/** Reloads after a stall before giving up, so a dead network cannot reload forever. */
private const val MAX_STALL_RECOVERIES = 3

/**
 * How close to the end counts as "finished", not "stalled": inside that window AVPlayer may sit
 * in `waiting` for a moment before delivering the end notification, and a reload there would
 * replay the last second instead of moving on.
 */
private const val STALL_MIN_REMAINING_MS = 2_000L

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
    private var timeObserver: Any? = null

    private var currentState = PlayerConstants.STATE_IDLE
    private var lastIsPlaying = false
    private var lastLoading = false
    private var lastBufferedPosition = 0L
    private var lastDuration = 0L
    private var stopped = false
    private var reportedFailure = false

    /** Ticks spent waiting while [playWhenReady] asks for sound, and reloads already tried. */
    private var stallTicks = 0
    private var recoveryAttempts = 0
    private var playingTicks = 0
    private var lastTimeControlStatus: Long = -1L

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
        IosPlayback.player = player
    }

    // ---------------------------------------------------------------- playback control

    override fun play() {
        _playWhenReady = true
        stopped = false
        stallTicks = 0
        recoveryAttempts = 0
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
        if (playerItem == null) {
            // Still resolving: remember it, playResolved starts there.
            pendingPositionMs = positionMs
            lastKnownPositionMs = positionMs
            notifySeeked(positionMs)
            return
        }
        player.seekToTime(
            CMTimeMakeWithSeconds(positionMs / 1000.0, 600),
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
            return if (seconds.isFinite() && seconds >= 0.0) (seconds * 1000).roundToLong() else 0L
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

    // ---------------------------------------------------------------- listeners

    override fun addListener(listener: MediaPlayerListener) {
        listeners += listener
    }

    override fun removeListener(listener: MediaPlayerListener) {
        listeners -= listener
    }

    override fun release() {
        detachItemObserver()
        resolveJob?.cancel()
        preResolveJob?.cancel()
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
        stallTicks = 0
        playingTicks = 0
        recoveryAttempts = 0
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
                val url =
                    try {
                        resolveUri(item)
                    } catch (c: CancellationException) {
                        throw c
                    } catch (t: Throwable) {
                        Logger.e("AvPlayer", "resolve failed for ${item.mediaId}: ${t.message}")
                        null
                    }
                if (url == null) {
                    failLoad(item, "Aucun flux lisible pour ${item.mediaId}")
                } else {
                    playResolved(newIndex, item, url)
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
    private suspend fun resolveUri(item: GenericMediaItem): String? {
        val raw = item.uri?.takeIf { it.isNotBlank() } ?: item.mediaId
        if (raw.startsWith("http://") || raw.startsWith("https://") || raw.startsWith("file://")) return raw

        val isVideo = raw.startsWith(MERGING_DATA_TYPE.VIDEO)
        val videoId = raw.removePrefix(MERGING_DATA_TYPE.VIDEO)
        val cacheKey = if (isVideo) "${MERGING_DATA_TYPE.VIDEO}$videoId" else videoId
        val cached = streamRepository.getNewFormat(cacheKey).firstOrNull()
        val cachedUrl = if (isVideo) cached?.videoUrl else cached?.audioUrl
        if (cached != null && cachedUrl != null && cached.expiredTime > now()) {
            Logger.d("AvPlayer", "cached stream for $videoId (itag ${cached.itag})")
            return cachedUrl
        }

        val fresh =
            streamRepository
                .getStream(dataStoreManager, videoId, isDownloading = false, isVideo = isVideo)
                .filterNotNull()
                .lastOrNull()
        if (fresh == null) Logger.e("AvPlayer", "no stream URL for $videoId")
        return fresh?.let(::withoutRange)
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
        url: String,
    ) {
        if (stopped || index != targetIndex || items.getOrNull(targetIndex)?.mediaId != item.mediaId) return
        val nsUrl =
            if (url.startsWith("http://") || url.startsWith("https://")) {
                NSURL.URLWithString(url)
            } else {
                NSURL.fileURLWithPath(url)
            } ?: return

        detachItemObserver()
        val asset = AVURLAsset(uRL = nsUrl, options = null)
        val newItem = AVPlayerItem(asset = asset)
        playerItem = newItem
        player.replaceCurrentItemWithPlayerItem(newItem)
        attachItemObserver(newItem)
        // A reload starts a fresh watch window: the stall counter belongs to the item we just left.
        stallTicks = 0
        reportedFailure = false

        if (pendingPositionMs > 0L) {
            player.seekToTime(
                CMTimeMakeWithSeconds(pendingPositionMs / 1000.0, 600),
                toleranceBefore = CMTimeMakeWithSeconds(0.0, 600),
                toleranceAfter = CMTimeMakeWithSeconds(0.0, 600),
            )
            lastKnownPositionMs = pendingPositionMs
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
    }

    private fun onEnded() {
        Logger.i("AvPlayer", "ended at ${currentPosition}ms of ${lastDuration}ms")
        if (repeatMode == PlayerConstants.REPEAT_MODE_ONE) {
            player.seekToTime(CMTimeMakeWithSeconds(0.0, 600))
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
        lastDuration = if (seconds.isFinite() && seconds > 0.0) (seconds * 1000).roundToLong() else 0L
        lastBufferedPosition = bufferedEndMs(item)

        val control = player.timeControlStatus
        val playing = control == AVPlayerTimeControlStatusPlaying
        if (playing) lastKnownPositionMs = currentPosition
        if (control != lastTimeControlStatus) {
            lastTimeControlStatus = control
            // Every commanded and uncommanded stop passes through here: an item that ends early,
            // a stall and a pause all show up as one line with the position it happened at.
            Logger.i(
                "AvPlayer",
                "time control ${timeControlName(control)} at ${currentPosition}ms/${lastDuration}ms " +
                    "(playWhenReady=$_playWhenReady, itemStatus=${item.status})",
            )
        }

        // Sound is wanted, the item is loaded, and the clock has stopped short of the end: that
        // is the "song stops halfway" state. AVPlayer waits instead of failing, so after six
        // seconds reload the item at the same second with a freshly signed URL.
        val stalled =
            _playWhenReady &&
                item.status == AVPlayerItemStatusReadyToPlay &&
                !playing &&
                currentPosition > 0L &&
                lastDuration > 0L &&
                currentPosition < lastDuration - STALL_MIN_REMAINING_MS
        if (stalled) {
            stallTicks++
            if (stallTicks == STALL_TICKS && resolveJob?.isActive != true) {
                if (recoveryAttempts < MAX_STALL_RECOVERIES) {
                    tryRecover("stalled")
                } else {
                    // Out of retries and the clock still is not moving: report it so the queue moves on.
                    stallTicks++
                    Logger.e("AvPlayer", "still stalled at ${currentPosition}ms after $recoveryAttempts retries")
                    invalidateCurrentFormat()
                    reportFailure(null)
                }
            }
        } else {
            stallTicks = 0
            playingTicks = if (playing) playingTicks + 1 else 0
            // Ten seconds of uninterrupted sound: the previous stall is behind us.
            if (playingTicks > 20) recoveryAttempts = 0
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
        recoveryAttempts++
        pendingPositionMs = at
        Logger.i(
            "AvPlayer",
            "$reason at ${at}ms/${lastDuration}ms, reloading ${item.mediaId} (attempt $recoveryAttempts)",
        )
        resolveJob =
            scope.launch {
                // Invalidate (and await it) before resolving: otherwise the cached row is still
                // fresh and resolveUri hands back the very URL that just died.
                formatCacheKey(item)?.let { key -> runCatching { streamRepository.invalidateFormat(key) } }
                val url =
                    try {
                        resolveUri(item)
                    } catch (c: CancellationException) {
                        throw c
                    } catch (t: Throwable) {
                        Logger.e("AvPlayer", "recovery failed to resolve ${item.mediaId}: ${t.message}")
                        null
                    }
                if (url == null) {
                    // Next tick starts a fresh six-second window; the attempts counter still caps it.
                    stallTicks = 0
                    failLoad(item, "Aucun flux lisible pour ${item.mediaId}")
                } else {
                    playResolved(index, item, url)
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
