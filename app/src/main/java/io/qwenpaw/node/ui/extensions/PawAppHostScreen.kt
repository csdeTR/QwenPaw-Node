package io.qwenpaw.node.ui.extensions

import android.annotation.SuppressLint
import android.net.http.SslError
import android.os.Build
import android.os.SystemClock
import android.webkit.HttpAuthHandler
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.qwenpaw.node.BuildConfig
import io.qwenpaw.node.R
import io.qwenpaw.node.data.isSameOriginUrl
import io.qwenpaw.node.data.remote.BasicAuth
import io.qwenpaw.node.data.resolvePawAppTargetUrl
import io.qwenpaw.node.ui.common.WebViewBackGuard
import io.qwenpaw.node.ui.common.WebViewCapsule
import io.qwenpaw.node.ui.common.WebViewCapsulePrefs
import io.qwenpaw.node.ui.common.WebViewErrorPane
import io.qwenpaw.node.ui.common.WebViewFullscreenBall
import io.qwenpaw.node.ui.common.WebViewFullscreenEffect
import io.qwenpaw.node.ui.common.WebViewLoadState
import io.qwenpaw.node.ui.common.WebViewMoreButton
import io.qwenpaw.node.ui.common.WebViewMoreSheet
import io.qwenpaw.node.ui.common.WebViewProgressBar
import io.qwenpaw.node.ui.common.WebViewZoom
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.design.QwenTopBar
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val PAWAPP_BLANK_PROBE = """
(function(){
  try {
    var b = document.body;
    if (!b) return '0';
    if ((b.innerText || '').trim().length > 0) return '1';
    if (b.querySelector('canvas,img,svg,video,iframe')) return '1';
    var children = b.children || [];
    for (var i = 0; i < children.length; i++) {
      var r = children[i].getBoundingClientRect();
      if (r.width > 0 && r.height > 0) return '1';
    }
    return '0';
  } catch (e) {
    return '1';
  }
})()
"""

/**
 * PawApp 端内运行页。
 *
 * Web 控制台登录门读取 localStorage 的 `qwenpaw_auth_token` 与
 * `qwenpaw-agent-storage`。先加载同源入口写入这两项，再进入应用地址；
 * 同源判断按 scheme、host 与有效端口进行，不能依赖字符串前缀。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PawAppHostScreen(
    appId: String,
    appName: String,
    baseUrl: String,
    agentId: String,
    token: String?,
    basicAuth: BasicAuth?,
    iframeUrl: String?,
    serverError: String? = null,
    startupFailure: String? = null,
    onRetryResolve: () -> Unit = {},
    onBack: () -> Unit,
    onOpenBrowser: (String) -> Unit,
) {
    val context = LocalContext.current
    val targetUrl = remember(baseUrl, appId, iframeUrl) {
        resolvePawAppTargetUrl(baseUrl, appId, iframeUrl)
    }
    // 用一个同源的轻量接口建立 origin，再写 localStorage；加载控制台首页会白屏数秒。
    val bootUrl = remember(baseUrl) { baseUrl.trimEnd('/') + "/api/version" }
    var loadState by remember { mutableStateOf(WebViewLoadState()) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var tokenInjected by remember { mutableStateOf(false) }
    var currentUrl by remember { mutableStateOf(targetUrl) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var generation by remember { mutableIntStateOf(0) }
    var zoomPercent by rememberSaveable { mutableIntStateOf(WebViewZoom.DEFAULT) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    val capsuleHost = remember(targetUrl) {
        runCatching { android.net.Uri.parse(targetUrl).host.orEmpty() }.getOrDefault("")
    }
    val capsulePrefs = remember(context) { WebViewCapsulePrefs(context) }
    var capsuleVisible by remember(capsuleHost) { mutableStateOf(capsulePrefs.visible(capsuleHost)) }
    val backGuard = remember { WebViewBackGuard() }
    val resolutionNote = listOfNotNull(startupFailure, serverError).firstOrNull { it.isNotBlank() }
    val shareUrl = currentUrl.takeIf {
        it != bootUrl && isSameOriginUrl(it, baseUrl)
    } ?: targetUrl

    fun reload() {
        loadState = WebViewLoadState()
        tokenInjected = false
        currentUrl = targetUrl
        reloadNonce += 1
    }

    WebViewFullscreenEffect(fullscreen)

    LaunchedEffect(zoomPercent) {
        webView?.evaluateJavascript(WebViewZoom.injectJs(zoomPercent), null)
    }

    LaunchedEffect(capsuleVisible, webView) {
        webView?.evaluateJavascript(WebViewCapsule.injectJs(capsuleVisible), null)
    }

    // 返回先走页面历史；多次返回仍停在同一地址时提示可用「强制退出」。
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

    BackHandler(enabled = webView?.canGoBack() == true) {
        pressBack()
    }

    // 全屏时返回键先退出全屏；Compose 中后声明的 BackHandler 优先。
    BackHandler(enabled = fullscreen) {
        fullscreen = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = if (fullscreen) WindowInsets.ime else pageContentInsets(),
        topBar = {
            if (!fullscreen) {
                QwenTopBar(
                    title = appName.ifBlank { appId },
                    onBack = ::pressBack,
                    actions = {
                        WebViewMoreButton(onClick = { moreOpen = true })
                    },
                )
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            WebViewProgressBar(loadState)
            Box(modifier = Modifier.fillMaxSize()) {
                if (baseUrl.isBlank()) {
                    WebViewErrorPane(
                        message = stringResource(R.string.extensions_pawapp_failed),
                        detail = resolutionNote,
                        onRetry = {
                            onRetryResolve()
                            reload()
                        },
                        onOpenBrowser = null,
                        onBack = onBack,
                    )
                } else {
                    key(reloadNonce, targetUrl) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                var clearedBootHistory = false
                                WebView(ctx).apply {
                                    if (BuildConfig.DEBUG) {
                                        WebView.setWebContentsDebuggingEnabled(true)
                                    }
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    settings.allowFileAccessFromFileURLs = false
                                    settings.allowUniversalAccessFromFileURLs = false
                                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    settings.loadWithOverviewMode = true
                                    settings.useWideViewPort = true
                                    webViewClient = object : WebViewClient() {
                                        override fun onPageStarted(
                                            view: WebView,
                                            url: String?,
                                            favicon: android.graphics.Bitmap?,
                                        ) {
                                            super.onPageStarted(view, url, favicon)
                                            generation += 1
                                            currentUrl = url.orEmpty()
                                            loadState = WebViewLoadState(loading = true)
                                        }

                                        override fun onPageFinished(view: WebView, url: String?) {
                                            super.onPageFinished(view, url)
                                            view.evaluateJavascript(WebViewZoom.injectJs(zoomPercent), null)
                                            view.evaluateJavascript(WebViewCapsule.injectJs(capsuleVisible), null)
                                            val pageGeneration = generation
                                            if (!token.isNullOrBlank() && !tokenInjected &&
                                                isSameOriginUrl(url, baseUrl)
                                            ) {
                                                injectAuth(view, url, pageGeneration)
                                                return
                                            }
                                            if (tokenInjected && !clearedBootHistory) {
                                                clearedBootHistory = true
                                                view.clearHistory()
                                            }
                                            loadState = WebViewLoadState(loading = false, progress = 100)
                                            view.postDelayed({
                                                if (generation != pageGeneration || loadState.error != null) return@postDelayed
                                                view.evaluateJavascript(PAWAPP_BLANK_PROBE) { raw ->
                                                    if (raw?.trim('"') == "0" && generation == pageGeneration) {
                                                        loadState = WebViewLoadState(
                                                            loading = false,
                                                            progress = 100,
                                                            error = context.getString(R.string.extensions_pawapp_blank),
                                                        )
                                                    }
                                                }
                                            }, 1200)
                                        }

                                        private fun injectAuth(view: WebView, url: String?, pageGeneration: Int) {
                                            val tokenJson = Json.encodeToString(String.serializer(), token!!)
                                            val selectedAgent = agentId.ifBlank { "default" }
                                            val storage = buildJsonObject {
                                                put(
                                                    "state",
                                                    buildJsonObject {
                                                        put("selectedAgent", selectedAgent)
                                                    },
                                                )
                                                put("version", 0)
                                            }.toString()
                                            val storageJson = Json.encodeToString(String.serializer(), storage)
                                            val script = "(function(){try{" +
                                                "localStorage.setItem('qwenpaw_auth_token',$tokenJson);" +
                                                "localStorage.setItem('qwenpaw-agent-storage',$storageJson);" +
                                                "return 'ok';}catch(e){return 'error';}})()"
                                            view.evaluateJavascript(script) { raw ->
                                                view.post {
                                                    if (generation != pageGeneration) return@post
                                                    if (raw?.trim('"') == "ok") {
                                                        tokenInjected = true
                                                        loadState = WebViewLoadState(loading = true)
                                                        view.loadUrl(targetUrl)
                                                    } else {
                                                        loadState = WebViewLoadState(
                                                            loading = false,
                                                            progress = 100,
                                                            error = context.getString(R.string.extensions_pawapp_auth_failed),
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        override fun shouldOverrideUrlLoading(
                                            view: WebView,
                                            request: WebResourceRequest,
                                        ): Boolean {
                                            val target = request.url.toString()
                                            if (isSameOriginUrl(target, baseUrl)) return false
                                            val scheme = request.url.scheme?.lowercase()
                                            if (scheme == "http" || scheme == "https") {
                                                onOpenBrowser(target)
                                            }
                                            return true
                                        }

                                        override fun onReceivedHttpAuthRequest(
                                            view: WebView,
                                            handler: HttpAuthHandler,
                                            host: String,
                                            realm: String,
                                        ) {
                                            if (basicAuth != null) {
                                                handler.proceed(basicAuth.user, basicAuth.password)
                                            } else {
                                                handler.cancel()
                                            }
                                        }

                                        override fun onReceivedError(
                                            view: WebView,
                                            request: WebResourceRequest,
                                            error: WebResourceError,
                                        ) {
                                            if (request.isForMainFrame) {
                                                loadState = WebViewLoadState(
                                                    loading = false,
                                                    progress = 100,
                                                    error = context.getString(R.string.extensions_pawapp_failed),
                                                )
                                            }
                                        }

                                        override fun onReceivedHttpError(
                                            view: WebView,
                                            request: WebResourceRequest,
                                            errorResponse: WebResourceResponse,
                                        ) {
                                            if (request.isForMainFrame && errorResponse.statusCode >= 400) {
                                                loadState = WebViewLoadState(
                                                    loading = false,
                                                    progress = 100,
                                                    error = context.getString(R.string.extensions_pawapp_http_error),
                                                )
                                            }
                                        }

                                        override fun onReceivedSslError(
                                            view: WebView,
                                            handler: SslErrorHandler,
                                            error: SslError,
                                        ) {
                                            loadState = WebViewLoadState(
                                                loading = false,
                                                progress = 100,
                                                error = context.getString(R.string.extensions_pawapp_failed),
                                            )
                                            handler.cancel()
                                        }

                                        override fun onRenderProcessGone(
                                            view: WebView,
                                            detail: RenderProcessGoneDetail,
                                        ): Boolean {
                                            loadState = WebViewLoadState(
                                                loading = false,
                                                progress = 100,
                                                error = context.getString(R.string.extensions_pawapp_failed),
                                            )
                                            return true
                                        }
                                    }
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(view: WebView, newProgress: Int) {
                                            val next = newProgress.coerceIn(0, 100)
                                            if (loadState.progress == next && loadState.loading == (next < 100)) return
                                            loadState = loadState.copy(
                                                loading = next < 100,
                                                progress = next,
                                            )
                                        }
                                    }
                                    if (token.isNullOrBlank()) loadUrl(targetUrl) else loadUrl(bootUrl)
                                    webView = this
                                }
                            },
                            update = { webView = it },
                        )
                    }
                    loadState.error?.let { message ->
                        WebViewErrorPane(
                            message = message,
                            detail = resolutionNote,
                            onRetry = {
                                onRetryResolve()
                                reload()
                            },
                            onOpenBrowser = { onOpenBrowser(shareUrl) },
                            onBack = onBack,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }

    if (fullscreen) {
        WebViewFullscreenBall(onTap = { moreOpen = true })
    }
    WebViewMoreSheet(
        open = moreOpen,
        onDismiss = { moreOpen = false },
        currentUrl = shareUrl,
        onRefresh = ::reload,
        onOpenBrowser = { url -> onOpenBrowser(url) },
        zoomPercent = zoomPercent,
        onZoomPercent = { zoomPercent = it },
        fullscreen = fullscreen,
        onToggleFullscreen = { fullscreen = !fullscreen },
        onForceExit = {
            moreOpen = false
            fullscreen = false
            onBack()
        },
        capsuleVisible = capsuleVisible,
        onToggleCapsule = {
            capsuleVisible = !capsuleVisible
            capsulePrefs.setVisible(capsuleHost, capsuleVisible)
        },
    )
    }

    DisposableEffect(webView) {
        val active = webView
        onDispose {
            active?.stopLoading()
            active?.loadUrl("about:blank")
            active?.destroy()
            if (webView === active) webView = null
        }
    }
}
