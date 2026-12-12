package com.simohypers.limusic.data.player

/** AVFoundation has no WebM demuxer; only the MP4/AAC renditions are playable. */
internal actual val playsWebmOpus: Boolean = false
