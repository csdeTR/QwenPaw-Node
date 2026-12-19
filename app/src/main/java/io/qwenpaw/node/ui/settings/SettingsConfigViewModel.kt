package io.qwenpaw.node.ui.settings

import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.EnvCatalogDto
import io.qwenpaw.node.data.model.EnvVarDto
import io.qwenpaw.node.data.model.FileGuardDto
import io.qwenpaw.node.data.model.OffloadPolicyDto
import io.qwenpaw.node.data.model.SandboxStatusDto
import io.qwenpaw.node.data.model.ToolDto
import io.qwenpaw.node.data.model.ToolGuardRuleDto
import io.qwenpaw.node.data.model.TranscriptionProviderDto
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.ErrorText
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.common.ScopedComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.cancel

/** 工具页状态。 */
data class ToolsUiState(
    val tools: List<ToolDto> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val loaded: Boolean = false,
    val bulk: ToolsBulkState = ToolsBulkState(),
)

/**
 * 批量启停的进度与结果。
 *
 * 端点 PATCH /api/tools/{name}/toggle 是取反语义，批量时先按当前列表算出
 * 与目标不一致的工具，再逐个调用；每完成一个就更新 [done] 与成功/失败计数。
 * [finished] 置真后界面显示结果，下一次批量开始时整份重置。
 */
data class ToolsBulkState(
    val running: Boolean = false,
    /** 本次批量想要的最终状态：true 为全部启用。 */
    val target: Boolean = false,
    /** 需要切换的工具数；零表示所有工具已经是目标状态。 */
    val total: Int = 0,
    val done: Int = 0,
    val succeeded: Int = 0,
    val failed: Int = 0,
    val finished: Boolean = false,
)

private const val AUTH_ENABLED_KEY = "QWENPAW_AUTH_ENABLED"

/** 环境变量页状态。`catalog` 用来区分内置变量（只能重置）与只读项。 */
data class EnvsUiState(
    val vars: List<EnvVarDto> = emptyList(),
    val catalog: List<EnvCatalogDto> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val loaded: Boolean = false,
)

/** 后台策略页状态。 */
data class OffloadUiState(
    val action: String = KEEP_FOREGROUND,
    val loading: Boolean = false,
    val error: String? = null,
    val loaded: Boolean = false,
)

/** 运行配置页状态。原始 JSON 必须保留，保存时整份回写。 */
data class RunningConfigUiState(
    val raw: JsonObject? = null,
    val form: RunningConfigForm = RunningConfigForm(),
    val loading: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    val loaded: Boolean = false,
    /** 可选的长期记忆后端；取不到时界面退化为只读展示当前值。 */
    val memoryBackends: List<MemoryBackendOption> = emptyList(),
    val language: String = "",
    val timezone: String = "",
    val projectDir: String = "",
    val envSaving: Boolean = false,
)

data class MemoryBackendOption(val id: String, val label: String)

private fun memoryBackendOption(
    element: kotlinx.serialization.json.JsonElement,
): MemoryBackendOption? {
    return when (element) {
        is kotlinx.serialization.json.JsonPrimitive ->
            element.content.takeIf { it.isNotBlank() }?.let { MemoryBackendOption(it, it) }
        is kotlinx.serialization.json.JsonObject -> {
            fun text(key: String) =
                (element[key] as? kotlinx.serialization.json.JsonPrimitive)?.content
            val id = text("id") ?: text("name") ?: return null
            MemoryBackendOption(id = id, label = text("label") ?: id)
        }
        else -> null
    }
}

/**
 * 一条检测规则在界面上的展示项。
 *
 * 内置规则表来自只读端点，自建规则藏在 `custom_rules` 里；控制台把两者并成一张表，
 * 再按 `disabled_rules` 与 `auto_denied_rules` 标注状态，这里保持一致。
 */
data class ToolGuardRuleItem(
    val rule: ToolGuardRuleDto,
    val builtin: Boolean,
    val enabled: Boolean,
    /** 命中后是否自动拒绝，来自配置里的 `auto_denied_rules`。 */
    val autoDeny: Boolean,
)

/** 扫描告警中的一条问题。字段与 `blocked-history` 的 `findings[]` 一一对应。 */
data class SkillScanFinding(
    val severity: String = "",
    val title: String = "",
    val description: String = "",
    val filePath: String = "",
    val lineNumber: Int? = null,
    val ruleId: String = "",
)

/** 一条技能扫描告警。[index] 是服务端数组下标，删除单条时原样回传。 */
data class SkillScanRecord(
    val index: Int,
    val skillName: String,
    /** `blocked` 或 `warned`；其他值按原样显示。 */
    val action: String,
    /** ISO 8601 字符串，界面用 TimeLabels 转成本地时刻。 */
    val blockedAt: String,
    val maxSeverity: String,
    val contentHash: String = "",
    val findings: List<SkillScanFinding> = emptyList(),
)

/** 白名单条目。`contentHash` 为空表示允许同名技能的任何内容。 */
data class SkillWhitelistEntry(
    val skillName: String,
    val contentHash: String,
    val addedAt: String,
)

/** 安全页状态。四组配置各自保留原始形状，只改开关、模式与多选项。 */
data class SecurityUiState(
    val toolGuard: JsonObject? = null,
    val toolGuardEnabled: Boolean = false,
    /** 只读的内置规则表，用来在每次回写后重新合并展示项。 */
    val builtinRules: List<ToolGuardRuleDto> = emptyList(),
    val rules: List<ToolGuardRuleItem> = emptyList(),
    /** 受保护的工具；空集等价于服务端的 `null`，即使用内置默认集合。 */
    val guardedTools: Set<String> = emptySet(),
    val deniedTools: Set<String> = emptySet(),
    val shellEvasion: Map<String, Boolean> = emptyMap(),
    val fileGuard: FileGuardDto? = null,
    val sandbox: SandboxStatusDto? = null,
    val skillScanner: JsonObject? = null,
    val skillScannerMode: String = SKILL_SCANNER_WARN,
    val skillScannerTimeout: Int = DEFAULT_SKILL_SCAN_TIMEOUT,
    /** 技能扫描拦截历史，原始形状保留给单条删除后的对齐。 */
    val blockedHistory: kotlinx.serialization.json.JsonArray =
        kotlinx.serialization.json.JsonArray(emptyList()),
    val scanRecords: List<SkillScanRecord> = emptyList(),
    val whitelistEntries: List<SkillWhitelistEntry> = emptyList(),
    val loading: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    val loaded: Boolean = false,
)

/**
 * 安全页上需要整份回写的编辑动作。
 *
 * tool-guard 与 skill-scanner 只接受完整对象，因此界面把改动描述成动作，
 * 由 ViewModel 在原始 JSON 上就地替换后整份提交；文件防护的 PUT 允许只提交
 * 改动字段，直接传字段即可。
 */
/** 单条规则启停只改 `disabled_rules`，其余字段原样保留。 */
internal fun applyRuleEnabled(
    raw: JsonObject,
    id: String,
    enabled: Boolean,
): JsonObject {
    val disabled = raw.stringSet("disabled_rules").toMutableSet()
    if (enabled) disabled.remove(id) else disabled.add(id)
    return JsonObject(
        raw + ("disabled_rules" to JsonArray(disabled.sorted().map(::JsonPrimitive))),
    )
}

/** 追加一条自建规则到 `custom_rules`。 */
internal fun appendCustomRule(
    raw: JsonObject,
    id: String,
    patterns: List<String>,
    description: String,
): JsonObject {
    val rules = raw["custom_rules"] as? JsonArray ?: JsonArray(emptyList())
    val rule = JsonObject(
        mapOf(
            "id" to JsonPrimitive(id),
            "patterns" to JsonArray(patterns.map(::JsonPrimitive)),
            "description" to JsonPrimitive(description),
        ),
    )
    return JsonObject(raw + ("custom_rules" to JsonArray(rules + rule)))
}

sealed interface SecurityEdit {
    /** 受保护的工具集合；空集在提交时转成 `null`，表示使用内置默认集合。 */
    data class GuardedTools(val tools: Set<String>) : SecurityEdit
    data class DeniedTools(val tools: Set<String>) : SecurityEdit
    data class ShellEvasion(val key: String, val enabled: Boolean) : SecurityEdit
    data class FileGuardPreview(val enabled: Boolean) : SecurityEdit
    /** 文件防护的完整路径列表。 */
    data class FileGuardPaths(val paths: List<String>) : SecurityEdit
    data class ScanTimeout(val seconds: Int) : SecurityEdit
    /** 单条规则的启停，写入 `disabled_rules`。 */
    data class RuleEnabled(val id: String, val enabled: Boolean) : SecurityEdit
    /** 新增自定义规则，追加到 `custom_rules`。 */
    data class AddCustomRule(
        val id: String,
        val patterns: List<String>,
        val description: String,
    ) : SecurityEdit
}

/** 服务端级设置：Web 控制台语言与上传上限。 */
data class ServerSettingsUiState(
    val language: String = "en",
    val uploadLimitMb: Long? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val loaded: Boolean = false,
)

/** 语音服务端设置：入站音频模式、转写档位、provider 与模型名。 */
data class VoiceServerUiState(
    val audioMode: String = "auto",
    val providerType: String = "disabled",
    val configuredProviderId: String = "",
    val providers: List<TranscriptionProviderDto> = emptyList(),
    val model: String = "",
    val loading: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    val loaded: Boolean = false,
    /** 本地 Whisper 依赖探测；服务端没有该端点时保持 false。 */
    val ffmpegInstalled: Boolean = false,
    val whisperInstalled: Boolean = false,
    val localWhisperAvailable: Boolean = false,
    /** 2.3.1 扩展状态；旧服务端只有前三个布尔量。 */
    val localWhisper: io.qwenpaw.node.data.model.LocalWhisperStatusDto? = null,
    val localWhisperBusy: Boolean = false,
)

internal const val SKILL_SCANNER_BLOCK = "block"
internal const val SKILL_SCANNER_WARN = "warn"
internal const val SKILL_SCANNER_OFF = "off"

/** 技能扫描超时的服务端约束（秒），见 `SkillScannerConfig.timeout`。 */
internal const val SKILL_SCAN_TIMEOUT_MIN = 5
internal const val SKILL_SCAN_TIMEOUT_MAX = 300
internal const val DEFAULT_SKILL_SCAN_TIMEOUT = 30

/**
 * 工具防护可多选的目标工具。
 *
 * 与 Web 控制台使用同一组能力名，而不是 `/api/tools` 返回的清单：
 * 防护规则按能力匹配，工具页的启停状态与这里的选择没有对应关系。
 */
internal val TOOL_GUARD_TOOL_OPTIONS = listOf(
    "execute_shell_command",
    "execute_python_code",
    "browser",
    "desktop_screenshot",
    "view_image",
    "read_file",
    "write_file",
    "edit_file",
    "append_file",
    "view_text_file",
    "write_text_file",
    "send_file_to_user",
)

/** Shell 逃逸检测项，顺序与服务端 `shell_evasion_checks` 的字段一致。 */
internal val SHELL_EVASION_CHECKS = listOf(
    "command_substitution",
    "obfuscated_flags",
    "backslash_escaped_whitespace",
    "backslash_escaped_operators",
    "newlines",
    "comment_quote_desync",
    "quoted_newline",
)

/**
 * 设置页下三张配置表单的状态与动作。
 *
 * 三项都是「小表单」，放在一个对象里而不是三个 ViewModel：它们共用同一个连接，
 * 生命周期也一致（进入设置页时按需拉取）。页面只读状态、调动作，不自己发请求。
 */
class SettingsConfigViewModel(
    private val api: QwenPawApi,
    private val connection: () -> Connection?,
) : ScopedComponent {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _tools = MutableStateFlow(ToolsUiState())
    val tools: StateFlow<ToolsUiState> = _tools.asStateFlow()

    private val _envs = MutableStateFlow(EnvsUiState())
    val envs: StateFlow<EnvsUiState> = _envs.asStateFlow()

    private val _offload = MutableStateFlow(OffloadUiState())
    val offload: StateFlow<OffloadUiState> = _offload.asStateFlow()

    private val _runningConfig = MutableStateFlow(RunningConfigUiState())
    val runningConfig: StateFlow<RunningConfigUiState> = _runningConfig.asStateFlow()

    private val _security = MutableStateFlow(SecurityUiState())
    val security: StateFlow<SecurityUiState> = _security.asStateFlow()

    private val _serverSettings = MutableStateFlow(ServerSettingsUiState())
    val serverSettings: StateFlow<ServerSettingsUiState> = _serverSettings.asStateFlow()

    private val _voice = MutableStateFlow(VoiceServerUiState())
    val voice: StateFlow<VoiceServerUiState> = _voice.asStateFlow()

    // ---------------- 工具 ----------------

    fun loadTools(force: Boolean = false) {
        if (!force && (_tools.value.loaded || _tools.value.loading)) return
        val conn = connection() ?: return
        _tools.update { it.copy(loading = true, error = null) }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.tools(conn) } }
                .onSuccess { list ->
                    // 只换列表、保留批量结果：批量收尾会重拉一次，
                    // 整份替换会把刚算出来的成功与失败数一起抹掉。
                    _tools.update {
                        it.copy(tools = list, loading = false, loaded = true)
                    }
                }
                .onFailure { e ->
                    _tools.update { it.copy(loading = false, loaded = true, error = ErrorText.of(e)) }
                }
        }
    }

    /**
     * 切换启用状态。
     *
     * 端点是「取反」语义且没有请求体，因此结果以服务端返回的对象为准，
     * 不在本地先行翻转——本地点两下会和真实状态错位。
     */
    fun toggleTool(name: String) {
        val conn = connection() ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.toggleTool(conn, name) } }
                .onSuccess { updated -> replaceTool(updated) }
                .onFailure { e -> _tools.update { it.copy(error = ErrorText.of(e)) } }
        }
    }

    /**
     * 全部启用 / 全部禁用。
     *
     * 端点是取反语义，因此先重读一次工具列表，再挑出与 [enabled] 不一致的逐个调用：
     * 已经处于目标状态的一个都不碰。用刚读到的列表而不是缓存，是因为别的设备
     * 或另一处设置可能刚改过开关，拿旧数据算会多打或漏打请求。
     * 串行发送而不用并发：工具最多几十个，逐个来既能给出真实进度，
     * 也不会让服务端在同一时刻处理一批写请求。
     */
    fun setAllTools(enabled: Boolean) {
        if (_tools.value.bulk.running) return
        val conn = connection() ?: return
        _tools.update {
            it.copy(error = null, bulk = ToolsBulkState(running = true, target = enabled))
        }
        scope.launch {
            val fetch = runCatching { withContext(Dispatchers.IO) { api.tools(conn) } }
            val latest = fetch.getOrNull()
            if (latest == null) {
                // 读不到当前状态就不动手：按旧数据猜测只会把开关越改越乱。
                _tools.update {
                    it.copy(
                        bulk = ToolsBulkState(),
                        error = fetch.exceptionOrNull()?.let { e -> ErrorText.of(e) },
                    )
                }
                return@launch
            }
            _tools.update { it.copy(tools = latest, loading = false, loaded = true) }
            val pending = latest.filter { it.enabled != enabled }.map { it.name }
            if (pending.isEmpty()) {
                _tools.update { it.copy(bulk = ToolsBulkState(target = enabled, finished = true)) }
                return@launch
            }
            _tools.update { it.copy(bulk = it.bulk.copy(total = pending.size)) }
            var succeeded = 0
            var failed = 0
            for (name in pending) {
                runCatching { withContext(Dispatchers.IO) { api.toggleTool(conn, name) } }
                    .onSuccess { updated ->
                        succeeded++
                        replaceTool(updated)
                    }
                    .onFailure { failed++ }
                _tools.update {
                    it.copy(
                        bulk = it.bulk.copy(
                            done = succeeded + failed,
                            succeeded = succeeded,
                            failed = failed,
                        ),
                    )
                }
            }
            _tools.update { it.copy(bulk = it.bulk.copy(running = false, finished = true)) }
            // 逐个请求之间可能有别的设备也改过状态，收尾按服务端重新对齐一次。
            loadTools(force = true)
        }
    }

    fun setToolAsync(name: String, enabled: Boolean) {
        val conn = connection() ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.setToolAsync(conn, name, enabled) } }
                .onSuccess { updated -> replaceTool(updated) }
                .onFailure { e -> _tools.update { it.copy(error = ErrorText.of(e)) } }
        }
    }

    /**
     * 保存工具配置。
     *
     * 表单给的是字符串，但服务端的配置值有数字与布尔类型，因此按字段声明的
     * `type` 转回对应 JSON 类型；无法转换时退回字符串，不静默丢值。
     */
    fun saveToolConfig(name: String, values: Map<String, String>) {
        val conn = connection() ?: return
        val fields = _tools.value.tools.firstOrNull { it.name == name }?.configFields.orEmpty()
            .associateBy { it.name }
        val payload = values.mapValues { (key, text) ->
            when (fields[key]?.type) {
                "number" -> text.trim().toDoubleOrNull()?.let { JsonPrimitive(it) } ?: JsonPrimitive(text)
                "boolean" -> JsonPrimitive(text.equals("true", ignoreCase = true))
                else -> JsonPrimitive(text)
            }
        }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.saveToolConfig(conn, name, payload) } }
                .onSuccess {
                    _tools.update { it.copy(error = null) }
                    // 保存后重拉一次：服务端会把密码字段重新打成 `***`，本地缓存的旧值要跟上。
                    loadTools(force = true)
                }
                .onFailure { e -> _tools.update { it.copy(error = ErrorText.of(e)) } }
        }
    }

    private fun replaceTool(updated: ToolDto) {
        _tools.update { s ->
            s.copy(tools = s.tools.map { if (it.name == updated.name) updated else it })
        }
    }

    // ---------------- 环境变量 ----------------

    fun loadEnvs(force: Boolean = false) {
        if (!force && (_envs.value.loaded || _envs.value.loading)) return
        val conn = connection() ?: return
        _envs.update { it.copy(loading = true, error = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val vars = api.envVars(conn)
                    // 规格表拿不到不影响读写，只影响「内置变量只能重置」的判定，
                    // 因此单独兜底，不让它把整页拖成错误态。
                    val catalog = runCatching { api.envCatalog(conn) }.getOrDefault(emptyList())
                    vars to catalog
                }
            }.onSuccess { (vars, catalog) ->
                _envs.value = EnvsUiState(vars = vars, catalog = catalog, loaded = true)
            }.onFailure { e ->
                _envs.update { it.copy(loading = false, loaded = true, error = ErrorText.of(e)) }
            }
        }
    }

    /** 合并保存。PATCH 不删除未提交的项，因此只传改动的那几条。 */
    fun saveEnvs(values: Map<String, String>) {
        val conn = connection() ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.patchEnvVars(conn, values) } }
                .onSuccess { vars -> _envs.update { it.copy(vars = vars, error = null) } }
                .onFailure { e -> _envs.update { it.copy(error = ErrorText.of(e)) } }
        }
    }

    /**
     * 保存 `QWENPAW_AUTH_ENABLED`。
     *
     * 该键不在 catalog 里，PUT 是实测可行的写入路径；PUT 会整体替换，
     * 因此把当前全部变量合并后再提交。空值表示删除。
     */
    fun saveAuthEnabled(value: String) {
        val conn = connection() ?: return
        // 未加载完成时 vars 为空，PUT 会删掉其他变量；此时不保存。
        if (!_envs.value.loaded) return
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    if (value.isBlank()) {
                        api.deleteEnvVar(conn, AUTH_ENABLED_KEY)
                    } else {
                        val current = _envs.value.vars.associate { it.key to it.value }
                        api.putEnvVars(conn, current + (AUTH_ENABLED_KEY to value))
                    }
                }
            }.onSuccess { vars -> _envs.update { it.copy(vars = vars, error = null) } }
                .onFailure { e -> _envs.update { it.copy(error = ErrorText.of(e)) } }
        }
    }

    fun deleteEnv(key: String) {
        val conn = connection() ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.deleteEnvVar(conn, key) } }
                .onSuccess { vars -> _envs.update { it.copy(vars = vars, error = null) } }
                .onFailure { e -> _envs.update { it.copy(error = ErrorText.of(e)) } }
        }
    }

    fun resetEnv(key: String) {
        val conn = connection() ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.resetEnvVar(conn, key) } }
                .onSuccess { vars -> _envs.update { it.copy(vars = vars, error = null) } }
                .onFailure { e -> _envs.update { it.copy(error = ErrorText.of(e)) } }
        }
    }

    // ---------------- 后台策略 ----------------

    fun loadOffload(force: Boolean = false) {
        if (!force && (_offload.value.loaded || _offload.value.loading)) return
        val conn = connection() ?: return
        _offload.update { it.copy(loading = true, error = null) }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.offloadPolicy(conn) } }
                .onSuccess { policy: OffloadPolicyDto ->
                    _offload.value = OffloadUiState(action = policy.defaultAction, loaded = true)
                }
                .onFailure { e ->
                    _offload.update { it.copy(loading = false, loaded = true, error = ErrorText.of(e)) }
                }
        }
    }

    fun setOffload(action: String) {
        val conn = connection() ?: return
        _offload.update { it.copy(action = action, loading = true, error = null) }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.setOffloadPolicy(conn, action) } }
                .onSuccess { policy ->
                    _offload.value = OffloadUiState(action = policy.defaultAction, loaded = true)
                }
                .onFailure { e ->
                    // 写失败要把开关拨回去，否则界面显示的是未生效的值。
                    _offload.update { it.copy(loading = false, error = ErrorText.of(e)) }
                    loadOffload(force = true)
                }
        }
    }

    // ---------------- 运行配置 ----------------

    fun loadRunningConfig(force: Boolean = false) {
        if (!force && (_runningConfig.value.loaded || _runningConfig.value.loading)) return
        val conn = connection() ?: return
        _runningConfig.update { it.copy(loading = true, error = null, notice = null) }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.runningConfig(conn) } }
                .onSuccess { raw ->
                    val backends = runCatching {
                        withContext(Dispatchers.IO) { api.memoryBackends(conn) }
                    }.getOrNull()?.mapNotNull(::memoryBackendOption).orEmpty()
                    val language = runCatching {
                        withContext(Dispatchers.IO) { api.workspaceLanguage(conn) }
                    }.getOrDefault("")
                    val timezone = runCatching {
                        withContext(Dispatchers.IO) { api.userTimezone(conn) }
                    }.getOrNull().orEmpty()
                    val projectDir = runCatching {
                        withContext(Dispatchers.IO) { api.projectDirectory(conn) }
                    }.getOrNull()?.path.orEmpty()
                    _runningConfig.value = RunningConfigUiState(
                        raw = raw,
                        form = RunningConfigEdit.fromJson(raw),
                        loaded = true,
                        memoryBackends = backends,
                        language = language,
                        timezone = timezone,
                        projectDir = projectDir,
                    )
                }
                .onFailure { e ->
                    _runningConfig.update {
                        it.copy(loading = false, loaded = true, error = ErrorText.of(e))
                    }
                }
        }
    }

    fun saveRunningConfig(form: RunningConfigForm, onResult: (Boolean) -> Unit = {}) {
        val current = _runningConfig.value
        if (current.raw == null) {
            onResult(false)
            return
        }
        if (form == current.form) {
            _runningConfig.update { it.copy(error = null) }
            onResult(true)
            return
        }
        RunningConfigEdit.validate(form, current.form)?.let { message ->
            _runningConfig.update { it.copy(error = message, notice = null) }
            onResult(false)
            return
        }
        val conn = connection()
        if (conn == null) {
            onResult(false)
            return
        }
        val raw = current.raw
        _runningConfig.update { it.copy(saving = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.saveRunningConfig(conn, RunningConfigEdit.apply(raw, form, current.form))
                }
            }.onSuccess { saved ->
                _runningConfig.value = RunningConfigUiState(
                    raw = saved,
                    form = RunningConfigEdit.fromJson(saved),
                    loaded = true,
                    notice = Texts.get(R.string.cfgvm_saved),
                )
                onResult(true)
            }.onFailure { e ->
                _runningConfig.update {
                    it.copy(saving = false, error = ErrorText.of(e))
                }
                onResult(false)
            }
        }
    }

    fun dismissRunningNotice() {
        _runningConfig.update { it.copy(notice = null, error = null) }
    }

    fun saveWorkspaceLanguage(language: String) {
        saveRunningEnv({ api.setWorkspaceLanguage(it, language); Unit }) {
            it.copy(language = language)
        }
    }

    fun saveUserTimezone(timezone: String) {
        saveRunningEnv({ api.setUserTimezone(it, timezone); Unit }) {
            it.copy(timezone = timezone)
        }
    }

    fun saveProjectDirectory(path: String) {
        val target = path.trim().ifBlank { null }
        saveRunningEnv({ api.setProjectDirectory(it, target); Unit }) {
            it.copy(projectDir = target.orEmpty())
        }
    }

    private fun saveRunningEnv(
        request: suspend (io.qwenpaw.node.data.remote.Connection) -> Unit,
        apply: (RunningConfigUiState) -> RunningConfigUiState,
    ) {
        val conn = connection() ?: return
        _runningConfig.update { it.copy(envSaving = true, error = null, notice = null) }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { request(conn) } }
                .onSuccess {
                    _runningConfig.update {
                        apply(it).copy(envSaving = false, notice = Texts.get(R.string.cfgvm_saved))
                    }
                }
                .onFailure { e ->
                    _runningConfig.update { it.copy(envSaving = false, error = ErrorText.of(e)) }
                }
        }
    }

    // ---------------- 安全 ----------------

    fun loadSecurity(force: Boolean = false) {
        if (!force && (_security.value.loaded || _security.value.loading)) return
        val conn = connection() ?: return
        _security.update { it.copy(loading = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val toolGuard = api.toolGuard(conn)
                    // 规则表拿不到不影响开关；单独兜底，避免整页变成错误态。
                    val rules = runCatching { api.toolGuardBuiltinRules(conn) }
                        .getOrDefault(emptyList<io.qwenpaw.node.data.model.ToolGuardRuleDto>())
                    SecuritySnapshot(
                        toolGuard = toolGuard,
                        rules = rules,
                        fileGuard = api.fileGuard(conn),
                        sandbox = api.sandboxStatus(conn),
                        skillScanner = api.skillScanner(conn),
                        blockedHistory = runCatching { api.blockedSkillHistory(conn) }
                            .getOrDefault(kotlinx.serialization.json.JsonArray(emptyList())),
                    )
                }
            }.onSuccess { snap ->
                _security.value = SecurityUiState(
                    builtinRules = snap.rules,
                    fileGuard = snap.fileGuard,
                    sandbox = snap.sandbox,
                    blockedHistory = snap.blockedHistory,
                    scanRecords = parseScanRecords(snap.blockedHistory),
                    loaded = true,
                ).withToolGuard(snap.toolGuard)
                    .withSkillScanner(snap.skillScanner)
            }.onFailure { e ->
                // 失败不标记 loaded：离开再进入或点重试时会重新拉取。
                _security.update {
                    it.copy(loading = false, loaded = false, error = ErrorText.of(e))
                }
            }
        }
    }

    fun saveToolGuardEnabled(enabled: Boolean) {
        val conn = connection() ?: return
        val raw = _security.value.toolGuard ?: return
        _security.update { it.copy(saving = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.saveToolGuard(conn, raw.with("enabled", JsonPrimitive(enabled)))
                }
            }.onSuccess { saved ->
                _security.update {
                    it.withToolGuard(saved).copy(
                        saving = false,
                        notice = if (enabled) {
                            Texts.get(R.string.cfgvm_tool_guard_on)
                        } else {
                            Texts.get(R.string.cfgvm_tool_guard_off)
                        },
                    )
                }
            }.onFailure { e ->
                _security.update { it.copy(saving = false, error = ErrorText.of(e)) }
            }
        }
    }

    fun saveFileGuardEnabled(enabled: Boolean) {
        val conn = connection() ?: return
        _security.update { it.copy(saving = true, error = null, notice = null) }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.setFileGuardEnabled(conn, enabled) } }
                .onSuccess { guard ->
                    _security.update {
                        it.copy(
                            fileGuard = guard,
                            saving = false,
                            notice = if (enabled) {
                                Texts.get(R.string.cfgvm_file_guard_on)
                            } else {
                                Texts.get(R.string.cfgvm_file_guard_off)
                            },
                        )
                    }
                }
                .onFailure { e ->
                    _security.update { it.copy(saving = false, error = ErrorText.of(e)) }
                }
        }
    }

    fun saveSandboxEnabled(enabled: Boolean) {
        val conn = connection() ?: return
        _security.update { it.copy(saving = true, error = null, notice = null) }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.setSandboxEnabled(conn, enabled) } }
                .onSuccess { status ->
                    _security.update {
                        it.copy(
                            sandbox = status,
                            saving = false,
                            notice = if (enabled) {
                                Texts.get(R.string.cfgvm_sandbox_on)
                            } else {
                                Texts.get(R.string.cfgvm_sandbox_off)
                            },
                        )
                    }
                }
                .onFailure { e ->
                    _security.update { it.copy(saving = false, error = ErrorText.of(e)) }
                }
        }
    }

    fun saveSkillScannerMode(mode: String) {
        val conn = connection() ?: return
        val raw = _security.value.skillScanner ?: return
        _security.update { it.copy(saving = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.saveSkillScanner(conn, raw.with("mode", JsonPrimitive(mode)))
                }
            }.onSuccess { saved ->
                _security.update {
                    it.withSkillScanner(saved).copy(
                        saving = false,
                        notice = Texts.get(R.string.cfgvm_skill_scanner_updated),
                    )
                }
            }.onFailure { e ->
                _security.update { it.copy(saving = false, error = ErrorText.of(e)) }
            }
        }
    }

    /**
     * 应用一条安全页编辑。
     *
     * tool-guard 与 skill-scanner 的 PUT 是整份替换，因此一律在最近一次读取的
     * 原始 JSON 上改一个键再提交；只发改动字段会把其余配置重置成默认值。
     */
    fun applySecurityEdit(edit: SecurityEdit) {
        when (edit) {
            is SecurityEdit.GuardedTools -> writeToolGuard { raw ->
                raw.with(
                    "guarded_tools",
                    if (edit.tools.isEmpty()) {
                        JsonNull
                    } else {
                        JsonArray(edit.tools.sorted().map(::JsonPrimitive))
                    },
                )
            }
            is SecurityEdit.DeniedTools -> writeToolGuard { raw ->
                raw.with("denied_tools", JsonArray(edit.tools.sorted().map(::JsonPrimitive)))
            }
            is SecurityEdit.ShellEvasion -> writeToolGuard { raw ->
                val checks = raw["shell_evasion_checks"] as? JsonObject ?: JsonObject(emptyMap())
                raw.with(
                    "shell_evasion_checks",
                    JsonObject(checks + (edit.key to JsonPrimitive(edit.enabled))),
                )
            }
            is SecurityEdit.FileGuardPreview -> saveFileGuard(
                allowPreviewOutsideWorkspace = edit.enabled,
            )
            is SecurityEdit.FileGuardPaths -> saveFileGuard(paths = edit.paths)
            is SecurityEdit.ScanTimeout -> saveSkillScannerTimeout(edit.seconds)
            is SecurityEdit.RuleEnabled -> writeToolGuard { raw ->
                applyRuleEnabled(raw, edit.id, edit.enabled)
            }
            is SecurityEdit.AddCustomRule -> writeToolGuard { raw ->
                appendCustomRule(raw, edit.id, edit.patterns, edit.description)
            }
        }
    }

    private fun writeToolGuard(transform: (JsonObject) -> JsonObject) {
        val raw = _security.value.toolGuard ?: return
        val conn = connection() ?: return
        _security.update { it.copy(saving = true, error = null, notice = null) }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.saveToolGuard(conn, transform(raw)) } }
                .onSuccess { saved ->
                    _security.update {
                        it.withToolGuard(saved).copy(
                            saving = false,
                            notice = Texts.get(R.string.cfgvm_saved),
                        )
                    }
                }
                .onFailure { e ->
                    _security.update { it.copy(saving = false, error = ErrorText.of(e)) }
                }
        }
    }

    /**
     * 文件防护的部分写入。
     *
     * 端点允许只提交改动的字段，未提交的项由服务端保持原值；新增路径与切换预览
     * 都走这里，成功文案由调用方指定，默认回到通用的「已保存」。
     */
    private fun saveFileGuard(
        enabled: Boolean? = null,
        paths: List<String>? = null,
        allowPreviewOutsideWorkspace: Boolean? = null,
        successText: String? = null,
    ) {
        val conn = connection() ?: return
        _security.update { it.copy(saving = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.updateFileGuard(
                        conn = conn,
                        enabled = enabled,
                        paths = paths,
                        allowPreviewOutsideWorkspace = allowPreviewOutsideWorkspace,
                    )
                }
            }.onSuccess { guard ->
                _security.update {
                    it.copy(
                        fileGuard = guard,
                        saving = false,
                        notice = successText ?: Texts.get(R.string.cfgvm_saved),
                    )
                }
            }.onFailure { e ->
                _security.update { it.copy(saving = false, error = ErrorText.of(e)) }
            }
        }
    }

    /** 添加一条受保护路径；重复与空值只在本地拦下，规范化交给服务端。 */
    fun addFileGuardPath(path: String) {
        val trimmed = path.trim()
        if (trimmed.isEmpty()) return
        val current = _security.value.fileGuard?.paths.orEmpty()
        if (current.any { it == trimmed }) {
            _security.update {
                it.copy(notice = Texts.get(R.string.security_file_guard_path_duplicate))
            }
            return
        }
        saveFileGuard(
            paths = current + trimmed,
            successText = Texts.get(R.string.security_file_guard_path_added),
        )
    }

    fun removeFileGuardPath(path: String) {
        val current = _security.value.fileGuard?.paths.orEmpty()
        saveFileGuard(
            paths = current.filterNot { it == path },
            successText = Texts.get(R.string.security_file_guard_path_removed),
        )
    }

    /**
     * 扫描超时。服务端约束为 5–300 秒，越界时直接提示而不发请求：
     * Pydantic 会以 422 拒绝，错误信息对用户没有意义。
     */
    fun saveSkillScannerTimeout(seconds: Int) {
        if (seconds < SKILL_SCAN_TIMEOUT_MIN || seconds > SKILL_SCAN_TIMEOUT_MAX) {
            _security.update {
                it.copy(error = Texts.get(R.string.security_scanner_timeout_invalid))
            }
            return
        }
        val raw = _security.value.skillScanner ?: return
        val conn = connection() ?: return
        _security.update { it.copy(saving = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.saveSkillScanner(conn, raw.with("timeout", JsonPrimitive(seconds)))
                }
            }.onSuccess { saved ->
                _security.update {
                    it.withSkillScanner(saved).copy(
                        saving = false,
                        notice = Texts.get(R.string.security_scanner_timeout_saved),
                    )
                }
            }.onFailure { e ->
                _security.update { it.copy(saving = false, error = ErrorText.of(e)) }
            }
        }
    }

    fun dismissSecurityNotice() {
        _security.update { it.copy(notice = null, error = null) }
    }

    fun clearBlockedSkillHistory() {
        val conn = connection() ?: return
        _security.update { it.copy(saving = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.clearBlockedSkillHistory(conn) }
            }.onSuccess {
                _security.update {
                    it.copy(
                        blockedHistory = kotlinx.serialization.json.JsonArray(emptyList()),
                        scanRecords = emptyList(),
                        saving = false,
                        notice = Texts.get(R.string.security_scanner_history_cleared),
                    )
                }
            }.onFailure { e ->
                _security.update { it.copy(saving = false, error = ErrorText.of(e)) }
            }
        }
    }

    fun removeBlockedSkillEntry(index: Int) {
        val conn = connection() ?: return
        _security.update { it.copy(saving = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.removeBlockedSkillEntry(conn, index) }
            }.onSuccess {
                val history = _security.value.blockedHistory
                    .filterIndexed { i, _ -> i != index }
                _security.update {
                    it.copy(
                        blockedHistory = kotlinx.serialization.json.JsonArray(history),
                        // 服务端按下标删除，本地同样按下标过滤，剩下的条目下标与
                        // 服务端仍一一对应，不必为此多打一次请求。
                        scanRecords = it.scanRecords.filterNot { record -> record.index == index }
                            .map { record ->
                                if (record.index > index) record.copy(index = record.index - 1)
                                else record
                            },
                        saving = false,
                        notice = Texts.get(R.string.security_scanner_entry_deleted),
                    )
                }
            }.onFailure { e ->
                _security.update { it.copy(saving = false, error = ErrorText.of(e)) }
            }
        }
    }

    /**
     * 把一条告警对应的技能加入白名单。
     *
     * 原型在加入后会把该条告警从列表移除；服务端不会自动删除历史，
     * 因此这里显式删除同一个下标，再重新读取扫描器配置与历史，
     * 保证本地下标与刷新后的服务端一致。
     */
    fun addSkillWhitelist(record: SkillScanRecord) {
        val conn = connection() ?: return
        val name = record.skillName.trim()
        if (name.isEmpty()) return
        _security.update { it.copy(saving = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.addSkillWhitelist(conn, name, record.contentHash)
                    // 删除失败不阻断白名单成功；刷新后的历史会如实反映结果。
                    runCatching { api.removeBlockedSkillEntry(conn, record.index) }
                    val scanner = runCatching { api.skillScanner(conn) }.getOrNull()
                    val history = runCatching { api.blockedSkillHistory(conn) }.getOrNull()
                    scanner to history
                }
            }.onSuccess { (scanner, history) ->
                _security.update { current ->
                    val next = if (scanner != null) {
                        current.withSkillScanner(scanner)
                    } else {
                        current
                    }
                    next.copy(
                        blockedHistory = history ?: current.blockedHistory,
                        scanRecords = history?.let(::parseScanRecords) ?: current.scanRecords,
                        saving = false,
                        notice = Texts.get(R.string.security_scanner_whitelist_added, name),
                    )
                }
            }.onFailure { e ->
                _security.update { it.copy(saving = false, error = ErrorText.of(e)) }
            }
        }
    }

    fun removeSkillWhitelist(name: String) {
        val conn = connection() ?: return
        _security.update { it.copy(saving = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.removeSkillWhitelist(conn, name) }
            }.onSuccess {
                val scanner = runCatching {
                    withContext(Dispatchers.IO) { api.skillScanner(conn) }
                }.getOrDefault(_security.value.skillScanner ?: JsonObject(emptyMap()))
                _security.update {
                    it.withSkillScanner(scanner).copy(
                        saving = false,
                        notice = Texts.get(R.string.security_scanner_whitelist_removed, name),
                    )
                }
            }.onFailure { e ->
                _security.update { it.copy(saving = false, error = ErrorText.of(e)) }
            }
        }
    }

    // ---------------- 语音（服务端） ----------------

    /**
     * 入站音频模式、转写档位、provider 与模型名。
     *
     * 读取四项彼此独立；任一项失败就整块显示错误，避免用户以为另外几项保存成功。
     */
    fun loadVoiceSettings(force: Boolean = false) {
        if (!force && (_voice.value.loaded || _voice.value.loading)) return
        val conn = connection() ?: return
        _voice.update { it.copy(loading = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val audio = api.audioMode(conn)
                    val type = api.transcriptionProviderType(conn)
                    val providers = api.transcriptionProviders(conn)
                    val model = api.transcriptionModel(conn)
                    val local = runCatching { api.localWhisperStatus(conn) }.getOrNull()
                    VoiceSnapshot(audio.audioMode, type.providerType, providers, model.model, local)
                }
            }.onSuccess { snap ->
                _voice.value = VoiceServerUiState(
                    audioMode = snap.audioMode,
                    providerType = snap.providerType,
                    configuredProviderId = snap.providers.configuredProviderId,
                    providers = snap.providers.providers,
                    model = snap.model,
                    loaded = true,
                    ffmpegInstalled = snap.localWhisper?.ffmpegInstalled == true,
                    whisperInstalled = snap.localWhisper?.whisperInstalled == true,
                    localWhisperAvailable = snap.localWhisper?.available == true,
                    localWhisper = snap.localWhisper,
                )
            }.onFailure { e ->
                _voice.update { it.copy(loading = false, loaded = true, error = ErrorText.of(e)) }
            }
        }
    }

    /** 安装/修复本地 Whisper 插件，并在服务端准备期间轮询状态。 */
    fun installLocalWhisper() {
        val conn = connection() ?: return
        if (_voice.value.localWhisperBusy) return
        _voice.update { it.copy(localWhisperBusy = true, error = null, notice = null) }
        scope.launch {
            val started = runCatching {
                withContext(Dispatchers.IO) { api.installLocalWhisper(conn) }
            }
            started.onFailure { e ->
                _voice.update { it.copy(localWhisperBusy = false, error = ErrorText.of(e)) }
                return@launch
            }
            var status = started.getOrNull()
            _applyLocalWhisper(status)
            var attempts = 0
            while (status?.state == "installing" && attempts < 90) {
                delay(2_000)
                attempts++
                status = runCatching {
                    withContext(Dispatchers.IO) { api.localWhisperStatus(conn) }
                }.getOrNull() ?: status
                _applyLocalWhisper(status)
            }
            _voice.update { it.copy(localWhisperBusy = false) }
        }
    }

    /** 启用已安装的本地 Whisper 插件并刷新状态。 */
    fun enableLocalWhisper() {
        val conn = connection() ?: return
        if (_voice.value.localWhisperBusy) return
        _voice.update { it.copy(localWhisperBusy = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.setPluginEnabled(conn, "local-whisper", true) }
            }.onFailure { e ->
                _voice.update { it.copy(localWhisperBusy = false, error = ErrorText.of(e)) }
                return@launch
            }
            val status = runCatching {
                withContext(Dispatchers.IO) { api.localWhisperStatus(conn) }
            }.getOrNull()
            _applyLocalWhisper(status)
            _voice.update { it.copy(localWhisperBusy = false) }
        }
    }

    /** 只刷新本地 Whisper 状态，不重载整页其余语音设置。 */
    fun refreshLocalWhisper() {
        val conn = connection() ?: return
        if (_voice.value.localWhisperBusy) return
        _voice.update { it.copy(localWhisperBusy = true, error = null) }
        scope.launch {
            val status = runCatching {
                withContext(Dispatchers.IO) { api.localWhisperStatus(conn) }
            }
            status.onFailure { e ->
                _voice.update { it.copy(localWhisperBusy = false, error = ErrorText.of(e)) }
            }
            status.onSuccess { _applyLocalWhisper(it) }
            _voice.update { it.copy(localWhisperBusy = false) }
        }
    }

    private fun _applyLocalWhisper(status: io.qwenpaw.node.data.model.LocalWhisperStatusDto?) {
        if (status == null) return
        _voice.update {
            it.copy(
                ffmpegInstalled = status.ffmpegInstalled,
                whisperInstalled = status.whisperInstalled,
                localWhisperAvailable = status.available,
                localWhisper = status,
            )
        }
    }

    fun setAudioMode(mode: String) {
        val conn = connection() ?: return
        _voice.update { it.copy(saving = true, error = null, notice = null) }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.setAudioMode(conn, mode) } }
                .onSuccess { saved ->
                    _voice.update { it.copy(audioMode = saved.audioMode, saving = false) }
                }
                .onFailure { e -> _voice.update { it.copy(saving = false, error = ErrorText.of(e)) } }
        }
    }

    fun setTranscriptionProviderType(type: String) {
        val conn = connection() ?: return
        _voice.update { it.copy(saving = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.setTranscriptionProviderType(conn, type) }
            }.onSuccess { saved ->
                _voice.update { it.copy(providerType = saved.providerType, saving = false) }
            }.onFailure { e ->
                _voice.update { it.copy(saving = false, error = ErrorText.of(e)) }
            }
        }
    }

    fun setTranscriptionProvider(providerId: String) {
        val conn = connection() ?: return
        _voice.update { it.copy(saving = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.setTranscriptionProvider(conn, providerId) }
            }.onSuccess {
                _voice.update { it.copy(configuredProviderId = providerId, saving = false) }
            }.onFailure { e ->
                _voice.update { it.copy(saving = false, error = ErrorText.of(e)) }
            }
        }
    }

    fun setTranscriptionModel(model: String) {
        val conn = connection() ?: return
        _voice.update { it.copy(saving = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.setTranscriptionModel(conn, model) }
            }.onSuccess { saved ->
                _voice.update { it.copy(model = saved.model, saving = false) }
            }.onFailure { e ->
                _voice.update { it.copy(saving = false, error = ErrorText.of(e)) }
            }
        }
    }

    // ---------------- 服务端设置（语言 / 上传上限） ----------------

    fun loadServerSettings(force: Boolean = false) {
        if (!force && (_serverSettings.value.loaded || _serverSettings.value.loading)) return
        val conn = connection() ?: return
        _serverSettings.update { it.copy(loading = true, error = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val language = api.serverLanguage(conn)
                    // 上传上限可能为 null（不限制），与「取不到」共用同一个返回值，
                    // 因此单独取一次并记录成功标志。
                    val limit = api.workspaceUploadLimit(conn)
                    language to limit
                }
            }.onSuccess { (language, limit) ->
                _serverSettings.value = ServerSettingsUiState(
                    language = language,
                    uploadLimitMb = limit,
                    loaded = true,
                )
            }.onFailure { e ->
                _serverSettings.update { it.copy(loading = false, loaded = true, error = ErrorText.of(e)) }
            }
        }
    }

    fun setServerLanguage(language: String) {
        val conn = connection() ?: return
        _serverSettings.update { it.copy(loading = true, error = null) }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.setServerLanguage(conn, language) } }
                .onSuccess { saved ->
                    _serverSettings.update { it.copy(language = saved, loading = false) }
                }
                .onFailure { e ->
                    _serverSettings.update { it.copy(loading = false, error = ErrorText.of(e)) }
                }
        }
    }

    private data class SecuritySnapshot(
        val toolGuard: JsonObject,
        val rules: List<ToolGuardRuleDto>,
        val fileGuard: FileGuardDto,
        val sandbox: SandboxStatusDto,
        val skillScanner: JsonObject,
        val blockedHistory: kotlinx.serialization.json.JsonArray,
    )

    private data class VoiceSnapshot(
        val audioMode: String,
        val providerType: String,
        val providers: io.qwenpaw.node.data.model.TranscriptionProvidersDto,
        val model: String,
        val localWhisper: io.qwenpaw.node.data.model.LocalWhisperStatusDto? = null,
    )

    private fun SecurityUiState.withToolGuard(raw: JsonObject): SecurityUiState = copy(
        toolGuard = raw,
        toolGuardEnabled = raw["enabled"]?.jsonPrimitive?.booleanOrNull ?: true,
        guardedTools = raw.stringSet("guarded_tools"),
        deniedTools = raw.stringSet("denied_tools"),
        shellEvasion = raw.shellEvasionChecks(),
        rules = mergedRuleItems(raw, builtinRules),
    )

    private fun SecurityUiState.withSkillScanner(raw: JsonObject): SecurityUiState = copy(
        skillScanner = raw,
        skillScannerMode = raw["mode"]?.jsonPrimitive?.contentOrNull ?: SKILL_SCANNER_WARN,
        skillScannerTimeout = raw["timeout"]?.jsonPrimitive?.intOrNull
            ?: DEFAULT_SKILL_SCAN_TIMEOUT,
        whitelistEntries = parseWhitelist(raw),
    )

    private fun JsonObject.with(key: String, value: JsonElement): JsonObject =
        JsonObject(this + (key to value))

    /** 换实例或换智能体后清空，下次进入重新拉取。 */
    fun clear() {
        _tools.value = ToolsUiState()
        _envs.value = EnvsUiState()
        _offload.value = OffloadUiState()
        _runningConfig.value = RunningConfigUiState()
        _security.value = SecurityUiState()
        _serverSettings.value = ServerSettingsUiState()
        _voice.value = VoiceServerUiState()
    }

    override fun close() {
        clear()
        scope.cancel()
    }
}

private val securityJson = kotlinx.serialization.json.Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

/** 解析安全配置里的字符串数组；`null`、缺失与非数组一律按空集处理。 */
private fun JsonObject.stringSet(key: String): Set<String> {
    val element = this[key] ?: return emptySet()
    if (element is kotlinx.serialization.json.JsonNull) return emptySet()
    return runCatching {
        element.jsonArray
            .mapNotNull { it.jsonPrimitive.contentOrNull?.takeIf(String::isNotBlank) }
            .toSet()
    }.getOrDefault(emptySet())
}

private fun JsonObject.shellEvasionChecks(): Map<String, Boolean> {
    val checks = this["shell_evasion_checks"] as? JsonObject ?: return emptyMap()
    return checks.mapNotNull { (key, value) ->
        value.jsonPrimitive.booleanOrNull?.let { key to it }
    }.toMap()
}

/**
 * 合并内置规则与自建规则。
 *
 * 顺序保持内置在前、自建在后；`disabled_rules` 与 `auto_denied_rules` 都按规则 ID
 * 生效，与规则来源无关，因此对两类规则一视同仁。
 */
private fun mergedRuleItems(
    raw: JsonObject,
    builtin: List<ToolGuardRuleDto>,
): List<ToolGuardRuleItem> {
    val disabled = raw.stringSet("disabled_rules")
    val autoDeny = raw.stringSet("auto_denied_rules")
    val custom = runCatching {
        (raw["custom_rules"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { element ->
            runCatching {
                securityJson.decodeFromJsonElement(ToolGuardRuleDto.serializer(), element)
            }.getOrNull()
        }.orEmpty()
    }.getOrDefault(emptyList())

    fun item(rule: ToolGuardRuleDto, isBuiltin: Boolean) = ToolGuardRuleItem(
        rule = rule,
        builtin = isBuiltin,
        enabled = rule.id !in disabled,
        autoDeny = rule.id in autoDeny,
    )
    return builtin.map { item(it, true) } + custom.map { item(it, false) }
}

internal fun parseScanRecords(
    history: kotlinx.serialization.json.JsonArray,
): List<SkillScanRecord> = history.mapIndexedNotNull { index, element ->
    val obj = element as? JsonObject ?: return@mapIndexedNotNull null
    SkillScanRecord(
        index = index,
        skillName = obj.text("skill_name"),
        action = obj.text("action").ifBlank { "blocked" },
        blockedAt = obj.text("blocked_at"),
        maxSeverity = obj.text("max_severity"),
        contentHash = obj.text("content_hash"),
        findings = parseFindings(obj),
    )
}

private fun parseFindings(obj: JsonObject): List<SkillScanFinding> =
    (obj["findings"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { element ->
        val finding = element as? JsonObject ?: return@mapNotNull null
        SkillScanFinding(
            severity = finding.text("severity"),
            title = finding.text("title"),
            description = finding.text("description"),
            filePath = finding.text("file_path"),
            lineNumber = finding["line_number"]?.jsonPrimitive?.intOrNull,
            ruleId = finding.text("rule_id"),
        )
    }.orEmpty()

internal fun parseWhitelist(scanner: JsonObject): List<SkillWhitelistEntry> =
    (scanner["whitelist"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        val name = obj.text("skill_name")
        if (name.isBlank()) {
            null
        } else {
            SkillWhitelistEntry(
                skillName = name,
                contentHash = obj.text("content_hash"),
                addedAt = obj.text("added_at"),
            )
        }
    }.orEmpty()

private fun JsonObject.text(key: String): String =
    this[key]?.jsonPrimitive?.contentOrNull.orEmpty()
