@file:OptIn(ExperimentalForeignApi::class)

package com.simohypers.limusic.expect.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.DialogProperties
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.requestAccessForMediaType
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString

/**
 * Camera scanning is not built for iOS yet. Reporting "no camera" (rather than "failed") keeps the
 * scanner's permission copy honest until the AVFoundation preview lands.
 */
@Composable
actual fun QrCameraPreview(
    onSighting: (QrSighting) -> Unit,
    onTrouble: (CameraTrouble) -> Unit,
    modifier: Modifier,
) {
    val currentOnTrouble by rememberUpdatedState(onTrouble)
    LaunchedEffect(Unit) { currentOnTrouble(CameraTrouble.None) }
}

@Composable
actual fun rememberCameraPermission(onResult: (granted: Boolean, blocked: Boolean) -> Unit): CameraPermission {
    val currentOnResult by rememberUpdatedState(onResult)
    val scope = rememberCoroutineScope()
    return remember(scope) {
        object : CameraPermission {
            override val granted: Boolean
                get() = AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo) == AVAuthorizationStatusAuthorized

            override val hasCamera: Boolean
                get() = AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo) != null

            override fun request() {
                AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { allowed ->
                    scope.launch(Dispatchers.Main) {
                        // iOS has no "won't ask again" distinction; an answer of no always routes
                        // the user to Settings.
                        currentOnResult(allowed, !allowed)
                    }
                }
            }

            override fun openSettings() {
                NSURL.URLWithString(UIApplicationOpenSettingsURLString)?.let { url ->
                    UIApplication.sharedApplication.openURL(
                        url = url,
                        options = emptyMap<Any?, Any>(),
                        completionHandler = null,
                    )
                }
            }
        }
    }
}

/** The camera opens as a full-screen cover on iOS; nothing to reconfigure on the window. */
@Composable
actual fun CameraDialogWindow() = Unit

actual fun scannerDialogProperties(): DialogProperties = DialogProperties(usePlatformDefaultWidth = false)
