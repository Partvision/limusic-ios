@file:OptIn(ExperimentalForeignApi::class)

package com.simohypers.limusic.viewModel

import com.simohypers.limusic.common.Config
import com.simohypers.limusic.logger.Logger
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSHTTPCookie
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.WebKit.WKNavigation
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKWebsiteDataStore
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.darwin.NSObject
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds

/**
 * A detached WKWebView, never shown: it shares the sign-in WebView's default data store, and
 * YouTube's own page load is what makes Google hand out the rotated cookies.
 */
internal actual suspend fun freshYouTubeJar(current: String): String? =
    withContext(Dispatchers.Main) {
        val account = sapisid(current) ?: return@withContext null
        val loaded = CompletableDeferred<Unit>()
        val delegate =
            object : NSObject(), WKNavigationDelegateProtocol {
                override fun webView(
                    webView: WKWebView,
                    didFinishNavigation: WKNavigation?,
                ) {
                    if (webView.URL?.absoluteString?.startsWith(Config.YOUTUBE_MUSIC_MAIN_URL) == true) {
                        if (!loaded.isCompleted) loaded.complete(Unit)
                    }
                }
            }
        val web =
            WKWebView(
                frame = CGRectZero.readValue(),
                configuration = WKWebViewConfiguration(),
            ).apply {
                navigationDelegate = delegate
            }
        try {
            NSURL.URLWithString(Config.YOUTUBE_MUSIC_MAIN_URL)?.let { web.loadRequest(NSURLRequest(uRL = it)) }
            if (withTimeoutOrNull(45.seconds) { loaded.await() } == null) return@withContext null
            // Landing on the page and having rotated are not the same instant.
            repeat(8) {
                val jar = youtubeCookies()
                if (sapisid(jar) == account && !sameJar(jar, current)) return@withContext jar
                delay(500)
            }
            null
        } catch (error: Exception) {
            Logger.w("Auth", "YouTube: could not refresh the session: ${error.message}")
            null
        } finally {
            web.stopLoading()
            web.navigationDelegate = null
        }
    }

private suspend fun youtubeCookies(): String =
    suspendCancellableCoroutine { continuation ->
        WKWebsiteDataStore.defaultDataStore().httpCookieStore.getAllCookies { cookies ->
            val header =
                cookies.orEmpty()
                    .mapNotNull { it as? NSHTTPCookie }
                    .filter { cookie ->
                        cookie.domain.endsWith("youtube.com") || cookie.domain.endsWith("google.com")
                    }.joinToString("; ") { cookie -> "${cookie.name}=${cookie.value}" }
            if (continuation.isActive) continuation.resume(header)
        }
    }
