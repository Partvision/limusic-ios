@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.simohypers.limusic.data.mediaservice

import com.simohypers.limusic.logger.Logger
import platform.AVFoundation.AVPlayerItem

/**
 * The native half of the iOS equalizer, implemented in `iosApp/Limusic/Audio` and registered by the
 * Swift host before Koin builds the playback backend.
 *
 * The DSP and the `MTAudioProcessingTap` live in Objective-C because they run on the audio thread
 * and cannot touch Kotlin or allocate. This interface is the whole contract: hand it an item and a
 * curve, and it either attaches the filter or reports why it could not.
 *
 * Public because the renderer is implemented in Swift, in the app target, and registered from the
 * `composeApp` iOS source set: `internal` in this module would put it out of reach of both.
 */
interface IosEqualizerRenderer {
    fun apply(
        item: AVPlayerItem,
        bandsCsv: String,
        preampDb: Double,
        result: (String?) -> Unit,
    )

    fun detach(item: AVPlayerItem)
}

/**
 * Settings and ownership of the ten-band equalizer for [AvPlayerMediaPlayer].
 *
 * The player creates a fresh `AVPlayerItem` for every load and every recovery, and an
 * `AVAudioMix` belongs to one item: the curve therefore has to be re-attached on each item, not
 * installed once. Keeping it here instead of in the player means the settings survive item swaps
 * and the player only has to say "this one is live now".
 *
 * A flat curve is not "no equalizer": [LiAudioEqualizer] removes the mix so the original playback
 * path is used, which matters for routes (AirPlay, some Bluetooth codecs) where an audio tap does
 * not receive frames. A tap that cannot process reports it and lets the sound through unprocessed
 * rather than muting or pausing the track.
 */
object IosEqualizer {
    private const val TAG = "Equalizer"

    private var renderer: IosEqualizerRenderer? = null
    private var bandsCsv: String = ""
    private var preampDb: Double = 0.0

    /** Called once by the Swift host; the player is created afterwards, so this is never racy. */
    fun install(renderer: IosEqualizerRenderer) {
        this.renderer = renderer
    }

    /**
     * Stores a curve in the shape the native bridge reads: comma-separated dB, ten bands, plus the
     * preamp in dB. Values that are not finite are flattened rather than handed to the DSP.
     */
    fun settings(
        bandsDb: List<Float>,
        preampDb: Float,
    ) {
        bandsCsv =
            bandsDb
                .take(10)
                .joinToString(",") { gain ->
                    (if (gain.isFinite()) gain.coerceIn(-60f, 60f) else 0f).toString()
                }
        this.preampDb = if (preampDb.isFinite()) preampDb.coerceIn(-60f, 60f).toDouble() else 0.0
    }

    /** Attaches the stored curve to [item], or detaches it when the curve is flat. */
    fun applyTo(item: AVPlayerItem?) {
        val target = item ?: return
        val renderer =
            renderer ?: run {
                Logger.w(TAG, "No native equalizer renderer installed; playing without it")
                return
            }
        renderer.apply(target, bandsCsv, preampDb) { error ->
            if (error == null) {
                Logger.d(TAG, "equalizer attached")
            } else {
                Logger.w(TAG, error)
            }
        }
    }

    fun detach(item: AVPlayerItem?) {
        val target = item ?: return
        renderer?.detach(target)
    }
}
