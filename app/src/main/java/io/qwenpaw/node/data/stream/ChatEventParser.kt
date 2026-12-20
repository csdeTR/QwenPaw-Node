package io.qwenpaw.node.data.stream

import io.qwenpaw.node.data.model.MessageDto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 把一帧 SSE JSON 归约成 UI 可以直接消费的事件。
 *
 * 实测形态（QwenPaw 2.3.0.post1）：
 * - `object=response`：一次运行的响应对象，`status` 走 created → in_progress → completed
 * - `object=message` + `type=message|reasoning`：思考/正文消息，delta 帧单独走 `object=content`
 * - `object=message` + `type=plugin_call`：`content[].data` 内是 {call_id, name, arguments}
 * - `object=message` + `type=plugin_call_output`：`content[].data` 内是 {call_id, name, output}
 * - `object=content` + `delta=true`：增量文本，带 `msg_id` / `index` / `text`
 * - `type=turn_usage`：上下文用量
 * - `type=rate_limited`：模型限流，带 alternatives
 * - 顶层 `error`：运行失败
 */
sealed interface ChatEvent {
    data class ResponseStatus(
        val status: String,
        val sequence: Int,
        /** 重连 replay 的完整消息快照；普通状态帧为空。 */
        val output: List<MessageDto> = emptyList(),
    ) : ChatEvent

    /** 一条消息的生命周期。kind 为 message / reasoning / plugin_call / plugin_call_output。 */
    data class MessageBlock(
        val msgId: String,
        val kind: String,
        val status: String?,
        val sequence: Int,
    ) : ChatEvent

    /** 增量文本。 */
    data class TextDelta(
        val msgId: String,
        val index: Int,
        val text: String,
    ) : ChatEvent

    /** 工具调用参数。 */
    data class ToolCall(
        val callId: String,
        val name: String,
        val arguments: String,
        val sequence: Int,
        val msgId: String = "",
    ) : ChatEvent

    /** 工具输出。 */
    data class ToolOutput(
        val callId: String,
        val name: String,
        val output: String,
        val sequence: Int,
        val msgId: String = "",
    ) : ChatEvent

    /** 上下文用量。 */
    data class TurnUsage(
        val estimatedTokens: Long,
        val maxInputLength: Long,
        val ratio: Double,
        /** 本轮 token 账目与模型名；服务端未提供时为 null。 */
        val stats: TurnStats? = null,
    ) : ChatEvent

    data class RateLimited(val message: String, val alternatives: List<String>) : ChatEvent

    /** 重连流里的持久化 replay 前缀结束标记；此后是实时增量。 */
    data object ReplayEnd : ChatEvent

    /** 服务端流缓冲溢出，需要重新拉取历史对齐。 */
    data class ReconnectRequired(val reason: String) : ChatEvent

    data class Failure(val message: String, val code: String? = null) : ChatEvent

    /** 无法识别但可以安全忽略的帧。 */
    data object Ignored : ChatEvent
}

object ChatEventParser {

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    fun parse(raw: String): ChatEvent {
        val root = runCatching { lenientJson.parseToJsonElement(raw).jsonObject }
            .getOrElse { return ChatEvent.Ignored }

        // rate_limited 自带 error 字段，必须先于通用错误分支处理。
        when (root.string("type")) {
            "turn_usage" -> return parseTurnUsage(root)
            "rate_limited" -> return ChatEvent.RateLimited(
                message = root.string("error").orEmpty(),
                alternatives = root.stringList("alternatives"),
            )
            "replay_end" -> return ChatEvent.ReplayEnd
            "reconnect_required" -> return ChatEvent.ReconnectRequired(
                reason = root.string("reason").orEmpty(),
            )
        }

        errorOf(root)?.let { return ChatEvent.Failure(it.message, it.code) }

        val sequence = root.int("sequence_number") ?: 0
        return when (root.string("object")) {
            "response" -> parseResponse(root, sequence)

            "message" -> parseMessage(root, sequence)

            "content" -> parseContent(root)

            else -> ChatEvent.Ignored
        }
    }

    private fun parseMessage(root: JsonObject, sequence: Int): ChatEvent {
        val kind = root.string("type").orEmpty()
        val msgId = root.string("id").orEmpty()

        // 工具调用与工具输出在消息完成时一次性带出完整 data 块。
        if (kind == "plugin_call" || kind == "plugin_call_output") {
            val block = root["content"]?.let { content ->
                runCatching { content.jsonArray.firstOrNull()?.jsonObject }.getOrNull()
            }
            val data = block?.get("data")?.let { runCatching { it.jsonObject }.getOrNull() }
            if (data != null) {
                val callId = data.string("call_id").orEmpty()
                val name = data.string("name").orEmpty()
                return if (kind == "plugin_call") {
                    ChatEvent.ToolCall(
                        callId = callId,
                        name = name,
                        arguments = data.stringOrJson("arguments").orEmpty(),
                        sequence = sequence,
                        msgId = msgId,
                    )
                } else {
                    ChatEvent.ToolOutput(
                        callId = callId,
                        name = name,
                        output = data.string("output").orEmpty(),
                        sequence = sequence,
                        msgId = msgId,
                    )
                }
            }
        }

        return ChatEvent.MessageBlock(
            msgId = msgId,
            kind = kind,
            status = root.string("status"),
            sequence = sequence,
        )
    }

    private fun parseResponse(root: JsonObject, sequence: Int): ChatEvent.ResponseStatus {
        val output = root["output"]?.let { element ->
            runCatching { element.jsonArray }.getOrNull()?.mapNotNull { item ->
                runCatching {
                    lenientJson.decodeFromJsonElement(MessageDto.serializer(), item)
                }.getOrNull()
            }.orEmpty()
        }.orEmpty()
        return ChatEvent.ResponseStatus(
            status = root.string("status").orEmpty(),
            sequence = sequence,
            output = output,
        )
    }

    private fun parseContent(root: JsonObject): ChatEvent {
        // 2.3.1 起工具参数增量也是 object=content + delta=true，但 type=data、没有 text。
        // 必须按 type 区分，否则会被当成空文本增量生成幽灵工具消息。
        if (root.string("type") != "text") return ChatEvent.Ignored
        if (!root.boolean("delta", default = false)) {
            // 非增量 content 帧是整段文本的收尾快照，忽略以免重复渲染。
            return ChatEvent.Ignored
        }
        return ChatEvent.TextDelta(
            msgId = root.string("msg_id").orEmpty(),
            index = root.int("index") ?: 0,
            text = root.string("text").orEmpty(),
        )
    }

    private fun parseTurnUsage(root: JsonObject): ChatEvent {
        val obj = root["context_usage"]
            ?.let { runCatching { it.jsonObject }.getOrNull() }
            ?: return ChatEvent.Ignored
        val tokens = obj.long("estimated_tokens") ?: 0
        val maxInput = obj.long("max_input_length") ?: 0
        // 服务端的 `context_usage_ratio` 是**百分数**（0-100）：
        // 实测 13815/131072 时给 10.54，959/131073 时给 0.7316，129/131072 时给 0.098。
        // 因此不能当作 0-1 小数用，否则 UI 乘 100 会放大 100 倍。
        // 优先用 token 比值（最稳），ratio 缺失时退化为百分数折算。
        val rawRatio = obj.double("context_usage_ratio") ?: 0.0
        val ratio = when {
            maxInput > 0 -> tokens.toDouble() / maxInput.toDouble()
            else -> rawRatio / 100.0
        }
        return ChatEvent.TurnUsage(
            estimatedTokens = tokens,
            maxInputLength = maxInput,
            ratio = ratio,
            stats = parseStats(root),
        )
    }

    /**
     * 解析本轮的 token 账目。
     *
     * 流式帧里 `usage` 与 `context_usage` 平级，都是 `turn_usage` 的子键。
     * 缺 `usage` 是正常的（例如被打断的运行），此时只丢统计、不影响上下文比例。
     */
    private fun parseStats(root: JsonObject): TurnStats? {
        val usage = root["usage"]
            ?.let { runCatching { it.jsonObject }.getOrNull() }
            ?: return null
        val prompt = usage.long("prompt_tokens") ?: 0
        val completion = usage.long("completion_tokens") ?: 0
        val model = usage.string("model_name")
        if (prompt <= 0 && completion <= 0 && model.isNullOrBlank()) return null
        return TurnStats(
            promptTokens = prompt,
            completionTokens = completion,
            cacheReadTokens = usage.long("cache_read_tokens") ?: 0,
            // 服务端给百分数（74.99 表示 75%），折成 0..1 小数后再交给界面。
            cacheHitRate = (usage.double("cache_hit_rate") ?: 0.0) / 100.0,
            model = model,
            providerId = usage.string("provider_id"),
        )
    }

    private data class ParsedError(val message: String, val code: String?)

    private fun errorOf(root: JsonObject): ParsedError? {
        val error: JsonElement = root["error"] ?: return null
        if (error is JsonObject) {
            val code = error.string("code")?.trim()?.takeIf { it.isNotEmpty() }
            val message = error.string("message")?.trim().orEmpty()
            return ParsedError(message, code)
        }
        val text = runCatching { error.jsonPrimitive.contentOrNull }.getOrNull() ?: return null
        return ParsedError(text, null)
    }

    private fun JsonObject.string(key: String): String? =
        this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }

    /** 取字符串字段；对象/数组值转成 JSON 文本，供 arguments 这类双形态字段使用。 */
    private fun JsonObject.stringOrJson(key: String): String? {
        val element = this[key] ?: return null
        return (element as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
            ?: element.toString()
    }

    private fun JsonObject.int(key: String): Int? =
        this[key]?.let { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() }

    private fun JsonObject.long(key: String): Long? =
        this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull?.toLongOrNull() }.getOrNull() }

    private fun JsonObject.double(key: String): Double? =
        this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull?.toDoubleOrNull() }.getOrNull() }

    private fun JsonObject.boolean(key: String, default: Boolean): Boolean =
        this[key]?.let { runCatching { it.jsonPrimitive.booleanOrNull }.getOrNull() } ?: default

    private fun JsonObject.stringList(key: String): List<String> =
        this[key]?.let { element ->
            runCatching {
                element.jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull }
            }.getOrDefault(emptyList())
        }.orEmpty()
}
