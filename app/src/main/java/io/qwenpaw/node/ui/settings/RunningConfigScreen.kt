package io.qwenpaw.node.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.ActiveModelDto
import io.qwenpaw.node.ui.design.qwenSheetMaxHeight
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenTabs
import io.qwenpaw.node.ui.design.QwenTextAction
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.chat.APPROVAL_OPTIONS
import io.qwenpaw.node.ui.chat.approvalVisual
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.theme.QwenIcons
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

/**
 * 运行配置。
 *
 * 页签对齐上游控制台：ReAct 智能体、LLM 自动重试、LLM 并发限流、
 * 智能体 Loop（入口与说明）、工具执行级别（治理策略，只读说明）。
 * 服务端要求 PUT 提交完整对象，因此只改界面上出现的字段，其余原样回写。
 */
@Composable
fun RunningConfigScreen(
    state: RunningConfigUiState,
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit,
    onSave: (RunningConfigForm) -> Unit,
    onDismissNotice: () -> Unit,
    agentExtras: AgentExtrasUiState = AgentExtrasUiState(),
    onLoadAgentExtras: () -> Unit = {},
    onLoopCreate: () -> Unit = {},
    onLoopEdit: (String) -> Unit = {},
    onLoopDuplicate: (String) -> Unit = {},
    onLoopDelete: (String) -> Unit = {},
    onLoopDraft: (String) -> Unit = {},
    onLoopSave: () -> Unit = {},
    onLoopClose: () -> Unit = {},
    onSaveLanguage: (String) -> Unit = {},
    onSaveTimezone: (String) -> Unit = {},
    onSaveProjectDir: (String) -> Unit = {},
    memoryStatus: kotlinx.serialization.json.JsonObject? = null,
    memoryRuntime: kotlinx.serialization.json.JsonObject? = null,
    memoryBusy: Boolean = false,
    memoryError: String? = null,
    memoryNotice: String? = null,
    embeddingTestResult: String? = null,
    onLoadMemory: () -> Unit = {},
    onTestEmbedding: () -> Unit = {},
    onReindexMemory: (String) -> Unit = {},
    onUndoMemoryReindex: () -> Unit = {},
    onDismissMemory: () -> Unit = {},
    onOpenAgentModels: (() -> Unit)? = null,
    onSetCodingEnabled: (Boolean) -> Unit = {},
    /** 主模型、思考强度、子智能体、决策与备用的摘要，来自 ModelDefaults。 */
    modelRows: List<Pair<String, String>> = emptyList(),
    fallbackEnabled: Boolean = false,
    onFallbackEnabled: (Boolean) -> Unit = {},
    initialTab: String = RunningTab.WORKSPACE.key,
    modelDefaults: ModelDefaultsUiState = ModelDefaultsUiState(),
    onEnsureModels: () -> Unit = {},
    onSetAgentPrimary: (String, String) -> Unit = { _, _ -> },
    onClearAgentPrimary: () -> Unit = {},
    onSetAgentDecision: (String?, String?) -> Unit = { _, _ -> },
    onSetAgentSubagent: (String?, String?) -> Unit = { _, _ -> },
    onSetAgentFallback: (String?, String?) -> Unit = { _, _ -> },
    onSetThinkingLevel: (String) -> Unit = {},
    onSaveModels: () -> Unit = {},
    advisorEnabled: Boolean = false,
    onSaveAdvisorEnabled: (Boolean) -> Unit = {},
    projectOptions: List<Pair<String, String>> = emptyList(),
    onLoadProjects: () -> Unit = {},
    memoryBackends: List<MemoryBackendOption> = emptyList(),
) {
    val baseline = remember(state.raw) { state.form }
    var form by remember(state.raw) { mutableStateOf(state.form) }
    var envLanguage by remember(state.language) { mutableStateOf(state.language) }
    var envTimezone by remember(state.timezone) { mutableStateOf(state.timezone) }
    var envProjectDir by remember(state.projectDir) { mutableStateOf(state.projectDir) }
    var codingDraft by remember(agentExtras.codingEnabled) {
        mutableStateOf(agentExtras.codingEnabled)
    }
    var fallbackDraft by remember(modelDefaults.fallbackEnabled) {
        mutableStateOf(modelDefaults.fallbackEnabled)
    }
    var advisorDraft by remember(advisorEnabled) { mutableStateOf(advisorEnabled) }
    var sheet by remember { mutableStateOf<RunSheet?>(null) }
    var customLoopOpen by remember { mutableStateOf(false) }
    var customEditId by remember { mutableStateOf<String?>(null) }
    var customEditJson by remember {
        mutableStateOf<kotlinx.serialization.json.JsonObject?>(null)
    }
    var memoryOverview by remember { mutableStateOf<String?>(null) }
    val dirty = form != baseline ||
        envLanguage != state.language ||
        envTimezone != state.timezone ||
        envProjectDir != state.projectDir ||
        codingDraft != agentExtras.codingEnabled ||
        fallbackDraft != modelDefaults.fallbackEnabled ||
        advisorDraft != advisorEnabled
    var approvalMenu by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(initialTab) }

    LaunchedEffect(Unit) {
        onEnsureLoaded()
        onLoadAgentExtras()
        onEnsureModels()
        onLoadProjects()
    }
    LaunchedEffect(tab) {
        if (tab == RunningTab.MEMORY.key) onLoadMemory()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = pageContentInsets(),
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.runconfig_title),
                onBack = onBack,
                action = stringResource(
                    if (dirty) R.string.runconfig_save_dirty else R.string.action_save,
                ),
                busy = state.saving,
                onAction = {
                    if (envLanguage != state.language) onSaveLanguage(envLanguage)
                    if (envTimezone != state.timezone) onSaveTimezone(envTimezone)
                    if (envProjectDir != state.projectDir) onSaveProjectDir(envProjectDir)
                    if (codingDraft != agentExtras.codingEnabled) {
                        onSetCodingEnabled(codingDraft)
                    }
                    if (fallbackDraft != modelDefaults.fallbackEnabled) {
                        onFallbackEnabled(fallbackDraft)
                    }
                    if (advisorDraft != advisorEnabled) onSaveAdvisorEnabled(advisorDraft)
                    onSaveModels()
                    onSave(form)
                },
            )
        },
    ) { padding ->
        QwenPage(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            QwenTabs(
                segments = RunningTab.entries.map {
                    QwenSegment(key = it.key, label = stringResource(it.labelRes))
                },
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier.padding(vertical = 2.dp),
            )

            if (state.loading && !state.loaded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            state.error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
            state.notice?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }

            when (RunningTab.entries.firstOrNull { it.key == tab } ?: RunningTab.WORKSPACE) {
                RunningTab.WORKSPACE -> ReactTab(
                    form = form,
                    onForm = { form = it },
                    language = envLanguage,
                    timezone = envTimezone,
                    projectDir = envProjectDir,
                    codingDraft = codingDraft,
                    onCodingDraft = { codingDraft = it },
                    fallbackDraft = fallbackDraft,
                    onFallbackDraft = { fallbackDraft = it },
                    modelDefaults = modelDefaults,
                    memoryBackends = memoryBackends,
                    onOpenSheet = { sheet = it },
                )

                RunningTab.EXECUTION -> ExecutionTab(
                    form = form,
                    onForm = { form = it },
                    advisorDraft = advisorDraft,
                    onAdvisorDraft = { advisorDraft = it },
                    onOpenApproval = { sheet = RunSheet.Approval },
                    onLoopCreate = { customLoopOpen = true },
                    customLoops = agentExtras.customLoops,
                    onLoopEdit = onLoopEdit,
                    onLoopDelete = onLoopDelete,
                    onEditCustom = { id ->
                        customEditId = id
                        customEditJson = agentExtras.customLoops.firstOrNull { element ->
                            (element as? kotlinx.serialization.json.JsonObject)
                                ?.get("id")
                                ?.jsonPrimitive
                                ?.contentOrNull == id
                        } as? kotlinx.serialization.json.JsonObject
                        customLoopOpen = true
                    },
                )

                RunningTab.FAILURE -> FailureTab(form = form, onForm = { form = it })

                RunningTab.CONTEXT -> ContextTab(form = form, onForm = { form = it })

                RunningTab.MEMORY -> MemoryTab(
                    form = form,
                    onForm = { form = it },
                    status = memoryStatus,
                    runtime = memoryRuntime,
                    busy = memoryBusy,
                    error = memoryError,
                    notice = memoryNotice,
                    embeddingTestResult = embeddingTestResult,
                    onRefresh = onLoadMemory,
                    onTestEmbedding = onTestEmbedding,
                    onReindex = onReindexMemory,
                    onUndo = onUndoMemoryReindex,
                    onDismiss = onDismissMemory,
                    onOpenOverview = { sheet = RunSheet.MemoryOverview(it) },
                )
            }

            if (state.notice != null || state.error != null) {
                Text(
                    text = stringResource(R.string.runconfig_action_clear_notice),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .clickable(onClick = onDismissNotice),
                )
            }
        }
    }

    agentExtras.customLoopDraft?.let { draft ->
        LoopEditorDialog(
            draft = draft,
            saving = agentExtras.customLoopSaving,
            error = agentExtras.customLoopError,
            onDraft = onLoopDraft,
            onSave = onLoopSave,
            onDismiss = onLoopClose,
        )
    }

    @Composable
    fun modelOptions(kind: String): List<ModelPickerOption> {
        fun choiceOptions(special: String?, specialLabel: String, slot: ActiveModelDto?): List<ModelPickerOption> {
            val list = mutableListOf<ModelPickerOption>()
            if (special != null) {
                list += ModelPickerOption(
                    key = special,
                    label = specialLabel,
                    selected = slot == null,
                )
            }
            val eligible = modelChoicesForSlot(
                modelDefaults.choices,
                decision = kind == "decision",
            )
            list += eligible.map { choice ->
                ModelPickerOption(
                    key = choice.providerId + "\u0000" + choice.modelId,
                    label = choice.modelName,
                    hint = choice.providerName,
                    selected = slot?.providerId == choice.providerId &&
                        slot.model == choice.modelId,
                )
            }
            return list
        }
        return when (kind) {
            "main" -> choiceOptions(
                "",
                stringResource(R.string.runconfig_model_follow_global),
                modelDefaults.agentChat,
            )
            "thinking" -> listOf(
                "inherit" to R.string.runconfig_thinking_inherit,
                "low" to R.string.runconfig_thinking_low,
                "medium" to R.string.runconfig_thinking_medium,
                "high" to R.string.runconfig_thinking_high,
            ).map { (code, label) ->
                ModelPickerOption(
                    key = code,
                    label = stringResource(label),
                    selected = (modelDefaults.thinkingLevel ?: "inherit") == code,
                )
            }
            "subagent" -> choiceOptions(
                "",
                stringResource(R.string.runconfig_model_same_as_main),
                modelDefaults.agentSubagent,
            )
            "decision" -> choiceOptions(
                "",
                stringResource(R.string.runconfig_model_unset),
                modelDefaults.agentDecision,
            )
            "fallback" -> choiceOptions(
                "",
                stringResource(R.string.runconfig_model_unset),
                modelDefaults.fallbacks.firstOrNull(),
            )
            else -> emptyList()
        }
    }

    fun pickModel(kind: String, key: String) {
        if (kind == "thinking") {
            onSetThinkingLevel(key)
            sheet = null
            return
        }
        val parts = key.split("\u0000")
        val provider = parts.getOrNull(0)?.takeIf { it.isNotBlank() }
        val model = parts.getOrNull(1)?.takeIf { it.isNotBlank() }
        when (kind) {
            "main" -> if (provider == null || model == null) {
                onClearAgentPrimary()
            } else {
                onSetAgentPrimary(provider, model)
            }
            "subagent" -> onSetAgentSubagent(provider, model)
            "decision" -> onSetAgentDecision(provider, model)
            "fallback" -> onSetAgentFallback(provider, model)
        }
        sheet = null
    }

    if (customLoopOpen) {
        CustomLoopSheet(
            saving = agentExtras.customLoopSaving,
            initialJson = customEditJson,
            onSave = { name, command, description, enabled, gates ->
                val mode = buildJsonObject {
                    put("id", command)
                    put("name", name)
                    put("slash_command", command)
                    put("description", description)
                    put("enabled", enabled)
                    put(
                        "gates",
                        buildJsonArray {
                            gates.forEach { gate ->
                                add(
                                    buildJsonObject {
                                        put("id", gate.type)
                                        put("type", gate.type)
                                        put("enabled", gate.enabled)
                                        put("params", customGateParamsJson(gate))
                                    },
                                )
                            }
                        },
                    )
                }
                customEditId?.let(onLoopEdit)
                onLoopDraft(mode.toString())
                onLoopSave()
                customLoopOpen = false
                customEditId = null
                customEditJson = null
            },
            onDismiss = {
                customLoopOpen = false
                customEditId = null
                customEditJson = null
            },
        )
    }

    val activeSheet = sheet
    RunSheetHost(
        sheet = activeSheet,
        language = envLanguage,
        timezone = envTimezone,
        projectDir = envProjectDir,
        projectOptions = projectOptions,
        modelTitle = when ((activeSheet as? RunSheet.Model)?.kind) {
            "main" -> stringResource(R.string.runconfig_model_main)
            "thinking" -> stringResource(R.string.runconfig_model_thinking)
            "subagent" -> stringResource(R.string.runconfig_model_subagent)
            "decision" -> stringResource(R.string.runconfig_model_decision)
            "fallback" -> stringResource(R.string.runconfig_model_fallback)
            else -> ""
        },
        modelOptions = (activeSheet as? RunSheet.Model)?.let {
            modelOptions(it.kind)
        } ?: emptyList(),
        approvalLevel = form.approvalLevel,
        memoryStatusJson = memoryStatus?.toString() ?: "-",
        onDismiss = { sheet = null },
        onLanguage = {
            envLanguage = it
            sheet = null
        },
        onTimezone = {
            envTimezone = it
            sheet = null
        },
        onWorkspace = {
            envProjectDir = it
            sheet = null
        },
        onModel = ::pickModel,
        onApproval = {
            form = form.copy(approvalLevel = it)
            sheet = null
        },
    )
}


@Composable
private fun thinkingLevelLabel(level: String?): String = when (level) {
    "inherit", null -> stringResource(R.string.runconfig_thinking_inherit)
    "off", "minimal", "low" -> stringResource(R.string.runconfig_thinking_low)
    "medium" -> stringResource(R.string.runconfig_thinking_medium)
    else -> stringResource(R.string.runconfig_thinking_high)
}

@Composable
private fun ReactTab(
    form: RunningConfigForm,
    onForm: (RunningConfigForm) -> Unit,
    language: String,
    timezone: String,
    projectDir: String,
    codingDraft: Boolean,
    onCodingDraft: (Boolean) -> Unit,
    fallbackDraft: Boolean,
    onFallbackDraft: (Boolean) -> Unit,
    modelDefaults: ModelDefaultsUiState,
    memoryBackends: List<MemoryBackendOption>,
    onOpenSheet: (RunSheet) -> Unit,
) {
    QwenSectionHeader(stringResource(R.string.runconfig_env_basic))
    QwenCard {
        Column {
            EnvRow(
                label = stringResource(R.string.runconfig_env_language),
                value = language,
                hint = stringResource(R.string.runconfig_env_language_hint),
                icon = QwenIcons.languages,
                onClick = { onOpenSheet(RunSheet.Language) },
            )
            Divider()
            EnvRow(
                label = stringResource(R.string.runconfig_env_timezone),
                value = timezone,
                hint = stringResource(R.string.runconfig_env_timezone_hint),
                icon = QwenIcons.clock,
                onClick = { onOpenSheet(RunSheet.Timezone) },
            )
            Divider()
            EnvRow(
                label = stringResource(R.string.runconfig_env_workspace),
                value = projectDir,
                hint = stringResource(R.string.runconfig_env_workspace_hint),
                icon = QwenIcons.folder,
                onClick = { onOpenSheet(RunSheet.Workspace) },
            )
        }
    }

    QwenSectionHeader(stringResource(R.string.runconfig_models_title))
    Text(
        text = stringResource(R.string.runconfig_models_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
    )
    QwenCard {
        Column {
            val main = modelDefaults.labelOf(modelDefaults.agentChat)
                ?: stringResource(R.string.runconfig_model_follow_global)
            val thinking = thinkingLevelLabel(modelDefaults.thinkingLevel)
            val subagent = modelDefaults.labelOf(modelDefaults.agentSubagent)
                ?: stringResource(R.string.runconfig_model_same_as_main)
            val decision = modelDefaults.labelOf(modelDefaults.agentDecision)
                ?: stringResource(R.string.runconfig_model_unset)
            val fallback = modelDefaults.labelOf(modelDefaults.fallbacks.firstOrNull())
                ?: stringResource(R.string.runconfig_model_unset)
            EnvRow(
                label = stringResource(R.string.runconfig_model_main),
                value = main,
                hint = "",
                onClick = { onOpenSheet(RunSheet.Model("main")) },
            )
            Divider()
            EnvRow(
                label = stringResource(R.string.runconfig_model_thinking),
                value = thinking,
                hint = "",
                onClick = { onOpenSheet(RunSheet.Model("thinking")) },
            )
            Divider()
            EnvRow(
                label = stringResource(R.string.runconfig_model_subagent),
                value = subagent,
                hint = "",
                onClick = { onOpenSheet(RunSheet.Model("subagent")) },
            )
            Divider()
            EnvRow(
                label = stringResource(R.string.runconfig_model_decision),
                value = decision,
                hint = "",
                onClick = { onOpenSheet(RunSheet.Model("decision")) },
            )
            Divider()
            SwitchRow(
                title = stringResource(R.string.models_rework_agent_fallback),
                subtitle = stringResource(R.string.models_rework_agent_fallback_hint),
                checked = fallbackDraft,
                onCheckedChange = onFallbackDraft,
            )
            Divider()
            EnvRow(
                label = stringResource(R.string.runconfig_model_fallback),
                value = fallback,
                hint = "",
                onClick = { onOpenSheet(RunSheet.Model("fallback")) },
            )
        }
    }

    QwenSectionHeader(stringResource(R.string.runconfig_section_run))
    QwenCard {
        Column {
            SwitchRow(
                title = stringResource(R.string.runconfig_code_mode),
                subtitle = stringResource(
                    if (codingDraft) R.string.runconfig_switch_on
                    else R.string.runconfig_switch_off,
                ),
                checked = codingDraft,
                onCheckedChange = onCodingDraft,
                hint = stringResource(R.string.runconfig_code_mode_hint),
            )
            Divider()
            SwitchRow(
                title = stringResource(R.string.runconfig_auto_title),
                subtitle = stringResource(
                    if (form.autoTitleEnabled) R.string.runconfig_switch_on
                    else R.string.runconfig_switch_off,
                ),
                checked = form.autoTitleEnabled,
                onCheckedChange = { onForm(form.copy(autoTitleEnabled = it)) },
                hint = stringResource(R.string.runconfig_auto_title_hint),
            )
        }
    }

    QwenSectionHeader(stringResource(R.string.runconfig_section_react))
    QwenCard {
        Column(modifier = Modifier.padding(14.dp)) {
            NumberField(
                label = stringResource(R.string.runconfig_shell_timeout),
                hint = stringResource(R.string.runconfig_shell_timeout_hint),
                value = form.shellCommandTimeout,
                decimal = true,
                onValueChange = { onForm(form.copy(shellCommandTimeout = it)) },
            )
            NumberField(
                label = stringResource(R.string.runconfig_shell_executable),
                hint = stringResource(R.string.runconfig_shell_executable_hint),
                value = form.shellCommandExecutable,
                onValueChange = { onForm(form.copy(shellCommandExecutable = it)) },
            )
            MemoryBackendDropdown(
                value = form.memoryManagerBackend,
                options = memoryBackends,
                onSelect = { onForm(form.copy(memoryManagerBackend = it)) },
            )
        }
    }
    Text(
        text = stringResource(R.string.runconfig_advanced_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
    )
}

@Composable
private fun ExecutionTab(
    form: RunningConfigForm,
    onForm: (RunningConfigForm) -> Unit,
    advisorDraft: Boolean,
    onAdvisorDraft: (Boolean) -> Unit,
    onOpenApproval: () -> Unit,
    onLoopCreate: () -> Unit,
    customLoops: kotlinx.serialization.json.JsonArray = kotlinx.serialization.json.JsonArray(emptyList()),
    onLoopEdit: (String) -> Unit = {},
    onLoopDelete: (String) -> Unit = {},
    onEditCustom: (String) -> Unit = {},
) {
    var loopTab by rememberSaveable { mutableStateOf("default") }
    var deleteTarget by remember { mutableStateOf<CustomLoopInfo?>(null) }
    val customModes = remember(customLoops) { customLoopInfos(customLoops) }
    LaunchedEffect(customModes) {
        if (loopTab.startsWith("custom:") &&
            customModes.none { loopTab == "custom:${it.id}" }
        ) {
            loopTab = "default"
        }
    }
    QwenSectionHeader(stringResource(R.string.runconfig_loop_title)) {
        QwenTextAction(
            label = stringResource(R.string.runconfig_loop_new),
            onClick = onLoopCreate,
        )
    }
    QwenCard {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                text = stringResource(R.string.runconfig_loop_section_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            QwenTabs(
                segments = listOf(
                    QwenSegment("default", stringResource(R.string.runconfig_loop_standard)),
                    QwenSegment("goal", stringResource(R.string.runconfig_loop_goal)),
                    QwenSegment("mission", stringResource(R.string.runconfig_loop_mission)),
                    QwenSegment("advisor", stringResource(R.string.runconfig_loop_advisor)),
                ) + customModes.map { mode ->
                    QwenSegment("custom:${mode.id}", mode.name)
                },
                selected = loopTab,
                onSelect = { loopTab = it },
            )
        }
    }

    val custom = customModes.firstOrNull { loopTab == "custom:${it.id}" }
    when {
        custom != null -> CustomLoopPane(
            loop = custom,
            onEdit = { onEditCustom(custom.id) },
            onDelete = { deleteTarget = custom },
        )
        loopTab == "default" -> StandardLoopGates(form, onForm)
        loopTab == "goal" -> GoalLoopGates(form, onForm)
        loopTab == "mission" -> MissionLoopGates(form, onForm)
        else -> AdvisorLoopGate(form, onForm, advisorDraft, onAdvisorDraft)
    }

    QwenSectionHeader(stringResource(R.string.runconfig_section_approval))
    QwenCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenApproval)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = QwenIcons.shieldCheck,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .padding(end = 10.dp)
                    .size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.runconfig_approval_row_title),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = APPROVAL_OPTIONS.firstOrNull { it.code == form.approvalLevel }?.label
                        ?: stringResource(R.string.runconfig_approval_unknown),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = QwenIcons.chevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
    Text(
        text = stringResource(R.string.runconfig_approval_help),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
    )
    deleteTarget?.let { loop ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.runconfig_loop_delete_title)) },
            text = {
                Text(stringResource(R.string.runconfig_loop_delete_message, loop.name))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onLoopDelete(loop.id)
                        deleteTarget = null
                        loopTab = "default"
                    },
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun StandardLoopGates(form: RunningConfigForm, onForm: (RunningConfigForm) -> Unit) {
    LoopDetailCard(
        title = stringResource(R.string.runconfig_loop_standard),
        description = stringResource(R.string.runconfig_loop_standard_desc),
    )
    StandardGateCards(form, onForm)
}

@Composable
private fun StandardGateCards(form: RunningConfigForm, onForm: (RunningConfigForm) -> Unit) {
    GateCard(
        title = stringResource(R.string.runconfig_guard_doom),
        description = stringResource(R.string.runconfig_guard_doom_hint),
        icon = QwenIcons.shield,
    ) {
        SwitchRow(
            title = stringResource(R.string.runconfig_doom_enabled),
            subtitle = stringResource(R.string.runconfig_guard_doom_hint),
            checked = form.doomLoopGuard == true,
            onCheckedChange = { onForm(form.copy(doomLoopGuard = it)) },
        )
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
            NumberField(
                label = stringResource(R.string.runconfig_doom_window),
                hint = stringResource(R.string.runconfig_doom_window_hint),
                value = form.doomWindowSize,
                onValueChange = { onForm(form.copy(doomWindowSize = it)) },
            )
            NumberField(
                label = stringResource(R.string.runconfig_doom_threshold),
                hint = stringResource(R.string.runconfig_doom_threshold_hint),
                value = form.doomThreshold,
                decimal = true,
                onValueChange = { onForm(form.copy(doomThreshold = it)) },
            )
            Text(
                text = stringResource(R.string.runconfig_doom_stages),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 6.dp),
            )
            form.doomStages.forEachIndexed { index, stage ->
                DoomStageEditor(
                    stage = stage,
                    onChange = { next ->
                        onForm(
                            form.copy(
                                doomStages = form.doomStages.toMutableList().also {
                                    it[index] = next
                                },
                            ),
                        )
                    },
                    onRemove = {
                        onForm(
                            form.copy(
                                doomStages = form.doomStages.filterIndexed { i, _ -> i != index },
                            ),
                        )
                    },
                )
            }
            QwenTextAction(
                label = stringResource(R.string.runconfig_doom_add_rule),
                onClick = {
                    onForm(
                        form.copy(
                            doomStages = form.doomStages + DoomStageForm(
                                after = "3",
                                action = "modify_prompt",
                            ),
                        ),
                    )
                },
            )
        }
    }
    GateCard(
        title = stringResource(R.string.runconfig_guard_iteration),
        description = stringResource(R.string.runconfig_guard_iteration_hint),
        icon = QwenIcons.repeat,
    ) {
        SwitchRow(
            title = stringResource(R.string.runconfig_iteration_enabled),
            subtitle = stringResource(R.string.runconfig_guard_iteration_hint),
            checked = form.iterationGuard == true,
            onCheckedChange = { onForm(form.copy(iterationGuard = it)) },
        )
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
            NumberField(
                label = stringResource(R.string.runconfig_iteration_max),
                hint = stringResource(R.string.runconfig_iteration_max_hint),
                value = form.iterationMax,
                onValueChange = { onForm(form.copy(iterationMax = it)) },
            )
        }
    }
    GateCard(
        title = stringResource(R.string.runconfig_guard_rubric),
        description = stringResource(R.string.runconfig_guard_rubric_hint),
        icon = QwenIcons.circleCheckBig,
    ) {
        SwitchRow(
            title = stringResource(R.string.runconfig_rubric_enabled),
            subtitle = stringResource(R.string.runconfig_guard_rubric_hint),
            checked = form.rubricGuard == true,
            onCheckedChange = { onForm(form.copy(rubricGuard = it)) },
        )
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
            SwitchRow(
                title = stringResource(R.string.runconfig_rubric_decision_model),
                subtitle = stringResource(R.string.runconfig_rubric_decision_hint),
                checked = form.rubricUseDecisionModel == true,
                onCheckedChange = { onForm(form.copy(rubricUseDecisionModel = it)) },
            )
            OutlinedTextField(
                value = form.rubricPrompt,
                onValueChange = { onForm(form.copy(rubricPrompt = it)) },
                label = { Text(stringResource(R.string.runconfig_rubric_prompt)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )
            NumberField(
                label = stringResource(R.string.runconfig_rubric_max),
                hint = stringResource(R.string.runconfig_rubric_max_hint),
                value = form.rubricMaxInterventions,
                onValueChange = { onForm(form.copy(rubricMaxInterventions = it)) },
            )
        }
    }
}

@Composable
private fun GoalLoopGates(form: RunningConfigForm, onForm: (RunningConfigForm) -> Unit) {
    LoopDetailCard(
        title = stringResource(R.string.runconfig_loop_goal),
        description = stringResource(R.string.runconfig_loop_goal_desc),
    )
    StandardGateCards(form, onForm)
    GoalGateCards(form, onForm)
}

@Composable
private fun GoalGateCards(form: RunningConfigForm, onForm: (RunningConfigForm) -> Unit) {
    GateCard(
        title = stringResource(R.string.runconfig_goal_iteration),
        description = stringResource(R.string.runconfig_goal_iteration_hint),
        icon = QwenIcons.target,
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
            NumberField(
                label = stringResource(R.string.runconfig_goal_iteration),
                hint = stringResource(R.string.runconfig_goal_iteration_hint),
                value = form.goalMaxIterations,
                onValueChange = { onForm(form.copy(goalMaxIterations = it)) },
            )
        }
    }
    GateCard(
        title = stringResource(R.string.runconfig_goal_tokens),
        description = stringResource(R.string.runconfig_goal_tokens_hint),
        icon = QwenIcons.wallet,
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
            NumberField(
                label = stringResource(R.string.runconfig_goal_tokens),
                hint = stringResource(R.string.runconfig_goal_tokens_hint),
                value = form.goalMaxTokens,
                onValueChange = { onForm(form.copy(goalMaxTokens = it)) },
            )
        }
    }
    GateCard(
        title = stringResource(R.string.runconfig_goal_completion),
        description = stringResource(R.string.runconfig_goal_completion_hint),
        icon = QwenIcons.circleCheckBig,
    ) {
        Text(
            text = stringResource(R.string.runconfig_goal_completion_readonly),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun MissionLoopGates(form: RunningConfigForm, onForm: (RunningConfigForm) -> Unit) {
    LoopDetailCard(
        title = stringResource(R.string.runconfig_loop_mission),
        description = stringResource(R.string.runconfig_loop_mission_desc),
    )
    StandardGateCards(form, onForm)
    GoalGateCards(form, onForm)
    MissionGateCards(form, onForm)
}

@Composable
private fun MissionGateCards(form: RunningConfigForm, onForm: (RunningConfigForm) -> Unit) {
    GateCard(
        title = stringResource(R.string.runconfig_mission_progress),
        description = stringResource(R.string.runconfig_mission_progress_hint),
        icon = QwenIcons.rocket,
    ) {
        Text(
            text = stringResource(R.string.runconfig_mission_progress_readonly),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
    GateCard(
        title = stringResource(R.string.runconfig_mission_iteration),
        description = stringResource(R.string.runconfig_mission_iteration_hint),
        icon = QwenIcons.gauge,
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
            NumberField(
                label = stringResource(R.string.runconfig_mission_iteration),
                hint = stringResource(R.string.runconfig_mission_iteration_hint),
                value = form.missionMaxIterations,
                onValueChange = { onForm(form.copy(missionMaxIterations = it)) },
            )
        }
    }
    GateCard(
        title = stringResource(R.string.runconfig_mission_retries),
        description = stringResource(R.string.runconfig_mission_retries_hint),
        icon = QwenIcons.wrench,
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
            NumberField(
                label = stringResource(R.string.runconfig_mission_retries),
                hint = stringResource(R.string.runconfig_mission_retries_hint),
                value = form.missionMaxRetries,
                onValueChange = { onForm(form.copy(missionMaxRetries = it)) },
            )
        }
    }
    GateCard(
        title = stringResource(R.string.runconfig_mission_verify),
        description = stringResource(R.string.runconfig_mission_verify_hint),
        icon = QwenIcons.listChecks,
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
            OutlinedTextField(
                value = form.missionVerificationInstructions,
                onValueChange = { onForm(form.copy(missionVerificationInstructions = it)) },
                label = { Text(stringResource(R.string.runconfig_mission_verify_instructions)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )
            OutlinedTextField(
                value = form.missionVerifyCommand,
                onValueChange = { onForm(form.copy(missionVerifyCommand = it)) },
                label = { Text(stringResource(R.string.runconfig_mission_verify_command)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun AdvisorLoopGate(
    form: RunningConfigForm,
    onForm: (RunningConfigForm) -> Unit,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    LoopDetailCard(
        title = stringResource(R.string.runconfig_loop_advisor),
        description = stringResource(R.string.runconfig_loop_advisor_desc),
    )
    StandardGateCards(form, onForm)
    GoalGateCards(form, onForm)
    MissionGateCards(form, onForm)
    GateCard(
        title = stringResource(R.string.runconfig_advisor_gate),
        description = stringResource(R.string.runconfig_advisor_gate_hint),
        icon = QwenIcons.sparkles,
    ) {
        SwitchRow(
            title = stringResource(R.string.runconfig_advisor_enabled),
            subtitle = stringResource(R.string.runconfig_advisor_gate_hint),
            checked = enabled,
            onCheckedChange = onChange,
        )
    }
}

@Composable
private fun LoopDetailCard(title: String, description: String) {
    QwenCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    text = stringResource(R.string.runconfig_loop_builtin),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                text = stringResource(R.string.runconfig_loop_gate_meta),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun GateCard(
    title: String,
    description: String,
    icon: ImageVector = QwenIcons.shield,
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    QwenCard {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .padding(end = 10.dp)
                        .size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = title, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = description,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = if (expanded) QwenIcons.chevronUp else QwenIcons.chevronDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (expanded) {
                Divider()
                content()
            }
        }
    }
}

@Composable
private fun DoomStageEditor(
    stage: DoomStageForm,
    onChange: (DoomStageForm) -> Unit,
    onRemove: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = stage.after,
                onValueChange = { onChange(stage.copy(after = it)) },
                label = { Text(stringResource(R.string.runconfig_doom_after)) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRemove) {
                Text(stringResource(R.string.action_remove))
            }
        }
        Row(
            modifier = Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            io.qwenpaw.node.ui.design.QwenChip(
                label = stringResource(R.string.runconfig_doom_action_notify),
                selected = stage.action == "modify_prompt",
                onClick = { onChange(stage.copy(action = "modify_prompt")) },
            )
            io.qwenpaw.node.ui.design.QwenChip(
                label = stringResource(R.string.runconfig_doom_action_stop),
                selected = stage.action == "stop",
                onClick = { onChange(stage.copy(action = "stop")) },
            )
        }
        OutlinedTextField(
            value = stage.prompt,
            onValueChange = { onChange(stage.copy(prompt = it)) },
            label = { Text(stringResource(R.string.runconfig_doom_prompt)) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        )
    }
}

@Composable
private fun FailureTab(form: RunningConfigForm, onForm: (RunningConfigForm) -> Unit) {
    QwenSectionHeader(stringResource(R.string.runconfig_section_retry))
    QwenCard {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            SwitchRow(
                title = stringResource(R.string.runconfig_retry_title),
                subtitle = stringResource(R.string.runconfig_retry_hint),
                checked = form.llmRetryEnabled,
                onCheckedChange = { onForm(form.copy(llmRetryEnabled = it)) },
            )
            val waits = RunningConfigEdit.retryWaitPreview(
                form.llmMaxRetries,
                form.llmBackoffBase,
                form.llmBackoffCap,
            )
            if (waits.isNotEmpty()) {
                Text(
                    text = stringResource(
                        R.string.runconfig_retry_preview,
                        waits.map { wait ->
                            if (wait % 1.0 == 0.0) {
                                wait.toInt().toString()
                            } else {
                                String.format(java.util.Locale.ROOT, "%.1f", wait)
                            }
                        }.joinToString("，"),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.weight(1f)) {
                    NumberField(
                        label = stringResource(R.string.runconfig_max_retries),
                        hint = stringResource(R.string.runconfig_max_retries_hint),
                        value = form.llmMaxRetries,
                        onValueChange = { onForm(form.copy(llmMaxRetries = it)) },
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    NumberField(
                        label = stringResource(R.string.runconfig_backoff_base),
                        hint = stringResource(R.string.runconfig_backoff_base_hint),
                        value = form.llmBackoffBase,
                        decimal = true,
                        onValueChange = { onForm(form.copy(llmBackoffBase = it)) },
                    )
                }
            }
            NumberField(
                label = stringResource(R.string.runconfig_backoff_cap),
                hint = stringResource(R.string.runconfig_backoff_cap_hint),
                value = form.llmBackoffCap,
                decimal = true,
                onValueChange = { onForm(form.copy(llmBackoffCap = it)) },
            )
        }
    }
    Text(
        text = stringResource(R.string.runconfig_retry_footer),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
    )

    QwenSectionHeader(stringResource(R.string.runconfig_section_rate))
    QwenCard {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.weight(1f)) {
                    NumberField(
                        label = stringResource(R.string.runconfig_rate_concurrent),
                        hint = stringResource(R.string.runconfig_rate_concurrent_hint),
                        value = form.llmMaxConcurrent,
                        onValueChange = { onForm(form.copy(llmMaxConcurrent = it)) },
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    NumberField(
                        label = stringResource(R.string.runconfig_rate_qpm),
                        hint = stringResource(R.string.runconfig_rate_qpm_hint),
                        value = form.llmMaxQpm,
                        onValueChange = { onForm(form.copy(llmMaxQpm = it)) },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.weight(1f)) {
                    NumberField(
                        label = stringResource(R.string.runconfig_rate_pause),
                        hint = stringResource(R.string.runconfig_rate_pause_hint),
                        value = form.llmRateLimitPause,
                        decimal = true,
                        onValueChange = { onForm(form.copy(llmRateLimitPause = it)) },
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    NumberField(
                        label = stringResource(R.string.runconfig_rate_jitter),
                        hint = stringResource(R.string.runconfig_rate_jitter_hint),
                        value = form.llmRateLimitJitter,
                        decimal = true,
                        onValueChange = { onForm(form.copy(llmRateLimitJitter = it)) },
                    )
                }
            }
            NumberField(
                label = stringResource(R.string.runconfig_rate_acquire),
                hint = stringResource(R.string.runconfig_rate_acquire_hint),
                value = form.llmAcquireTimeout,
                decimal = true,
                onValueChange = { onForm(form.copy(llmAcquireTimeout = it)) },
            )
        }
    }
}

@Composable
private fun ContextTab(form: RunningConfigForm, onForm: (RunningConfigForm) -> Unit) {
    val budget = form.maxInputLength.trim().toLongOrNull()?.takeIf { it > 0 }
    val thresholdRatio = form.compactThresholdRatio.trim().toDoubleOrNull() ?: 0.8
    val reserveRatio = form.reserveThresholdRatio.trim().toDoubleOrNull() ?: 0.1
    val budgetText = budget?.let { String.format(Locale.US, "%,d tokens", it) }
        ?: stringResource(R.string.runconfig_context_capacity_auto)

    QwenSectionHeader(stringResource(R.string.runconfig_section_compact))
    QwenCard {
        Column {
            SwitchRow(
                title = stringResource(R.string.runconfig_context_enabled),
                subtitle = stringResource(R.string.runconfig_context_enabled_hint),
                checked = form.compactEnabled == true,
                onCheckedChange = { onForm(form.copy(compactEnabled = it)) },
            )
            InfoRow(stringResource(R.string.runconfig_context_budget), budgetText)
            InfoRow(
                stringResource(R.string.runconfig_reserve),
                budget?.let { String.format(Locale.US, "%,d tokens", (it * reserveRatio).toLong()) } ?: "—",
            )
            InfoRow(
                stringResource(R.string.runconfig_context_trigger),
                budget?.let { String.format(Locale.US, "%,d tokens", (it * thresholdRatio).toLong()) } ?: "—",
            )
        }
    }
    Text(
        text = stringResource(R.string.runconfig_context_capacity_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )

    QwenSectionHeader(stringResource(R.string.runconfig_compact_threshold))
    QwenCard {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            val threshold = form.compactThresholdRatio.trim().toDoubleOrNull() ?: 0.8
            Text(
                text = stringResource(R.string.runconfig_compact_threshold),
                style = MaterialTheme.typography.labelMedium,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Slider(
                    value = threshold.toFloat().coerceIn(0.1f, 0.9f),
                    onValueChange = {
                        onForm(
                            form.copy(
                                compactThresholdRatio = String.format(
                                    java.util.Locale.ROOT,
                                    "%.2f",
                                    it,
                                ),
                            ),
                        )
                    },
                    valueRange = 0.1f..0.9f,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = String.format(java.util.Locale.ROOT, "%.2f", threshold),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Text(
                text = stringResource(R.string.runconfig_compact_threshold_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                text = stringResource(R.string.runconfig_reserve),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 10.dp),
            )
            val reserve = form.reserveThresholdRatio.trim().toDoubleOrNull() ?: 0.1
            Row(verticalAlignment = Alignment.CenterVertically) {
                Slider(
                    value = reserve.toFloat().coerceIn(0.01f, 0.3f),
                    onValueChange = {
                        onForm(
                            form.copy(
                                reserveThresholdRatio = String.format(
                                    java.util.Locale.ROOT,
                                    "%.2f",
                                    it,
                                ),
                            ),
                        )
                    },
                    valueRange = 0.01f..0.3f,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = String.format(java.util.Locale.ROOT, "%.2f", reserve),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Text(
                text = stringResource(R.string.runconfig_reserve_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
    QwenSectionHeader(stringResource(R.string.runconfig_section_retention))
    QwenCard {
        Column {
            Column(modifier = Modifier.padding(horizontal = 14.dp)) {
                NumberField(
                    label = stringResource(R.string.runconfig_retention_days),
                    hint = stringResource(R.string.runconfig_retention_days_hint),
                    value = form.historyRetentionDays,
                    onValueChange = { onForm(form.copy(historyRetentionDays = it)) },
                )
            }
            SwitchRow(
                title = stringResource(R.string.runconfig_pruning_enabled),
                subtitle = stringResource(R.string.runconfig_pruning_enabled_hint),
                checked = form.pruningEnabled == true,
                onCheckedChange = { onForm(form.copy(pruningEnabled = it)) },
            )
            Column(modifier = Modifier.padding(horizontal = 14.dp)) {
                NumberField(
                    label = stringResource(R.string.runconfig_pruning_bytes),
                    hint = stringResource(R.string.runconfig_pruning_bytes_hint),
                    value = form.pruningOldMaxBytes,
                    onValueChange = { onForm(form.copy(pruningOldMaxBytes = it)) },
                )
                NumberField(
                    label = stringResource(R.string.runconfig_pruning_retention),
                    hint = stringResource(R.string.runconfig_pruning_retention_hint),
                    value = form.pruningRetentionDays,
                    onValueChange = { onForm(form.copy(pruningRetentionDays = it)) },
                )
            }
            SwitchRow(
                title = stringResource(R.string.runconfig_decision_compact),
                subtitle = stringResource(R.string.runconfig_decision_compact_hint),
                checked = form.decisionCompactEnabled == true,
                onCheckedChange = { onForm(form.copy(decisionCompactEnabled = it)) },
            )
            if (form.decisionCompactEnabled == true) {
                Column(modifier = Modifier.padding(horizontal = 14.dp)) {
                    NumberField(
                        label = stringResource(R.string.runconfig_decision_threshold),
                        hint = stringResource(R.string.runconfig_compact_threshold_hint),
                        value = form.decisionDropThreshold,
                        decimal = true,
                        onValueChange = { onForm(form.copy(decisionDropThreshold = it)) },
                    )
                    NumberField(
                        label = stringResource(R.string.runconfig_decision_recent),
                        hint = stringResource(R.string.runconfig_decision_recent),
                        value = form.decisionPreserveRecent,
                        onValueChange = { onForm(form.copy(decisionPreserveRecent = it)) },
                    )
                    NumberField(
                        label = stringResource(R.string.runconfig_decision_preview),
                        hint = stringResource(R.string.runconfig_decision_preview),
                        value = form.decisionPreviewChars,
                        onValueChange = { onForm(form.copy(decisionPreviewChars = it)) },
                    )
                    NumberField(
                        label = stringResource(R.string.runconfig_decision_timeout),
                        hint = stringResource(R.string.runconfig_decision_timeout),
                        value = form.decisionTimeout,
                        decimal = true,
                        onValueChange = { onForm(form.copy(decisionTimeout = it)) },
                    )
                }
            }
            SwitchRow(
                title = stringResource(R.string.runconfig_visual_compact),
                subtitle = stringResource(R.string.runconfig_visual_compact_hint),
                checked = form.visualCompactEnabled == true,
                onCheckedChange = { onForm(form.copy(visualCompactEnabled = it)) },
            )
            if (form.visualCompactEnabled == true) {
                Column(modifier = Modifier.padding(horizontal = 14.dp)) {
                    Text(
                        text = stringResource(R.string.runconfig_visual_effort),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    Row(
                        modifier = Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            "low" to R.string.runconfig_effort_low,
                            "medium" to R.string.runconfig_effort_medium,
                            "high" to R.string.runconfig_effort_high,
                        ).forEach { (code, labelRes) ->
                            io.qwenpaw.node.ui.design.QwenChip(
                                label = stringResource(labelRes),
                                selected = form.visualEffort == code,
                                onClick = { onForm(form.copy(visualEffort = code)) },
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
            if (form.dialogPath.isNotBlank()) {
                InfoRow(
                    stringResource(R.string.runconfig_context_store_path),
                    form.dialogPath,
                )
            }
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = stringResource(R.string.runconfig_divisor),
                    style = MaterialTheme.typography.labelMedium,
                )
                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("2", "3", "4", "5").forEach { divisor ->
                        io.qwenpaw.node.ui.design.QwenChip(
                            label = divisor,
                            selected = form.tokenEstimateDivisor == divisor,
                            onClick = { onForm(form.copy(tokenEstimateDivisor = divisor)) },
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.runconfig_divisor_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun MemoryStat(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

private fun kotlinx.serialization.json.JsonObject?.jsonText(vararg path: String): String? {
    var current: kotlinx.serialization.json.JsonElement = this ?: return null
    for (key in path) {
        current = (current as? kotlinx.serialization.json.JsonObject)?.get(key) ?: return null
    }
    return (current as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemoryTab(
    form: RunningConfigForm,
    onForm: (RunningConfigForm) -> Unit,
    status: kotlinx.serialization.json.JsonObject?,
    runtime: kotlinx.serialization.json.JsonObject?,
    busy: Boolean,
    error: String?,
    notice: String?,
    embeddingTestResult: String?,
    onRefresh: () -> Unit,
    onTestEmbedding: () -> Unit,
    onReindex: (String) -> Unit,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
    onOpenOverview: (String) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    QwenSectionHeader(stringResource(R.string.runconfig_section_memory))
    QwenCard {
        Column(modifier = Modifier.padding(14.dp)) {
            val workerState = status.jsonText("runtime", "worker", "status") ?: "-"
            val pending = status.jsonText("runtime", "worker", "queue_pending") ?: "0"
            val running = status.jsonText("runtime", "worker", "tasks_running") ?: "0"
            val total = status.jsonText("components_total")
                ?: runtime.jsonText("components_total") ?: "-"
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = QwenIcons.workflow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .padding(end = 10.dp)
                        .size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.runconfig_memory_service_title),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(
                            R.string.runconfig_memory_service_line,
                            pending,
                            running,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(
                        if (status != null) R.string.runconfig_memory_service_ok
                        else R.string.runconfig_memory_service_unknown,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (status != null) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MemoryStat(workerState, stringResource(R.string.runconfig_memory_stat_status), Modifier.weight(1f)) {
                    onOpenOverview("status")
                }
                MemoryStat("$pending+$running", stringResource(R.string.runconfig_memory_stat_jobs), Modifier.weight(1f)) {
                    onOpenOverview("jobs")
                }
                MemoryStat(total, stringResource(R.string.runconfig_memory_stat_resources), Modifier.weight(1f)) {
                    onOpenOverview("resources")
                }
            }
            Row(
                modifier = Modifier.padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.runconfig_memory_powered),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                QwenTextAction(
                    label = stringResource(R.string.runconfig_memory_docs),
                    onClick = {
                        uriHandler.openUri("https://qwenpaw.agentscope.io/docs/memory/")
                    },
                )
            }
            error?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
            notice?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            }
            embeddingTestResult?.let {
                Text(it, style = MaterialTheme.typography.labelSmall)
            }
        }
    }

    QwenSectionHeader(stringResource(R.string.runconfig_memory_maintain_title))
    QwenCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = QwenIcons.refresh,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .padding(end = 10.dp)
                    .size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.runconfig_memory_reindex_bm25),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(R.string.runconfig_memory_reindex_bm25_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!busy) {
                QwenTextAction(
                    label = stringResource(R.string.runconfig_memory_rebuild),
                    onClick = { onReindex("bm25") },
                )
            }
        }
    }

    val mem = form.memory
    fun update(block: (MemoryConfigForm) -> MemoryConfigForm) {
        onForm(form.copy(memory = block(mem)))
    }
    val autoMemoryEnabled = (mem.autoMemoryInterval.trim().toIntOrNull() ?: 0) > 0
    var lastEnabledInterval by rememberSaveable { mutableStateOf("5") }
    LaunchedEffect(mem.autoMemoryInterval) {
        val interval = mem.autoMemoryInterval.trim().toIntOrNull() ?: 0
        if (interval > 0) lastEnabledInterval = mem.autoMemoryInterval
    }

    QwenSectionHeader(stringResource(R.string.runconfig_memory_auto_title))
    QwenCard {
        Column(modifier = Modifier.padding(14.dp)) {
            SwitchRow(
                title = stringResource(R.string.runconfig_memory_auto_enabled),
                subtitle = stringResource(R.string.runconfig_memory_auto_enabled_hint),
                checked = autoMemoryEnabled,
                onCheckedChange = { enabled ->
                    update {
                        it.copy(
                            autoMemoryInterval = if (enabled) {
                                lastEnabledInterval.ifBlank { "5" }
                            } else {
                                "0"
                            },
                        )
                    }
                },
            )
            NumberField(
                label = stringResource(R.string.runconfig_memory_auto_interval),
                hint = stringResource(R.string.runconfig_memory_auto_interval_hint),
                value = mem.autoMemoryInterval,
                enabled = autoMemoryEnabled,
                onValueChange = { value -> update { it.copy(autoMemoryInterval = value) } },
            )
            SwitchRow(
                title = stringResource(R.string.runconfig_memory_auto_images),
                subtitle = stringResource(R.string.runconfig_memory_auto_images_hint),
                checked = mem.autoMemoryIncludeImages == true,
                onCheckedChange = { value -> update { it.copy(autoMemoryIncludeImages = value) } },
            )
            SwitchRow(
                title = stringResource(R.string.runconfig_memory_auto_tags),
                subtitle = stringResource(R.string.runconfig_memory_auto_tags_hint),
                checked = mem.autoMemoryTags == true,
                onCheckedChange = { value -> update { it.copy(autoMemoryTags = value) } },
            )
            SwitchRow(
                title = stringResource(R.string.runconfig_memory_inbox_push),
                subtitle = stringResource(R.string.runconfig_memory_auto_inbox_hint),
                checked = mem.autoMemoryInboxPush == true,
                onCheckedChange = { value -> update { it.copy(autoMemoryInboxPush = value) } },
            )
        }
    }

    QwenSectionHeader(stringResource(R.string.runconfig_memory_search_title))
    QwenCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.runconfig_memory_search_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SwitchRow(
                title = stringResource(R.string.runconfig_memory_search_tool),
                subtitle = stringResource(R.string.runconfig_memory_search_tool_hint),
                checked = mem.memorySearchEnabled == true,
                onCheckedChange = { value -> update { it.copy(memorySearchEnabled = value) } },
            )
            SwitchRow(
                title = stringResource(R.string.runconfig_memory_recall),
                subtitle = stringResource(R.string.runconfig_memory_recall_hint),
                checked = mem.autoRecallEnabled == true,
                onCheckedChange = { value -> update { it.copy(autoRecallEnabled = value) } },
            )
            NumberField(
                label = stringResource(R.string.runconfig_memory_recall_max),
                hint = stringResource(R.string.runconfig_memory_recall_max_hint),
                value = mem.autoRecallMaxResults,
                onValueChange = { value -> update { it.copy(autoRecallMaxResults = value) } },
            )
        }
    }

    QwenSectionHeader(stringResource(R.string.runconfig_memory_reranker_title))
    QwenCard {
        Column(modifier = Modifier.padding(14.dp)) {
            SwitchRow(
                title = stringResource(R.string.runconfig_memory_reranker_enabled),
                subtitle = stringResource(R.string.runconfig_memory_reranker_hint),
                checked = mem.rerankerEnabled == true,
                onCheckedChange = { value -> update { it.copy(rerankerEnabled = value) } },
            )
            if (mem.rerankerEnabled == true) {
                OutlinedTextField(
                    value = mem.rerankerBaseUrl,
                    onValueChange = { value -> update { it.copy(rerankerBaseUrl = value) } },
                    label = { Text(stringResource(R.string.runconfig_memory_reranker_url)) },
                    supportingText = {
                        Text(stringResource(R.string.runconfig_memory_reranker_url_hint))
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                )
                OutlinedTextField(
                    value = mem.rerankerModel,
                    onValueChange = { value -> update { it.copy(rerankerModel = value) } },
                    label = { Text(stringResource(R.string.runconfig_memory_reranker_model)) },
                    supportingText = {
                        Text(stringResource(R.string.runconfig_memory_reranker_model_hint))
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                )
                OutlinedTextField(
                    value = mem.rerankerApiKey,
                    onValueChange = { value -> update { it.copy(rerankerApiKey = value) } },
                    label = { Text(stringResource(R.string.runconfig_memory_reranker_key)) },
                    supportingText = {
                        Text(stringResource(R.string.runconfig_memory_reranker_key_hint))
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                )
                NumberField(
                    label = stringResource(R.string.runconfig_memory_reranker_multiplier),
                    hint = stringResource(R.string.runconfig_memory_reranker_multiplier_hint),
                    value = mem.rerankerMultiplier,
                    onValueChange = { value -> update { it.copy(rerankerMultiplier = value) } },
                )
                NumberField(
                    label = stringResource(R.string.runconfig_memory_reranker_timeout),
                    hint = stringResource(R.string.runconfig_memory_reranker_timeout_hint),
                    value = mem.rerankerTimeout,
                    decimal = true,
                    onValueChange = { value -> update { it.copy(rerankerTimeout = value) } },
                )
            }
        }
    }

    QwenSectionHeader(stringResource(R.string.runconfig_memory_embedding_title))
    QwenCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.runconfig_memory_embedding_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = mem.embeddingBackend,
                onValueChange = { value -> update { it.copy(embeddingBackend = value) } },
                label = { Text(stringResource(R.string.runconfig_memory_embedding_backend)) },
                supportingText = {
                    Text(stringResource(R.string.runconfig_memory_embedding_backend_hint))
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )
            OutlinedTextField(
                value = mem.embeddingModel,
                onValueChange = { value -> update { it.copy(embeddingModel = value) } },
                label = { Text(stringResource(R.string.runconfig_memory_embedding_model)) },
                supportingText = {
                    Text(stringResource(R.string.runconfig_memory_embedding_model_hint))
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )
            OutlinedTextField(
                value = mem.embeddingApiKey,
                onValueChange = { value -> update { it.copy(embeddingApiKey = value) } },
                label = { Text(stringResource(R.string.runconfig_memory_embedding_key)) },
                supportingText = {
                    Text(stringResource(R.string.runconfig_memory_embedding_key_hint))
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )
            OutlinedTextField(
                value = mem.embeddingBaseUrl,
                onValueChange = { value -> update { it.copy(embeddingBaseUrl = value) } },
                label = { Text(stringResource(R.string.runconfig_memory_embedding_base)) },
                supportingText = {
                    Text(stringResource(R.string.runconfig_memory_embedding_base_hint))
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )
            NumberField(
                label = stringResource(R.string.runconfig_memory_embedding_dimensions),
                hint = stringResource(R.string.runconfig_memory_embedding_dimensions_hint),
                value = mem.embeddingDimensions,
                onValueChange = { value -> update { it.copy(embeddingDimensions = value) } },
            )
            SwitchRow(
                title = stringResource(R.string.runconfig_memory_embedding_use_dimensions),
                subtitle = stringResource(R.string.runconfig_memory_embedding_use_dimensions_hint),
                checked = mem.embeddingUseDimensions == true,
                onCheckedChange = { value -> update { it.copy(embeddingUseDimensions = value) } },
            )
            NumberField(
                label = stringResource(R.string.runconfig_memory_embedding_health),
                hint = stringResource(R.string.runconfig_memory_embedding_health_hint),
                value = mem.embeddingHealthTimeout,
                decimal = true,
                onValueChange = { value -> update { it.copy(embeddingHealthTimeout = value) } },
            )
            SwitchRow(
                title = stringResource(R.string.runconfig_memory_embedding_cache),
                subtitle = stringResource(R.string.runconfig_memory_embedding_cache_hint),
                checked = mem.embeddingCache == true,
                onCheckedChange = { value -> update { it.copy(embeddingCache = value) } },
            )
            NumberField(
                label = stringResource(R.string.runconfig_memory_embedding_batch),
                hint = stringResource(R.string.runconfig_memory_embedding_batch_hint),
                value = mem.embeddingMaxBatch,
                onValueChange = { value -> update { it.copy(embeddingMaxBatch = value) } },
            )
            NumberField(
                label = stringResource(R.string.runconfig_memory_embedding_cache_size),
                hint = stringResource(R.string.runconfig_memory_embedding_cache_size_hint),
                value = mem.embeddingMaxCache,
                onValueChange = { value -> update { it.copy(embeddingMaxCache = value) } },
            )
            NumberField(
                label = stringResource(R.string.runconfig_memory_embedding_input),
                hint = stringResource(R.string.runconfig_memory_embedding_input_hint),
                value = mem.embeddingMaxInput,
                onValueChange = { value -> update { it.copy(embeddingMaxInput = value) } },
            )
            FlowRow(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                io.qwenpaw.node.ui.design.QwenChip(
                    label = stringResource(R.string.runconfig_memory_reindex_embedding),
                    selected = false,
                    onClick = { onReindex("embedding") },
                )
                io.qwenpaw.node.ui.design.QwenChip(
                    label = stringResource(R.string.runconfig_memory_reindex_undo),
                    selected = false,
                    onClick = onUndo,
                )
                io.qwenpaw.node.ui.design.QwenChip(
                    label = stringResource(R.string.runconfig_memory_test_embedding),
                    selected = false,
                    onClick = onTestEmbedding,
                )
            }
        }
    }

    QwenSectionHeader(stringResource(R.string.runconfig_memory_external_title)) {
        Text(
            text = stringResource(R.string.runconfig_memory_coming_soon),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
    QwenCard {
        Column(modifier = Modifier.padding(14.dp)) {
            SwitchRow(
                title = stringResource(R.string.runconfig_memory_daily_paper),
                subtitle = stringResource(R.string.runconfig_memory_daily_paper_hint),
                checked = mem.dailyPaperEnabled == true,
                onCheckedChange = { value -> update { it.copy(dailyPaperEnabled = value) } },
            )
            OutlinedTextField(
                value = mem.dailyPaperCron,
                onValueChange = { value -> update { it.copy(dailyPaperCron = value) } },
                label = { Text(stringResource(R.string.runconfig_memory_cron)) },
                supportingText = { Text(stringResource(R.string.runconfig_memory_cron_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )
            OutlinedTextField(
                value = mem.dailyPaperTopics,
                onValueChange = { value -> update { it.copy(dailyPaperTopics = value) } },
                label = { Text(stringResource(R.string.runconfig_memory_topics)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )
            SwitchRow(
                title = stringResource(R.string.runconfig_memory_hf_mirror),
                subtitle = stringResource(R.string.runconfig_memory_hf_mirror_hint),
                checked = mem.dailyPaperHfMirror == true,
                onCheckedChange = { value -> update { it.copy(dailyPaperHfMirror = value) } },
            )
            SwitchRow(
                title = stringResource(R.string.runconfig_memory_inbox_push),
                subtitle = stringResource(R.string.runconfig_memory_daily_paper_inbox_hint),
                checked = mem.dailyPaperInboxPush == true,
                onCheckedChange = { value -> update { it.copy(dailyPaperInboxPush = value) } },
            )
        }
    }
    QwenCard {
        Column(modifier = Modifier.padding(14.dp)) {
            SwitchRow(
                title = stringResource(R.string.runconfig_memory_auto_fin),
                subtitle = stringResource(R.string.runconfig_memory_auto_fin_hint),
                checked = mem.autoFinEnabled == true,
                onCheckedChange = { value -> update { it.copy(autoFinEnabled = value) } },
            )
            OutlinedTextField(
                value = mem.autoFinCron,
                onValueChange = { value -> update { it.copy(autoFinCron = value) } },
                label = { Text(stringResource(R.string.runconfig_memory_cron)) },
                supportingText = { Text(stringResource(R.string.runconfig_memory_cron_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )
            OutlinedTextField(
                value = mem.autoFinTopics,
                onValueChange = { value -> update { it.copy(autoFinTopics = value) } },
                label = { Text(stringResource(R.string.runconfig_memory_topics)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )
            NumberField(
                label = stringResource(R.string.runconfig_memory_fin_window),
                hint = stringResource(R.string.runconfig_memory_fin_window_hint),
                value = mem.autoFinWindowHours,
                decimal = true,
                onValueChange = { value -> update { it.copy(autoFinWindowHours = value) } },
            )
            SwitchRow(
                title = stringResource(R.string.runconfig_memory_inbox_push),
                subtitle = stringResource(R.string.runconfig_memory_fin_inbox_hint),
                checked = mem.autoFinInboxPush == true,
                onCheckedChange = { value -> update { it.copy(autoFinInboxPush = value) } },
            )
        }
    }

    Text(
        text = stringResource(R.string.runconfig_memory_fin_disclaimer),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
    )

    QwenSectionHeader(stringResource(R.string.runconfig_memory_dream_title))
    QwenCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.runconfig_memory_dream_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SwitchRow(
                title = stringResource(R.string.runconfig_memory_dream_enabled),
                subtitle = stringResource(R.string.runconfig_memory_dream_enabled_hint),
                checked = mem.dreamEnabled == true,
                onCheckedChange = { value -> update { it.copy(dreamEnabled = value) } },
            )
            OutlinedTextField(
                value = mem.dreamCron,
                onValueChange = { value -> update { it.copy(dreamCron = value) } },
                label = { Text(stringResource(R.string.runconfig_memory_cron)) },
                supportingText = {
                    Text(stringResource(R.string.runconfig_memory_dream_cron_hint))
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )
            SwitchRow(
                title = stringResource(R.string.runconfig_memory_inbox_push),
                subtitle = stringResource(R.string.runconfig_memory_dream_inbox_hint),
                checked = mem.dreamInboxPush == true,
                onCheckedChange = { value -> update { it.copy(dreamInboxPush = value) } },
            )
        }
    }
}

private enum class EnvField { LANGUAGE, TIMEZONE, WORKSPACE }

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MemoryBackendDropdown(
    value: String,
    options: List<MemoryBackendOption>,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val items = options.ifEmpty {
        value.takeIf { it.isNotBlank() }
            ?.let { listOf(MemoryBackendOption(it, it)) }
            .orEmpty()
    }
    val selectedLabel = items.firstOrNull { it.id == value }?.label ?: value
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { if (items.isNotEmpty()) expanded = it },
        modifier = Modifier.padding(vertical = 4.dp),
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.runconfig_memory_backend_label)) },
            supportingText = { Text(stringResource(R.string.runconfig_memory_hint)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            items.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        onSelect(option.id)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun EnvRow(
    label: String,
    value: String,
    hint: String,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let {
            Icon(
                imageVector = it,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(end = 10.dp)
                    .size(18.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            if (value.isNotBlank()) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (hint.isNotBlank()) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Icon(
            imageVector = QwenIcons.chevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun EnvChoiceDialog(
    title: String,
    options: List<Pair<String, String>>,
    current: String,
    saving: Boolean,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !saving) { onPick(value) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        if (value == current) {
                            Icon(
                                imageVector = QwenIcons.check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun EnvEditDialog(
    title: String,
    initial: String,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var value by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(enabled = !saving, onClick = { onSave(value.trim()) }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

private enum class RunningTab(val key: String, @StringRes val labelRes: Int) {
    WORKSPACE("workspace", R.string.runconfig_tab_workspace),
    EXECUTION("execution", R.string.runconfig_tab_execution),
    FAILURE("failure", R.string.runconfig_tab_failure),
    CONTEXT("context", R.string.runconfig_tab_context),
    MEMORY("memory", R.string.runconfig_tab_memory),
}

@Composable
private fun NumberField(
    label: String,
    hint: String,
    value: String,
    decimal: Boolean = false,
    enabled: Boolean = true,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        supportingText = { Text(hint) },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    )
}


private data class CustomLoopInfo(
    val id: String,
    val name: String,
    val description: String,
    val command: String,
    val enabled: Boolean,
    val gateCount: Int,
)

private fun customLoopInfos(items: kotlinx.serialization.json.JsonArray): List<CustomLoopInfo> =
    items.mapNotNull { element ->
        val obj = element as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
        val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return@mapNotNull null
        CustomLoopInfo(
            id = id,
            name = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: id,
            description = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            command = obj["slash_command"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            enabled = obj["enabled"]?.jsonPrimitive?.booleanOrNull == true,
            gateCount = (obj["gates"] as? kotlinx.serialization.json.JsonArray)?.size ?: 0,
        )
    }

@Composable
private fun CustomLoopPane(
    loop: CustomLoopInfo,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    QwenCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = loop.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    text = stringResource(R.string.runconfig_loop_custom),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
            if (loop.description.isNotBlank()) {
                Text(
                    text = loop.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Text(
                text = stringResource(
                    R.string.runconfig_custom_loop_summary,
                    loop.command,
                    loop.gateCount,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(top = 8.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QwenTextAction(
                    label = stringResource(R.string.runconfig_loop_edit),
                    onClick = onEdit,
                )
                QwenTextAction(
                    label = stringResource(R.string.runtime_loop_delete),
                    onClick = onDelete,
                )
            }
        }
    }
}

private data class ToolCallLimit(
    val tool: String = "",
    val calls: String = "",
)

private data class CustomGateDraft(
    val type: String,
    val enabled: Boolean = false,
    val params: Map<String, String> = emptyMap(),
    val stages: List<DoomStageForm> = emptyList(),
    val perTool: List<ToolCallLimit> = emptyList(),
)

private data class CustomGateSpec(
    val type: String,
    @androidx.annotation.StringRes val labelRes: Int,
    val defaultParams: Map<String, String> = emptyMap(),
    val exclusiveGroup: String? = null,
)

private val customGateSpecs = listOf(
    CustomGateSpec(
        "iteration",
        R.string.runconfig_guard_iteration,
        mapOf("max_iterations" to "40"),
        "limits",
    ),
    CustomGateSpec(
        "doom_loop",
        R.string.runconfig_guard_doom,
        mapOf("window_size" to "3", "similarity_threshold" to "1.0"),
        "safety",
    ),
    CustomGateSpec(
        "token_budget",
        R.string.runconfig_custom_gate_tokens,
        mapOf("max_total_tokens" to "120000"),
        "limits",
    ),
    CustomGateSpec(
        "timeout",
        R.string.runconfig_custom_gate_timeout,
        mapOf("max_seconds" to "1800"),
        "limits",
    ),
    CustomGateSpec(
        "tool_call_budget",
        R.string.runconfig_custom_gate_tools,
        mapOf("max_calls" to "30"),
        "limits",
    ),
    CustomGateSpec(
        "qualitative_rubric",
        R.string.runconfig_guard_rubric,
        emptyMap(),
        "quality",
    ),
    CustomGateSpec(
        "completion_rubric",
        R.string.runconfig_custom_gate_completion,
        emptyMap(),
        "quality",
    ),
)

private fun kotlinx.serialization.json.JsonObject?.text(key: String): String =
    (this?.get(key) as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull.orEmpty()

private fun kotlinx.serialization.json.JsonObject?.boolean(key: String): Boolean? =
    (this?.get(key) as? kotlinx.serialization.json.JsonPrimitive)?.booleanOrNull

private fun customGateDrafts(
    json: kotlinx.serialization.json.JsonObject?,
): List<CustomGateDraft> {
    val existing = (json?.get("gates") as? kotlinx.serialization.json.JsonArray)
        ?.mapNotNull { element ->
            val obj = element as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
            val type = obj.text("type").ifBlank { return@mapNotNull null }
            val spec = customGateSpecs.firstOrNull { it.type == type }
                ?: return@mapNotNull null
            val params = obj["params"] as? kotlinx.serialization.json.JsonObject
            val values = params?.mapNotNull { (key, value) ->
                val text = (value as? kotlinx.serialization.json.JsonPrimitive)?.content
                if (text != null) key to text else null
            }?.toMap().orEmpty()
            val stages = (params?.get("stages") as? kotlinx.serialization.json.JsonArray)
                ?.mapNotNull { stage ->
                    val stageObj = stage as? kotlinx.serialization.json.JsonObject
                        ?: return@mapNotNull null
                    DoomStageForm(
                        after = stageObj.text("after"),
                        action = stageObj.text("action").ifBlank { "modify_prompt" },
                        prompt = stageObj.text("prompt"),
                    )
                }.orEmpty()
            val perTool = (params?.get("per_tool")
                as? kotlinx.serialization.json.JsonObject)
                ?.mapNotNull { (tool, value) ->
                    val calls = (value
                        as? kotlinx.serialization.json.JsonPrimitive)?.content
                    if (tool.isBlank() || calls == null) null else ToolCallLimit(tool, calls)
                }.orEmpty()
            CustomGateDraft(
                type = type,
                enabled = obj.boolean("enabled") == true,
                params = spec.defaultParams + values - "stages",
                stages = stages,
                perTool = perTool,
            )
        }
        .orEmpty()
    val byType = existing.associateBy { it.type }
    return customGateSpecs.map { spec ->
        byType[spec.type] ?: CustomGateDraft(
            spec.type,
            params = spec.defaultParams,
        )
    }
}

@Composable
private fun CustomGateParamsEditor(
    gate: CustomGateDraft,
    onChange: (CustomGateDraft) -> Unit,
) {
    fun set(key: String, value: String) {
        onChange(gate.copy(params = gate.params + (key to value)))
    }
    Column(modifier = Modifier.padding(top = 4.dp)) {
        when (gate.type) {
            "iteration" -> NumberField(
                label = stringResource(R.string.runconfig_custom_param_max_iterations),
                hint = "",
                value = gate.params["max_iterations"].orEmpty(),
                onValueChange = { set("max_iterations", it) },
            )
            "doom_loop" -> {
                NumberField(
                    label = stringResource(R.string.runconfig_doom_window),
                    hint = stringResource(R.string.runconfig_doom_window_hint),
                    value = gate.params["window_size"].orEmpty(),
                    onValueChange = { set("window_size", it) },
                )
                NumberField(
                    label = stringResource(R.string.runconfig_doom_threshold),
                    hint = stringResource(R.string.runconfig_doom_threshold_hint),
                    value = gate.params["similarity_threshold"].orEmpty(),
                    decimal = true,
                    onValueChange = { set("similarity_threshold", it) },
                )
                Text(
                    text = stringResource(R.string.runconfig_doom_stages),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 6.dp),
                )
                gate.stages.forEachIndexed { stageIndex, stage ->
                    DoomStageEditor(
                        stage = stage,
                        onChange = { next ->
                            onChange(
                                gate.copy(
                                    stages = gate.stages.toMutableList().also {
                                        it[stageIndex] = next
                                    },
                                ),
                            )
                        },
                        onRemove = {
                            onChange(
                                gate.copy(
                                    stages = gate.stages.filterIndexed { i, _ ->
                                        i != stageIndex
                                    },
                                ),
                            )
                        },
                    )
                }
                QwenTextAction(
                    label = stringResource(R.string.runconfig_doom_add_rule),
                    onClick = {
                        onChange(
                            gate.copy(
                                stages = gate.stages + DoomStageForm(
                                    after = "3",
                                    action = "modify_prompt",
                                ),
                            ),
                        )
                    },
                )
            }
            "token_budget" -> {
                NumberField(
                    label = stringResource(R.string.runconfig_custom_param_total_tokens),
                    hint = "",
                    value = gate.params["max_total_tokens"].orEmpty(),
                    onValueChange = { set("max_total_tokens", it) },
                )
                NumberField(
                    label = stringResource(R.string.runconfig_custom_param_prompt_tokens),
                    hint = stringResource(R.string.runconfig_custom_param_optional),
                    value = gate.params["max_prompt_tokens"].orEmpty(),
                    onValueChange = { set("max_prompt_tokens", it) },
                )
                NumberField(
                    label = stringResource(R.string.runconfig_custom_param_completion_tokens),
                    hint = stringResource(R.string.runconfig_custom_param_optional),
                    value = gate.params["max_completion_tokens"].orEmpty(),
                    onValueChange = { set("max_completion_tokens", it) },
                )
            }
            "timeout" -> NumberField(
                label = stringResource(R.string.runconfig_custom_param_seconds),
                hint = "",
                value = gate.params["max_seconds"].orEmpty(),
                decimal = true,
                onValueChange = { set("max_seconds", it) },
            )
            "tool_call_budget" -> {
                NumberField(
                    label = stringResource(R.string.runconfig_custom_param_max_calls),
                    hint = "",
                    value = gate.params["max_calls"].orEmpty(),
                    onValueChange = { set("max_calls", it) },
                )
                Text(
                    text = stringResource(R.string.runconfig_custom_param_per_tool),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 6.dp),
                )
                gate.perTool.forEachIndexed { limitIndex, limit ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = limit.tool,
                            onValueChange = { value ->
                                onChange(
                                    gate.copy(
                                        perTool = gate.perTool.toMutableList().also {
                                            it[limitIndex] = limit.copy(tool = value)
                                        },
                                    ),
                                )
                            },
                            label = { Text(stringResource(R.string.runconfig_custom_param_tool)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.size(6.dp))
                        OutlinedTextField(
                            value = limit.calls,
                            onValueChange = { value ->
                                onChange(
                                    gate.copy(
                                        perTool = gate.perTool.toMutableList().also {
                                            it[limitIndex] = limit.copy(calls = value)
                                        },
                                    ),
                                )
                            },
                            label = { Text(stringResource(R.string.runconfig_custom_param_calls)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                onChange(
                                    gate.copy(
                                        perTool = gate.perTool.filterIndexed { i, _ ->
                                            i != limitIndex
                                        },
                                    ),
                                )
                            },
                        ) {
                            Text(stringResource(R.string.action_remove))
                        }
                    }
                }
                QwenTextAction(
                    label = stringResource(R.string.runconfig_custom_param_add_tool),
                    onClick = {
                        onChange(gate.copy(perTool = gate.perTool + ToolCallLimit()))
                    },
                )
            }
            "qualitative_rubric" -> {
                SwitchRow(
                    title = stringResource(R.string.runconfig_rubric_decision_model),
                    subtitle = stringResource(R.string.runconfig_rubric_decision_hint),
                    checked = gate.params["use_decision_model"] == "true",
                    onCheckedChange = { set("use_decision_model", it.toString()) },
                )
                OutlinedTextField(
                    value = gate.params["rubric"].orEmpty(),
                    onValueChange = { set("rubric", it) },
                    label = { Text(stringResource(R.string.runconfig_custom_param_rubric)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                NumberField(
                    label = stringResource(R.string.runconfig_custom_param_max_evaluations),
                    hint = "",
                    value = gate.params["max_evaluations"].orEmpty(),
                    onValueChange = { set("max_evaluations", it) },
                )
            }
            "completion_rubric" -> {
                OutlinedTextField(
                    value = gate.params["prompt"].orEmpty(),
                    onValueChange = { set("prompt", it) },
                    label = { Text(stringResource(R.string.runconfig_custom_param_prompt)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = gate.params["completion_signal"]
                        .orEmpty()
                        .ifBlank { "COMPLETED" },
                    onValueChange = { set("completion_signal", it) },
                    label = { Text(stringResource(R.string.runconfig_custom_param_signal)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                NumberField(
                    label = stringResource(R.string.runconfig_custom_param_max_evaluations),
                    hint = "",
                    value = gate.params["max_evaluations"].orEmpty(),
                    onValueChange = { set("max_evaluations", it) },
                )
            }
        }
    }
}

private fun customGateParamsJson(gate: CustomGateDraft): kotlinx.serialization.json.JsonObject =
    buildJsonObject {
        gate.params.forEach { (key, value) ->
            if (value.isBlank()) return@forEach
            when (key) {
                "use_decision_model" ->
                    value.toBooleanStrictOrNull()?.let { put(key, it) }
                "similarity_threshold", "max_seconds" ->
                    value.toDoubleOrNull()?.let { put(key, it) }
                "rubric", "prompt", "completion_signal" ->
                    put(key, value)
                else -> value.toIntOrNull()?.let { put(key, it) }
            }
        }
        if (gate.perTool.isNotEmpty()) {
            put(
                "per_tool",
                buildJsonObject {
                    gate.perTool.forEach { limit ->
                        limit.calls.trim().toIntOrNull()?.let {
                            put(limit.tool.trim(), it)
                        }
                    }
                },
            )
        }
        if (gate.stages.isNotEmpty()) {
            put(
                "stages",
                buildJsonArray {
                    gate.stages.forEach { stage ->
                        add(
                            buildJsonObject {
                                put("after", stage.after.trim().toIntOrNull() ?: 1)
                                put("action", stage.action)
                                put("prompt", stage.prompt)
                            },
                        )
                    }
                },
            )
        }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomLoopSheet(
    saving: Boolean,
    initialJson: kotlinx.serialization.json.JsonObject? = null,
    onSave: (String, String, String, Boolean, List<CustomGateDraft>) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(initialJson) {
        mutableStateOf(initialJson.text("name"))
    }
    var command by remember(initialJson) {
        mutableStateOf(initialJson.text("slash_command").ifBlank { initialJson.text("id") })
    }
    var description by remember(initialJson) {
        mutableStateOf(initialJson.text("description"))
    }
    var enabled by remember(initialJson) {
        mutableStateOf(initialJson.boolean("enabled") ?: true)
    }
    var gates by remember(initialJson) {
        mutableStateOf(customGateDrafts(initialJson))
    }
    val canSave = name.isNotBlank() && command.isNotBlank() &&
        gates.any { it.enabled } && !saving
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .qwenSheetMaxHeight(0.9f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SheetTitle(stringResource(R.string.runconfig_custom_loop_title), onDismiss)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.runconfig_custom_loop_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = command,
                onValueChange = { command = it },
                label = { Text(stringResource(R.string.runconfig_custom_loop_command)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text(stringResource(R.string.runconfig_custom_loop_description)) },
                modifier = Modifier.fillMaxWidth(),
            )
            SwitchRow(
                title = stringResource(R.string.runconfig_custom_loop_enabled),
                subtitle = stringResource(R.string.runconfig_custom_loop_enabled_hint),
                checked = enabled,
                onCheckedChange = { enabled = it },
            )
            Text(
                text = stringResource(R.string.runconfig_custom_template),
                style = MaterialTheme.typography.labelMedium,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "blank" to R.string.runconfig_custom_template_blank,
                    "safe" to R.string.runconfig_custom_template_safe,
                    "research" to R.string.runconfig_custom_template_research,
                    "quality" to R.string.runconfig_custom_template_quality,
                ).forEach { (id, labelRes) ->
                    io.qwenpaw.node.ui.design.QwenChip(
                        label = stringResource(labelRes),
                        selected = false,
                        onClick = {
                            val enabledTypes = when (id) {
                                "safe" -> setOf("iteration", "doom_loop")
                                "research" -> setOf(
                                    "iteration",
                                    "token_budget",
                                    "timeout",
                                )
                                "quality" -> setOf("iteration", "qualitative_rubric")
                                else -> emptySet()
                            }
                            gates = gates.map { gate ->
                                gate.copy(enabled = gate.type in enabledTypes)
                            }
                        },
                    )
                }
            }
            Text(
                text = stringResource(R.string.runconfig_custom_loop_gates),
                style = MaterialTheme.typography.labelMedium,
            )
            customGateSpecs.forEach { spec ->
                val index = gates.indexOfFirst { it.type == spec.type }
                val gate = gates[index]
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(spec.labelRes),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = gate.enabled,
                            onCheckedChange = { checked ->
                                gates = gates.mapIndexed { i, item ->
                                    when {
                                        i == index -> item.copy(enabled = checked)
                                        checked && spec.exclusiveGroup != null &&
                                            customGateSpecs.firstOrNull { it.type == item.type }
                                                ?.exclusiveGroup == spec.exclusiveGroup ->
                                            item.copy(enabled = false)
                                        else -> item
                                    }
                                }
                            },
                            colors = io.qwenpaw.node.ui.theme.qwenSwitchColors(),
                        )
                    }
                    if (gate.enabled) {
                        CustomGateParamsEditor(
                            gate = gate,
                            onChange = { next ->
                                gates = gates.mapIndexed { i, item ->
                                    if (i == index) next else item
                                }
                            },
                        )
                    }
                }
            }
            Button(
                enabled = canSave,
                onClick = { onSave(name.trim(), command.trim(), description.trim(), enabled, gates) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.action_save))
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
