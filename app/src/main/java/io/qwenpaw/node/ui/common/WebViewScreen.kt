package io.qwenpaw.node.ui.common

import android.annotation.SuppressLint
import android.os.SystemClock
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import io.qwenpaw.node.R
import io.qwenpaw.node.data.validateBrowserUrl
import io.qwenpaw.node.ui.design.QwenTopBar

/**
 * 通用内置网页。
 *
 * 只负责加载一个 http(s) 地址，不注入令牌、不映射本地资源；
 * 页面内的跨站链接交给系统浏览器，避免把外部站点读进应用进程。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewScreen(
    url: String,
    onBack: () -> Unit,
    onOpenBrowser: (String) -> Unit,
) {
    val context = LocalContext.current
    val check = remember(url) { validateBrowserUrl(url) }
    val targetUrl = check.url
    var loadState by remember { mutableStateOf(WebViewLoadState()) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf(targetUrl.orEmpty()) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var zoomPercent by rememberSaveable { mutableIntStateOf(WebViewZoom.DEFAULT) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    val backGuard = remember { WebViewBackGuard() }

    fun reload() {
        loadState = WebViewLoadState()
        reloadNonce += 1
    }

    fun pressBack() {
        val view = webView
        if (view?.canGoBack() == true) {
            val before = view.url
            view.goBack()
            view.postDelayed({
                if (view.url == before && backGuard.record(SystemClock.elapsedRealtime())) {
                    Toast.makeText(context, R.string.webview_force_exit_hint, Toast.LENGTH_SHORT).show()
                }
            }, 600)
        } else {
            onBack()
        }
    }

    BackHandler(enabled = webView?.canGoBack() == true) { pressBack() }
    BackHandler(enabled = fullscreen) { fullscreen = false }

    LaunchedEffect(zoomPercent) {
        webView?.evaluateJavascript(WebViewZoom.injectJs(zoomPercent), null)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        WebViewFullscreenEffect(fullscreen)
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = if (fullscreen) WindowInsets.ime else pageContentInsets(),
            topBar = {
                if (!fullscreen) {
                    QwenTopBar(
                        title = stringResource(R.string.webview_document_title),
                        onBack = ::pressBack,
                        actions = { WebViewMoreButton(onClick = { moreOpen = true }) },
                    )
                }
            },
        ) { padding ->
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                WebViewProgressBar(loadState)
                Box(modifier = Modifier.fillMaxSize()) {
                    if (targetUrl == null) {
                        WebViewErrorPane(
                            message = stringResource(R.string.webview_invalid_url),
                            onRetry = {},
                            onOpenBrowser = null,
                            onBack = onBack,
                        )
                    } else {
                        key(reloadNonce, targetUrl) {
                            AndroidView(
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        layoutParams = android.view.ViewGroup.LayoutParams(
                                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                        )
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.allowFileAccess = false
                                        settings.allowContentAccess = false
                                        settings.allowFileAccessFromFileURLs = false
                                        settings.allowUniversalAccessFromFileURLs = false
                                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                                        webViewClient = object : WebViewClient() {
                                            override fun shouldOverrideUrlLoading(
                                                view: WebView,
                                                request: WebResourceRequest,
                                            ): Boolean {
                                                val next = request.url.toString()
                                                val nextCheck = validateBrowserUrl(next)
                                                if (nextCheck.url == null) return true
                                                val sameHost =
                                                    nextCheck.host.equals(check.host, ignoreCase = true)
                                                if (sameHost) return false
                                                onOpenBrowser(next)
                                                return true
                                            }

                                            override fun onPageStarted(
                                                view: WebView,
                                                url: String?,
                                                favicon: android.graphics.Bitmap?,
                                            ) {
                                                loadState = loadState.copy(loading = true, error = null)
                                                if (!url.isNullOrBlank()) currentUrl = url
                                            }

                                            override fun onPageFinished(view: WebView, url: String?) {
                                                loadState = loadState.copy(loading = false, progress = 100)
                                                if (!url.isNullOrBlank()) currentUrl = url
                                            }

                                            override fun onReceivedError(
                                                view: WebView,
                                                request: WebResourceRequest,
                                                error: WebResourceError,
                                            ) {
                                                if (request.isForMainFrame) {
                                                    loadState = loadState.copy(
                                                        loading = false,
                                                        error = error.description?.toString()
                                                            ?: context.getString(R.string.webview_load_failed),
                                                    )
                                                }
                                            }
                                        }
                                        webChromeClient = object : WebChromeClient() {
                                            override fun onProgressChanged(view: WebView, newProgress: Int) {
                                                loadState = loadState.copy(progress = newProgress)
                                            }
                                        }
                                        loadUrl(targetUrl)
                                        webView = this
                                    }
                                },
                                update = { view -> view.evaluateJavascript(WebViewZoom.injectJs(zoomPercent), null) },
                                onRelease = { view ->
                                    view.stopLoading()
                                    view.destroy()
                                },
                            )
                        }
                        if (loadState.error != null) {
                            WebViewErrorPane(
                                message = loadState.error.orEmpty(),
                                onRetry = ::reload,
                                onOpenBrowser = { onOpenBrowser(currentUrl) },
                                onBack = onBack,
                            )
                        }
                    }
                }
            }
        }
    }

    WebViewMoreSheet(
        open = moreOpen,
        onDismiss = { moreOpen = false },
        currentUrl = currentUrl,
        onRefresh = ::reload,
        onOpenBrowser = { value -> onOpenBrowser(value) },
        zoomPercent = zoomPercent,
        onZoomPercent = { zoomPercent = it },
        fullscreen = fullscreen,
        onToggleFullscreen = { fullscreen = !fullscreen },
        onForceExit = {
            moreOpen = false
            fullscreen = false
            onBack()
        },
    )
}
