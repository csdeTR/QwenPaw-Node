package io.qwenpaw.node.ui.agents

import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.AgentBackendDto
import io.qwenpaw.node.data.model.AgentDto
import io.qwenpaw.node.data.model.AgentStatusDto
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.ErrorText
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.common.ScopedComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.cancel

/** 列表里的一行：智能体本身加上它的运行时状态。 */
data class AgentRow(
    val agent: AgentDto,
    val status: AgentStatusDto? = null,
)

/**
 * 列表接口的 `description` 用 `" | "` 拼接用户描述与 profile.md；
 * 卡片只允许显示用户描述，不能把 profile.md 当成描述展示。
 */
internal fun pureAgentDescription(listed: String): String =
    if (" | " in listed) listed.substringBefore(" | ") else listed

data class AgentsUiState(
    val rows: List<AgentRow> = emptyList(),
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    /** 当前实例绑定的智能体；用于列表里标出「当前」。 */
    val currentAgentId: String? = null,
    /** 可选后端；`qwenpaw` 与插件提供的第三方后端。 */
    val backends: List<AgentBackendDto> = emptyList(),
    /**
     * 完整配置里的纯描述，key 为智能体 id。
     *
     * `GET /api/agents` 的 description 是「用户描述 | profile.md 内容」的拼接，
     * 首页只能显示这里读取到的纯描述。
     */
    val descriptions: Map<String, String> = emptyMap(),
)

/**
 * 智能体管理：列表、增删改、启停、置顶、排序与复制。
 *
 * 每次写操作后整表重拉。智能体数量在个位数，乐观更新带来的状态回滚反而更容易
 * 出现「界面已变、服务端没变」的错位；重拉一次最省心。
 */
class AgentsViewModel(
    private val api: QwenPawApi,
    private val connection: () -> Connection?,
    private val onAgentDeleted: (String) -> Unit,
    private val onUseAgent: (String) -> Unit,
) : ScopedComponent {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(AgentsUiState())
    val state: StateFlow<AgentsUiState> = _state.asStateFlow()

    /** 防止同一 id 在刷新与切智能体两条路径上重复请求。 */
    private val descriptionLoading = mutableSetOf<String>()

    fun setCurrentAgent(agentId: String?) {
        _state.update { it.copy(currentAgentId = agentId) }
        loadDescription(agentId)
    }

    fun refresh() {
        val conn = connection() ?: run {
            _state.update {
                it.copy(
                    loading = false,
                    loaded = true,
                    error = Texts.get(R.string.agents_error_not_connected),
                )
            }
            return
        }
        _state.update { it.copy(loading = true, error = null) }
        scope.launch {
            try {
                val (rows, backends) = withContext(Dispatchers.IO) {
                    // App 托管智能体不参与对话，也不在智能体列表展示。
                    val agents = api.agents(conn).filter { it.availableInChat }
                    // 逐个取状态：数量很少，顺序请求比并发更容易读日志，
                    // 也不会在弱网下同时挂起一堆请求。
                    val rows = agents.map { agent ->
                        val status = runCatching { api.agentStatus(conn, agent.id) }.getOrNull()
                        AgentRow(agent, status)
                    }
                    rows to runCatching { api.agentsBackends(conn) }.getOrDefault(emptyList())
                }
                _state.update {
                    it.copy(
                        rows = rows,
                        backends = backends,
                        loading = false,
                        loaded = true,
                        error = null,
                    )
                }
                rows.forEach { row -> loadDescription(row.agent.id) }
            } catch (e: Exception) {
                _state.update {
                    it.copy(loading = false, loaded = true, error = ErrorText.of(e))
                }
            }
        }
    }

    /**
     * 读取完整配置里的纯描述。
     *
     * 列表接口把描述与 profile.md 拼在一起，首页和卡片不能直接用。请求失败时只取
     * 列表字段第一个 `" | "` 之前的部分，不把 profile.md 展示给用户。
     */
    fun loadDescription(agentId: String?, force: Boolean = false) {
        if (agentId.isNullOrBlank()) return
        if (!force && (_state.value.descriptions.containsKey(agentId) || agentId in descriptionLoading)) {
            return
        }
        val conn = connection() ?: return
        descriptionLoading += agentId
        scope.launch {
            try {
                val raw = runCatching {
                    withContext(Dispatchers.IO) { api.agentRaw(conn, agentId) }
                }.getOrNull()
                val description = if (raw != null) {
                    raw["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
                } else {
                    val listed = _state.value.rows
                        .firstOrNull { it.agent.id == agentId }
                        ?.agent?.description.orEmpty()
                    pureAgentDescription(listed)
                }
                _state.update { it.copy(descriptions = it.descriptions + (agentId to description)) }
            } finally {
                descriptionLoading -= agentId
            }
        }
    }

    /** 编辑保存后让首页尽快拿到新描述。 */
    fun invalidateDescription(agentId: String) {
        _state.update { it.copy(descriptions = it.descriptions - agentId) }
        loadDescription(agentId, force = true)
    }

    /**
     * 按完整草稿创建智能体。成功后只刷新列表，不自动切换当前实例
     * （与官方 Console 一致）；返回新 id 供「创建后导入」使用。
     */
    fun create(
        draft: AgentCreateDraft,
        allSkills: List<String>,
        builtinSkills: List<String>,
        onResult: (newId: String?, error: String?) -> Unit,
    ) {
        val conn = connection() ?: return
        _state.update { it.copy(busy = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.createAgent(conn, draft.toRequestDto(allSkills, builtinSkills))
                }
            }.onSuccess { created ->
                _state.update {
                    it.copy(
                        busy = false,
                        notice = Texts.get(R.string.agents_notice_created, draft.name.trim()),
                    )
                }
                refresh()
                onResult(created.id.ifBlank { null }, null)
            }.onFailure { e ->
                val message = ErrorText.of(e)
                _state.update { it.copy(busy = false, error = message) }
                onResult(null, message)
            }
        }
    }

    /**
     * 保存编辑中的智能体。只覆盖用户改过的块，其余字段从完整配置原文保留。
     */
    fun updateAgent(
        agentId: String,
        draft: AgentCreateDraft,
        touched: AgentEditTouched,
        onResult: (String?) -> Unit,
    ) {
        val conn = connection() ?: return
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val raw = api.agentRaw(conn, agentId)
                    api.updateAgentRaw(conn, agentId, buildAgentUpdateBody(raw, draft, touched))
                }
            }.onSuccess {
                _state.update {
                    it.copy(busy = false, notice = Texts.get(R.string.agents_notice_saved))
                }
                refresh()
                invalidateDescription(agentId)
                onResult(null)
            }.onFailure { e ->
                val message = ErrorText.of(e)
                _state.update { it.copy(busy = false, error = message) }
                onResult(message)
            }
        }
    }

    fun copy(
        sourceId: String,
        name: String,
        copySkills: Boolean,
        copyJobs: Boolean,
        onResult: (Boolean) -> Unit,
    ) {
        val conn = connection() ?: return
        _state.update { it.copy(busy = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.copyAgent(
                        conn = conn,
                        sourceId = sourceId,
                        name = name.trim().ifBlank { null },
                        copySkills = copySkills,
                        copyJobs = copyJobs,
                    )
                }
            }.onSuccess {
                _state.update {
                    it.copy(busy = false, notice = Texts.get(R.string.agents_notice_copied))
                }
                refresh()
                onResult(true)
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = ErrorText.of(e)) }
                onResult(false)
            }
        }
    }

    fun rename(agentId: String, name: String, description: String, onResult: (Boolean) -> Unit) {
        val conn = connection() ?: return
        _state.update { it.copy(busy = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.updateAgentProfile(conn, agentId, name.trim(), description.trim())
                }
            }.onSuccess {
                _state.update { it.copy(busy = false, notice = Texts.get(R.string.agents_notice_saved)) }
                refresh()
                onResult(true)
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = ErrorText.of(e)) }
                onResult(false)
            }
        }
    }

    /** 切换智能体后端；第三方后端的模型在会话页写入 backend-settings。 */
    fun saveBackend(agentId: String, backend: String) {
        val conn = connection() ?: return
        _state.update { it.copy(busy = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.updateAgentBackend(conn, agentId, backend) }
            }.onSuccess {
                _state.update {
                    it.copy(busy = false, notice = Texts.get(R.string.agents_notice_saved))
                }
                refresh()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = ErrorText.of(e)) }
            }
        }
    }

    fun setEnabled(agentId: String, enabled: Boolean) {
        val conn = connection() ?: return
        _state.update { it.copy(busy = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.setAgentEnabled(conn, agentId, enabled) }
            }.onSuccess {
                _state.update {
                    it.copy(
                        busy = false,
                        notice = if (enabled) {
                            Texts.get(R.string.agents_notice_enabled)
                        } else {
                            Texts.get(R.string.agents_state_disabled)
                        },
                    )
                }
                refresh()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = ErrorText.of(e)) }
            }
        }
    }

    fun setPinned(agentId: String, pinned: Boolean) {
        val conn = connection() ?: return
        _state.update { it.copy(busy = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.setAgentPinned(conn, agentId, pinned) }
            }.onSuccess {
                _state.update {
                    it.copy(
                        busy = false,
                        notice = if (pinned) {
                            Texts.get(R.string.agents_notice_pinned)
                        } else {
                            Texts.get(R.string.agents_notice_unpinned)
                        },
                    )
                }
                refresh()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = ErrorText.of(e)) }
            }
        }
    }

    fun move(agentId: String, delta: Int) {
        val conn = connection() ?: return
        val ids = AgentOrdering.move(_state.value.rows.map { it.agent }, agentId, delta) ?: return
        _state.update { it.copy(busy = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.reorderAgents(conn, ids) }
            }.onSuccess {
                _state.update { it.copy(busy = false) }
                refresh()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = ErrorText.of(e)) }
                refresh()
            }
        }
    }

    fun delete(agentId: String) {
        val conn = connection() ?: return
        _state.update { it.copy(busy = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.deleteAgent(conn, agentId) }
            }.onSuccess {
                _state.update {
                    it.copy(busy = false, notice = Texts.get(R.string.agents_notice_deleted))
                }
                onAgentDeleted(agentId)
                refresh()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = ErrorText.of(e)) }
            }
        }
    }

    fun useAsCurrent(agentId: String) {
        onUseAgent(agentId)
        _state.update {
            it.copy(
                currentAgentId = agentId,
                notice = Texts.get(R.string.agents_notice_current_switched),
            )
        }
    }

    fun dismissNotice() {
        _state.update { it.copy(notice = null, error = null) }
    }

    fun clear() {
        _state.value = AgentsUiState()
    }

    override fun close() {
        clear()
        scope.cancel()
    }
}

/** 智能体排序规则：default 固定第一，置顶块与未置顶块互不跨越。 */
internal object AgentOrdering {

    /** 返回新的完整 id 列表；无法移动时返回 null。 */
    fun move(agents: List<AgentDto>, agentId: String, delta: Int): List<String>? {
        if (agentId == "default") return null
        val index = agents.indexOfFirst { it.id == agentId }
        if (index < 0) return null
        val target = index + delta
        if (target <= 0 || target >= agents.size) return null
        val moving = agents[index]
        val other = agents[target]
        if (other.id == "default") return null
        if (moving.pinned != other.pinned) return null
        val reordered = agents.toMutableList()
        reordered[index] = other
        reordered[target] = moving
        return reordered.map { it.id }
    }
}

/** 删除智能体后，实例应当回退到 default。 */
internal fun fallbackAgentId(current: String, deletedId: String): String =
    if (current == deletedId) "default" else current
