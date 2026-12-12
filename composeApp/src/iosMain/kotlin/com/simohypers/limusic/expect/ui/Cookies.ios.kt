@file:OptIn(ExperimentalForeignApi::class)

package com.simohypers.limusic.expect.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import com.simohypers.limusic.expect.cookieHeader
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSDate
import platform.Foundation.NSHTTPCookie
import platform.Foundation.NSHTTPCookieStorage
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.Foundation.distantPast
import platform.WebKit.WKNavigation
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKWebsiteDataStore
import platform.WebKit.WKWebsiteDataTypeCookies
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.darwin.NSObject

actual fun createWebViewCookieManager(): WebViewCookieManager =
    object : WebViewCookieManager {
        // The sign-in flow only needs the session cookies, which iOS mirrors into the app's
        // shared NSHTTPCookieStorage. WKHTTPCookieStore itself is async and has no sync read.
        override fun getCookie(url: String): String = cookieHeader(url)

        override fun removeAllCookies(done: () -> Unit) {
            NSHTTPCookieStorage.sharedHTTPCookieStorage.removeCookiesSinceDate(NSDate.distantPast)
            WKWebsiteDataStore.defaultDataStore().removeDataOfTypes(
                dataTypes = setOf(WKWebsiteDataTypeCookies),
                modifiedSince = NSDate.distantPast,
                completionHandler = { done() },
            )
        }
    }

@Composable
actual fun PlatformWebView(
    state: MutableState<WebViewState>,
    initUrl: String,
    aboveContent: @Composable (BoxScope.() -> Unit),
    onPageFinished: (String) -> Unit,
) {
    val currentOnPageFinished = rememberUpdatedState(onPageFinished)
    val currentState = rememberUpdatedState(state)
    val delegate =
        remember(initUrl) {
            WebViewDelegate { url ->
                currentState.value.value = WebViewState.Finished
                currentOnPageFinished.value(url)
            }
        }
    val webView =
        remember(initUrl) {
            WKWebView(frame = CGRectZero.readValue(), configuration = WKWebViewConfiguration()).apply {
                navigationDelegate = delegate
                NSURL.URLWithString(initUrl)?.let { loadRequest(NSURLRequest(uRL = it)) }
            }
        }

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.navigationDelegate = null
        }
    }

    Box {
        UIKitView(factory = { webView }, modifier = Modifier.fillMaxSize())
        aboveContent()
    }
}

private class WebViewDelegate(
    private val onFinished: (String) -> Unit,
) : NSObject(),
    WKNavigationDelegateProtocol {
    override fun webView(
        webView: WKWebView,
        didFinishNavigation: WKNavigation?,
    ) {
        // WKWebView keeps its own cookie jar: copy it into NSHTTPCookieStorage before announcing
        // the page, because the common sign-in code reads the Cookie header synchronously right
        // after this callback and would otherwise see an empty session.
        webView.configuration.websiteDataStore.httpCookieStore.getAllCookies { cookies ->
            val storage = NSHTTPCookieStorage.sharedHTTPCookieStorage
            cookies?.forEach { cookie -> storage.setCookie(cookie as NSHTTPCookie) }
            webView.URL?.absoluteString?.let(onFinished)
        }
    }
}
