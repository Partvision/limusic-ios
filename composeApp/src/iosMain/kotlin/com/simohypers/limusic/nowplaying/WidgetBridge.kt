@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.simohypers.limusic.nowplaying

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.UIKit.UIImage

interface WidgetSink {
    fun clear()

    fun update(
        title: String,
        artist: String,
        playing: Boolean,
        cover: UIImage?,
        upcoming: String,
    )
}

fun installWidget(sink: WidgetSink) {
    NowPlayingBridge.widget = sink
}

@Throws(Exception::class)
suspend fun widgetAction(action: String) {
    withContext(Dispatchers.Main) { NowPlayingBridge.widgetAction(action) }
}
