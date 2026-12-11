@file:OptIn(ExperimentalForeignApi::class)

package com.simohypers.limusic.expect.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.simohypers.limusic.expect.documentsDirectory
import com.simohypers.limusic.expect.directoryUnder
import com.simohypers.limusic.expect.present
import com.simohypers.limusic.expect.safeFileName
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerMode
import platform.UIKit.UIDocumentPickerViewController
import platform.darwin.NSObject

/**
 * The document picker imports a copy into the app's sandbox, so the returned path stays readable
 * after the picker closes and across restarts.
 */
private class FilePickerDelegate(
    private val onResult: (String?) -> Unit,
) : NSObject(),
    UIDocumentPickerDelegateProtocol {
    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>,
    ) {
        onResult((didPickDocumentsAtURLs.firstOrNull() as? NSURL)?.path)
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        onResult(null)
    }
}

@Composable
actual fun filePickerResult(onResultUri: (String?) -> Unit): FilePickerLauncher {
    val currentOnResult by rememberUpdatedState(onResultUri)
    val delegate = remember { FilePickerDelegate { currentOnResult(it) } }
    return remember(delegate) {
        object : FilePickerLauncher {
            override fun launch() {
                val picker =
                    UIDocumentPickerViewController(
                        documentTypes = listOf("public.data"),
                        inMode = UIDocumentPickerMode.UIDocumentPickerModeImport,
                    )
                picker.delegate = delegate
                present(picker)
            }
        }
    }
}

/**
 * iOS has no free-standing save panel for app documents. Writing into the app's Documents folder
 * (visible in Files when file sharing is enabled) is the honest equivalent.
 */
@Composable
actual fun fileSaverResult(
    fileName: String,
    mimeType: String,
    onResultUri: (String?) -> Unit,
): FilePickerLauncher {
    val currentOnResult by rememberUpdatedState(onResultUri)
    return remember(fileName) {
        object : FilePickerLauncher {
            override fun launch() {
                currentOnResult("${documentsDirectory()}/${safeFileName(fileName)}")
            }
        }
    }
}

/** Downloads live under Documents/Music/Limusic; the folder is fixed on iOS. */
@Composable
actual fun folderPickerResult(onResultUri: (String?) -> Unit): FilePickerLauncher {
    val currentOnResult by rememberUpdatedState(onResultUri)
    return remember {
        object : FilePickerLauncher {
            override fun launch() {
                currentOnResult(directoryUnder(documentsDirectory(), "Music/Limusic"))
            }
        }
    }
}
