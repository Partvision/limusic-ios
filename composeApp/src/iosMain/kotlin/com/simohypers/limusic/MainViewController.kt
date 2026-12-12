package com.simohypers.limusic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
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
import kotlinx.cinterop.ExperimentalForeignApi
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.buffer
import org.koin.core.context.loadKoinModules
import org.koin.core.context.startKoin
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
    if (!booted) {
        booted = true
        bootFailure = startLimusic()
    }
    val failure = bootFailure
    return if (failure == null) {
        ComposeUIViewController { BootContent() }
    } else {
        errorViewController(failure)
    }
}

private const val TAG = "Boot"

private var booted = false
private var bootFailure: Throwable? = null

private fun startLimusic(): Throwable? =
    try {
        mark("log file")
        Logger.enableFileLogging(documentsSubdirectory("logs"))
        val version = BuildKonfig.versionName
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
        FileSystem.SYSTEM.sink(path, append = true).buffer().use { sink ->
            sink.writeUtf8("${NSDate().description} $step\n")
            if (detail != null) sink.writeUtf8("$detail\n\n")
        }
    }
}

@Composable
private fun BootContent() {
    try {
        App()
    } catch (t: Throwable) {
        Logger.e(TAG, "compose failed: ${t.message}", t)
        recordSync("compose failed", t.stackTraceToString())
        BootError(t)
    }
}

@Composable
private fun BootError(error: Throwable) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
    ) {
        Text(
            text = "Limusic n'a pas pu dessiner l'interface.\n\n${error.stackTraceToString()}",
            style = TextStyle(color = Color.Black, fontSize = 11.sp),
        )
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun errorViewController(error: Throwable): UIViewController {
    val controller = UIViewController()
    controller.view.backgroundColor = UIColor.whiteColor
    val text =
        UITextView(frame = UIScreen.mainScreen.bounds).apply {
            text = "Limusic n'a pas pu démarrer.\n\n$error\n\n${error.stackTraceToString()}"
            font = UIFont.monospacedSystemFontOfSize(11.0, UIFontWeightRegular)
            editable = false
        }
    controller.view.addSubview(text)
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
