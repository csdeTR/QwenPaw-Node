package io.qwenpaw.node.data.remote

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/** 服务端 `detail` 可以是字符串、pydantic 数组，或 `{code, message}` 对象。 */
internal data class ServerDetail(
    val message: String,
    val code: String? = null,
)

internal object ServerDetailParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    fun parse(body: String, httpCode: Int): ServerDetail {
        if (body.isBlank()) return ServerDetail("HTTP $httpCode")
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return ServerDetail(body.trim('"').take(400))
        val detail = root["detail"] ?: return ServerDetail(body.trim('"').take(400))
        if (detail is JsonObject) {
            val code = (detail["code"] as? JsonPrimitive)?.contentOrNull?.trim()
            val message = (detail["message"] as? JsonPrimitive)?.contentOrNull?.trim()
            if (!message.isNullOrBlank()) {
                return ServerDetail(message.take(400), code?.takeIf { it.isNotBlank() })
            }
            if (!code.isNullOrBlank()) return ServerDetail(code, code)
        }
        return ServerDetail(detail.toString().trim('"').take(400))
    }
}
