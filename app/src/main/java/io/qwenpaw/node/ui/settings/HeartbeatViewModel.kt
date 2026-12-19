package io.qwenpaw.node.ui.settings

import io.qwenpaw.node.R
import io.qwenpaw.node.data.remote.ApiException
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.ErrorText
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.workspace.EDIT_MAX_CHARS
import io.qwenpaw.node.ui.common.ScopedComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.coroutines.cancel

/** 活跃时段；两端均为 `HH:MM`，允许跨零点。 */
data class HeartbeatActiveHours(val start: String, val end: String)

/** 心跳配置的服务端字段。 */
data class HeartbeatConfig(
    val enabled: Boolean = false,
    /** 执行间隔，例如 `6h`；服务端允许固定几档，未知值原样保留。 */
    val every: String = "6h",
    /** `main` 静默运行、`last` 上次对话、`inbox` 收件箱。 */
    val target: String = "main",
    val timeoutSeconds: Int = 300,
    val activeHours: HeartbeatActiveHours? = null,
)

/**
 * 心跳字段的解析与回写。
 *
 * 服务端 `GET` 用 alias 输出 `timeoutSeconds` / `activeHours`，旧版本写的是
 * snake_case；两套都读，写回统一用 camelCase alias，避免再出现「保存成功但超时没变」。
 */
object HeartbeatCodec {

    fun parse(raw: JsonObject?): HeartbeatConfig? {
        raw ?: return null
        val enabled = raw["enabled"]?.jsonPrimitive?.booleanOrNull ?: false
        val every = raw["every"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "6h"
        val target = raw["target"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "main"
        val timeout = (raw["timeoutSeconds"] ?: raw["timeout_seconds"])
            ?.jsonPrimitive?.intOrNull ?: 300
        val hoursRaw = raw["activeHours"] ?: raw["active_hours"]
        val hours = runCatching {
            val obj = hoursRaw as? JsonObject ?: return@runCatching null
            val start = obj["start"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val end = obj["end"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (start.isBlank() || end.isBlank()) null else HeartbeatActiveHours(start, end)
        }.getOrNull()
        return HeartbeatConfig(
            enabled = enabled,
            every = every,
            target = target,
            timeoutSeconds = clampTimeout(timeout),
            activeHours = hours,
        )
    }

    /** 只覆盖给定键，保留服务端返回但本页不认识的字段。 */
    fun patch(raw: JsonObject, key: String, value: JsonElement): JsonObject =
        JsonObject(raw + (key to value))

    fun enabledValue(enabled: Boolean): JsonElement = JsonPrimitive(enabled)

    fun timeoutValue(seconds: Int): JsonElement = JsonPrimitive(clampTimeout(seconds))

    fun activeHoursValue(hours: HeartbeatActiveHours?): JsonElement = hours?.let {
        buildJsonObject {
            put("start", it.start)
            put("end", it.end)
        }
    } ?: JsonNull

    fun clampTimeout(value: Int): Int = value.coerceIn(1, 3600)

    /** 服务端可选档位；当前值不在其中时由界面额外显示一格。 */
    val intervalOptions: List<String> = listOf("1h", "3h", "6h", "12h")
}

/**
 * 心跳自检正文的路径。
 *
 * `HEARTBEAT.md` 是智能体工作区根目录下的文件，与 SOUL.md、AGENTS.md 等根文件同组，
 * 不在记忆根里，因此走 `root=workspace` 的 `file-content` 端点而不是 `memory`。
 */
internal const val HEARTBEAT_DOC_PATH = "HEARTBEAT.md"

/** 工作区接口的根参数；未绑定项目目录时服务端回落为智能体工作区。 */
internal const val HEARTBEAT_DOC_ROOT = "workspace"

/**
 * 心跳指令的编辑态。
 *
 * `savedText` 是服务端已确认的正文，`dirty = draft != savedText`；保存成功即关闭编辑器，
 * 因此不再保留「已保存」标记，也不出现保存后继续改同一份草稿的情形。
 */
data class HeartbeatEditState(
    val draft: String,
    val savedText: String,
    /** 打开文件时服务端给的 etag；文件尚不存在时为 null，保存会创建它。 */
    val etag: String?,
    val saving: Boolean = false,
    val error: String? = null,
) {
    val dirty: Boolean get() = draft != savedText
}

/**
 * 心跳页可触发的动作。
 *
 * 心跳页由 console 子页统一组装，只把 [HeartbeatUiState] 传下来；本轮不改那条参数链，
 * 因此把编辑相关动作随状态下发，界面不直接持有 ViewModel。
 */
data class HeartbeatActions(
    val beginEdit: () -> Unit = {},
    val updateDraft: (String) -> Unit = {},
    val saveEdit: () -> Unit = {},
    val cancelEdit: () -> Unit = {},
    val consumeNotice: () -> Unit = {},
)

data class HeartbeatUiState(
    val config: HeartbeatConfig? = null,
    val raw: JsonObject? = null,
    val loading: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
    val loaded: Boolean = false,
    /** 非空表示编辑器打开；draft 与 etag 都在这里，心跳字段的即时保存不受影响。 */
    val edit: HeartbeatEditState? = null,
    /** 正在读取 HEARTBEAT.md。 */
    val editOpening: Boolean = false,
    /** 打开失败的原因；再次点「编辑」或刷新时清空。 */
    val editOpeningError: String? = null,
    /** 保存成功后一次性提示，界面弹出后调用 [HeartbeatActions.consumeNotice] 清掉。 */
    val editNotice: String? = null,
    val actions: HeartbeatActions = HeartbeatActions(),
)

class HeartbeatViewModel(
    private val api: QwenPawApi,
    private val connection: () -> Connection?,
) : ScopedComponent {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun close() {
        scope.cancel()
    }

    private val _state = MutableStateFlow(HeartbeatUiState())
    val state: StateFlow<HeartbeatUiState> = _state.asStateFlow()

    private val actions = HeartbeatActions(
        beginEdit = { beginEdit() },
        updateDraft = { updateDraft(it) },
        saveEdit = { saveEdit() },
        cancelEdit = { cancelEdit() },
        consumeNotice = { _state.update { state -> state.copy(editNotice = null) } },
    )

    init {
        // 心跳页只拿到状态，动作随状态下发；写入放在初始化末尾，避免与 _state 的初始化顺序纠缠。
        _state.update { it.copy(actions = actions) }
    }

    fun refresh() {
        val conn = connection() ?: return
        if (_state.value.loading) return
        _state.update { it.copy(loading = true, error = null, editOpeningError = null) }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.heartbeat(conn) } }
                .onSuccess { raw ->
                    _state.update {
                        it.copy(
                            raw = raw,
                            config = HeartbeatCodec.parse(raw),
                            loading = false,
                            loaded = true,
                        )
                    }
                }
                .onFailure { e ->
                    _state.update {
                        it.copy(loading = false, loaded = true, error = ErrorText.of(e))
                    }
                }
        }
    }

    fun setEnabled(enabled: Boolean) =
        patch("enabled", HeartbeatCodec.enabledValue(enabled))

    fun setEvery(every: String) =
        patch("every", JsonPrimitive(every))

    fun setTarget(target: String) =
        patch("target", JsonPrimitive(target))

    fun setTimeout(seconds: Int) =
        patch("timeoutSeconds", HeartbeatCodec.timeoutValue(seconds))

    fun setActiveHours(hours: HeartbeatActiveHours?) =
        patch("activeHours", HeartbeatCodec.activeHoursValue(hours))

    fun runNow() {
        val conn = connection() ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.runHeartbeat(conn) } }
                .onFailure { e -> _state.update { it.copy(error = ErrorText.of(e)) } }
        }
    }

    /** 打开 HEARTBEAT.md 编辑。文件不存在时按空正文打开，保存会创建它。 */
    private fun beginEdit() {
        val current = _state.value
        if (current.edit != null || current.editOpening) return
        val conn = connection()
        if (conn == null) {
            _state.update { it.copy(editOpeningError = Texts.get(R.string.heartbeat_edit_offline)) }
            return
        }
        _state.update { it.copy(editOpening = true, editOpeningError = null) }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { readDoc(conn) } }
                .onSuccess { doc ->
                    _state.update { state ->
                        // 读取期间用户可能已离开页面再次点开，只接受还没有编辑态的那次。
                        if (state.edit != null) {
                            state.copy(editOpening = false)
                        } else {
                            state.copy(
                                editOpening = false,
                                edit = HeartbeatEditState(
                                    draft = doc.content,
                                    savedText = doc.content,
                                    etag = doc.etag,
                                ),
                            )
                        }
                    }
                }
                .onFailure { e ->
                    _state.update {
                        it.copy(
                            editOpening = false,
                            editOpeningError = if (e is DocTooLargeException) {
                                Texts.get(R.string.heartbeat_edit_too_large)
                            } else {
                                Texts.get(R.string.heartbeat_edit_load_failed, ErrorText.of(e))
                            },
                        )
                    }
                }
        }
    }

    private fun updateDraft(text: String) {
        _state.update { state ->
            val edit = state.edit ?: return@update state
            if (edit.saving) return@update state
            state.copy(edit = edit.copy(draft = text, error = null))
        }
    }

    private fun saveEdit() {
        val edit = _state.value.edit ?: return
        if (edit.saving) return
        val conn = connection()
        if (conn == null) {
            setEditError(Texts.get(R.string.heartbeat_edit_offline))
            return
        }
        _state.update { it.copy(edit = it.edit?.copy(saving = true, error = null)) }
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    api.workspaceSaveFileContent(
                        conn,
                        HEARTBEAT_DOC_ROOT,
                        HEARTBEAT_DOC_PATH,
                        edit.draft,
                        edit.etag,
                    )
                }
                _state.update {
                    it.copy(
                        edit = null,
                        editNotice = Texts.get(R.string.heartbeat_edit_saved),
                    )
                }
                // 提示只出现一次；清空后留在心跳页，心跳字段的保存状态不受影响。
                delay(3_000)
                actions.consumeNotice()
            } catch (e: Exception) {
                setEditError(
                    if (e is ApiException && e.code == 409) {
                        Texts.get(R.string.heartbeat_edit_conflict)
                    } else {
                        Texts.get(R.string.heartbeat_edit_save_failed, ErrorText.of(e))
                    },
                )
            }
        }
    }

    /** 关闭编辑器。草稿随状态一起丢弃；未保存确认由编辑器外壳负责。 */
    private fun cancelEdit() {
        _state.update { it.copy(edit = null) }
    }

    private fun setEditError(message: String) {
        _state.update { state ->
            val edit = state.edit ?: return@update state
            state.copy(edit = edit.copy(saving = false, error = message))
        }
    }

    /**
     * 整篇读取 HEARTBEAT.md。
     *
     * 保存是整篇覆盖，只读到一半就开编辑会把未加载的部分截断，因此必须读到 `eof`；
     * 超过 [EDIT_MAX_CHARS] 不再继续，交给界面提示去电脑端修改。
     */
    private fun readDoc(conn: Connection): HeartbeatDoc {
        val builder = StringBuilder()
        var offset = 0L
        var etag: String? = null
        while (true) {
            val page = try {
                api.workspaceFileContent(conn, HEARTBEAT_DOC_ROOT, HEARTBEAT_DOC_PATH, offset)
            } catch (e: ApiException) {
                // 首次读取 404 表示还没有这份文件；保存时不带 etag，服务端会创建它。
                if (e.code == 404 && offset == 0L) return HeartbeatDoc("", null)
                throw e
            }
            etag = page.etag ?: etag
            builder.append(page.content)
            if (builder.length > EDIT_MAX_CHARS) throw DocTooLargeException()
            if (page.eof || page.nextOffset <= offset) break
            offset = page.nextOffset
        }
        return HeartbeatDoc(builder.toString(), etag)
    }

    private data class HeartbeatDoc(val content: String, val etag: String?)

    /** 文件超过编辑器上限。异常不在栈上传递语义，只用于区分提示文案。 */
    private class DocTooLargeException : Exception()

    private fun patch(key: String, value: JsonElement) {
        val conn = connection() ?: return
        val raw = _state.value.raw ?: return
        if (_state.value.saving) return
        _state.update { it.copy(saving = true, error = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.saveHeartbeat(conn, HeartbeatCodec.patch(raw, key, value))
                }
            }.onSuccess { saved ->
                _state.update {
                    it.copy(
                        raw = saved,
                        config = HeartbeatCodec.parse(saved),
                        saving = false,
                    )
                }
            }.onFailure { e ->
                _state.update { it.copy(saving = false, error = ErrorText.of(e)) }
            }
        }
    }
}
