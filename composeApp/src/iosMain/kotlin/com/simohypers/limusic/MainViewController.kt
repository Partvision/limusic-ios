package com.simohypers.limusic

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.ComposeUIViewController
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import com.eygraber.uri.Uri
import com.simohypers.limusic.common.AppIdentity
import com.simohypers.limusic.data.di.loader.loadAllModules
import com.simohypers.limusic.di.viewModelModule
import com.simohypers.limusic.diagnostics.flushCrashReport
import com.simohypers.limusic.diagnostics.installCrashReporter
import com.simohypers.limusic.domain.data.model.intent.GenericIntent
import com.simohypers.limusic.expect.cachesSubdirectory
import com.simohypers.limusic.expect.documentsSubdirectory
import com.simohypers.limusic.lastfm.configLastfm
import com.simohypers.limusic.logger.Logger
import com.simohypers.limusic.logger.iosOsLogWriter
import com.simohypers.limusic.network.platformHttpClient
import com.simohypers.limusic.nowplaying.NowPlayingBridge
import com.simohypers.limusic.utils.appVersionName
import com.simohypers.limusic.viewModel.SharedViewModel
import kotlinx.cinterop.ExperimentalForeignApi
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.buffer
import okio.use
import org.koin.core.context.loadKoinModules
import org.koin.core.context.startKoin
import org.koin.mp.KoinPlatform
import platform.Foundation.NSBundle
import platform.Foundation.NSDate
import platform.UIKit.UIColor
import platform.UIKit.UIDevice
import platform.UIKit.UIFont
import platform.UIKit.UIFontWeightRegular
import platform.UIKit.UIScreen
import platform.UIKit.UITextView
import platform.UIKit.UIViewController

/**
 * The iOS counterpart of `LimusicApplication` + `MainActivity`: install the log, the Koin graph
 * and the image loader once, then hand Compose the root view controller.
 *
 * A startup failure is shown instead of aborting: on a device with no Xcode attached, the only
 * way to read a Kotlin exception is to draw it, and to write it to `Documents/logs/boot.log`
 * synchronously (the normal log writer is asynchronous and loses its tail when the process dies).
 */
fun MainViewController(): UIViewController {
    preparePlayback()
    val failure = bootFailure
    return if (failure == null) {
        ComposeUIViewController { BootContent() }
    } else {
        errorViewController(failure)
    }
}

/** Widget audio intents can launch the process without creating a view controller. */
fun preparePlayback() {
    if (!booted) {
        booted = true
        installCrashReporter(documentsSubdirectory("logs"))
        bootFailure = startLimusic()
    }
}

private const val TAG = "Boot"

private var booted = false
private var bootFailure: Throwable? = null

/** A link that arrived before Koin was up, delivered as soon as it is. */
private var pendingUrl: String? = null

/**
 * The iOS counterpart of Android's `onNewIntent`: a `limusic://` link opened by the system (the
 * Discord sign-in redirect, a track or playlist shared to the app, a room QR code, a launcher
 * shortcut). It becomes the same `GenericIntent` the activity builds, so the router handles both
 * platforms from one place.
 */
fun handleOpenUrl(url: String) {
    Logger.i(TAG, "open url: $url")
    pendingUrl = url
    deliverPendingUrl()
}

private fun deliverPendingUrl() {
    val url = pendingUrl ?: return
    val viewModel = runCatching { KoinPlatform.getKoin().get<SharedViewModel>() }.getOrNull() ?: return
    pendingUrl = null
    viewModel.setIntent(GenericIntent(data = Uri.parse(url)))
}

private fun startLimusic(): Throwable? =
    try {
        mark("log file")
        Logger.setBaseLogWriters(iosOsLogWriter())
        Logger.enableFileLogging(documentsSubdirectory("logs"))
        flushCrashReport()
        val version = appVersionName()
        val system = UIDevice.currentDevice.systemVersion
        Logger.i("App", "started $version on iOS $system")

        mark("last.fm")
        configLastfm(BuildKonfig.lastfmApiKey, BuildKonfig.lastfmSecret)

        mark("koin modules")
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

        mark("image loader")
        // Same role as LimusicApplication's ImageLoader factory: one disk cache for every cover.
        SingletonImageLoader.setSafe { context -> imageLoader(context) }

        mark("now playing")
        // Android gets the lock screen from Media3's MediaSession; iOS has to be fed by hand.
        // Failure here must not take the app down, so it is logged and skipped.
        runCatching { NowPlayingBridge.start() }
            .onFailure { Logger.e(TAG, "now-playing bridge failed: ${it.message}", it) }

        // A limusic:// link can be the reason the app was launched: hold it until Koin exists.
        deliverPendingUrl()

        mark("startup done")
        null
    } catch (t: Throwable) {
        Logger.e(TAG, "startup failed: ${t.message}", t)
        recordSync("startup failed", t.stackTraceToString())
        t
    }

/** Announces a step on disk before running it, so a hard crash still names its last step. */
private fun mark(step: String) = recordSync(step, null)

@OptIn(ExperimentalForeignApi::class)
private fun recordSync(
    step: String,
    detail: String?,
) {
    runCatching {
        val path = "${documentsSubdirectory("logs")}/boot.log".toPath()
        FileSystem.SYSTEM.appendingSink(path).buffer().use { sink ->
            sink.writeUtf8("${NSDate().description} $step\n")
            if (detail != null) sink.writeUtf8("$detail\n\n")
        }
    }
}

@Composable
private fun BootContent() {
    Logger.i(TAG, "first composition")
    App()
}

@OptIn(ExperimentalForeignApi::class)
private fun errorViewController(error: Throwable): UIViewController {
    val controller = UIViewController()
    controller.view.backgroundColor = UIColor.whiteColor
    val view =
        UITextView(frame = UIScreen.mainScreen.bounds).apply {
            this.text = "Limusic n'a pas pu démarrer.\n\n$error\n\n${error.stackTraceToString()}"
            font = UIFont.monospacedSystemFontOfSize(11.0, UIFontWeightRegular)
        }
    controller.view.addSubview(view)
    return controller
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
