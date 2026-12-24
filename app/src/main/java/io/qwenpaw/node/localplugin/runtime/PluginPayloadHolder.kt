package io.qwenpaw.node.localplugin.runtime

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 聊天页“发送到插件”的一次性载荷。 */
@Serializable
sealed interface PluginPayload {

    @Serializable
    @SerialName("code")
    data class Code(
        val text: String,
        val language: String = "",
        val messageId: String? = null,
    ) : PluginPayload

    @Serializable
    @SerialName("attachment")
    data class Attachment(
        val url: String,
        val mime: String = "",
        val fileName: String = "",
        val sizeBytes: Long = 0L,
        /** 文本类附件（TEXT/MARKDOWN/CSV）附带的正文，避免插件重复下载。 */
        val text: String? = null,
    ) : PluginPayload
}

/**
 * Activity/App 级的一次性 payload 容器。
 *
 * 只存内存、不进入导航参数：大文本走路由会撑爆 savedState，且进程重建后本就不该
 * 恢复“上一次点发送”的旧内容。插件页消费一次后即清空，重复 [getPayload] 返回 null。
 */
class PluginPayloadHolder {

    private val _pending = MutableStateFlow<PluginPayload?>(null)
    val pending: StateFlow<PluginPayload?> = _pending.asStateFlow()

    fun post(payload: PluginPayload) {
        _pending.value = payload
    }

    fun consume(): PluginPayload? = _pending.getAndUpdate { null }

    fun peek(): PluginPayload? = _pending.value

    fun clear() {
        _pending.value = null
    }

    /** 输出 camelCase 字段；无待消费内容时返回 null。 */
    fun toJson(payload: PluginPayload? = peek()): String? =
        payload?.let { json.encodeToString(PluginPayload.serializer(), it) }

    private companion object {
        val json = Json { encodeDefaults = true }
    }
}
