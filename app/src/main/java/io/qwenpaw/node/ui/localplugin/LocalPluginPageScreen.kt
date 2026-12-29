package io.qwenpaw.node.ui.localplugin

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnAttach
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import io.qwenpaw.node.BuildConfig
import io.qwenpaw.node.R
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.localplugin.manifest.PluginManifestParseResult
import io.qwenpaw.node.localplugin.manifest.PluginManifestParser
import io.qwenpaw.node.localplugin.registry.PluginRegistry
import io.qwenpaw.node.localplugin.runtime.PluginJsBridge
import io.qwenpaw.node.localplugin.runtime.PluginPayloadHolder
import io.qwenpaw.node.localplugin.store.PluginDataStore
import io.qwenpaw.node.localplugin.store.PluginStore
import io.qwenpaw.node.ui.common.WebViewErrorPane
import io.qwenpaw.node.ui.common.WebViewBackGuard
import io.qwenpaw.node.ui.common.WebViewFullscreenBall
import io.qwenpaw.node.ui.common.WebViewFullscreenEffect
import io.qwenpaw.node.ui.common.WebViewLoadState
import io.qwenpaw.node.ui.common.WebViewMoreButton
import io.qwenpaw.node.ui.common.WebViewMoreSheet
import io.qwenpaw.node.ui.common.WebViewProgressBar
import io.qwenpaw.node.ui.common.WebViewZoom
import io.qwenpaw.node.ui.design.QwenEmptyState
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.theme.LocalChatFontScale
import io.qwenpaw.node.ui.theme.LocalQwenDarkTheme
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URLConnection
import java.security.MessageDigest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val LOCAL_PLUGIN_BLANK_PROBE = """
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
 * 插件内容页的原生外壳。
 *
 * WebView 只承载插件页面内容；标题栏、返回、错误态与主题注入都在原生侧完成。
 * 插件资源经 WebViewAssetLoader 映射到 `<id-hash>.qwenpaw.local`，每个插件一个
 * origin，localStorage 不互通。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LocalPluginPageScreen(
    pluginId: String,
    pageId: String,
    pluginStore: PluginStore,
    registry: PluginRegistry,
    dataStore: PluginDataStore,
    payloadHolder: PluginPayloadHolder,
    api: QwenPawApi,
    connection: () -> Connection?,
    trustedHosts: Set<String> = emptySet(),
    onBack: () -> Unit,
    onOpenPage: (String, String) -> Unit,
    onOpenBrowser: (String) -> Unit,
) {
    val context = LocalContext.current
    val reference = registry.page(pluginId, pageId)
    val installed = pluginStore.find(pluginId)
    val activeDir = pluginStore.activeDir(pluginId)
    val manifest = remember(activeDir?.absolutePath) {
        activeDir?.let { dir ->
            runCatching {
                (PluginManifestParser().parse(File(dir, "plugin.json").readBytes()) as? PluginManifestParseResult.Success)
                    ?.parsed?.manifest
            }.getOrNull()
        }
    }
    val page = manifest?.pages?.firstOrNull { it.id == pageId }
    if (reference == null || installed == null || activeDir == null || page == null) {
        Column(modifier = Modifier.fillMaxSize()) {
            QwenTopBar(title = stringResource(R.string.local_plugin_manage_title), onBack = onBack)
            QwenEmptyState(stringResource(R.string.local_plugin_page_missing))
        }
        return
    }

    val dark = LocalQwenDarkTheme.current
    val chatScale = LocalChatFontScale.current
    val pageBackground = MaterialTheme.colorScheme.background
    var title by remember(reference.pluginId, reference.pageId) { mutableStateOf(reference.title) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    val allowMixed = pluginAllowsMixedContent(connection()?.baseUrl, trustedHosts)
    LaunchedEffect(allowMixed) {
        webView?.settings?.mixedContentMode =
            if (allowMixed) WebSettings.MIXED_CONTENT_ALWAYS_ALLOW else WebSettings.MIXED_CONTENT_NEVER_ALLOW
    }
    var bridge by remember { mutableStateOf<PluginJsBridge?>(null) }
    val domain = remember(pluginId) { pluginDomain(pluginId) }
    val devPrefs = remember(context) {
        context.getSharedPreferences("local_plugin_prefs", android.content.Context.MODE_PRIVATE)
    }
    val devMode = devPrefs.getBoolean("local_plugin_dev_mode", false)
    val devUrl = devPrefs.getString("local_plugin_dev_url", "").orEmpty().trim()
    val devActive = devMode && (devUrl.startsWith("http://") || devUrl.startsWith("https://"))
    val pageOrigin = if (devActive) {
        runCatching {
            val parsed = Uri.parse(devUrl)
            "${parsed.scheme}://${parsed.authority}"
        }.getOrDefault("https://$domain")
    } else {
        "https://$domain"
    }
    val pageUrl = if (devActive) devUrl else "https://$domain/${page.entry.trimStart('/')}"
    val pageHost = Uri.parse(pageOrigin).host.orEmpty().ifBlank { domain }
    var loadState by remember { mutableStateOf(WebViewLoadState()) }
    var currentUrl by remember { mutableStateOf(pageUrl) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var generation by remember { mutableIntStateOf(0) }
    var autoReloadUsed by remember { mutableStateOf(false) }
    val softwareHost = remember { isSoftwareRenderedHost() }
    var zoomPercent by rememberSaveable { mutableIntStateOf(WebViewZoom.DEFAULT) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    val backGuard = remember { WebViewBackGuard() }

    fun reload() {
        autoReloadUsed = false
        loadState = WebViewLoadState()
        currentUrl = pageUrl
        reloadNonce += 1
    }

    // 软件渲染环境首帧偶发不合成：自动重建一次旧 WebView，等价于用户点「更多 → 刷新」。
    fun autoReloadOnce() {
        if (autoReloadUsed) return
        autoReloadUsed = true
        loadState = WebViewLoadState()
        currentUrl = pageUrl
        reloadNonce += 1
    }

    // bridge 必须与 webView 同帧快照：onDispose 触发时可变 bridge 已指向新实例，
    // 直接读它会取消新桥的协程作用域，使全部异步 API 永久挂起。
    val activeBridge = remember(webView) { bridge }
    DisposableEffect(webView) {
        val active = webView
        onDispose {
            activeBridge?.close()
            active?.stopLoading()
            active?.loadUrl("about:blank")
            active?.destroy()
            if (webView === active) webView = null
        }
    }

    WebViewFullscreenEffect(fullscreen)

    LaunchedEffect(zoomPercent) {
        webView?.evaluateJavascript(WebViewZoom.injectJs(zoomPercent), null)
    }

    // 返回先走页面历史；多次返回仍停在同一地址时提示可用「强制退出」。
    fun pressBack() {
        val view = webView
        if (view?.canGoBack() == true) {
            val before = view.url
            view.goBack()
            view.postDelayed({
                if (view.url == before && backGuard.record(android.os.SystemClock.elapsedRealtime())) {
                    Toast.makeText(context, R.string.webview_force_exit_hint, Toast.LENGTH_SHORT).show()
                }
            }, 600)
        } else {
            onBack()
        }
    }

    BackHandler { pressBack() }

    // 全屏时返回键先退出全屏；Compose 中后声明的 BackHandler 优先。
    BackHandler(enabled = fullscreen) {
        fullscreen = false
    }

    val moreUrl = currentUrl.takeIf {
        devActive && (it.startsWith("http://") || it.startsWith("https://"))
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .then(if (fullscreen) Modifier.imePadding() else Modifier),
    ) {
        if (!fullscreen) {
            QwenTopBar(
                title = title,
                onBack = onBack,
                actions = {
                    WebViewMoreButton(onClick = { moreOpen = true })
                },
            )
        }
        WebViewProgressBar(loadState)
        Box(modifier = Modifier.fillMaxSize()) {
            key(reloadNonce, pageUrl) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        if (BuildConfig.DEBUG || devMode) {
                            WebView.setWebContentsDebuggingEnabled(true)
                        }
                        val root = activeDir
                        val assetLoader = WebViewAssetLoader.Builder()
                            .setDomain(domain)
                            .addPathHandler("/", assetPathHandler(root))
                            .build()
                        val view = WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            setBackgroundColor(pageBackground.toArgb())
                            if (softwareHost) {
                                // redroid 等软件渲染环境没有可用的 GPU 合成层，透明背景的
                                // WebView 首帧可能永不产出；软件层与 Mermaid 离屏渲染同款。
                                setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                            }
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.allowFileAccessFromFileURLs = false
                            settings.allowUniversalAccessFromFileURLs = false
                            settings.mixedContentMode =
                                if (allowMixed) WebSettings.MIXED_CONTENT_ALWAYS_ALLOW else WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.cacheMode = if (devActive) WebSettings.LOAD_DEFAULT else WebSettings.LOAD_NO_CACHE
                            var pageCommitVisible = false
                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): WebResourceResponse? {
                                    if (devActive || request.url.host != domain) return null
                                    return assetLoader.shouldInterceptRequest(request.url)
                                        ?: WebResourceResponse(
                                            "text/plain",
                                            "UTF-8",
                                            404,
                                            "Not Found",
                                            emptyMap(),
                                            ByteArrayInputStream(ByteArray(0)),
                                        )
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): Boolean {
                                    val target = request.url
                                    if (target.host == pageHost) return false
                                    val scheme = target.scheme?.lowercase()
                                    if (scheme == "http" || scheme == "https") {
                                        onOpenBrowser(target.toString())
                                    }
                                    return true
                                }

                                override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                                    super.onPageStarted(view, url, favicon)
                                    generation += 1
                                    pageCommitVisible = false
                                    currentUrl = url
                                    loadState = WebViewLoadState(loading = true)
                                }

                                override fun onPageCommitVisible(view: WebView, url: String) {
                                    super.onPageCommitVisible(view, url)
                                    pageCommitVisible = true
                                    Log.d("LocalPlugin", "pageCommitVisible url=$url")
                                }

                                override fun onPageFinished(view: WebView, url: String) {
                                    super.onPageFinished(view, url)
                                    injectTheme(view, dark, chatScale)
                                    view.evaluateJavascript(WebViewZoom.injectJs(zoomPercent), null)
                                    loadState = WebViewLoadState(loading = false, progress = 100)
                                    val pageGeneration = generation
                                    Log.d(
                                        "LocalPlugin",
                                        "pageFinished gen=$pageGeneration committed=$pageCommitVisible software=$softwareHost",
                                    )
                                    if (softwareHost) {
                                        view.postDelayed({
                                            if (generation == pageGeneration &&
                                                !pageCommitVisible &&
                                                loadState.error == null
                                            ) {
                                                Log.d("LocalPlugin", "first frame missing; auto reload")
                                                autoReloadOnce()
                                            }
                                        }, 1500)
                                    }
                                    view.postDelayed({
                                        if (generation != pageGeneration || loadState.error != null) return@postDelayed
                                        view.evaluateJavascript(LOCAL_PLUGIN_BLANK_PROBE) { raw ->
                                            if (raw?.trim('"') == "0" && generation == pageGeneration) {
                                                loadState = WebViewLoadState(
                                                    loading = false,
                                                    progress = 100,
                                                    error = context.getString(R.string.local_plugin_page_blank),
                                                )
                                            }
                                        }
                                    }, 1200)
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
                                            error = context.getString(R.string.local_plugin_page_load_failed),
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
                                            error = context.getString(R.string.local_plugin_page_load_failed),
                                        )
                                    }
                                }

                                override fun onRenderProcessGone(
                                    view: WebView,
                                    detail: RenderProcessGoneDetail,
                                ): Boolean {
                                    loadState = WebViewLoadState(
                                        loading = false,
                                        progress = 100,
                                        error = context.getString(R.string.local_plugin_page_load_failed),
                                    )
                                    return true
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView, newProgress: Int) {
                                    val next = newProgress.coerceIn(0, 100)
                                    if (loadState.progress == next && loadState.loading == (next < 100)) return
                                    loadState = loadState.copy(loading = next < 100, progress = next)
                                }

                                override fun onConsoleMessage(message: android.webkit.ConsoleMessage): Boolean {
                                    Log.d("LocalPlugin", "[${message.messageLevel()}] ${message.message()}")
                                    return true
                                }
                            }
                        }
                        val jsBridge = PluginJsBridge(
                        context = ctx,
                        pluginId = pluginId,
                        pageId = pageId,
                        permissions = manifest.permissions.toSet(),
                        dataStore = dataStore,
                        payloadHolder = payloadHolder,
                        connection = connection,
                        api = api,
                        callbacks = object : PluginJsBridge.Callbacks {
                            override fun respond(script: String) {
                                view.post { view.evaluateJavascript(script, null) }
                            }

                            override fun openPage(pluginId: String, pageId: String) {
                                view.post { onOpenPage(pluginId, pageId) }
                            }

                            override fun close() {
                                view.post { onBack() }
                            }

                            override fun setTitle(next: String) {
                                view.post { title = next }
                            }

                            override fun toast(message: String) {
                                view.post { Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show() }
                            }

                            override fun log(level: String, message: String) {
                                Log.d("LocalPlugin", "[$level] $message")
                            }

                            override fun contextJson(): String = buildJsonObject {
                                put("pluginId", pluginId)
                                put("pageId", pageId)
                                put("dark", dark)
                                put("chatFontScale", chatScale)
                                put("locale", io.qwenpaw.node.ui.i18n.AppLocale.currentTag(ctx))
                                put("appVersion", BuildConfig.VERSION_NAME)
                            }.toString()
                        },
                    )
                    view.addJavascriptInterface(jsBridge, "QwenPawNative")
                    installHostScript(view, ctx, pageOrigin)
                    view.loadAfterFirstLayout(pageUrl)
                    // factory 在组合/布局阶段执行，直接写 Compose 状态会让这一帧被丢弃，
                    // WebView 随即销毁，表现为首次打开白屏、手动刷新才出现。
                    view.post {
                        if (view.isAttachedToWindow) {
                            bridge = jsBridge
                            webView = view
                        }
                    }
                    view
                },
            )
            }
            if (devActive) {
                Text(
                    text = stringResource(R.string.local_plugin_dev_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onError,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .background(MaterialTheme.colorScheme.error, RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            loadState.error?.let { message ->
                WebViewErrorPane(
                    message = message,
                    onRetry = ::reload,
                    onOpenBrowser = if (devActive) {
                        { onOpenBrowser(currentUrl) }
                    } else {
                        null
                    },
                    onBack = onBack,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    if (fullscreen) {
        WebViewFullscreenBall(onTap = { moreOpen = true })
    }
    WebViewMoreSheet(
        open = moreOpen,
        onDismiss = { moreOpen = false },
        currentUrl = moreUrl,
        onRefresh = ::reload,
        onOpenBrowser = if (devActive) onOpenBrowser else null,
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
}

private fun assetPathHandler(root: File) = object : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse? {
        val rootCanonical = root.canonicalFile
        val file = File(root, path).canonicalFile
        if (!file.path.startsWith(rootCanonical.path + File.separator) || !file.isFile) return null
        val mime = URLConnection.guessContentTypeFromName(file.name) ?: "application/octet-stream"
        return WebResourceResponse(mime, "UTF-8", file.inputStream())
    }
}

private fun installHostScript(view: WebView, context: android.content.Context, origin: String) {
    val script = runCatching {
        context.assets.open("localplugin/host.js").bufferedReader().use { it.readText() }
    }.getOrNull() ?: return
    if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
        WebViewCompat.addDocumentStartJavaScript(view, script, setOf(origin))
    } else {
        view.evaluateJavascript(script, null)
    }
}

private fun injectTheme(view: WebView, dark: Boolean, scale: Float) {
    val theme = if (dark) "dark" else "light"
    val bg = if (dark) "#1b1b1f" else "#ffffff"
    val fg = if (dark) "#e6e1e5" else "#1b1b1f"
    val script = "document.documentElement.dataset.qwenTheme='$theme';" +
        "document.documentElement.style.setProperty('--qwen-font-scale','$scale');" +
        "document.documentElement.style.setProperty('--qwen-bg','$bg');" +
        "document.documentElement.style.setProperty('--qwen-text','$fg');"
    view.evaluateJavascript(script, null)
}

/** redroid / 模拟器没有可用的 GPU 合成层，WebView 需要走软件层；真实设备保持硬件层。 */
internal fun isSoftwareRenderedHost(
    hardware: String = Build.HARDWARE,
    fingerprint: String = Build.FINGERPRINT,
): Boolean {
    val softwareTokens = listOf(
        "redroid",
        "ranchu",
        "goldfish",
        "sdk_gphone",
        "sdk_phone",
        "generic_x86",
        "emulator",
    )
    return softwareTokens.any { token ->
        hardware.contains(token, ignoreCase = true) || fingerprint.contains(token, ignoreCase = true)
    }
}

/** WebView 在 AndroidView factory 里创建时尚未 attach/测量；0×0 视口加载不会生成可绘制图层。 */
private fun WebView.loadAfterFirstLayout(url: String) {
    fun loadWhenSized(): Boolean {
        if (width <= 0 || height <= 0) return false
        loadUrl(url)
        return true
    }
    doOnAttach {
        if (loadWhenSized()) return@doOnAttach
        val listener = object : View.OnLayoutChangeListener {
            override fun onLayoutChange(
                v: View,
                left: Int,
                top: Int,
                right: Int,
                bottom: Int,
                oldLeft: Int,
                oldTop: Int,
                oldRight: Int,
                oldBottom: Int,
            ) {
                if (loadWhenSized()) removeOnLayoutChangeListener(this)
            }
        }
        addOnLayoutChangeListener(listener)
    }
}

private fun pluginDomain(pluginId: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(pluginId.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
    return "p-${digest.take(16)}.qwenpaw.local"
}
