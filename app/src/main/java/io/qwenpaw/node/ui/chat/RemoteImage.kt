package io.qwenpaw.node.ui.chat

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.remote.BINARY_MAX_BYTES
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.data.remote.readCapped
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 会话图片加载器。
 *
 * 不引入 Coil，直接 OkHttp + BitmapFactory：
 * - `data:image/...;base64,...`：历史接口把本地图片内联成 data URI，本地解码。
 * - `http(s)://...`：外链，直接下载。
 * - 其余（服务端本地绝对路径）：走 `GET /api/files/preview/{path}`。
 *
 * 结果放进内存 LRU，避免列表滚动时反复解码。
 */
class ChatImageLoader {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        // 图片下载失败往往只表现为「一直转圈」，挂日志才能在排查时看到状态码。
        // 挂在 network 层：图片也可能被反代跳转，跳转那一跳只有这一层看得到。
        .addNetworkInterceptor(io.qwenpaw.node.log.LoggingInterceptor())
        .build()

    private val cache = object : LruCache<String, Bitmap>(24) {
        override fun sizeOf(key: String, value: Bitmap): Int = 1
    }

    /** 把各种形式的图片地址解析成可下载的完整 URL。 */
    fun resolve(conn: Connection, url: String): String {
        val trimmed = url.trim()
        if (trimmed.startsWith("data:") ||
            trimmed.startsWith("http://") ||
            trimmed.startsWith("https://")
        ) {
            return trimmed
        }
        // 服务端本地绝对路径 → 预览端点。交付文件给的是 `file:///tmp/a.webp`，
        // 这层前缀必须先剥掉，否则会拼成 `/api/files/preview/file:///tmp/a.webp`。
        // 文件名里的 `#`、`?`、`%` 与中文按段编码，避免被解析成锚点或查询串。
        val relative = trimmed.removePrefix("file://").removePrefix("/")
        val path = "/api/files/preview/" + relative
            .split('/')
            .joinToString("/") { QwenPawApi.encodePathSegment(it) }
        return QwenPawApi.resolve(conn.baseUrl, path).toString()
    }

    suspend fun load(conn: Connection, url: String): Bitmap? {
        val key = resolve(conn, url)
        cache.get(key)?.let { return it }
        val bytes = fetchBytes(conn, url) ?: return null
        val bitmap = decodeSampled(bytes) ?: return null
        cache.put(key, bitmap)
        return bitmap
    }

    /**
     * 构造附件请求。只有与实例同源才带凭据，跨源外链不外泄令牌。
     *
     * 下载与文本/PDF 预览共用这一份规则，避免预览能读、下载却 401。
     */
    fun request(conn: Connection, url: String): Request {
        val key = resolve(conn, url)
        val sameOrigin = isSameOrigin(conn.baseUrl, key)
        val imageUrl = if (sameOrigin &&
            conn.basicAuth != null &&
            !conn.token.isNullOrBlank()
        ) {
            (key.toHttpUrlOrNull() ?: return Request.Builder().url(key).build())
                .newBuilder()
                .addQueryParameter("token", conn.token)
                .build()
                .toString()
        } else {
            key
        }
        val builder = Request.Builder().url(imageUrl)
        if (sameOrigin) {
            conn.basicAuth?.let { builder.header("Authorization", it.headerValue) }
                ?: conn.token?.takeIf { it.isNotBlank() }
                    ?.let { builder.header("Authorization", "Bearer $it") }
            builder.header("X-Agent-Id", conn.agentId)
        }
        return builder.build()
    }

    /** 读取附件原始字节；支持 data URI、同源路径与外链。 */
    suspend fun fetchBytes(conn: Connection, url: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val key = resolve(conn, url)
            if (key.startsWith("data:")) {
                decodeDataUri(key)
            } else {
                client.newCall(request(conn, url)).execute().use { response ->
                    if (!response.isSuccessful) null
                    else readCapped(response, BINARY_MAX_BYTES)
                }
            }
        }.getOrNull()
    }

    /** 以 UTF-8 读取文本附件；截断上限按字符计，避免超大日志拖垮界面。 */
    suspend fun fetchText(conn: Connection, url: String, maxChars: Int): String? {
        val bytes = fetchBytes(conn, url) ?: return null
        val text = String(bytes, Charsets.UTF_8)
        return if (text.length > maxChars) text.take(maxChars) else text
    }

    private fun decodeDataUri(uri: String): ByteArray? {
        val comma = uri.indexOf(',')
        if (comma < 0) return null
        val payload = uri.substring(comma + 1)
        val cleaned = payload.filterNot { it == '\n' || it == '\r' || it == ' ' }
        // Base64 膨胀系数约 4/3；先按长度拦截，避免解码前先把超大字符串放进内存。
        if (cleaned.length.toLong() * 3 / 4 > BINARY_MAX_BYTES) return null
        return runCatching { Base64.decode(cleaned, Base64.DEFAULT) }.getOrNull()
    }

    /** 先读尺寸再按目标宽度采样，避免超大图直接 OOM。 */
    private fun decodeSampled(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= TARGET_WIDTH) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        }.getOrNull()
    }

    companion object {
        private const val TARGET_WIDTH = 1080
    }
}

/**
 * 图片是否与实例同源。
 *
 * scheme、host、port 三者都相同才算同源。解析失败一律按跨源处理：
 * 宁可图片加载不出来，也不能把实例令牌发给一个没认出来的地址。
 */
internal fun isSameOrigin(baseUrl: String, imageUrl: String): Boolean = runCatching {
    val base = QwenPawApi.resolve(baseUrl, "/")
    val target = imageUrl.toHttpUrlOrNull() ?: return false
    base.scheme == target.scheme && base.host == target.host && base.port == target.port
}.getOrDefault(false)

/** 会话里的图片块：自适应高度，加载失败给文案。 */
@Composable
fun RemoteImage(
    loader: ChatImageLoader?,
    conn: Connection?,
    url: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(url) { mutableStateOf(false) }

    LaunchedEffect(url, loader, conn) {
        if (loader == null || conn == null) return@LaunchedEffect
        val result = loader.load(conn, url)
        if (result == null) failed = true else bitmap = result
    }

    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = bitmap != null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        when {
            bitmap != null -> Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = stringResource(R.string.msg_cd_image),
                modifier = Modifier.fillMaxWidth(),
                contentScale = ContentScale.Fit,
            )

            failed -> Text(
                text = stringResource(R.string.msg_image_failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            else -> CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        }
    }
}