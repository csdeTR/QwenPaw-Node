package io.qwenpaw.node.ui.localplugin

import android.annotation.SuppressLint
import android.net.Uri
import android.util.Log
import android.view.ViewGroup
import android.webkit.WebChromeClient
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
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
import io.qwenpaw.node.ui.design.QwenEmptyState
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.theme.LocalChatFontScale
import io.qwenpaw.node.ui.theme.LocalQwenDarkTheme
import java.io.File
import java.net.URLConnection
import java.security.MessageDigest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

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
    onBack: () -> Unit,
    onOpenPage: (String, String) -> Unit,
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
    var title by remember(reference.pluginId, reference.pageId) { mutableStateOf(reference.title) }
    var webView by remember { mutableStateOf<WebView?>(null) }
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

    DisposableEffect(activeDir.absolutePath, pageId) {
        onDispose {
            bridge?.close()
            webView?.apply {
                stopLoading()
                loadUrl("about:blank")
                destroy()
            }
            bridge = null
            webView = null
        }
    }

    BackHandler {
        val view = webView
        if (view?.canGoBack() == true) view.goBack() else onBack()
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        QwenTopBar(title = title, onBack = onBack)
        Box(modifier = Modifier.fillMaxSize()) {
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
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.allowFileAccessFromFileURLs = false
                        settings.allowUniversalAccessFromFileURLs = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView,
                                request: WebResourceRequest,
                            ): WebResourceResponse? =
                                if (request.url.host == domain) assetLoader.shouldInterceptRequest(request.url) else null

                            override fun shouldOverrideUrlLoading(
                                view: WebView,
                                request: WebResourceRequest,
                            ): Boolean {
                                val target = request.url
                                if (target.host == domain) return false
                                // 外部链接不交给插件 WebView 打开，避免离开插件 origin 后仍持有桥。
                                runCatching {
                                    ctx.startActivity(
                                        android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(target.toString())),
                                    )
                                }
                                return true
                            }

                            override fun onPageFinished(view: WebView, url: String) {
                                super.onPageFinished(view, url)
                                injectTheme(view, dark, chatScale)
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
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

                            override fun openPage(pluginId: String, pageId: String) =
                                onOpenPage(pluginId, pageId)

                            override fun close() = onBack()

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
                    bridge = jsBridge
                    webView = view
                    installHostScript(view, ctx, pageOrigin)
                    view.loadUrl(pageUrl)
                    view
                },
            )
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
        }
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

private fun pluginDomain(pluginId: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(pluginId.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
    return "p-${digest.take(16)}.qwenpaw.local"
}
