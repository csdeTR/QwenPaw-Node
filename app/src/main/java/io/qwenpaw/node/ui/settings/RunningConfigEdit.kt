package io.qwenpaw.node.ui.settings

import androidx.annotation.StringRes
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.chat.APPROVAL_OPTIONS
import io.qwenpaw.node.ui.i18n.Texts
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 运行配置的表单值。
 *
 * 数字一律用字符串承载：服务端返回的完整对象里只有部分字段在界面上出现，
 * 其余必须原样回写。用字符串可以先接受草稿，再在保存时统一校验，
 * 避免 `TextField` 在输入途中把 `1.` 解析失败回写成 1。
 *
 * 字段分组对齐上游控制台的五个页签：ReAct 智能体、LLM 自动重试、
 * LLM 并发限流、智能体 Loop、工具执行级别（Loop 与工具级别只做入口与说明）。
 */
data class RunningConfigForm(
    val maxIters: String = "",
    val maxInputLength: String = "",
    val historyMaxLength: String = "",
    val shellCommandTimeout: String = "",
    val shellCommandExecutable: String = "",
    val autoTitleEnabled: Boolean = true,
    val memoryManagerBackend: String = "",
    val llmRetryEnabled: Boolean = true,
    val llmMaxRetries: String = "",
    val llmBackoffBase: String = "",
    val llmBackoffCap: String = "",
    val llmMaxConcurrent: String = "",
    val llmMaxQpm: String = "",
    val llmRateLimitPause: String = "",
    val llmRateLimitJitter: String = "",
    val llmAcquireTimeout: String = "",
    val approvalLevel: String = "AUTO",
    val compactThresholdRatio: String = "",
)

/**
 * 运行配置的读取、修改与校验。
 *
 * 只碰界面上出现的字段，其余字段与嵌套结构（记忆后端密钥、Loop 明细等）保持不变。
 * 这条约束由单测兜底：客户端认不出的字段一旦被抹掉，用户会在 Web 端看到配置丢失。
 */
internal object RunningConfigEdit {

    private val COMPACT_PATH = listOf(
        "light_context_config",
        "context_compact_config",
        "compact_threshold_ratio",
    )
    private val AUTO_TITLE_PATH = listOf("auto_title_config", "enabled")

    fun fromJson(raw: JsonObject): RunningConfigForm = RunningConfigForm(
        maxIters = raw.textAt("max_iters"),
        maxInputLength = raw.textAt("max_input_length"),
        historyMaxLength = raw.textAt("history_max_length"),
        shellCommandTimeout = raw.textAt("shell_command_timeout"),
        shellCommandExecutable = raw.textAt("shell_command_executable"),
        autoTitleEnabled = raw.booleanAt(AUTO_TITLE_PATH) ?: true,
        memoryManagerBackend = raw.textAt("memory_manager_backend"),
        llmRetryEnabled = raw["llm_retry_enabled"]?.jsonPrimitive?.booleanOrNull ?: true,
        llmMaxRetries = raw.textAt("llm_max_retries"),
        llmBackoffBase = raw.textAt("llm_backoff_base"),
        llmBackoffCap = raw.textAt("llm_backoff_cap"),
        llmMaxConcurrent = raw.textAt("llm_max_concurrent"),
        llmMaxQpm = raw.textAt("llm_max_qpm"),
        llmRateLimitPause = raw.textAt("llm_rate_limit_pause"),
        llmRateLimitJitter = raw.textAt("llm_rate_limit_jitter"),
        llmAcquireTimeout = raw.textAt("llm_acquire_timeout"),
        approvalLevel = raw["approval_level"]?.jsonPrimitive?.contentOrNull ?: "AUTO",
        compactThresholdRatio = raw.textAt(COMPACT_PATH),
    )

    /** 把表单写回原始 JSON。空字符串表示「本次不改这一项」。 */
    fun apply(raw: JsonObject, form: RunningConfigForm): JsonObject {
        var out = raw
        form.maxIters.trim().toIntOrNull()?.let { out = out.putPath(listOf("max_iters"), JsonPrimitive(it)) }
        form.maxInputLength.trim().toIntOrNull()?.let {
            out = out.putPath(listOf("max_input_length"), JsonPrimitive(it))
        }
        form.historyMaxLength.trim().toIntOrNull()?.let {
            out = out.putPath(listOf("history_max_length"), JsonPrimitive(it))
        }
        form.shellCommandTimeout.trim().toDoubleOrNull()?.let {
            out = out.putPath(listOf("shell_command_timeout"), JsonPrimitive(it))
        }
        form.shellCommandExecutable.trim().takeIf { it.isNotEmpty() }?.let {
            out = out.putPath(listOf("shell_command_executable"), JsonPrimitive(it))
        }
        out = out.putPath(AUTO_TITLE_PATH, JsonPrimitive(form.autoTitleEnabled))
        form.memoryManagerBackend.trim().takeIf { it.isNotEmpty() }?.let {
            out = out.putPath(listOf("memory_manager_backend"), JsonPrimitive(it))
        }
        out = out.putPath(listOf("llm_retry_enabled"), JsonPrimitive(form.llmRetryEnabled))
        form.llmMaxRetries.trim().toIntOrNull()?.let {
            out = out.putPath(listOf("llm_max_retries"), JsonPrimitive(it))
        }
        form.llmBackoffBase.trim().toDoubleOrNull()?.let {
            out = out.putPath(listOf("llm_backoff_base"), JsonPrimitive(it))
        }
        form.llmBackoffCap.trim().toDoubleOrNull()?.let {
            out = out.putPath(listOf("llm_backoff_cap"), JsonPrimitive(it))
        }
        form.llmMaxConcurrent.trim().toIntOrNull()?.let {
            out = out.putPath(listOf("llm_max_concurrent"), JsonPrimitive(it))
        }
        form.llmMaxQpm.trim().toIntOrNull()?.let {
            out = out.putPath(listOf("llm_max_qpm"), JsonPrimitive(it))
        }
        form.llmRateLimitPause.trim().toDoubleOrNull()?.let {
            out = out.putPath(listOf("llm_rate_limit_pause"), JsonPrimitive(it))
        }
        form.llmRateLimitJitter.trim().toDoubleOrNull()?.let {
            out = out.putPath(listOf("llm_rate_limit_jitter"), JsonPrimitive(it))
        }
        form.llmAcquireTimeout.trim().toDoubleOrNull()?.let {
            out = out.putPath(listOf("llm_acquire_timeout"), JsonPrimitive(it))
        }
        out = out.putPath(listOf("approval_level"), JsonPrimitive(form.approvalLevel))
        form.compactThresholdRatio.trim().toDoubleOrNull()?.let {
            out = out.putPath(COMPACT_PATH, JsonPrimitive(it))
        }
        return out
    }

    /** 返回需要展示给用户的错误；null 表示可以提交。 */
    fun validate(form: RunningConfigForm): String? {
        nonNegativeInt(form.maxIters, R.string.runconfig_max_iters, allowZero = false)?.let { return it }
        nonNegativeInt(
            form.maxInputLength,
            R.string.runconfig_max_input_length,
            allowZero = true,
        )?.let { return it }
        nonNegativeInt(
            form.historyMaxLength,
            R.string.runconfig_history_length,
            allowZero = true,
        )?.let { return it }
        val timeout = form.shellCommandTimeout.trim()
        if (timeout.isNotEmpty()) {
            val value = timeout.toDoubleOrNull()
                ?: return Texts.get(R.string.runconfig_error_timeout_nan)
            if (value <= 0) return Texts.get(R.string.runconfig_error_timeout_positive)
        }
        nonNegativeInt(form.llmMaxRetries, R.string.runconfig_retries_label, allowZero = true)
            ?.let { return it }
        nonNegativeInt(form.llmMaxConcurrent, R.string.runconfig_rate_concurrent, allowZero = false)
            ?.let { return it }
        nonNegativeInt(form.llmMaxQpm, R.string.runconfig_rate_qpm, allowZero = true)
            ?.let { return it }
        doubleAtLeast(form.llmBackoffBase, R.string.runconfig_backoff_base, 0.1)?.let { return it }
        doubleAtLeast(form.llmBackoffCap, R.string.runconfig_backoff_cap, 0.5)?.let { return it }
        val base = form.llmBackoffBase.trim().toDoubleOrNull()
        val cap = form.llmBackoffCap.trim().toDoubleOrNull()
        if (base != null && cap != null && cap < base) {
            return Texts.get(R.string.runconfig_error_cap_gte_base)
        }
        doubleAtLeast(form.llmRateLimitPause, R.string.runconfig_rate_pause, 1.0)?.let { return it }
        doubleAtLeast(form.llmRateLimitJitter, R.string.runconfig_rate_jitter, 0.0)?.let { return it }
        doubleAtLeast(form.llmAcquireTimeout, R.string.runconfig_rate_acquire, 10.0)?.let { return it }
        if (APPROVAL_OPTIONS.none { it.code == form.approvalLevel }) {
            return Texts.get(R.string.runconfig_error_approval_invalid)
        }
        val ratio = form.compactThresholdRatio.trim()
        if (ratio.isNotEmpty()) {
            val value = ratio.toDoubleOrNull()
                ?: return Texts.get(R.string.runconfig_error_ratio_nan)
            if (value < 0 || value > 1) return Texts.get(R.string.runconfig_error_ratio_range)
        }
        return null
    }

    private fun nonNegativeInt(text: String, @StringRes labelRes: Int, allowZero: Boolean): String? {
        val value = text.trim()
        if (value.isEmpty()) return null
        val parsed = value.toIntOrNull()
            ?: return Texts.get(R.string.runconfig_error_must_be_int, Texts.get(labelRes))
        val min = if (allowZero) 0 else 1
        if (parsed < min) return Texts.get(R.string.runconfig_error_min, Texts.get(labelRes), min)
        return null
    }

    private fun doubleAtLeast(text: String, @StringRes labelRes: Int, min: Double): String? {
        val value = text.trim()
        if (value.isEmpty()) return null
        val parsed = value.toDoubleOrNull()
            ?: return Texts.get(R.string.runconfig_error_number, Texts.get(labelRes))
        if (parsed < min) {
            return Texts.get(R.string.runconfig_error_min_decimal, Texts.get(labelRes), min.toString())
        }
        return null
    }

    private fun JsonObject.textAt(key: String): String =
        this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

    private fun JsonObject.textAt(path: List<String>): String {
        var current: JsonElement = this
        for (key in path) {
            current = (current as? JsonObject)?.get(key) ?: return ""
        }
        return current.jsonPrimitiveOrNull()?.contentOrNull.orEmpty()
    }

    private fun JsonObject.booleanAt(path: List<String>): Boolean? {
        var current: JsonElement = this
        for (key in path) {
            current = (current as? JsonObject)?.get(key) ?: return null
        }
        return current.jsonPrimitiveOrNull()?.booleanOrNull
    }

    private fun JsonObject.putPath(path: List<String>, value: JsonElement): JsonObject {
        val key = path.first()
        if (path.size == 1) return JsonObject(this + (key to value))
        val child = (this[key] as? JsonObject) ?: JsonObject(emptyMap())
        return JsonObject(this + (key to child.putPath(path.drop(1), value)))
    }

    private fun JsonElement.jsonPrimitiveOrNull(): JsonPrimitive? = runCatching { jsonPrimitive }.getOrNull()
}
