package com.simohypers.limusic.data.player

/**
 * Whether the platform player can open YouTube's WebM/Opus adaptive audio.
 *
 * ExoPlayer demuxes WebM on Android, so the app can take whatever YouTube serves. AVPlayer cannot:
 * it only opens MP4 containers, which makes the Opus itags fail with `AVErrorUnknown` (-11800) the
 * moment they are loaded. The stream resolver asks this to pick the MP4/AAC rendition instead.
 */
internal expect val playsWebmOpus: Boolean
