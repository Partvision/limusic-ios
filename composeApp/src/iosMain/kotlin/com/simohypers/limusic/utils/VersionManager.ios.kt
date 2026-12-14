package com.simohypers.limusic.utils

import platform.Foundation.NSBundle

/**
 * `MARKETING_VERSION` from `iosApp/project.yml`, through the Info.plist Xcode stamps into the
 * bundle. Falls back to a version older than any release so an About screen never claims one.
 */
actual fun appVersionName(): String =
    (NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String)
        ?.takeIf { it.isNotBlank() }
        ?: "0.0.0"
