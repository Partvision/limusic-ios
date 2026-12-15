@file:OptIn(
    kotlinx.cinterop.ExperimentalForeignApi::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class,
)

package com.simohypers.limusic.expect.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.viewinterop.UIKitInteropInteractionMode
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.readValue
import platform.AVKit.AVRoutePickerView
import platform.CoreGraphics.CGRectZero
import platform.UIKit.UIColor

/**
 * System audio routing, not a Google Cast session: Apple's route picker hands the existing playback
 * session to AirPlay, Bluetooth, the speaker or a connected device. It must never replace the
 * player, the queue or the Now Playing command handlers, which is why this stays a plain UIView.
 *
 * The picker is present even with no receiver in range: discovery is the system's job, and the
 * popover lists routes as they appear.
 */
@Composable
actual fun PlatformCastButton(
    modifier: Modifier,
    tint: Color,
) {
    UIKitView(
        factory = { createAudioRoutePicker(tint) },
        modifier = modifier,
        update = { it.tintColor = tint.routePickerColor() },
        // UIKit owns the tap and the popover. Cooperative mode would hold the touch for Compose
        // gesture arbitration first, and the route list would need a second tap to open.
        properties =
            UIKitInteropProperties(
                interactionMode = UIKitInteropInteractionMode.NonCooperative,
                isNativeAccessibilityEnabled = true,
            ),
    )
}

/** True wherever the system picker can be presented, whether or not a route is in range. */
actual fun isPlatformCastAvailable(): Boolean = true

internal fun createAudioRoutePicker(tint: Color): AVRoutePickerView =
    AVRoutePickerView(frame = CGRectZero.readValue()).apply {
        prioritizesVideoDevices = false
        backgroundColor = UIColor.clearColor
        tintColor = tint.routePickerColor()
    }

internal fun Color.routePickerColor(): UIColor {
    // UIColor's RGB initializer reads sRGB components, including for cover-derived colours.
    val srgb = convert(ColorSpaces.Srgb)
    return UIColor(
        red = srgb.red.toDouble(),
        green = srgb.green.toDouble(),
        blue = srgb.blue.toDouble(),
        alpha = srgb.alpha.toDouble(),
    )
}

/** iOS routes through the system picker; there is no receiver list for the app to draw. */
@Composable
actual fun rememberCastReceivers(discover: Boolean): CastReceivers =
    remember {
        CastReceivers(
            receivers = emptyList(),
            connect = {},
            disconnect = {},
        )
    }
