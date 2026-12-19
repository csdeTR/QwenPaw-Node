package io.qwenpaw.node.ui.agents

import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.PortabilityAssetDto
import io.qwenpaw.node.data.model.PortabilityJobDto
import io.qwenpaw.node.data.model.PortabilitySelectionDto
import io.qwenpaw.node.data.model.PortabilitySourceDto
import io.qwenpaw.node.data.remote.ApiException
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.ErrorText
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.common.ScopedComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.cancel

enum class ImportStep { SOURCES, SCANNING, INVENTORY, REVIEW, RUNNING, RESULT }

data class PortabilityUiState(
    val step: ImportStep = ImportStep.SOURCES,
    val sources: List<PortabilitySourceDto> = emptyList(),
    val selectedSources: Set<String> = emptySet(),
    val job: PortabilityJobDto? = null,
    val selectedAssets: Set<String> = emptySet(),
    val sessions: Map<String, Boolean> = emptyMap(),
    val allowPluginExecution: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    /** 目标智能体的显示名，取服务端配置；取不到时界面回落到调用方传入的名字。 */
    val targetAgentName: String? = null,
    /** 目标智能体后端；null 表示尚未取到，不据此拦截。 */
    val targetBackend: String? = null,
    /**
     * 目标智能体后端不是 `qwenpaw`。
     *
     * 插件在创建任务与开始导入时都会校验这一条（409），而来源检测不校验，
     * 因此手机端必须在扫描前先看目标智能体，否则用户会先选完来源再被拒。
     */
    val backendBlocked: Boolean = false,
)

/**
 * 从其他客户端导入。
 *
 * 任务状态由插件转发核心的 `PortabilityImportJobManager`；客户端只轮询，
 * 不用 SSE。轮询挂在 ViewModel 上，页面离开时调用 [stopPolling]。
 */
class PortabilityViewModel(
    private val api: QwenPawApi,
    private val connection: () -> Connection?,
    /** 导入目标；空表示当前实例绑定的智能体。 */
    private var targetAgentId: String? = null,
) : ScopedComponent {
    /** 连接同服务器同凭据，只把 agentId 换成导入目标。 */
    private fun conn(): Connection? {
        val base = connection() ?: return null
        val target = targetAgentId?.takeIf { it.isNotBlank() } ?: return base
        return base.copy(agentId = target)
    }

    /** 设置导入目标；页面从路由参数拿不到时有 ViewModel 兜底。 */
    fun setTargetAgent(agentId: String?) {
        if (targetAgentId == agentId) return
        targetAgentId = agentId
        // 目标换了，上一个智能体的名字与后端结论都不再适用。
        _state.update {
            it.copy(targetAgentName = null, targetBackend = null, backendBlocked = false)
        }
        load()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PortabilityUiState())
    val state: StateFlow<PortabilityUiState> = _state.asStateFlow()

    private var pollJob: Job? = null

    fun load() {
        val conn = conn() ?: run {
            _state.update {
                it.copy(loading = false, error = Texts.get(R.string.portability_error_not_connected))
            }
            return
        }
        _state.update { it.copy(loading = true, error = null, notice = null) }
        scope.launch {
            try {
                val (profile, sources, current) = withContext(Dispatchers.IO) {
                    // 目标智能体放在来源之前取：后端不是 qwenpaw 时，来源列表仍要显示，
                    // 但每一行都要标成「需 qwenpaw 后端」且不可选。
                    val profile = runCatching { api.agent(conn, conn.agentId) }.getOrNull()
                    val list = api.portabilitySources(conn)
                    val job = runCatching { api.portabilityCurrentJob(conn) }.getOrNull()
                    Triple(profile, list, job)
                }
                val blocked = profile != null && profile.backend != "qwenpaw"
                val detected = sources.filter { it.detected }.map { it.source }
                _state.update {
                    it.copy(
                        sources = sources,
                        selectedSources = when {
                            blocked -> emptySet()
                            it.selectedSources.isEmpty() -> detected.toSet()
                            else -> it.selectedSources
                        },
                        job = current,
                        step = current?.let(::stepFor) ?: ImportStep.SOURCES,
                        loading = false,
                        targetAgentName = profile?.name?.takeIf { name -> name.isNotBlank() },
                        targetBackend = profile?.backend,
                        backendBlocked = blocked,
                    )
                }
                if (current != null && !current.isTerminal) {
                    applyJob(current)
                    startPolling(current.jobId)
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(loading = false, error = ErrorText.of(e))
                }
            }
        }
    }

    fun toggleSource(source: String) {
        // 后端不匹配时来源在界面上禁选，这里再兜一次，避免选择集出现无法导入的来源。
        if (_state.value.backendBlocked) return
        _state.update {
            val selected = if (source in it.selectedSources) {
                it.selectedSources - source
            } else {
                it.selectedSources + source
            }
            it.copy(selectedSources = selected)
        }
    }

    fun createJob() {
        val conn = conn() ?: return
        if (_state.value.backendBlocked) {
            _state.update { it.copy(error = Texts.get(R.string.import_backend_blocked)) }
            return
        }
        val sources = _state.value.selectedSources.toList()
        if (sources.isEmpty()) {
            _state.update { it.copy(error = Texts.get(R.string.portability_error_no_source)) }
            return
        }
        _state.update { it.copy(loading = true, error = null, notice = null) }
        scope.launch {
            try {
                val job = withContext(Dispatchers.IO) { api.portabilityCreateJob(conn, sources) }
                _state.update {
                    it.copy(
                        step = ImportStep.SCANNING,
                        job = job,
                        loading = false,
                        selectedAssets = emptySet(),
                        sessions = emptyMap(),
                    )
                }
                startPolling(job.jobId)
            } catch (e: Exception) {
                // 预检之外再兜一次：预检取不到智能体配置时，后端不匹配只能在这里发现。
                val blocked = e.isQwenpawBackendRequired()
                _state.update {
                    it.copy(
                        loading = false,
                        backendBlocked = it.backendBlocked || blocked,
                        error = if (blocked) {
                            Texts.get(R.string.import_backend_blocked)
                        } else {
                            ErrorText.of(e)
                        },
                    )
                }
            }
        }
    }

    fun toggleAsset(key: String) {
        _state.update {
            val selected = if (key in it.selectedAssets) {
                it.selectedAssets - key
            } else {
                it.selectedAssets + key
            }
            it.copy(selectedAssets = selected)
        }
    }

    fun setSessions(source: String, enabled: Boolean) {
        _state.update { it.copy(sessions = it.sessions + (source to enabled)) }
    }

    fun setAllowPluginExecution(enabled: Boolean) {
        _state.update { it.copy(allowPluginExecution = enabled) }
    }

    /** 从选择内容进入第 3 步摘要；没有勾选时留在原步并提示。 */
    fun toReview() {
        val current = _state.value
        if (current.selectedAssets.isEmpty() && current.sessions.values.none { it }) {
            _state.update { it.copy(error = Texts.get(R.string.portability_error_no_selection)) }
            return
        }
        _state.update { it.copy(step = ImportStep.REVIEW, error = null) }
    }

    fun backToInventory() {
        if (_state.value.step == ImportStep.REVIEW) {
            _state.update { it.copy(step = ImportStep.INVENTORY, error = null) }
        }
    }

    /** 回到第 1 步重新选应用；扫描结果一并丢弃。 */
    fun backToSources() {
        stopPolling()
        _state.update {
            it.copy(
                step = ImportStep.SOURCES,
                job = null,
                selectedAssets = emptySet(),
                sessions = emptyMap(),
                error = null,
                notice = null,
            )
        }
    }

    fun startImport() {
        val conn = conn() ?: return
        val current = _state.value
        val job = current.job ?: return
        if (current.selectedAssets.isEmpty() && current.sessions.values.none { it }) {
            _state.update { it.copy(error = Texts.get(R.string.portability_error_no_selection)) }
            return
        }
        val selections = buildSelections(job, current.selectedAssets, current.sessions)
        _state.update { it.copy(loading = true, error = null, notice = null) }
        scope.launch {
            try {
                val updated = withContext(Dispatchers.IO) {
                    api.portabilityStartJob(conn, job.jobId, selections, current.allowPluginExecution)
                }
                _state.update {
                    it.copy(step = ImportStep.RUNNING, job = updated, loading = false)
                }
                startPolling(job.jobId)
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = ErrorText.of(e)) }
            }
        }
    }

    fun retryFailed() {
        val conn = conn() ?: return
        val current = _state.value
        val job = current.job ?: return
        val selections = buildSelections(job, current.selectedAssets, current.sessions)
        _state.update { it.copy(loading = true, error = null, notice = null) }
        scope.launch {
            try {
                val updated = withContext(Dispatchers.IO) {
                    api.portabilityRetryJob(conn, job.jobId, selections, current.allowPluginExecution)
                }
                _state.update {
                    it.copy(step = ImportStep.RUNNING, job = updated, loading = false)
                }
                startPolling(updated.jobId)
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = ErrorText.of(e)) }
            }
        }
    }

    fun cancel() {
        val conn = conn() ?: return
        val job = _state.value.job ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.portabilityCancelJob(conn, job.jobId) } }
                .onSuccess { updated -> applyJob(updated) }
                .onFailure { e -> _state.update { it.copy(error = ErrorText.of(e)) } }
        }
    }

    private fun startPolling(jobId: String) {
        val conn = conn() ?: return
        pollJob?.cancel()
        pollJob = scope.launch {
            repeat(400) {
                delay(1_500)
                val job = runCatching {
                    withContext(Dispatchers.IO) { api.portabilityJob(conn, jobId) }
                }.getOrNull() ?: return@repeat
                applyJob(job)
                if (job.isTerminal) return@launch
                // 扫描结束后服务端停在 `awaiting_selection`（旧版本写 `ready`），
                // 这一步已经不需要轮询：选完资产由 start/retry 重新开始。
                if (job.state == "ready" || job.state == "awaiting_selection") return@launch
            }
        }
    }

    private fun applyJob(job: PortabilityJobDto) {
        _state.update { state ->
            val step = stepFor(job)
            val defaults = if (step == ImportStep.INVENTORY && state.selectedAssets.isEmpty()) {
                defaultAssetKeys(job)
            } else {
                state.selectedAssets
            }
            val sessions = if (step == ImportStep.INVENTORY && state.sessions.isEmpty()) {
                job.providers.associate { it.source to true }
            } else {
                state.sessions
            }
            state.copy(
                job = job,
                step = step,
                selectedAssets = defaults,
                sessions = sessions,
                notice = if (job.isTerminal) resultNotice(job) else state.notice,
            )
        }
        if (job.isTerminal) pollJob?.cancel()
    }

    fun stopPolling() {
        pollJob?.cancel()
    }

    fun reset() {
        stopPolling()
        _state.value = PortabilityUiState()
    }

    fun clear() = reset()

    override fun close() {
        clear()
        scope.cancel()
    }

    fun dismissNotice() {
        _state.update { it.copy(notice = null, error = null) }
    }
}

/** `ready` / `awaiting_selection` 表示扫描完成、等待选择；其余非终态按运行中处理。 */
internal fun stepFor(job: PortabilityJobDto): ImportStep = when {
    job.isTerminal -> ImportStep.RESULT
    job.state == "ready" || job.state == "awaiting_selection" -> ImportStep.INVENTORY
    job.state == "scanning" -> ImportStep.SCANNING
    else -> ImportStep.RUNNING
}

internal fun assetKey(source: String, asset: PortabilityAssetDto): String =
    "$source|${asset.assetType}|${asset.sourceId}"

/** 默认勾选可导入且尚未存在的资产；已存在、失败与被阻止的默认不选。 */
internal fun defaultAssetKeys(job: PortabilityJobDto): Set<String> =
    job.providers.flatMap { provider ->
        provider.assets.filter { asset ->
            asset.blockedReason.isBlank() &&
                asset.state != "existing" &&
                asset.state != "failed" &&
                asset.state != "succeeded"
        }.map { assetKey(provider.source, it) }
    }.toSet()

internal fun buildSelections(
    job: PortabilityJobDto,
    selected: Set<String>,
    sessions: Map<String, Boolean>,
): Map<String, PortabilitySelectionDto> {
    return job.providers.associate { provider ->
        val assets = provider.assets.filter { assetKey(provider.source, it) in selected }
        fun ids(field: String): List<String> =
            assets.filter { selectionField(it.assetType) == field }.map { it.sourceId }
        provider.source to PortabilitySelectionDto(
            sessions = sessions[provider.source] ?: true,
            memory = ids("memory"),
            cron = ids("cron"),
            skills = ids("skills"),
            mcp = ids("mcp"),
            plugins = ids("plugins"),
        )
    }
}

/**
 * 服务端资产的 `asset_type` 是单数（`skill` / `plugin` / `scheduled_task`），
 * `ImportSelection` 的字段却是复数（`skills` / `plugins` / `cron`）。
 * 这里做唯一映射；两边的写法都接受，避免服务端归一化后再次对不上。
 */
internal fun selectionField(assetType: String): String? = when (assetType) {
    "memory" -> "memory"
    "cron", "scheduled_task" -> "cron"
    "skill", "skills" -> "skills"
    "mcp" -> "mcp"
    "plugin", "plugins" -> "plugins"
    else -> null
}

/**
 * 插件 409 里表示「目标智能体后端不匹配」的那一种。
 *
 * 原文出自 Bridge 的 `_require_qwenpaw_backend`：
 * `PawPort requires the destination Agent to use the qwenpaw backend`。
 * 409 还会用于「任务已在运行」等场景，只能按这句话判断，不能按状态码判断。
 */
internal fun Throwable.isQwenpawBackendRequired(): Boolean =
    this is ApiException &&
        detail.orEmpty().contains("requires the destination Agent to use the qwenpaw backend")

internal fun resultNotice(job: PortabilityJobDto): String = when (job.state) {
    "completed" -> Texts.get(R.string.portability_notice_done)
    "completed_with_issues" -> Texts.get(R.string.portability_notice_partial)
    "failed" -> Texts.get(R.string.portability_notice_failed)
    "interrupted" -> Texts.get(R.string.portability_notice_interrupted)
    "cancelled" -> Texts.get(R.string.portability_notice_cancelled)
    else -> ""
}
