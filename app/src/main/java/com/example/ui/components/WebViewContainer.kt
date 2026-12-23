package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.example.browser.MediaInspectorScript
import com.example.data.MediaType
import com.example.data.isSafeWebUrl
import com.example.ui.BrowserCommand
import com.example.ui.InspectPurpose
import kotlinx.coroutines.flow.Flow

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PersistentBrowserWebView(
    isVisible: Boolean,
    commands: Flow<BrowserCommand>,
    onUserAgentReady: (String) -> Unit,
    onPageStarted: (String, Boolean, Boolean) -> Unit,
    onPageProgress: (Int) -> Unit,
    onPageFinished: (String, String, Boolean, Boolean) -> Unit,
    onNetworkMediaSniffed: (String, MediaType, String) -> Unit,
    onDownloadIntercepted: (String, String, String, String) -> Unit,
    onInspectionResult: (String, InspectPurpose) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val latestOnStarted by rememberUpdatedState(onPageStarted)
    val latestOnProgress by rememberUpdatedState(onPageProgress)
    val latestOnFinished by rememberUpdatedState(onPageFinished)
    val latestOnSniffed by rememberUpdatedState(onNetworkMediaSniffed)
    val latestOnDownload by rememberUpdatedState(onDownloadIntercepted)
    val latestOnInspect by rememberUpdatedState(onInspectionResult)
    val latestOnUa by rememberUpdatedState(onUserAgentReady)

    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val webView = remember {
        WebView(context).apply {
            setBackgroundColor(Color.parseColor("#0A0E14"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                loadWithOverviewMode = true
                useWideViewPort = true
                builtInZoomControls = true
                displayZoomControls = false
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                setSupportMultipleWindows(false)
            }

            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            latestOnUa(settings.userAgentString.orEmpty())

            // CRITICAL: Intercept EVERY WebView download so it NEVER saves to local device/gallery
            setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
                latestOnDownload(url.orEmpty(), userAgent.orEmpty(), contentDisposition.orEmpty(), mimetype.orEmpty())
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return false
                    val scheme = uri.scheme?.lowercase().orEmpty()
                    // Only allow http/https navigation inside the browser
                    return scheme != "http" && scheme != "https"
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    val safeUrl = url.orEmpty()
                    if (isSafeWebUrl(safeUrl)) {
                        latestOnStarted(safeUrl, view?.canGoBack() == true, view?.canGoForward() == true)
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    val safeUrl = url.orEmpty()
                    if (isSafeWebUrl(safeUrl)) {
                        latestOnFinished(
                            safeUrl,
                            view?.title.orEmpty(),
                            view?.canGoBack() == true,
                            view?.canGoForward() == true,
                        )
                    }
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): WebResourceResponse? {
                    // Read-only passive sniffing for streaming media URLs loaded dynamically by JS players
                    val reqUrl = request?.url?.toString().orEmpty()
                    if (isSafeWebUrl(reqUrl)) {
                        val match = MediaInspectorScript.classifyNetworkMediaUrl(reqUrl)
                        if (match != null) {
                            view?.post { latestOnSniffed(reqUrl, match.first, match.second) }
                        }
                    }
                    return super.shouldInterceptRequest(view, request)
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    super.onProgressChanged(view, newProgress)
                    latestOnProgress(newProgress)
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (customView != null) {
                        callback?.onCustomViewHidden()
                        return
                    }
                    customView = view
                    customViewCallback = callback
                }

                override fun onHideCustomView() {
                    customViewCallback?.onCustomViewHidden()
                    customView = null
                    customViewCallback = null
                }
            }
        }
    }

    LaunchedEffect(webView, commands) {
        commands.collect { cmd ->
            when (cmd) {
                is BrowserCommand.LoadUrl -> webView.loadUrl(cmd.url)
                BrowserCommand.GoBack -> if (webView.canGoBack()) webView.goBack()
                BrowserCommand.GoForward -> if (webView.canGoForward()) webView.goForward()
                BrowserCommand.Reload -> webView.reload()
                BrowserCommand.Stop -> webView.stopLoading()
                is BrowserCommand.InspectPage -> {
                    webView.evaluateJavascript(MediaInspectorScript.INSPECT_JS) { result ->
                        latestOnInspect(result.orEmpty(), cmd.action)
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                webView.stopLoading()
                webView.destroy()
            } catch (_: Exception) {
            }
        }
    }

    if (isVisible) {
        Box(modifier = modifier.fillMaxSize()) {
            AndroidView(
                factory = {
                    (webView.parent as? ViewGroup)?.removeView(webView)
                    webView
                },
                modifier = Modifier.fillMaxSize(),
            )
            customView?.let { fsView ->
                AndroidView(
                    factory = {
                        FrameLayout(it).apply {
                            setBackgroundColor(Color.BLACK)
                            addView(fsView)
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .background(androidx.compose.ui.graphics.Color.Black),
                )
            }
        }
    } else {
        // Keep WebView alive without destroying playback/scroll state when viewing Media/Home
        LaunchedEffect(isVisible) {
            // Pause audio/video gracefully? Leave user control intact while hiding surface
        }
    }
}
