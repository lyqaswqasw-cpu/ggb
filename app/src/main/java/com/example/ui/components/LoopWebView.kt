package com.example.ui.components

import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun LoopWebView(tabName: String = "") {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            // Enable WebView contents debugging for inspectability
            WebView.setWebContentsDebuggingEnabled(true)
            
            WebView(context).apply {
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    allowFileAccess = true
                    allowContentAccess = true
                    allowFileAccessFromFileURLs = true
                    allowUniversalAccessFromFileURLs = true
                    mediaPlaybackRequiresUserGesture = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                }
                webViewClient = WebViewClient()
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                        consoleMessage?.let {
                            Log.d("LoopWebView", "${it.message()} -- From line ${it.lineNumber()} of ${it.sourceId()}")
                        }
                        return super.onConsoleMessage(consoleMessage)
                    }
                }
                
                val url = if (tabName.isNotEmpty()) {
                    "file:///android_asset/loop.html#$tabName"
                } else {
                    "file:///android_asset/loop.html"
                }
                loadUrl(url)
            }
        },
        update = { webView ->
            val url = if (tabName.isNotEmpty()) {
                "file:///android_asset/loop.html#$tabName"
            } else {
                "file:///android_asset/loop.html"
            }
            if (webView.url != url) {
                webView.loadUrl(url)
            }
            webView.evaluateJavascript("window.handleHashChange && window.handleHashChange();", null)
        }
    )
}
