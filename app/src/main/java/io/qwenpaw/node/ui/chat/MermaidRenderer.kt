package io.qwenpaw.node.ui.chat

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

/** Mermaid 版本；资源与缓存键共用，升级 assets 时必须同步修改。 */
internal const val MERMAID_VERSION = "11.12.0"

/** 单次 Mermaid 源码上限：超过 20KB 直接回退源码，不启动 WebView。 */
internal const val MAX_SOURCE_CHARS = 20 * 1024

/** 源码门禁纯函数：入参不合法时返回原因，合法返回 null。 */
internal fun validateSource(source: String): String? = when {
    source.isBlank() -> "Mermaid source is empty"
    source.length > MAX_SOURCE_CHARS -> "Mermaid source exceeds the 20 KB limit"
    else -> null
}

/** 缩放档位：0.05 一档，微小差异共用缓存。 */
internal fun scaleBucket(fontScale: Float): Int {
    val scale = if (fontScale.isFinite() && fontScale > 0f) fontScale else 1f
    return (scale / 0.05f + 0.5f).toInt()
}

/** 宽度档位：16dp 一档，避免像素级抖动击穿缓存。 */
internal fun widthBucket(widthPx: Int, density: Float): Int {
    val safeDensity = if (density.isFinite() && density > 0f) density else 1f
    return (widthPx.coerceAtLeast(1) / (16f * safeDensity) + 0.5f).toInt()
}

/** 缓存键：SHA-256(源码 + 主题 + 缩放档 + 宽度档 + Mermaid 版本)。 */
internal fun cacheKey(
    source: String,
    dark: Boolean,
    fontScale: Float,
    widthPx: Int,
    density: Float = 1f,
    version: String = MERMAID_VERSION,
): String {
    val raw = buildString {
        append(source)
        append('|')
        append(if (dark) "dark" else "light")
        append('|')
        append(scaleBucket(fontScale))
        append('|')
        append(widthBucket(widthPx, density))
        append('|')
        append(version)
    }
    return MessageDigest.getInstance("SHA-256")
        .digest(raw.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }
}

/** 渲染结果：成功时给出位图与像素尺寸，失败时给出可回退的原因。 */
sealed interface MermaidRenderResult {
    data class Success(
        val bitmap: Bitmap,
        val widthPx: Int,
        val heightPx: Int,
    ) : MermaidRenderResult

    data class Failure(val reason: String) : MermaidRenderResult
}

/**
 * JS 回调桥。
 *
 * `@JavascriptInterface` 必须放在独立类上：R8 的 keep 规则按注解方法匹配，
 * 放在渲染器内部容易被类名混淆或成员内联破坏。
 */
class MermaidJsBridge(
    private val onRendered: (id: String, width: Float, height: Float, error: String?) -> Unit,
) {
    @JavascriptInterface
    fun notifyRendered(id: String, width: Float, height: Float, error: String?) {
        onRendered(id, width, height, error)
    }
}

/**
 * 聊天 Mermaid 内联渲染器。
 *
 * 应用级单例由外部持有。构造时不创建 WebView，首次 [render] 才在主线程懒创建；
 * 离屏 WebView 只通过 [WebViewAssetLoader] 加载 `assets/mermaid/render.html`，
 * file/content 访问与所有非 appassets 请求均被禁用。
 *
 * [render] 内部用 Mutex 串行化，单次 8 秒超时；渲染结果按
 * [cacheKey] 缓存在 16MB 的 [LruCache] 中。每次渲染完成后重置 60 秒空闲计时，
 * 超时调用 [dispose]；[onTrimMemory] 立即释放。
 */
open class MermaidRenderer(context: Context) {

    private val appContext: Context = context.applicationContext ?: context
    private val mainHandler = Handler(Looper.getMainLooper())
    private val queue = Mutex()
    private val generation = AtomicInteger(0)
    private val idleDispose = Runnable { dispose() }

    private val memoryCache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    @Volatile
    private var created = false

    @Volatile
    private var pageLoaded = false

    @Volatile
    private var pending: PendingRender? = null

    private var webView: WebView? = null
    private var pageReady: CompletableDeferred<Unit>? = null

    /** 是否已经创建了离屏 WebView；[dispose] 后回到 false。 */
    open val isCreated: Boolean get() = created

    /**
     * 渲染一段 Mermaid 源码。
     *
     * @param dark 是否使用 Mermaid 深色主题
     * @param widthPx 目标位图宽度（物理像素）
     * @param fontScale 聊天字号缩放，参与缓存键并传给渲染页
     */
    open suspend fun render(
        source: String,
        dark: Boolean,
        widthPx: Int,
        fontScale: Float,
    ): MermaidRenderResult {
        validateSource(source)?.let { return MermaidRenderResult.Failure(it) }
        if (widthPx <= 0) return MermaidRenderResult.Failure("Invalid Mermaid render width")

        val density = appContext.resources.displayMetrics.density
        val key = cacheKey(source, dark, fontScale, widthPx, density)
        memoryCache.get(key)?.let { return MermaidRenderResult.Success(it, it.width, it.height) }

        val startGeneration = generation.get()
        return queue.withLock {
            if (generation.get() != startGeneration) {
                return@withLock MermaidRenderResult.Failure("Mermaid renderer has been disposed")
            }
            memoryCache.get(key)?.let {
                return@withLock MermaidRenderResult.Success(it, it.width, it.height)
            }

            val result: MermaidRenderResult = try {
                val bitmap = withTimeoutOrNull(RENDER_TIMEOUT_MS) {
                    withContext(Dispatchers.Main) {
                        renderOnMain(source, dark, widthPx, density, fontScale, startGeneration)
                    }
                }
                if (bitmap != null) {
                    memoryCache.put(key, bitmap)
                    MermaidRenderResult.Success(bitmap, bitmap.width, bitmap.height)
                } else {
                    destroyWebView()
                    MermaidRenderResult.Failure("Mermaid render timed out")
                }
            } catch (cancelled: CancellationException) {
                destroyWebView()
                throw cancelled
            } catch (error: Throwable) {
                destroyWebView()
                MermaidRenderResult.Failure(
                    error.message?.takeIf { it.isNotBlank() } ?: "Mermaid render failed",
                )
            }

            if (generation.get() == startGeneration && created) {
                mainHandler.removeCallbacks(idleDispose)
                mainHandler.postDelayed(idleDispose, IDLE_DISPOSE_MS)
            }
            result
        }
    }

    /** 应用回收内存时立即释放 WebView；位图缓存保留，下次渲染可直接命中。 */
    fun onTrimMemory() {
        dispose()
    }

    /** [android.content.ComponentCallbacks2.onTrimMemory] 的接入点。 */
    fun onTrimMemory(level: Int) {
        onTrimMemory()
    }

    /** 空闲销毁或设置关闭时调用：取消排队请求并销毁 WebView。 */
    fun dispose() {
        generation.incrementAndGet()
        mainHandler.removeCallbacks(idleDispose)
        if (Looper.myLooper() == Looper.getMainLooper()) {
            destroyWebViewOnMain()
        } else {
            mainHandler.post { destroyWebViewOnMain() }
        }
    }

    private suspend fun renderOnMain(
        source: String,
        dark: Boolean,
        widthPx: Int,
        density: Float,
        fontScale: Float,
        startGeneration: Int,
    ): Bitmap {
        if (generation.get() != startGeneration) {
            throw IllegalStateException("Mermaid renderer has been disposed")
        }
        mainHandler.removeCallbacks(idleDispose)
        val view = ensureWebViewOnMain(widthPx)

        val current = PendingRender(
            id = UUID.randomUUID().toString(),
            result = CompletableDeferred(),
        )
        pending = current
        try {
            layoutWebView(view, widthPx, INITIAL_HEIGHT_PX)
            view.evaluateJavascript(
                buildRenderScript(current.id, source, dark, fontScale, widthPx, density),
                null,
            )

            val size = current.result.await()
            if (!size.width.isFinite() || !size.height.isFinite() || size.width <= 0f || size.height <= 0f) {
                throw IllegalStateException("Mermaid returned invalid dimensions")
            }
            // 以目标宽度为基准等比缩放；超长图表截断到 4096px 上限。
            val heightPx = (size.height.toDouble() * widthPx / size.width.toDouble())
                .roundToInt()
                .coerceIn(1, MAX_HEIGHT_PX)
            layoutWebView(view, widthPx, heightPx)
            view.invalidate()

            val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            repeat(MAX_DRAW_ATTEMPTS) { attempt ->
                if (attempt > 0) delay(DRAW_RETRY_DELAY_MS)
                view.draw(Canvas(bitmap))
                if (hasVisiblePixels(bitmap)) return bitmap
                bitmap.eraseColor(Color.TRANSPARENT)
            }
            throw IllegalStateException("Mermaid WebView produced an empty bitmap")
        } catch (error: Throwable) {
            // 在 Main 上下文内同步销毁，避免销毁消息排队期间下一个渲染复用坏掉的 WebView。
            destroyWebViewOnMain()
            throw error
        } finally {
            if (pending === current) pending = null
        }
    }

    private suspend fun ensureWebViewOnMain(widthPx: Int): WebView {
        val existing = webView
        if (existing != null && pageLoaded) return existing

        destroyWebViewOnMain()
        val ready = CompletableDeferred<Unit>()
        val view = WebView(appContext)
        webView = view
        pageReady = ready
        created = true

        return try {
            // 先按目标宽度布局再加载：0×0 视口下加载的页面不会生成可绘制的图层。
            layoutWebView(view, widthPx, INITIAL_HEIGHT_PX)
            configureWebView(view, ready)
            view.loadUrl(RENDER_PAGE_URL)
            val loaded = withTimeoutOrNull(PAGE_LOAD_TIMEOUT_MS) { ready.await() }
            if (loaded == null) throw IllegalStateException("Mermaid render page timed out")
            view
        } catch (error: Throwable) {
            destroyWebViewOnMain()
            throw error
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Suppress("DEPRECATION")
    private fun configureWebView(view: WebView, ready: CompletableDeferred<Unit>) {
        view.setBackgroundColor(Color.TRANSPARENT)
        view.overScrollMode = View.OVER_SCROLL_NEVER
        view.isVerticalScrollBarEnabled = false
        view.isHorizontalScrollBarEnabled = false
        // 离屏 WebView 不附着窗口，软件层确保 draw(Canvas) 能拿到实际内容。
        view.setLayerType(View.LAYER_TYPE_SOFTWARE, null)

        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = false
            databaseEnabled = false
            allowFileAccess = false
            allowContentAccess = false
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_NO_CACHE
            loadWithOverviewMode = false
            useWideViewPort = false
            textZoom = 100
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
        }

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(appContext))
            .build()

        // 非 appassets 请求一律 403，等效于断网；不能开 blockNetworkLoads，
        // 否则 AssetLoader 映射出来的 https 主文档也会被当成网络请求拦截。
        view.addJavascriptInterface(
            MermaidJsBridge { id, width, height, error ->
                handleJsResult(id, width, height, error)
            },
            BRIDGE_NAME,
        )

        view.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest,
            ): WebResourceResponse? {
                val url = request.url
                if (url.scheme == "https" && url.host == ASSET_HOST) {
                    return assetLoader.shouldInterceptRequest(url) ?: blockedResponse()
                }
                return blockedResponse()
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean = true

            override fun onPageFinished(view: WebView, url: String) {
                if (!ready.isCompleted) {
                    pageLoaded = true
                    ready.complete(Unit)
                }
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError,
            ) {
                if (request.isForMainFrame && !ready.isCompleted) {
                    ready.completeExceptionally(IllegalStateException("Mermaid render page failed to load"))
                }
            }

            override fun onRenderProcessGone(
                view: WebView,
                detail: RenderProcessGoneDetail,
            ): Boolean {
                destroyWebViewOnMain()
                return true
            }
        }
    }

    private fun handleJsResult(id: String, width: Float, height: Float, error: String?) {
        // addJavascriptInterface 的回调发生在 JavaBridge 线程，统一切回主线程处理。
        mainHandler.post {
            val current = pending
            if (current == null || current.id != id) return@post
            pending = null
            if (error.isNullOrBlank()) {
                current.result.complete(JsSize(width, height))
            } else {
                current.result.completeExceptionally(IllegalStateException(error))
            }
        }
    }

    private fun buildRenderScript(
        id: String,
        source: String,
        dark: Boolean,
        fontScale: Float,
        widthPx: Int,
        density: Float,
    ): String {
        val theme = if (dark) "dark" else "default"
        val scale = if (fontScale.isFinite() && fontScale > 0f) fontScale else 1f
        // CSS 像素 = 物理像素 / density；显式给容器定宽，避免未附着 WebView 的视口测量偏差。
        val cssWidth = widthPx / (density.takeIf { it > 0f } ?: 1f)
        return """
            window.__qwenMermaidFontScale = $scale;
            window.__qwenMermaidWidth = $cssWidth;
            (function () {
                var id = ${JSONObject.quote(id)};
                try {
                    Promise.resolve(window.renderMermaid(${JSONObject.quote(source)}, ${JSONObject.quote(theme)}))
                        .then(function (r) {
                            QwenMermaid.notifyRendered(id, Number(r && r.width) || 0, Number(r && r.height) || 0, null);
                        })
                        .catch(function (e) {
                            QwenMermaid.notifyRendered(id, 0, 0, String((e && e.message) || e));
                        });
                } catch (e) {
                    QwenMermaid.notifyRendered(id, 0, 0, String((e && e.message) || e));
                }
            })();
        """.trimIndent()
    }

    private fun layoutWebView(view: WebView, widthPx: Int, heightPx: Int) {
        val exactWidth = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
        val exactHeight = View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        view.measure(exactWidth, exactHeight)
        view.layout(0, 0, widthPx, heightPx)
    }

    /** 失败或取消时清理 WebView，下次渲染重新创建，避免坏的 JS 状态残留。 */
    private fun destroyWebView() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            destroyWebViewOnMain()
        } else {
            mainHandler.post { destroyWebViewOnMain() }
        }
    }

    private fun destroyWebViewOnMain() {
        val current = pending
        pending = null
        current?.result?.completeExceptionally(IllegalStateException("Mermaid render cancelled"))

        val ready = pageReady
        pageReady = null
        ready?.completeExceptionally(IllegalStateException("Mermaid render page has been disposed"))

        val view = webView
        webView = null
        pageLoaded = false
        created = false
        if (view != null) {
            runCatching { view.stopLoading() }
            runCatching { view.removeJavascriptInterface(BRIDGE_NAME) }
            runCatching { view.destroy() }
        }
    }

    /** 抽样检查位图是否有可见像素；空位图说明 WebView 尚未真正绘制。 */
    private fun hasVisiblePixels(bitmap: Bitmap): Boolean {
        val stepX = (bitmap.width / 32).coerceAtLeast(1)
        val stepY = (bitmap.height / 32).coerceAtLeast(1)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                if (Color.alpha(bitmap.getPixel(x, y)) > 8) return true
                x += stepX
            }
            y += stepY
        }
        return false
    }

    private data class PendingRender(
        val id: String,
        val result: CompletableDeferred<JsSize>,
    )

    private data class JsSize(val width: Float, val height: Float)

    private companion object {
        const val RENDER_PAGE_URL = "https://appassets.androidplatform.net/assets/mermaid/render.html"
        const val ASSET_HOST = "appassets.androidplatform.net"
        const val BRIDGE_NAME = "QwenMermaid"
        const val CACHE_BYTES = 16 * 1024 * 1024
        const val RENDER_TIMEOUT_MS = 8_000L
        const val PAGE_LOAD_TIMEOUT_MS = 5_000L
        const val IDLE_DISPOSE_MS = 60_000L
        const val MAX_HEIGHT_PX = 4096
        const val INITIAL_HEIGHT_PX = 2048
        const val MAX_DRAW_ATTEMPTS = 3
        const val DRAW_RETRY_DELAY_MS = 80L

        fun blockedResponse(): WebResourceResponse = WebResourceResponse(
            "text/plain",
            "utf-8",
            403,
            "Blocked",
            mapOf("Cache-Control" to "no-store"),
            ByteArrayInputStream(ByteArray(0)),
        )
    }
}
