package io.qwenpaw.node.data.remote

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 把任意层级的 `input` 子树替换为 `***`。
 *
 * FastAPI 422 的 `detail` 会原样带回提交的值，按键名猜密码/令牌不可靠，
 * 因此 `input` 整体丢弃，只保留字段形状用于诊断。
 */
internal fun redactDetailInputs(element: JsonElement): JsonElement = when (element) {
    is JsonObject -> buildJsonObject {
        element.forEach { (key, value) ->
            val redacted = if (key.equals("input", ignoreCase = true)) {
                JsonPrimitive("***")
            } else {
                redactDetailInputs(value)
            }
            put(key, redacted)
        }
    }
    is JsonArray -> buildJsonArray { element.forEach { add(redactDetailInputs(it)) } }
    else -> element
}