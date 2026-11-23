package io.qwenpaw.node.ui.agents

import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.PortabilityAssetDto
import io.qwenpaw.node.data.model.PortabilityJobDto
import io.qwenpaw.node.data.model.PortabilitySelectionDto
import io.qwenpaw.node.data.model.PortabilitySourceDto
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.ErrorText
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.ui.i18n.Texts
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

enum class ImportStep { SOURCES, SCANNING, INVENTORY, RUNNING, RESULT }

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
) {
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
        if (agentId != null) load()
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
                val (sources, current) = withContext(Dispatchers.IO) {
                    val list = api.portabilitySources(conn)
                    val job = runCatching { api.portabilityCurrentJob(conn) }.getOrNull()
                    list to job
                }
                val detected = sources.filter { it.detected }.map { it.source }
                _state.update {
                    it.copy(
                        sources = sources,
                        selectedSources = if (it.selectedSources.isEmpty()) detected.toSet() else it.selectedSources,
                        job = current,
                        step = current?.let(::stepFor) ?: ImportStep.SOURCES,
                        loading = false,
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
                _state.update { it.copy(loading = false, error = ErrorText.of(e)) }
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
                if (job.state == "ready") return@launch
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

    fun dismissNotice() {
        _state.update { it.copy(notice = null, error = null) }
    }
}

/** `ready` 表示扫描完成、等待选择；其余非终态按运行中处理。 */
internal fun stepFor(job: PortabilityJobDto): ImportStep = when {
    job.isTerminal -> ImportStep.RESULT
    job.state == "ready" -> ImportStep.INVENTORY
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

internal fun resultNotice(job: PortabilityJobDto): String = when (job.state) {
    "completed" -> Texts.get(R.string.portability_notice_done)
    "completed_with_issues" -> Texts.get(R.string.portability_notice_partial)
    "failed" -> Texts.get(R.string.portability_notice_failed)
    "interrupted" -> Texts.get(R.string.portability_notice_interrupted)
    "cancelled" -> Texts.get(R.string.portability_notice_cancelled)
    else -> ""
}
