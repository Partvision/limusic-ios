@file:OptIn(ExperimentalForeignApi::class)

package com.simohypers.limusic.expect.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.simohypers.limusic.expect.documentsSubdirectory
import com.simohypers.limusic.expect.present
import kotlinx.cinterop.ExperimentalForeignApi
import kotlin.time.Clock
import platform.Foundation.writeToFile
import platform.UIKit.UIImage
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UIImagePNGRepresentation
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.darwin.NSObject

/**
 * The old UIImagePickerController rather than PHPickerViewController: it is deprecated in name
 * only, still works on every supported iOS, and hands back UIImage synchronously instead of
 * requiring an NSItemProvider dance for a single cover image.
 */
private class PhotoPickerDelegate(
    private val onResult: (String?) -> Unit,
) : NSObject(),
    UIImagePickerControllerDelegateProtocol,
    UINavigationControllerDelegateProtocol {
    override fun imagePickerController(
        picker: UIImagePickerController,
        didFinishPickingMediaWithInfo: Map<Any?, *>,
    ) {
        picker.dismissViewControllerAnimated(true, null)
        val image = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
        val data = image?.let { UIImagePNGRepresentation(it) }
        if (data == null) {
            onResult(null)
            return
        }
        val name = "picked_${Clock.System.now().toEpochMilliseconds()}.png"
        val path = "${documentsSubdirectory("picked")}/$name"
        onResult(if (data.writeToFile(path, atomically = true)) path else null)
    }

    override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
        picker.dismissViewControllerAnimated(true, null)
        onResult(null)
    }
}

@Composable
actual fun photoPickerResult(onResultUri: (String?) -> Unit): PhotoPickerLauncher {
    val currentOnResult by rememberUpdatedState(onResultUri)
    val delegate = remember { PhotoPickerDelegate { currentOnResult(it) } }
    return remember(delegate) {
        object : PhotoPickerLauncher {
            override fun launch() {
                val picker =
                    UIImagePickerController().apply {
                        sourceType = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypePhotoLibrary
                        this.delegate = delegate
                    }
                present(picker)
            }
        }
    }
}
