package io.qwenpaw.node.ui.settings

import androidx.annotation.StringRes
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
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
    val iterationGuard: Boolean? = null,
    val doomLoopGuard: Boolean? = null,
    val rubricGuard: Boolean? = null,
    val iterationMax: String = "",
    val doomWindowSize: String = "",
    val doomThreshold: String = "",
    val doomStages: List<DoomStageForm> = emptyList(),
    val rubricUseDecisionModel: Boolean? = null,
    val rubricPrompt: String = "",
    val rubricMaxInterventions: String = "",
    val goalMaxIterations: String = "",
    val goalMaxTokens: String = "",
    val missionMaxIterations: String = "",
    val missionMaxRetries: String = "",
    val missionVerificationInstructions: String = "",
    val missionVerifyCommand: String = "",
    val compactEnabled: Boolean? = null,
    /** 只读展示：对话记录相对工作区的存储目录。 */
    val dialogPath: String = "",
    val compactThresholdRatio: String = "",
    val reserveThresholdRatio: String = "",
    val tokenEstimateDivisor: String = "",
    val pruningEnabled: Boolean? = null,
    val pruningOldMaxBytes: String = "",
    val pruningRetentionDays: String = "",
    val historyRetentionDays: String = "",
    val decisionCompactEnabled: Boolean? = null,
    val decisionDropThreshold: String = "",
    val decisionPreserveRecent: String = "",
    val decisionPreviewChars: String = "",
    val decisionTimeout: String = "",
    val visualCompactEnabled: Boolean? = null,
    val visualEffort: String = "",
    val memory: MemoryConfigForm = MemoryConfigForm(),
)

/** 一条重复行为干预规则；[action] 为 modify_prompt 或 stop。 */
data class DoomStageForm(
    val after: String = "",
    val action: String = "modify_prompt",
    val prompt: String = "",
)

/**
 * 记忆写入模型的编辑态。
 *
 * 未改动时不写该字段，保留服务端原始 JSON（可能是对象、裸字符串或 null）；
 * 清除写 `null`；选择模型写 `{provider_id, model}`。
 */
sealed interface MemoryModelForm {
    data object Unchanged : MemoryModelForm
    data object Clear : MemoryModelForm
    data class Set(val providerId: String, val model: String) : MemoryModelForm
}

/**
 * `reme_light_memory_config` 的表单值。
 *
 * 布尔项用可空类型：字段缺失（旧版插件）时保持 null，保存时不写入，
 * 避免把服务端默认值改写成客户端的猜测。字符串为空同样表示不修改。
 */
data class MemoryConfigForm(
    val autoMemoryInterval: String = "",
    val autoMemoryIncludeImages: Boolean? = null,
    val autoMemoryInboxPush: Boolean? = null,
    val autoMemoryTags: Boolean? = null,
    val memorySearchEnabled: Boolean? = null,
    val autoRecallEnabled: Boolean? = null,
    val autoRecallMaxResults: String = "",
    val dreamEnabled: Boolean? = null,
    val dreamCron: String = "",
    val dreamInboxPush: Boolean? = null,
    val dailyPaperEnabled: Boolean? = null,
    val dailyPaperCron: String = "",
    val dailyPaperTopics: String = "",
    val dailyPaperHfMirror: Boolean? = null,
    val dailyPaperInboxPush: Boolean? = null,
    val autoFinEnabled: Boolean? = null,
    val autoFinCron: String = "",
    val autoFinTopics: String = "",
    val autoFinWindowHours: String = "",
    val autoFinInboxPush: Boolean? = null,
    val rerankerEnabled: Boolean? = null,
    val rerankerBaseUrl: String = "",
    val rerankerModel: String = "",
    val rerankerApiKey: String = "",
    val rerankerMultiplier: String = "",
    val rerankerTimeout: String = "",
    val embeddingBackend: String = "",
    val embeddingModel: String = "",
    val embeddingApiKey: String = "",
    val embeddingBaseUrl: String = "",
    val embeddingDimensions: String = "",
    val embeddingUseDimensions: Boolean? = null,
    val embeddingHealthTimeout: String = "",
    val embeddingCache: Boolean? = null,
    val embeddingMaxBatch: String = "",
    val embeddingMaxCache: String = "",
    val embeddingMaxInput: String = "",
    val memoryModel: MemoryModelForm = MemoryModelForm.Unchanged,
)

/**
 * 运行配置的读取、修改与校验。
 *
 * 只碰界面上出现的字段，其余字段与嵌套结构（记忆后端密钥、Loop 明细等）保持不变。
 * 这条约束由单测兜底：客户端认不出的字段一旦被抹掉，用户会在 Web 端看到配置丢失。
 */
internal object RunningConfigEdit {

    private val AUTO_TITLE_PATH = listOf("auto_title_config", "enabled")
    private val MEM = listOf("reme_light_memory_config")
    private val CTX = listOf("light_context_config")
    private val COMPACT = CTX + listOf("context_compact_config")
    private val PRUNING = CTX + listOf("tool_result_pruning_config")
    private val SCROLL = CTX + listOf("scroll_config")
    private val DECISION = CTX + listOf("decision_compact_config")
    private val VISUAL = CTX + listOf("visual_compact_config")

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
        iterationGuard = raw.booleanAt(listOf("loop", "iteration", "enabled")),
        doomLoopGuard = raw.booleanAt(listOf("loop", "doom_loop", "enabled")),
        rubricGuard = raw.booleanAt(listOf("loop", "rubric", "enabled")),
        iterationMax = raw.textAt(listOf("loop", "iteration", "max_iterations")),
        doomWindowSize = raw.textAt(listOf("loop", "doom_loop", "window_size")),
        doomThreshold = raw.textAt(listOf("loop", "doom_loop", "similarity_threshold")),
        doomStages = raw.arrayAt(listOf("loop", "doom_loop", "stages")).mapNotNull { element ->
            val stage = element as? JsonObject ?: return@mapNotNull null
            DoomStageForm(
                after = stage.textAt("after"),
                action = stage.textAt("action").ifBlank { "modify_prompt" },
                prompt = stage.textAt("prompt"),
            )
        },
        rubricUseDecisionModel = raw.booleanAt(
            listOf("loop", "rubric", "use_decision_model"),
        ),
        rubricPrompt = raw.textAt(listOf("loop", "rubric", "prompt")),
        rubricMaxInterventions = raw.textAt(
            listOf("loop", "rubric", "max_interventions"),
        ),
        goalMaxIterations = raw.textAt(listOf("loop", "goal", "max_iterations")),
        goalMaxTokens = raw.textAt(listOf("loop", "goal", "max_tokens")),
        missionMaxIterations = raw.textAt(listOf("loop", "mission", "max_iterations")),
        missionMaxRetries = raw.textAt(
            listOf("loop", "mission", "max_retries_per_story"),
        ),
        missionVerificationInstructions = raw.textAt(
            listOf("loop", "mission", "default_verification_instructions"),
        ),
        missionVerifyCommand = raw.textAt(
            listOf("loop", "mission", "default_verify_command"),
        ),
        compactEnabled = raw.booleanAt(COMPACT + "enabled"),
        dialogPath = raw.textAt(CTX + "dialog_path"),
        compactThresholdRatio = raw.textAt(COMPACT + "compact_threshold_ratio"),
        reserveThresholdRatio = raw.textAt(COMPACT + "reserve_threshold_ratio"),
        tokenEstimateDivisor = raw.textAt(CTX + "token_count_estimate_divisor"),
        pruningEnabled = raw.booleanAt(PRUNING + "enabled"),
        pruningOldMaxBytes = raw.textAt(PRUNING + "pruning_old_msg_max_bytes"),
        pruningRetentionDays = raw.textAt(PRUNING + "offload_retention_days"),
        historyRetentionDays = raw.textAt(SCROLL + "history_retention_days"),
        decisionCompactEnabled = raw.booleanAt(DECISION + "enabled"),
        decisionDropThreshold = raw.textAt(DECISION + "drop_threshold"),
        decisionPreserveRecent = raw.textAt(DECISION + "preserve_recent_messages"),
        decisionPreviewChars = raw.textAt(DECISION + "preview_chars"),
        decisionTimeout = raw.textAt(DECISION + "total_timeout_seconds"),
        visualCompactEnabled = raw.booleanAt(VISUAL + "enabled"),
        visualEffort = raw.textAt(VISUAL + "effort"),
        memory = raw.memoryConfig(),
    )

    /** 把表单写回原始 JSON。空字符串表示「本次不改这一项」。 */
    fun apply(
        raw: JsonObject,
        form: RunningConfigForm,
        baseline: RunningConfigForm? = null,
    ): JsonObject {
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
        if (baseline == null || form.autoTitleEnabled != baseline.autoTitleEnabled) {
            out = out.putPath(AUTO_TITLE_PATH, JsonPrimitive(form.autoTitleEnabled))
        }
        form.memoryManagerBackend.trim().takeIf { it.isNotEmpty() }?.let {
            out = out.putPath(listOf("memory_manager_backend"), JsonPrimitive(it))
        }
        if (baseline == null || form.llmRetryEnabled != baseline.llmRetryEnabled) {
            out = out.putPath(listOf("llm_retry_enabled"), JsonPrimitive(form.llmRetryEnabled))
        }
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
        if (baseline == null || form.approvalLevel != baseline.approvalLevel) {
            out = out.putPath(listOf("approval_level"), JsonPrimitive(form.approvalLevel))
        }
        form.iterationGuard?.let {
            out = out.putPath(listOf("loop", "iteration", "enabled"), JsonPrimitive(it))
        }
        form.doomLoopGuard?.let {
            out = out.putPath(listOf("loop", "doom_loop", "enabled"), JsonPrimitive(it))
        }
        form.rubricGuard?.let {
            out = out.putPath(listOf("loop", "rubric", "enabled"), JsonPrimitive(it))
        }
        form.iterationMax.trim().toIntOrNull()?.let {
            out = out.putPath(listOf("loop", "iteration", "max_iterations"), JsonPrimitive(it))
        }
        form.doomWindowSize.trim().toIntOrNull()?.let {
            out = out.putPath(listOf("loop", "doom_loop", "window_size"), JsonPrimitive(it))
        }
        form.doomThreshold.trim().toDoubleOrNull()?.let {
            out = out.putPath(
                listOf("loop", "doom_loop", "similarity_threshold"),
                JsonPrimitive(it),
            )
        }
        if (form.doomStages.isNotEmpty()) {
            val stages = form.doomStages.map { stage ->
                JsonObject(
                    mapOf(
                        "after" to JsonPrimitive(stage.after.trim().toIntOrNull() ?: 1),
                        "action" to JsonPrimitive(stage.action),
                        "prompt" to JsonPrimitive(stage.prompt),
                    ),
                )
            }
            out = out.putPath(
                listOf("loop", "doom_loop", "stages"),
                kotlinx.serialization.json.JsonArray(stages),
            )
        }
        form.rubricUseDecisionModel?.let {
            out = out.putPath(
                listOf("loop", "rubric", "use_decision_model"),
                JsonPrimitive(it),
            )
        }
        form.rubricPrompt.takeIf { it.isNotEmpty() }?.let {
            out = out.putPath(listOf("loop", "rubric", "prompt"), JsonPrimitive(it))
        }
        form.rubricMaxInterventions.trim().toIntOrNull()?.let {
            out = out.putPath(
                listOf("loop", "rubric", "max_interventions"),
                JsonPrimitive(it),
            )
        }
        form.goalMaxIterations.trim().toIntOrNull()?.let {
            out = out.putPath(listOf("loop", "goal", "max_iterations"), JsonPrimitive(it))
        }
        form.goalMaxTokens.trim().toIntOrNull()?.let {
            out = out.putPath(listOf("loop", "goal", "max_tokens"), JsonPrimitive(it))
        }
        form.missionMaxIterations.trim().toIntOrNull()?.let {
            out = out.putPath(
                listOf("loop", "mission", "max_iterations"),
                JsonPrimitive(it),
            )
        }
        form.missionMaxRetries.trim().toIntOrNull()?.let {
            out = out.putPath(
                listOf("loop", "mission", "max_retries_per_story"),
                JsonPrimitive(it),
            )
        }
        form.missionVerificationInstructions.takeIf { it.isNotEmpty() }?.let {
            out = out.putPath(
                listOf("loop", "mission", "default_verification_instructions"),
                JsonPrimitive(it),
            )
        }
        form.missionVerifyCommand.takeIf { it.isNotEmpty() }?.let {
            out = out.putPath(
                listOf("loop", "mission", "default_verify_command"),
                JsonPrimitive(it),
            )
        }
        form.compactEnabled?.let { out = out.putPath(COMPACT + "enabled", JsonPrimitive(it)) }
        form.compactThresholdRatio.trim().toDoubleOrNull()?.let {
            out = out.putPath(COMPACT + "compact_threshold_ratio", JsonPrimitive(it))
        }
        form.reserveThresholdRatio.trim().toDoubleOrNull()?.let {
            out = out.putPath(COMPACT + "reserve_threshold_ratio", JsonPrimitive(it))
        }
        form.tokenEstimateDivisor.trim().toDoubleOrNull()?.let {
            out = out.putPath(CTX + "token_count_estimate_divisor", JsonPrimitive(it))
        }
        form.pruningEnabled?.let { out = out.putPath(PRUNING + "enabled", JsonPrimitive(it)) }
        form.pruningOldMaxBytes.trim().toIntOrNull()?.let {
            out = out.putPath(PRUNING + "pruning_old_msg_max_bytes", JsonPrimitive(it))
        }
        form.pruningRetentionDays.trim().toIntOrNull()?.let {
            out = out.putPath(PRUNING + "offload_retention_days", JsonPrimitive(it))
        }
        form.historyRetentionDays.trim().toIntOrNull()?.let {
            out = out.putPath(SCROLL + "history_retention_days", JsonPrimitive(it))
        }
        form.decisionCompactEnabled?.let {
            out = out.putPath(DECISION + "enabled", JsonPrimitive(it))
        }
        form.decisionDropThreshold.trim().toDoubleOrNull()?.let {
            out = out.putPath(DECISION + "drop_threshold", JsonPrimitive(it))
        }
        form.decisionPreserveRecent.trim().toIntOrNull()?.let {
            out = out.putPath(DECISION + "preserve_recent_messages", JsonPrimitive(it))
        }
        form.decisionPreviewChars.trim().toIntOrNull()?.let {
            out = out.putPath(DECISION + "preview_chars", JsonPrimitive(it))
        }
        form.decisionTimeout.trim().toDoubleOrNull()?.let {
            out = out.putPath(DECISION + "total_timeout_seconds", JsonPrimitive(it))
        }
        form.visualCompactEnabled?.let {
            out = out.putPath(VISUAL + "enabled", JsonPrimitive(it))
        }
        form.visualEffort.trim().takeIf { it.isNotEmpty() }?.let {
            out = out.putPath(VISUAL + "effort", JsonPrimitive(it))
        }
        return out.applyMemory(form.memory)
    }

    private fun JsonObject.applyMemory(m: MemoryConfigForm): JsonObject {
        var out = this
        fun bool(key: String, value: Boolean?) {
            if (value != null) out = out.putPath(MEM + key, JsonPrimitive(value))
        }
        fun int(key: String, text: String) {
            text.trim().toIntOrNull()?.let { out = out.putPath(MEM + key, JsonPrimitive(it)) }
        }
        fun double(key: String, text: String) {
            text.trim().toDoubleOrNull()?.let { out = out.putPath(MEM + key, JsonPrimitive(it)) }
        }
        fun text(key: String, value: String) {
            value.trim().takeIf { it.isNotEmpty() }?.let {
                out = out.putPath(MEM + key, JsonPrimitive(it))
            }
        }
        int("auto_memory_interval", m.autoMemoryInterval)
        bool("auto_memory_include_images", m.autoMemoryIncludeImages)
        bool("auto_memory_inbox_push_enabled", m.autoMemoryInboxPush)
        bool("auto_memory_generate_tags", m.autoMemoryTags)
        bool("memory_search_enabled", m.memorySearchEnabled)
        if (m.autoRecallEnabled != null) {
            out = out.putPath(
                MEM + listOf("auto_memory_search_config", "enabled"),
                JsonPrimitive(m.autoRecallEnabled),
            )
        }
        m.autoRecallMaxResults.trim().toIntOrNull()?.let {
            out = out.putPath(
                MEM + listOf("auto_memory_search_config", "max_results"),
                JsonPrimitive(it),
            )
        }
        bool("dream_cron_enabled", m.dreamEnabled)
        text("dream_cron", m.dreamCron)
        bool("auto_dream_inbox_push_enabled", m.dreamInboxPush)
        bool("daily_paper_cron_enabled", m.dailyPaperEnabled)
        text("daily_paper_cron", m.dailyPaperCron)
        text("daily_paper_topics", m.dailyPaperTopics)
        bool("daily_paper_use_hf_mirror", m.dailyPaperHfMirror)
        bool("daily_paper_inbox_push_enabled", m.dailyPaperInboxPush)
        bool("auto_fin_cron_enabled", m.autoFinEnabled)
        text("auto_fin_cron", m.autoFinCron)
        text("auto_fin_topics", m.autoFinTopics)
        double("auto_fin_window_hours", m.autoFinWindowHours)
        bool("auto_fin_inbox_push_enabled", m.autoFinInboxPush)
        if (m.rerankerEnabled != null) {
            out = out.putPath(MEM + listOf("reranker_config", "enabled"), JsonPrimitive(m.rerankerEnabled))
        }
        if (m.rerankerBaseUrl.isNotBlank()) {
            out = out.putPath(MEM + listOf("reranker_config", "base_url"), JsonPrimitive(m.rerankerBaseUrl.trim()))
        }
        if (m.rerankerModel.isNotBlank()) {
            out = out.putPath(MEM + listOf("reranker_config", "model_name"), JsonPrimitive(m.rerankerModel.trim()))
        }
        if (m.rerankerApiKey.isNotBlank()) {
            out = out.putPath(MEM + listOf("reranker_config", "api_key"), JsonPrimitive(m.rerankerApiKey.trim()))
        }
        m.rerankerMultiplier.trim().toIntOrNull()?.let {
            out = out.putPath(MEM + listOf("reranker_config", "candidate_multiplier"), JsonPrimitive(it))
        }
        m.rerankerTimeout.trim().toDoubleOrNull()?.let {
            out = out.putPath(MEM + listOf("reranker_config", "timeout"), JsonPrimitive(it))
        }
        if (m.embeddingBackend.isNotBlank()) {
            out = out.putPath(MEM + listOf("embedding_model_config", "backend"), JsonPrimitive(m.embeddingBackend.trim()))
        }
        if (m.embeddingModel.isNotBlank()) {
            out = out.putPath(MEM + listOf("embedding_model_config", "model_name"), JsonPrimitive(m.embeddingModel.trim()))
        }
        if (m.embeddingApiKey.isNotBlank()) {
            out = out.putPath(MEM + listOf("embedding_model_config", "api_key"), JsonPrimitive(m.embeddingApiKey.trim()))
        }
        if (m.embeddingBaseUrl.isNotBlank()) {
            out = out.putPath(MEM + listOf("embedding_model_config", "base_url"), JsonPrimitive(m.embeddingBaseUrl.trim()))
        }
        m.embeddingDimensions.trim().toIntOrNull()?.let {
            out = out.putPath(MEM + listOf("embedding_model_config", "dimensions"), JsonPrimitive(it))
        }
        if (m.embeddingUseDimensions != null) {
            out = out.putPath(MEM + listOf("embedding_model_config", "use_dimensions"), JsonPrimitive(m.embeddingUseDimensions))
        }
        m.embeddingHealthTimeout.trim().toDoubleOrNull()?.let {
            out = out.putPath(MEM + listOf("embedding_model_config", "health_check_timeout"), JsonPrimitive(it))
        }
        if (m.embeddingCache != null) {
            out = out.putPath(MEM + listOf("embedding_model_config", "enable_cache"), JsonPrimitive(m.embeddingCache))
        }
        m.embeddingMaxBatch.trim().toIntOrNull()?.let {
            out = out.putPath(MEM + listOf("embedding_model_config", "max_batch_size"), JsonPrimitive(it))
        }
        m.embeddingMaxCache.trim().toIntOrNull()?.let {
            out = out.putPath(MEM + listOf("embedding_model_config", "max_cache_size"), JsonPrimitive(it))
        }
        m.embeddingMaxInput.trim().toIntOrNull()?.let {
            out = out.putPath(MEM + listOf("embedding_model_config", "max_input_length"), JsonPrimitive(it))
        }
        when (val model = m.memoryModel) {
            MemoryModelForm.Unchanged -> {}
            MemoryModelForm.Clear -> out = out.putPath(MEM + "memory_model", JsonNull)
            is MemoryModelForm.Set -> out = out.putPath(
                MEM + "memory_model",
                buildJsonObject {
                    if (model.providerId.isNotBlank()) {
                        put("provider_id", JsonPrimitive(model.providerId))
                    }
                    put("model", JsonPrimitive(model.model))
                },
            )
        }
        return out
    }

    /** 返回需要展示给用户的错误；null 表示可以提交。传 baseline 时只校验改动的字段。 */
    fun validate(form: RunningConfigForm, baseline: RunningConfigForm? = null): String? {
        val base = baseline
        fun <T> changed(selector: (RunningConfigForm) -> T): Boolean =
            base == null || selector(form) != selector(base)

        if (changed { it.maxIters }) {
            nonNegativeInt(form.maxIters, R.string.runconfig_max_iters, allowZero = false)?.let { return it }
        }
        if (changed { it.maxInputLength }) {
            nonNegativeInt(form.maxInputLength, R.string.runconfig_max_input_length, allowZero = true)?.let { return it }
        }
        if (changed { it.historyMaxLength }) {
            nonNegativeInt(form.historyMaxLength, R.string.runconfig_history_length, allowZero = true)?.let { return it }
        }
        if (changed { it.shellCommandTimeout }) {
            val timeout = form.shellCommandTimeout.trim()
            if (timeout.isNotEmpty()) {
                val value = timeout.toDoubleOrNull()
                    ?: return Texts.get(R.string.runconfig_error_timeout_nan)
                if (value <= 0) return Texts.get(R.string.runconfig_error_timeout_positive)
            }
        }
        if (changed { it.llmMaxRetries }) {
            nonNegativeInt(form.llmMaxRetries, R.string.runconfig_retries_label, allowZero = true)?.let { return it }
        }
        if (changed { it.llmMaxConcurrent }) {
            nonNegativeInt(form.llmMaxConcurrent, R.string.runconfig_rate_concurrent, allowZero = false)?.let { return it }
        }
        if (changed { it.llmMaxQpm }) {
            nonNegativeInt(form.llmMaxQpm, R.string.runconfig_rate_qpm, allowZero = true)?.let { return it }
        }
        if (changed { it.llmBackoffBase }) {
            doubleAtLeast(form.llmBackoffBase, R.string.runconfig_backoff_base, 0.1)?.let { return it }
        }
        if (changed { it.llmBackoffCap }) {
            doubleAtLeast(form.llmBackoffCap, R.string.runconfig_backoff_cap, 0.5)?.let { return it }
        }
        if (changed { it.llmBackoffBase } || changed { it.llmBackoffCap }) {
            val baseValue = form.llmBackoffBase.trim().toDoubleOrNull()
            val cap = form.llmBackoffCap.trim().toDoubleOrNull()
            if (baseValue != null && cap != null && cap < baseValue) {
                return Texts.get(R.string.runconfig_error_cap_gte_base)
            }
        }
        if (changed { it.llmRateLimitPause }) {
            doubleAtLeast(form.llmRateLimitPause, R.string.runconfig_rate_pause, 1.0)?.let { return it }
        }
        if (changed { it.llmRateLimitJitter }) {
            doubleAtLeast(form.llmRateLimitJitter, R.string.runconfig_rate_jitter, 0.0)?.let { return it }
        }
        if (changed { it.llmAcquireTimeout }) {
            doubleAtLeast(form.llmAcquireTimeout, R.string.runconfig_rate_acquire, 10.0)?.let { return it }
        }
        if (changed { it.approvalLevel } && APPROVAL_OPTIONS.none { it.code == form.approvalLevel }) {
            return Texts.get(R.string.runconfig_error_approval_invalid)
        }
        if (changed { it.compactThresholdRatio }) {
            ratioError(form.compactThresholdRatio)?.let { return it }
        }
        if (changed { it.reserveThresholdRatio }) {
            ratioError(form.reserveThresholdRatio)?.let { return it }
        }
        if (changed { it.decisionDropThreshold }) {
            ratioError(form.decisionDropThreshold)?.let { return it }
        }
        if (changed { it.tokenEstimateDivisor }) {
            val divisor = form.tokenEstimateDivisor.trim()
            if (divisor.isNotEmpty()) {
                val value = divisor.toDoubleOrNull()
                    ?: return Texts.get(R.string.runconfig_error_number, Texts.get(R.string.runconfig_divisor))
                if (value < 1 || value > 32) return Texts.get(R.string.runconfig_error_ratio_range)
            }
        }
        if (changed { it.decisionPreserveRecent }) {
            nonNegativeInt(form.decisionPreserveRecent, R.string.runconfig_decision_recent, allowZero = true)?.let { return it }
        }
        if (changed { it.decisionPreviewChars }) {
            nonNegativeInt(form.decisionPreviewChars, R.string.runconfig_decision_preview, allowZero = true)?.let { return it }
        }
        if (changed { it.decisionTimeout }) {
            doubleAtLeast(form.decisionTimeout, R.string.runconfig_decision_timeout, 1.0)?.let { return it }
        }
        if (changed { it.historyRetentionDays }) {
            nonNegativeInt(form.historyRetentionDays, R.string.runconfig_retention_days, allowZero = true)?.let { return it }
        }
        if (changed { it.pruningOldMaxBytes }) {
            nonNegativeInt(form.pruningOldMaxBytes, R.string.runconfig_pruning_bytes, allowZero = true)?.let { return it }
        }
        if (changed { it.memory }) {
            memoryError(form.memory, base?.memory)?.let { return it }
        }
        return null
    }

    private fun memoryError(m: MemoryConfigForm, baseline: MemoryConfigForm? = null): String? {
        val base = baseline
        fun <T> changed(selector: (MemoryConfigForm) -> T): Boolean =
            base == null || selector(m) != selector(base)

        if (changed { it.autoMemoryInterval }) {
            nonNegativeInt(m.autoMemoryInterval, R.string.runconfig_memory_auto_interval, allowZero = true)?.let { return it }
        }
        if (changed { it.autoRecallMaxResults }) {
            nonNegativeInt(m.autoRecallMaxResults, R.string.runconfig_memory_recall_max, allowZero = false)?.let { return it }
        }
        val rerankerChanged = changed { it.rerankerEnabled } ||
            changed { it.rerankerBaseUrl } ||
            changed { it.rerankerModel }
        if (rerankerChanged && m.rerankerEnabled == true) {
            if (m.rerankerBaseUrl.isBlank()) return Texts.get(R.string.runconfig_memory_error_reranker_url)
            if (m.rerankerModel.isBlank()) return Texts.get(R.string.runconfig_memory_error_reranker_model)
        }
        if (changed { it.rerankerMultiplier }) {
            nonNegativeInt(m.rerankerMultiplier, R.string.runconfig_memory_reranker_multiplier, allowZero = false)?.let { return it }
        }
        if (changed { it.rerankerTimeout }) {
            doubleAtLeast(m.rerankerTimeout, R.string.runconfig_memory_reranker_timeout, 1.0)?.let { return it }
        }
        if (changed { it.embeddingBackend } || changed { it.embeddingModel }) {
            if (m.embeddingBackend.isNotBlank() && m.embeddingModel.isBlank()) {
                return Texts.get(R.string.runconfig_memory_error_embedding_model)
            }
        }
        if (changed { it.embeddingDimensions }) {
            nonNegativeInt(m.embeddingDimensions, R.string.runconfig_memory_embedding_dimensions, allowZero = false)?.let { return it }
        }
        if (changed { it.embeddingHealthTimeout }) {
            doubleAtLeast(m.embeddingHealthTimeout, R.string.runconfig_memory_embedding_health, 1.0)?.let { return it }
        }
        if (changed { it.embeddingMaxBatch }) {
            nonNegativeInt(m.embeddingMaxBatch, R.string.runconfig_memory_embedding_batch, allowZero = false)?.let { return it }
        }
        if (changed { it.embeddingMaxCache }) {
            nonNegativeInt(m.embeddingMaxCache, R.string.runconfig_memory_embedding_cache_size, allowZero = true)?.let { return it }
        }
        if (changed { it.embeddingMaxInput }) {
            nonNegativeInt(m.embeddingMaxInput, R.string.runconfig_memory_embedding_input, allowZero = false)?.let { return it }
        }
        return null
    }

    private fun ratioError(text: String): String? {
        val value = text.trim()
        if (value.isEmpty()) return null
        val parsed = value.toDoubleOrNull()
            ?: return Texts.get(R.string.runconfig_error_ratio_nan)
        if (parsed < 0 || parsed > 1) return Texts.get(R.string.runconfig_error_ratio_range)
        return null
    }

    /** 重试等待预览：第 n 次等待 = min(基础 × 2^(n-1), 上限)。 */
    fun retryWaitPreview(maxRetries: String, base: String, cap: String): List<Double> {
        val max = maxRetries.trim().toIntOrNull()?.coerceIn(1, 3) ?: return emptyList()
        val baseValue = base.trim().toDoubleOrNull() ?: 1.0
        val capValue = cap.trim().toDoubleOrNull() ?: 10.0
        return (1..max).map { attempt ->
            (baseValue * Math.pow(2.0, (attempt - 1).toDouble())).coerceAtMost(capValue)
        }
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

    private fun JsonObject.memoryConfig(): MemoryConfigForm {
        val m = this["reme_light_memory_config"] as? JsonObject ?: JsonObject(emptyMap())
        return MemoryConfigForm(
            autoMemoryInterval = m.textAt("auto_memory_interval"),
            autoMemoryIncludeImages = m.booleanAt(listOf("auto_memory_include_images")),
            autoMemoryInboxPush = m.booleanAt(listOf("auto_memory_inbox_push_enabled")),
            autoMemoryTags = m.booleanAt(listOf("auto_memory_generate_tags")),
            memorySearchEnabled = m.booleanAt(listOf("memory_search_enabled")),
            autoRecallEnabled = m.booleanAt(listOf("auto_memory_search_config", "enabled")),
            autoRecallMaxResults = m.textAt(listOf("auto_memory_search_config", "max_results")),
            dreamEnabled = m.booleanAt(listOf("dream_cron_enabled")),
            dreamCron = m.textAt("dream_cron"),
            dreamInboxPush = m.booleanAt(listOf("auto_dream_inbox_push_enabled")),
            dailyPaperEnabled = m.booleanAt(listOf("daily_paper_cron_enabled")),
            dailyPaperCron = m.textAt("daily_paper_cron"),
            dailyPaperTopics = m.textAt("daily_paper_topics"),
            dailyPaperHfMirror = m.booleanAt(listOf("daily_paper_use_hf_mirror")),
            dailyPaperInboxPush = m.booleanAt(listOf("daily_paper_inbox_push_enabled")),
            autoFinEnabled = m.booleanAt(listOf("auto_fin_cron_enabled")),
            autoFinCron = m.textAt("auto_fin_cron"),
            autoFinTopics = m.textAt("auto_fin_topics"),
            autoFinWindowHours = m.textAt("auto_fin_window_hours"),
            autoFinInboxPush = m.booleanAt(listOf("auto_fin_inbox_push_enabled")),
            rerankerEnabled = m.booleanAt(listOf("reranker_config", "enabled")),
            rerankerBaseUrl = m.textAt(listOf("reranker_config", "base_url")),
            rerankerModel = m.textAt(listOf("reranker_config", "model_name")),
            rerankerApiKey = m.textAt(listOf("reranker_config", "api_key")),
            rerankerMultiplier = m.textAt(listOf("reranker_config", "candidate_multiplier")),
            rerankerTimeout = m.textAt(listOf("reranker_config", "timeout")),
            embeddingBackend = m.textAt(listOf("embedding_model_config", "backend")),
            embeddingModel = m.textAt(listOf("embedding_model_config", "model_name")),
            embeddingApiKey = m.textAt(listOf("embedding_model_config", "api_key")),
            embeddingBaseUrl = m.textAt(listOf("embedding_model_config", "base_url")),
            embeddingDimensions = m.textAt(listOf("embedding_model_config", "dimensions")),
            embeddingUseDimensions = m.booleanAt(listOf("embedding_model_config", "use_dimensions")),
            embeddingHealthTimeout = m.textAt(listOf("embedding_model_config", "health_check_timeout")),
            embeddingCache = m.booleanAt(listOf("embedding_model_config", "enable_cache")),
            embeddingMaxBatch = m.textAt(listOf("embedding_model_config", "max_batch_size")),
            embeddingMaxCache = m.textAt(listOf("embedding_model_config", "max_cache_size")),
            embeddingMaxInput = m.textAt(listOf("embedding_model_config", "max_input_length")),
            memoryModel = m.memoryModelForm(),
        )
    }

    /** 读取 `memory_model`：对象取 `provider_id`/`model`，裸字符串按 provider 为空处理。 */
    private fun JsonObject.memoryModelForm(): MemoryModelForm = when (val value = this["memory_model"]) {
        null, is JsonNull -> MemoryModelForm.Unchanged
        is JsonPrimitive -> value.contentOrNull?.takeIf { it.isNotBlank() }
            ?.let { MemoryModelForm.Set(providerId = "", model = it) }
            ?: MemoryModelForm.Unchanged
        is JsonObject -> {
            val model = (value["model"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val provider = (value["provider_id"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            if (model.isBlank()) {
                MemoryModelForm.Unchanged
            } else {
                MemoryModelForm.Set(providerId = provider, model = model)
            }
        }
        else -> MemoryModelForm.Unchanged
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

    private fun JsonObject.arrayAt(path: List<String>): List<JsonElement> {
        var current: JsonElement = this
        for (key in path) {
            current = (current as? JsonObject)?.get(key) ?: return emptyList()
        }
        return (current as? kotlinx.serialization.json.JsonArray)?.toList().orEmpty()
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
