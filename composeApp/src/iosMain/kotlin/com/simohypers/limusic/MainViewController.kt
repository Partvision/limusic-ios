package com.simohypers.limusic

import androidx.compose.ui.window.ComposeUIViewController
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import com.simohypers.limusic.common.AppIdentity
import com.simohypers.limusic.data.di.loader.loadAllModules
import com.simohypers.limusic.di.viewModelModule
import com.simohypers.limusic.expect.cachesSubdirectory
import com.simohypers.limusic.expect.documentsSubdirectory
import com.simohypers.limusic.lastfm.configLastfm
import com.simohypers.limusic.logger.Logger
import com.simohypers.limusic.network.platformHttpClient
import okio.Path.Companion.toPath
import org.koin.core.context.loadKoinModules
import org.koin.core.context.startKoin
import platform.Foundation.NSBundle
import platform.UIKit.UIDevice
import platform.UIKit.UIViewController

/**
 * The iOS counterpart of `LimusicApplication` + `MainActivity`: install the log, the Koin graph
 * and the image loader once, then hand Compose the root view controller.
 */
fun MainViewController(): UIViewController {
    startLimusic()
    return ComposeUIViewController { App() }
}

private var started = false

private fun startLimusic() {
    if (started) return
    started = true

    Logger.enableFileLogging(documentsSubdirectory("logs"))
    val version = BuildKonfig.versionName
    val system = UIDevice.currentDevice.systemVersion
    Logger.i("App", "started $version on iOS $system")

    configLastfm(BuildKonfig.lastfmApiKey, BuildKonfig.lastfmSecret)

    startKoin {
        loadAllModules(
            AppIdentity(
                applicationId = NSBundle.mainBundle.bundleIdentifier ?: "com.simohypers.limusic",
                versionName = version,
                platform = "iOS $system",
                isDevBuild = false,
            ),
        )
        loadKoinModules(viewModelModule)
    }

    // Same role as LimusicApplication's ImageLoader factory: one disk cache for every cover.
    SingletonImageLoader.setSafe { context -> imageLoader(context) }
}

private fun imageLoader(context: PlatformContext): ImageLoader =
    ImageLoader
        .Builder(context)
        .components {
            add(KtorNetworkFetcherFactory(httpClient = { platformHttpClient() }))
        }.diskCache(
            DiskCache
                .Builder()
                .directory(cachesSubdirectory("image_cache").toPath())
                .maxSizeBytes(512L * 1024 * 1024)
                .build(),
        ).crossfade(true)
        .build()
