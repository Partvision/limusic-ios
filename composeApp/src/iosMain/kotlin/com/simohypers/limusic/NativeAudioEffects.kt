@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.simohypers.limusic

import com.simohypers.limusic.data.mediaservice.IosEqualizer
import com.simohypers.limusic.data.mediaservice.IosEqualizerRenderer
import platform.AVFoundation.AVPlayerItem

/**
 * The Swift side of the native equalizer: `NativeEqualizerHost` in `iosApp/Limusic/Audio` wraps the
 * Objective-C tap and reports back here.
 *
 * A Kotlin function type does not survive into an Objective-C protocol an implementer writes, so
 * the completion is an interface too: `completed(error:)` from Swift becomes `completed(error:)`
 * here. Everything else (queue, session, Now Playing) stays in the existing Kotlin backend.
 */
interface NativeEqualizerResult {
    fun completed(error: String?)
}

interface NativeEqualizerRenderer {
    fun apply(
        item: AVPlayerItem,
        bandsCsv: String,
        preampDb: Double,
        result: NativeEqualizerResult,
    )

    fun detach(item: AVPlayerItem)
}

/** Called by the Swift host before the Compose UI creates the playback backend. */
fun installNativeEqualizer(renderer: NativeEqualizerRenderer) {
    IosEqualizer.install(
        object : IosEqualizerRenderer {
            override fun apply(
                item: AVPlayerItem,
                bandsCsv: String,
                preampDb: Double,
                result: (String?) -> Unit,
            ) {
                renderer.apply(
                    item,
                    bandsCsv,
                    preampDb,
                    object : NativeEqualizerResult {
                        override fun completed(error: String?) = result(error)
                    },
                )
            }

            override fun detach(item: AVPlayerItem) = renderer.detach(item)
        },
    )
}
