package com.simohypers.limusic.nowplaying

import com.simohypers.limusic.common.AppVisible
import com.simohypers.limusic.domain.data.player.LiveStreamRegistry
import com.simohypers.limusic.domain.mediaservice.handler.MediaPlayerHandler
import com.simohypers.limusic.domain.mediaservice.handler.PlayerEvent
import com.simohypers.limusic.domain.mediaservice.handler.SimpleMediaState
import com.simohypers.limusic.expect.toUIImage
import com.simohypers.limusic.logger.Logger
import com.simohypers.limusic.network.platformHttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.mp.KoinPlatform.getKoin
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionInterruptionOptionKey
import platform.AVFAudio.AVAudioSessionInterruptionOptionShouldResume
import platform.AVFAudio.AVAudioSessionInterruptionTypeBegan
import platform.AVFAudio.AVAudioSessionInterruptionTypeEnded
import platform.AVFAudio.AVAudioSessionInterruptionTypeKey
import platform.AVFAudio.AVAudioSessionRouteChangeNotification
import platform.AVFAudio.AVAudioSessionRouteChangeReasonKey
import platform.AVFAudio.AVAudioSessionRouteChangeReasonOldDeviceUnavailable
import platform.AVFAudio.setActive
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.MediaPlayer.MPChangePlaybackPositionCommandEvent
import platform.MediaPlayer.MPMediaItemArtwork
import platform.MediaPlayer.MPMediaItemPropertyAlbumTitle
import platform.MediaPlayer.MPMediaItemPropertyArtist
import platform.MediaPlayer.MPMediaItemPropertyArtwork
import platform.MediaPlayer.MPMediaItemPropertyPlaybackDuration
import platform.MediaPlayer.MPMediaItemPropertyTitle
import platform.MediaPlayer.MPNowPlayingInfoCenter
import platform.MediaPlayer.MPNowPlayingInfoPropertyElapsedPlaybackTime
import platform.MediaPlayer.MPNowPlayingInfoPropertyIsLiveStream
import platform.MediaPlayer.MPNowPlayingInfoPropertyPlaybackQueueCount
import platform.MediaPlayer.MPNowPlayingInfoPropertyPlaybackQueueIndex
import platform.MediaPlayer.MPNowPlayingInfoPropertyPlaybackRate
import platform.MediaPlayer.MPNowPlayingPlaybackStatePaused
import platform.MediaPlayer.MPNowPlayingPlaybackStatePlaying
import platform.MediaPlayer.MPRemoteCommandCenter
import platform.MediaPlayer.MPRemoteCommandHandlerStatusSuccess
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationDidReceiveMemoryWarningNotification
import platform.UIKit.UIApplicationState
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UIKit.UIApplicationWillTerminateNotification
import kotlin.math.roundToLong

/**
 * Feeds iOS's now-playing panel (lock screen, Control Center, AirPods, CarPlay) from the shared
 * playback handler, and turns the system's playback commands back into handler events.
 *
 * Android gets this from Media3's `MediaSession`; iOS has no equivalent, so the metadata has to be
 * copied into `MPNowPlayingInfoCenter` by hand and every remote button wired to
 * `MPRemoteCommandCenter`. This bridge is also the app's audio-session citizen: it tells
 * `AppVisible` when the UI is on screen, pauses on calls and headphone unplugs, and resumes after
 * an interruption only when iOS says it may.
 *
 * Position is published on state changes only: iOS extrapolates it from `elapsedPlaybackTime` and
 * `playbackRate`, so refreshing every second would only cost wake-ups. The one extra refresh
 * happens when the app leaves the foreground, so the panel opens on the right second.
 */
@OptIn(ExperimentalForeignApi::class)
internal object NowPlayingBridge {
    private const val TAG = "NowPlaying"
    private const val ARTWORK_POINTS = 1024.0

    /** Skip intervals the lock-screen buttons use, as Apple's own player does. */
    private const val SKIP_MS = 15_000L

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var started = false
    private var handler: MediaPlayerHandler? = null

    private var artworkUrl: String? = null
    private var cover: platform.UIKit.UIImage? = null
    var widget: WidgetSink? = null

    suspend fun widgetAction(action: String) {
        val h = handler ?: return
        when (action) {
            "toggle" -> if (h.controlState.value.isPlaying) h.onPlayerEvent(PlayerEvent.PlayPause) else playFromRemote()
            "previous" -> if (h.controlState.value.isPreviousAvailable || h.getProgress() > 0) h.onPlayerEvent(PlayerEvent.Previous)
            "next" -> if (h.controlState.value.isNextAvailable) h.onPlayerEvent(PlayerEvent.Next)
        }
        publish(h)
    }
    private var artwork: MPMediaItemArtwork? = null
    private var resumeAfterInterruption = false

    fun start() {
        if (started) return
        started = true
        val h =
            runCatching { getKoin().get<MediaPlayerHandler>() }.getOrElse {
                Logger.e(TAG, "media handler unavailable: ${it.message}")
                return
            }
        handler = h

        AppVisible.state.value = UIApplication.sharedApplication.applicationState == UIApplicationState.UIApplicationStateActive
        observeLifecycle()
        observeAudioSession()
        configureCommands(h)
        observePlaybackState(h)
        publish(h)
        Logger.i(TAG, "now-playing bridge started")
    }

    // ------------------------------------------------------------------ state -> system

    private fun observePlaybackState(h: MediaPlayerHandler) {
        scope.launch { h.nowPlayingState.collect { publish(h) } }
        scope.launch { h.controlState.collect { publish(h) } }
        scope.launch { h.queueData.collect { publish(h) } }
        scope.launch { h.currentSongIndex.collect { publish(h) } }
        // Buffer/ready transitions matter (they replace the queue), plain progress does not: iOS
        // extrapolates the position from the last published point.
        scope.launch {
            h.simpleMediaState.collect { state ->
                if (state is SimpleMediaState.Progress) return@collect
                publish(h)
            }
        }
    }

    private fun publish(h: MediaPlayerHandler) {
        val state = h.nowPlayingState.value
        val control = h.controlState.value
        val item = state.mediaItem
        val center = MPNowPlayingInfoCenter.defaultCenter()
        if (item.mediaId.isEmpty()) {
            widget?.clear()
            center.nowPlayingInfo = null
            center.playbackState = MPNowPlayingPlaybackStatePaused
            return
        }

        val song = state.songEntity
        val track = state.track
        val title = song?.title ?: track?.title ?: item.metadata.title ?: return
        val artist =
            song?.artistName?.joinToString(", ")
                ?: track?.artists?.mapNotNull { it.name }?.joinToString(", ")
                ?: item.metadata.artist
        val album = song?.albumName ?: track?.album?.name ?: item.metadata.albumTitle
        val durationSeconds =
            song?.durationSeconds?.takeIf { it > 0 }?.toDouble()
                ?: (h.getPlayerDuration() / 1000.0).takeIf { it > 0.0 }
                ?: 0.0
        val elapsed = (h.getProgress() / 1000.0).coerceAtLeast(0.0)
        val playing = control.isPlaying
        val rate = if (playing) h.player.playbackParameters.speed.toDouble() else 0.0
        val videoId = song?.videoId ?: track?.videoId ?: item.mediaId.removePrefix("Video")
        val queue = h.queueData.value?.data?.listTracks.orEmpty()
        val queueIndex = h.currentSongIndex.value

        refreshArtwork(h, song?.thumbnails ?: track?.thumbnails?.lastOrNull()?.url ?: item.metadata.artworkUri)

        val info: MutableMap<Any?, Any> =
            mutableMapOf(
                MPMediaItemPropertyTitle to title,
                MPMediaItemPropertyPlaybackDuration to NSNumber(double = durationSeconds),
                MPNowPlayingInfoPropertyElapsedPlaybackTime to NSNumber(double = elapsed),
                MPNowPlayingInfoPropertyPlaybackRate to NSNumber(float = rate.toFloat()),
                MPNowPlayingInfoPropertyPlaybackQueueIndex to NSNumber(long = queueIndex.toLong()),
                MPNowPlayingInfoPropertyPlaybackQueueCount to NSNumber(long = queue.size.toLong()),
                MPNowPlayingInfoPropertyIsLiveStream to NSNumber(bool = LiveStreamRegistry.isLive(videoId)),
            )
        artist?.takeIf { it.isNotBlank() }?.let { info[MPMediaItemPropertyArtist] = it }
        album?.takeIf { it.isNotBlank() }?.let { info[MPMediaItemPropertyAlbumTitle] = it }
        artwork?.let { info[MPMediaItemPropertyArtwork] = it }

        center.nowPlayingInfo = info
        val upcoming = (1..3).mapNotNull { queue.getOrNull(queueIndex + it)?.title }.joinToString("\n")
        widget?.update(title, artist.orEmpty(), playing, cover, upcoming)
        center.playbackState = if (playing) MPNowPlayingPlaybackStatePlaying else MPNowPlayingPlaybackStatePaused
        updateCommandAvailability(h)
    }

    private fun refreshArtwork(
        h: MediaPlayerHandler,
        url: String?,
    ) {
        val normalized = url?.takeIf { it.isNotBlank() }?.replaceFirst("http://", "https://")
        if (normalized == artworkUrl) return
        artworkUrl = normalized
        cover = null
        artwork = null
        if (normalized == null) return
        scope.launch {
            // Ktor rather than NSData's loader: the pinned client already has the cookies and the
            // User-Agent YouTube expects, and this runs off the main thread.
            val image =
                withContext(Dispatchers.Default) {
                    runCatching { platformHttpClient().get(normalized).bodyAsBytes().toUIImage() }
                        .getOrNull()
                }
            if (artworkUrl != normalized) return@launch
            if (image == null) {
                Logger.w(TAG, "artwork could not be decoded")
                return@launch
            }
            cover = image
            artwork = MPMediaItemArtwork(CGSizeMake(ARTWORK_POINTS, ARTWORK_POINTS)) { _ -> image }
            publish(h)
        }
    }

    // ------------------------------------------------------------------ system -> player

    private fun configureCommands(h: MediaPlayerHandler) {
        val center = MPRemoteCommandCenter.sharedCommandCenter()
        center.playCommand.addTargetWithHandler {
            Logger.i(TAG, "remote play")
            scope.launch { playFromRemote() }
            MPRemoteCommandHandlerStatusSuccess
        }
        center.pauseCommand.addTargetWithHandler {
            Logger.i(TAG, "remote pause")
            scope.launch {
                if (h.controlState.value.isPlaying) h.onPlayerEvent(PlayerEvent.PlayPause)
                publish(h)
            }
            MPRemoteCommandHandlerStatusSuccess
        }
        center.togglePlayPauseCommand.addTargetWithHandler {
            Logger.i(TAG, "remote toggle")
            scope.launch { playFromRemote() }
            MPRemoteCommandHandlerStatusSuccess
        }
        center.nextTrackCommand.addTargetWithHandler {
            Logger.i(TAG, "remote next")
            scope.launch {
                h.onPlayerEvent(PlayerEvent.Next)
                publish(h)
            }
            MPRemoteCommandHandlerStatusSuccess
        }
        center.previousTrackCommand.addTargetWithHandler {
            Logger.i(TAG, "remote previous")
            scope.launch {
                h.onPlayerEvent(PlayerEvent.Previous)
                publish(h)
            }
            MPRemoteCommandHandlerStatusSuccess
        }
        center.seekForwardCommand.addTargetWithHandler {
            scope.launch { skipBy(h, SKIP_MS) }
            MPRemoteCommandHandlerStatusSuccess
        }
        center.seekBackwardCommand.addTargetWithHandler {
            scope.launch { skipBy(h, -SKIP_MS) }
            MPRemoteCommandHandlerStatusSuccess
        }
        center.changePlaybackPositionCommand.addTargetWithHandler { event ->
            val position = (event as? MPChangePlaybackPositionCommandEvent)?.positionTime
            if (position != null) {
                scope.launch {
                    h.player.seekTo((position * 1000.0).roundToLong())
                    publish(h)
                }
            }
            MPRemoteCommandHandlerStatusSuccess
        }
    }

    /**
     * A plain seek, not `PlayerEvent.Forward`: that one is the in-app 10-second step, while the
     * lock screen's buttons (and the AirPods double-tap) mean 15 seconds.
     */
    private fun skipBy(
        h: MediaPlayerHandler,
        deltaMs: Long,
    ) {
        val target = (h.getProgress() + deltaMs).coerceAtLeast(0L)
        val duration = h.getPlayerDuration()
        h.player.seekTo(if (duration > 0) target.coerceAtMost(duration) else target)
        publish(h)
    }

    private suspend fun playFromRemote() {
        val h = handler ?: return
        if (h.controlState.value.isPlaying) return
        // A Bluetooth button after a cold launch: no media item, so there is nothing to toggle.
        if (h.getCurrentMediaItem() == null) {
            if (!h.restoreQueueAndPlay()) return
        } else {
            h.onPlayerEvent(PlayerEvent.PlayPause)
        }
        AVAudioSession.sharedInstance().setActive(true, error = null)
        publish(h)
    }

    private fun updateCommandAvailability(h: MediaPlayerHandler) {
        val center = MPRemoteCommandCenter.sharedCommandCenter()
        val control = h.controlState.value
        center.nextTrackCommand.enabled = control.isNextAvailable
        center.previousTrackCommand.enabled = control.isPreviousAvailable || h.getProgress() > 0
        val seekable = h.getPlayerDuration() > 0
        center.changePlaybackPositionCommand.enabled = seekable
        center.seekForwardCommand.enabled = seekable
        center.seekBackwardCommand.enabled = seekable
    }

    // ------------------------------------------------------------------ session and lifecycle

    private fun observeLifecycle() {
        val center = NSNotificationCenter.defaultCenter
        center.addObserverForName(
            name = UIApplicationDidBecomeActiveNotification,
            `object` = UIApplication.sharedApplication,
            queue = NSOperationQueue.mainQueue,
        ) {
            AppVisible.state.value = true
            handler?.let(::publish)
        }
        center.addObserverForName(
            name = UIApplicationWillResignActiveNotification,
            `object` = UIApplication.sharedApplication,
            queue = NSOperationQueue.mainQueue,
        ) {
            // The moment the lock screen is about to read the panel: the last chance to hand it an
            // exact position, since nothing is refreshed while the UI is hidden.
            handler?.let(::publish)
            AppVisible.state.value = false
        }
        // Breadcrumbs for the "the music stopped while I was not looking" reports: iOS kills or
        // suspends an app without telling it, so whatever was written last is the only evidence.
        // Each line is one write, cheap enough to leave on in release builds.
        center.addObserverForName(
            name = UIApplicationDidEnterBackgroundNotification,
            `object` = UIApplication.sharedApplication,
            queue = NSOperationQueue.mainQueue,
        ) {
            handler?.let { h ->
                Logger.i(TAG, "backgrounded while ${if (h.controlState.value.isPlaying) "playing" else "paused"} at ${h.getProgress()}ms")
            }
        }
        center.addObserverForName(
            name = UIApplicationWillEnterForegroundNotification,
            `object` = UIApplication.sharedApplication,
            queue = NSOperationQueue.mainQueue,
        ) {
            Logger.i(TAG, "foregrounded")
        }
        center.addObserverForName(
            name = UIApplicationDidReceiveMemoryWarningNotification,
            `object` = UIApplication.sharedApplication,
            queue = NSOperationQueue.mainQueue,
        ) {
            Logger.w(TAG, "memory warning: iOS is short on RAM")
        }
        center.addObserverForName(
            name = UIApplicationWillTerminateNotification,
            `object` = UIApplication.sharedApplication,
            queue = NSOperationQueue.mainQueue,
        ) {
            Logger.i(TAG, "terminating")
        }
    }

    private fun observeAudioSession() {
        val center = NSNotificationCenter.defaultCenter
        val session = AVAudioSession.sharedInstance()
        center.addObserverForName(
            name = AVAudioSessionInterruptionNotification,
            `object` = session,
            queue = NSOperationQueue.mainQueue,
        ) { notification ->
            val info = notification?.userInfo
            val type = (info?.get(AVAudioSessionInterruptionTypeKey) as? NSNumber)?.unsignedLongValue
            when (type) {
                AVAudioSessionInterruptionTypeBegan -> {
                    val h = handler ?: return@addObserverForName
                    resumeAfterInterruption = h.controlState.value.isPlaying
                    Logger.i(TAG, "audio interruption began (wasPlaying=$resumeAfterInterruption)")
                    if (resumeAfterInterruption) scope.launch { h.onPlayerEvent(PlayerEvent.PlayPause) }
                }

                AVAudioSessionInterruptionTypeEnded -> {
                    val options =
                        (info?.get(AVAudioSessionInterruptionOptionKey) as? NSNumber)?.unsignedLongValue ?: 0uL
                    val mayResume = (options and AVAudioSessionInterruptionOptionShouldResume) != 0uL
                    Logger.i(TAG, "audio interruption ended (mayResume=$mayResume, wasPlaying=$resumeAfterInterruption)")
                    val h = handler
                    if (resumeAfterInterruption && mayResume && h != null) {
                        scope.launch {
                            session.setActive(true, error = null)
                            h.onPlayerEvent(PlayerEvent.PlayPause)
                            publish(h)
                        }
                    }
                    resumeAfterInterruption = false
                }
            }
        }
        center.addObserverForName(
            name = AVAudioSessionRouteChangeNotification,
            `object` = session,
            queue = NSOperationQueue.mainQueue,
        ) { notification ->
            val reason =
                (notification?.userInfo?.get(AVAudioSessionRouteChangeReasonKey) as? NSNumber)?.unsignedLongValue
            Logger.i(TAG, "audio route changed (reason=$reason)")
            if (reason == AVAudioSessionRouteChangeReasonOldDeviceUnavailable) {
                // Headphones unplugged: never blast the room through the speaker.
                handler?.let { h ->
                    if (h.controlState.value.isPlaying) {
                        scope.launch {
                            h.onPlayerEvent(PlayerEvent.PlayPause)
                            publish(h)
                        }
                    }
                }
            }
        }
    }
}
