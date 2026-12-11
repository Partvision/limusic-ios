@file:OptIn(ExperimentalForeignApi::class)

package com.simohypers.limusic.expect

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSHTTPCookie
import platform.Foundation.NSHTTPCookieStorage
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithBytes
import platform.Foundation.getBytes
import platform.Foundation.writeToFile
import platform.UIKit.UIApplication
import platform.UIKit.UIImage
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.popoverPresentationController

/**
 * Foundation pieces shared by the iOS actuals: where the app keeps its files, how to turn a
 * Compose request into a presented system sheet, and the two conversions every byte-array API
 * needs (Kotlin `ByteArray` ↔ `NSData`).
 */

internal fun documentsDirectory(): String {
    val url =
        NSFileManager.defaultManager.URLForDirectory(
            NSDocumentDirectory,
            NSUserDomainMask,
            null,
            true,
            null,
        )
    return requireNotNull(url?.path) { "No Documents directory on this device" }
}

internal fun cachesDirectory(): String {
    val url =
        NSFileManager.defaultManager.URLForDirectory(
            NSCachesDirectory,
            NSUserDomainMask,
            null,
            true,
            null,
        )
    return requireNotNull(url?.path) { "No Caches directory on this device" }
}

/** Creates [name] under [parent] (absolute) and returns its path. */
internal fun directoryUnder(
    parent: String,
    name: String,
): String {
    val path = "$parent/$name"
    NSFileManager.defaultManager.createDirectoryAtPath(
        path = path,
        withIntermediateDirectories = true,
        attributes = null,
        error = null,
    )
    return path
}

internal fun documentsSubdirectory(name: String): String = directoryUnder(documentsDirectory(), name)

internal fun cachesSubdirectory(name: String): String = directoryUnder(cachesDirectory(), name)

/**
 * The controller a sheet should be presented from: the frontmost one, so a picker opened from a
 * sheet lands on that sheet rather than being swallowed by it.
 */
internal fun topViewController(): UIViewController? {
    val windows = UIApplication.sharedApplication.windows.mapNotNull { it as? UIWindow }
    val window = windows.firstOrNull { it.isKeyWindow() } ?: windows.firstOrNull()
    var current = window?.rootViewController
    while (true) {
        val presented = current?.presentedViewController ?: break
        current = presented
    }
    return current
}

internal fun present(controller: UIViewController) {
    val host = topViewController() ?: return
    // iPad presents activity/document sheets in a popover and crashes without an anchor.
    controller.popoverPresentationController?.let { popover ->
        popover.sourceView = host.view
        popover.sourceRect = host.view.bounds
        popover.permittedArrowDirections = 0u
    }
    host.presentViewController(controller, animated = true, completion = null)
}

/** A name that cannot escape the directory it is written into. */
internal fun safeFileName(name: String): String =
    name.replace(Regex("[^A-Za-z0-9._-]"), "_").takeIf { it.isNotBlank() && it != "." && it != ".." } ?: "file"

/** A `file://` URL or a plain path as a filesystem path. */
internal fun filePathOf(uri: String): String =
    if (uri.startsWith("file:")) {
        NSURL(string = uri)?.path ?: uri.removePrefix("file://")
    } else {
        uri
    }

internal fun ByteArray.toNSData(): NSData =
    if (isEmpty()) {
        NSData()
    } else {
        usePinned { pinned -> NSData.dataWithBytes(pinned.addressOf(0), size.toULong()) }
    }

internal fun NSData.toByteArray(): ByteArray {
    val count = length.toInt()
    if (count == 0) return ByteArray(0)
    return ByteArray(count).also { out ->
        out.usePinned { pinned -> getBytes(pinned.addressOf(0), length) }
    }
}

internal fun ByteArray.toUIImage(): UIImage? = UIImage(data = toNSData())

/** Writes [bytes] into the caches' shared folder, the copy handed to the share sheet. */
internal fun writeSharedFile(
    bytes: ByteArray,
    fileName: String,
): NSURL? {
    val path = "${cachesSubdirectory("shared")}/${safeFileName(fileName)}"
    val data = bytes.toNSData()
    return if (data.writeToFile(path, atomically = true)) NSURL.fileURLWithPath(path) else null
}

/**
 * The cookies NSURLSession/UIKit keep for [url], as a `Cookie:` header.
 *
 * WKWebView has its own store (WKHTTPCookieStore); iOS mirrors the web-view session cookies into
 * `NSHTTPCookieStorage` for the app, which is what the YouTube sign-in flow reads back.
 */
internal fun cookieHeader(url: String): String {
    val nsUrl = NSURL.URLWithString(url) ?: return ""
    val cookies = NSHTTPCookieStorage.sharedHTTPCookieStorage.cookiesForURL(nsUrl).orEmpty()
    return cookies
        .mapNotNull { it as? NSHTTPCookie }
        .joinToString("; ") { cookie -> "${cookie.name}=${cookie.value}" }
}
