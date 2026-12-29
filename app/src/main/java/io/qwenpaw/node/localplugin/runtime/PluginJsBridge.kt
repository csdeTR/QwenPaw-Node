package io.qwenpaw.node.localplugin.runtime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Base64
import android.webkit.JavascriptInterface
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.localplugin.model.Permission
import io.qwenpaw.node.localplugin.store.PluginDataStore
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * 插件页面与宿主之间的 JS 桥。
 *
 * 约束：
 * - 服务端 token 永远不进入 JS；`fetch` 由宿主代理并按权限注入凭据。
 * - 所有方法都可能被 WebView 在 JavaBridge 线程调用，涉及 UI 的动作通过回调
 *   切回主线程，网络与 Bridge 存储切到 IO。
 * - 方法名是插件 API 的一部分，改名会让已发布插件失效；R8 keep 规则见
 *   `app/proguard-rules.pro`。
 */
class PluginJsBridge(
    private val context: Context,
    private val pluginId: String,
    private val pageId: String,
    private val permissions: Set<Permission>,
    private val dataStore: PluginDataStore,
    private val payloadHolder: PluginPayloadHolder,
    private val connection: () -> Connection?,
    private val api: QwenPawApi,
    private val callbacks: Callbacks,
) {

    interface Callbacks {
        fun respond(script: String)
        fun openPage(pluginId: String, pageId: String)
        fun close()
        fun setTitle(title: String)
        fun toast(message: String)
        fun log(level: String, message: String)
        fun contextJson(): String
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // encodeDefaults 必须开：空列表等默认值字段否则会被省略，违反 JS API 的形状契约。
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    /** 页面销毁时取消未完成的网络请求。 */
    fun close() {
        scope.cancel()
    }

    @JavascriptInterface
    fun getContext(): String = callbacks.contextJson()

    @JavascriptInterface
    fun getPayload(): String = payloadHolder.toJson(payloadHolder.consume()) ?: "null"

    @JavascriptInterface
    fun fetch(reqId: String, url: String, method: String, headers: String?, bodyBase64: String?) {
        scope.launch {
            val result = runCatching { doFetch(url, method, headers, bodyBase64) }
            respond(reqId, result.getOrElse { errorJson(it.message ?: "fetch failed") })
        }
    }

    @JavascriptInterface
    fun storageGet(key: String): String =
        if (Permission.STORAGE in permissions) {
            dataStore.get(pluginId, key)?.toString() ?: "null"
        } else {
            "null"
        }

    @JavascriptInterface
    fun storageSet(key: String, value: String): Boolean =
        Permission.STORAGE in permissions && runCatching {
            dataStore.put(pluginId, key, json.parseToJsonElement(value))
        }.getOrDefault(false)

    @JavascriptInterface
    fun storageRemove(key: String): Boolean =
        Permission.STORAGE in permissions && runCatching { dataStore.remove(pluginId, key) }.getOrDefault(false)

    @JavascriptInterface
    fun bridgeList(reqId: String) {
        scope.launch {
            val result = runCatching {
                requireBridgePermission()
                val list = api.bridgePluginDataList(connection() ?: error("Not connected"))
                val own = list.copy(items = list.items.filter { it.pluginId == pluginId })
                json.encodeToString(io.qwenpaw.node.data.model.PluginDataListDto.serializer(), own)
            }
            respond(reqId, result.getOrElse { errorJson(it.message ?: "bridge list failed") })
        }
    }

    @JavascriptInterface
    fun bridgeGet(reqId: String, targetPluginId: String, scopeName: String) {
        scope.launch {
            val result = runCatching {
                requireBridgePermission(targetPluginId)
                val conn = connection() ?: error("Not connected")
                val request = api.bridgePluginDataRequest(conn, targetPluginId, scopeName)
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("HTTP ${response.code}")
                    val bytes = response.body?.bytes() ?: error("empty")
                    if (bytes.size > MAX_BRIDGE_BYTES) error("Data too large")
                    buildJsonObject {
                        put("etag", response.header("ETag").orEmpty())
                        put("data", Base64.encodeToString(bytes, Base64.NO_WRAP))
                    }.toString()
                }
            }
            respond(reqId, result.getOrElse { errorJson(it.message ?: "bridge get failed") })
        }
    }

    @JavascriptInterface
    fun bridgePut(reqId: String, targetPluginId: String, scopeName: String, dataBase64: String, ifMatch: String?) {
        scope.launch {
            val result = runCatching {
                requireBridgePermission(targetPluginId)
                val conn = connection() ?: error("Not connected")
                val bytes = Base64.decode(dataBase64, Base64.DEFAULT)
                if (bytes.size > MAX_BRIDGE_BYTES) error("Data too large")
                val meta = api.uploadBridgePluginData(conn, targetPluginId, scopeName, bytes, ifMatch)
                json.encodeToString(io.qwenpaw.node.data.model.PluginDataMetaDto.serializer(), meta)
            }
            respond(reqId, result.getOrElse { errorJson(it.message ?: "bridge put failed") })
        }
    }

    @JavascriptInterface
    fun bridgeDelete(reqId: String, targetPluginId: String, scopeName: String) {
        scope.launch {
            val result = runCatching {
                requireBridgePermission(targetPluginId)
                api.deleteBridgePluginData(connection() ?: error("Not connected"), targetPluginId, scopeName)
                "{}"
            }
            respond(reqId, result.getOrElse { errorJson(it.message ?: "bridge delete failed") })
        }
    }

    /**
     * 取一张 Bridge TCP 中继的 ticket，并返回可直接连接的 WebSocket 地址。
     *
     * 只允许连本机配置的中继服务，服务名与目标地址都由 Bridge 设置页维护；
     * 插件拿不到主机与端口，也无法指定任意目标。
     */
    @JavascriptInterface
    fun relaySession(reqId: String, service: String) {
        scope.launch {
            val result = runCatching {
                requireBridgePermission()
                val conn = connection() ?: error("Not connected")
                val name = service.trim()
                if (!name.matches(Regex("^[a-z0-9][a-z0-9._-]{0,31}$"))) error("Invalid service name")
                val ticket = api.bridgeRelayTicket(conn, name)
                buildJsonObject {
                    put("service", name)
                    put("url", api.bridgeRelayUrl(conn, name, ticket.ticket))
                    put("expiresIn", ticket.expiresIn)
                }.toString()
            }
            respond(reqId, result.getOrElse { errorJson(it.message ?: "relay session failed") })
        }
    }

    @JavascriptInterface
    fun clipboardWrite(text: String): Boolean {
        if (Permission.CLIPBOARD !in permissions) return false
        return runCatching {
            val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            manager.setPrimaryClip(ClipData.newPlainText("plugin", text))
        }.isSuccess
    }

    @JavascriptInterface
    fun clipboardRead(): String {
        if (Permission.CLIPBOARD !in permissions) return ""
        return runCatching {
            val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            manager.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        }.getOrDefault("")
    }

    @JavascriptInterface
    fun openPage(targetPluginId: String, targetPageId: String) =
        callbacks.openPage(targetPluginId, targetPageId)

    @JavascriptInterface
    fun closePage() = callbacks.close()

    @JavascriptInterface
    fun setTitle(title: String) = callbacks.setTitle(title)

    @JavascriptInterface
    fun toast(message: String) = callbacks.toast(message)

    @JavascriptInterface
    fun log(level: String, message: String) = callbacks.log(level, message)

    /** Bridge 数据只对声明了 qwenpawApi 权限的插件开放，且只能读写自己的数据。 */
    private fun requireBridgePermission(targetPluginId: String = pluginId) {
        if (Permission.QWENPAW_API !in permissions) error("Missing server data permission")
        if (targetPluginId != pluginId) error("Cannot access another plugin's data")
    }

    private fun doFetch(url: String, method: String, headers: String?, bodyBase64: String?): String {
        val conn = connection() ?: error("Not connected")
        val raw = url.trim()
        require(!raw.startsWith("file:") && !raw.startsWith("content:") && !raw.startsWith("javascript:")) {
            "Unsupported protocol"
        }
        val base = conn.baseUrl.trim().trimEnd('/').toHttpUrlOrNull() ?: error("Invalid server URL")
        val target = raw.toHttpUrlOrNull() ?: base.resolve(raw) ?: error("Invalid URL")
        val sameOrigin = target.scheme == base.scheme && target.host == base.host && target.port == base.port
        if (!sameOrigin && Permission.NETWORK !in permissions) error("Missing network permission")
        val full = target.toString()
        val builder = Request.Builder().url(full)
        if (sameOrigin) {
            builder.header("X-Agent-Id", conn.agentId)
            conn.basicAuth?.let { builder.header("Authorization", it.headerValue) }
                ?: conn.token?.takeIf { it.isNotBlank() }?.let { builder.header("Authorization", "Bearer $it") }
        }
        runCatching { headers?.let { json.parseToJsonElement(it).jsonObject } }.getOrNull()?.forEach { (key, value) ->
            if (key.equals("authorization", ignoreCase = true) || key.equals("host", ignoreCase = true)) return@forEach
            builder.header(key, value.jsonPrimitive.content)
        }
        val body = bodyBase64?.takeIf { it.isNotBlank() }?.let {
            Base64.decode(it, Base64.DEFAULT).toRequestBody("application/octet-stream".toMediaType())
        }
        when (method.uppercase()) {
            "GET" -> builder.get()
            "POST" -> builder.post(body ?: ByteArray(0).toRequestBody(null))
            "PUT" -> builder.put(body ?: ByteArray(0).toRequestBody(null))
            "PATCH" -> builder.patch(body ?: ByteArray(0).toRequestBody(null))
            "DELETE" -> builder.delete()
            else -> error("Unsupported request method")
        }
        return client.newCall(builder.build()).execute().use { response ->
            val bytes = response.body?.bytes() ?: ByteArray(0)
            if (bytes.size > MAX_FETCH_BYTES) error("Response too large")
            buildJsonObject {
                put("status", response.code)
                put("body", Base64.encodeToString(bytes, Base64.NO_WRAP))
                put("contentType", response.header("Content-Type").orEmpty())
            }.toString()
        }
    }

    private fun respond(reqId: String, payload: String) {
        val quoted = json.encodeToString(payload)
        callbacks.respond("window.__qwenpawResolve(${json.encodeToString(String.serializer(), reqId)}, $quoted)")
    }

    private fun errorJson(message: String): String =
        buildJsonObject { put("error", message) }.toString()

    private companion object {
        const val MAX_FETCH_BYTES = 8 * 1024 * 1024
        const val MAX_BRIDGE_BYTES = 16 * 1024 * 1024
    }
}
