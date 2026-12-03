package io.qwenpaw.node.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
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
import kotlinx.serialization.json.contentOrNull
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
) {
    val baseline = remember(state.raw) { state.form }
    var form by remember(state.raw) { mutableStateOf(state.form) }
    val dirty = form != baseline
    var approvalMenu by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(initialTab) }

    LaunchedEffect(Unit) {
        onEnsureLoaded()
        onLoadAgentExtras()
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
                onAction = { onSave(form) },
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
                    backends = state.memoryBackends,
                    approvalMenu = approvalMenu,
                    onApprovalMenu = { approvalMenu = it },
                    language = state.language,
                    timezone = state.timezone,
                    projectDir = state.projectDir,
                    envSaving = state.envSaving,
                    onSaveLanguage = onSaveLanguage,
                    onSaveTimezone = onSaveTimezone,
                    onSaveProjectDir = onSaveProjectDir,
                    onOpenAgentModels = onOpenAgentModels,
                    codingEnabled = agentExtras.codingEnabled,
                    onSetCodingEnabled = onSetCodingEnabled,
                    modelRows = modelRows,
                    fallbackEnabled = fallbackEnabled,
                    onFallbackEnabled = onFallbackEnabled,
                )

                RunningTab.EXECUTION -> ExecutionTab(
                    form = form,
                    onForm = { form = it },
                    approvalMenu = approvalMenu,
                    onApprovalMenu = { approvalMenu = it },
                    loops = agentExtras.loops,
                    customLoops = agentExtras.customLoops,
                    onLoopCreate = onLoopCreate,
                    onLoopEdit = onLoopEdit,
                    onLoopDuplicate = onLoopDuplicate,
                    onLoopDelete = onLoopDelete,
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
}

@Composable
private fun ReactTab(
    form: RunningConfigForm,
    onForm: (RunningConfigForm) -> Unit,
    backends: List<MemoryBackendOption>,
    approvalMenu: Boolean,
    onApprovalMenu: (Boolean) -> Unit,
    language: String,
    timezone: String,
    projectDir: String,
    envSaving: Boolean,
    onSaveLanguage: (String) -> Unit,
    onSaveTimezone: (String) -> Unit,
    onSaveProjectDir: (String) -> Unit,
    onOpenAgentModels: (() -> Unit)? = null,
    codingEnabled: Boolean = false,
    onSetCodingEnabled: (Boolean) -> Unit = {},
    modelRows: List<Pair<String, String>> = emptyList(),
    fallbackEnabled: Boolean = false,
    onFallbackEnabled: (Boolean) -> Unit = {},
) {
    var envDialog by remember { mutableStateOf<EnvField?>(null) }
    QwenSectionHeader(stringResource(R.string.runconfig_env_basic))
    QwenCard {
        Column {
            EnvRow(
                label = stringResource(R.string.runconfig_env_language),
                value = language,
                hint = stringResource(R.string.runconfig_env_language_hint),
                icon = QwenIcons.languages,
                onClick = { envDialog = EnvField.LANGUAGE },
            )
            Divider()
            EnvRow(
                label = stringResource(R.string.runconfig_env_timezone),
                value = timezone,
                hint = stringResource(R.string.runconfig_env_timezone_hint),
                icon = QwenIcons.clock,
                onClick = { envDialog = EnvField.TIMEZONE },
            )
            Divider()
            EnvRow(
                label = stringResource(R.string.runconfig_env_workspace),
                value = projectDir,
                hint = stringResource(R.string.runconfig_env_workspace_hint),
                icon = QwenIcons.folder,
                onClick = { envDialog = EnvField.WORKSPACE },
            )
        }
    }
    envDialog?.let { field ->
        if (field == EnvField.WORKSPACE) {
            EnvEditDialog(
                title = stringResource(R.string.runconfig_env_workspace),
                initial = projectDir,
                saving = envSaving,
                onDismiss = { envDialog = null },
                onSave = {
                    onSaveProjectDir(it)
                    envDialog = null
                },
            )
        } else {
            val options = if (field == EnvField.LANGUAGE) {
                listOf(
                    "zh" to stringResource(R.string.lang_name_zh),
                    "en" to stringResource(R.string.lang_name_en),
                )
            } else {
                val deviceZone = remember {
                    java.time.ZoneId.systemDefault().id
                }
                listOf(
                    "Asia/Shanghai" to "Asia/Shanghai",
                    deviceZone to stringResource(R.string.runconfig_tz_device, deviceZone),
                    "UTC" to "UTC",
                    "Asia/Tokyo" to "Asia/Tokyo",
                    "Europe/London" to "Europe/London",
                    "America/New_York" to "America/New_York",
                ).distinctBy { it.first }
            }
            EnvChoiceDialog(
                title = stringResource(
                    if (field == EnvField.LANGUAGE) R.string.runconfig_env_language
                    else R.string.runconfig_env_timezone,
                ),
                options = options,
                current = if (field == EnvField.LANGUAGE) language else timezone,
                saving = envSaving,
                onPick = {
                    if (field == EnvField.LANGUAGE) onSaveLanguage(it) else onSaveTimezone(it)
                    envDialog = null
                },
                onDismiss = { envDialog = null },
            )
        }
    }

    onOpenAgentModels?.let { open ->
        QwenSectionHeader(stringResource(R.string.runconfig_models_title))
        QwenCard {
            Column {
                if (modelRows.isEmpty()) {
                    EnvRow(
                        label = stringResource(R.string.runconfig_models_title),
                        value = stringResource(R.string.runconfig_agent_models_open),
                        hint = stringResource(R.string.runconfig_agent_models_open),
                        onClick = open,
                    )
                } else {
                    modelRows.forEachIndexed { index, (label, value) ->
                        if (index > 0) Divider()
                        EnvRow(
                            label = label,
                            value = value,
                            hint = "",
                            onClick = open,
                        )
                        if (index == modelRows.lastIndex - 1) {
                            Divider()
                            SwitchRow(
                                title = stringResource(R.string.models_rework_agent_fallback),
                                subtitle = stringResource(R.string.models_rework_agent_fallback_hint),
                                checked = fallbackEnabled,
                                onCheckedChange = onFallbackEnabled,
                            )
                        }
                    }
                }
            }
        }
    }

    QwenSectionHeader(stringResource(R.string.runconfig_section_run))
    QwenCard {
        Column {
            SwitchRow(
                title = stringResource(R.string.runconfig_code_mode),
                subtitle = stringResource(R.string.runconfig_code_mode_hint),
                checked = codingEnabled,
                onCheckedChange = onSetCodingEnabled,
            )
            Divider()
            SwitchRow(
                title = stringResource(R.string.runconfig_auto_title),
                subtitle = stringResource(R.string.runconfig_auto_title_hint),
                checked = form.autoTitleEnabled,
                onCheckedChange = { onForm(form.copy(autoTitleEnabled = it)) },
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
        }
    }



    QwenSectionHeader(stringResource(R.string.runconfig_section_memory))
    QwenCard {
        Box {
            var menu by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = backends.isNotEmpty()) { menu = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = form.memoryManagerBackend.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.runconfig_memory_empty),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(R.string.runconfig_memory_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (backends.isNotEmpty()) {
                    Icon(
                        imageVector = QwenIcons.chevronDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            DropdownMenu(
                expanded = menu,
                onDismissRequest = { menu = false },
                modifier = Modifier.widthIn(max = 360.dp),
            ) {
                backends.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        trailingIcon = if (option.id == form.memoryManagerBackend) {
                            {
                                Icon(
                                    imageVector = QwenIcons.check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        } else {
                            null
                        },
                        onClick = {
                            onForm(form.copy(memoryManagerBackend = option.id))
                            menu = false
                        },
                    )
                }
            }
        }
    }

}

@Composable
private fun ExecutionTab(
    form: RunningConfigForm,
    onForm: (RunningConfigForm) -> Unit,
    approvalMenu: Boolean,
    onApprovalMenu: (Boolean) -> Unit,
    loops: kotlinx.serialization.json.JsonArray,
    customLoops: kotlinx.serialization.json.JsonArray,
    onLoopCreate: () -> Unit,
    onLoopEdit: (String) -> Unit,
    onLoopDuplicate: (String) -> Unit,
    onLoopDelete: (String) -> Unit,
) {
    QwenSectionHeader(stringResource(R.string.runconfig_loop_title))
    QwenCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.runconfig_loop_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val options = remember(loops, customLoops) { loopOptions(loops, customLoops) }
            var selectedId by rememberSaveable { mutableStateOf("") }
            var menu by remember { mutableStateOf(false) }
            val selected = options.firstOrNull { it.id == selectedId } ?: options.firstOrNull()
            Spacer(Modifier.height(6.dp))
            Box {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = options.isNotEmpty()) { menu = true }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selected?.name ?: stringResource(R.string.runconfig_loop_title),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        selected?.description?.takeIf { it.isNotBlank() }?.let { description ->
                            Text(
                                text = description,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (options.isNotEmpty()) {
                        Icon(
                            imageVector = QwenIcons.chevronDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                DropdownMenu(
                    expanded = menu,
                    onDismissRequest = { menu = false },
                    modifier = Modifier.widthIn(max = 360.dp),
                ) {
                    options.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(option.name, style = MaterialTheme.typography.bodyMedium)
                                        Spacer(Modifier.size(6.dp))
                                        Text(
                                            text = stringResource(
                                                if (option.custom) {
                                                    R.string.runconfig_loop_custom
                                                } else {
                                                    R.string.runconfig_loop_builtin
                                                },
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (option.description.isNotBlank()) {
                                        Text(
                                            text = option.description,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            },
                            trailingIcon = if (option.id == selected?.id) {
                                {
                                    Icon(
                                        imageVector = QwenIcons.check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = {
                                selectedId = option.id
                                menu = false
                            },
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                selected?.takeIf { it.custom }?.let { option ->
                    TextButton(onClick = { onLoopEdit(option.id) }) {
                        Text(stringResource(R.string.runconfig_loop_edit))
                    }
                    TextButton(onClick = { onLoopDuplicate(option.id) }) {
                        Text(stringResource(R.string.runtime_loop_duplicate))
                    }
                    TextButton(onClick = { onLoopDelete(option.id) }) {
                        Text(stringResource(R.string.runtime_loop_delete))
                    }
                }
                TextButton(onClick = onLoopCreate) {
                    Text(stringResource(R.string.runconfig_loop_new))
                }
            }
        }
    }

    QwenSectionHeader(stringResource(R.string.runconfig_run_guard_title))
    QwenCard {
        Column {
            SwitchRow(
                title = stringResource(R.string.runconfig_guard_iteration),
                subtitle = stringResource(R.string.runconfig_guard_iteration_hint),
                checked = form.iterationGuard == true,
                onCheckedChange = { onForm(form.copy(iterationGuard = it)) },
            )
            Divider()
            SwitchRow(
                title = stringResource(R.string.runconfig_guard_doom),
                subtitle = stringResource(R.string.runconfig_guard_doom_hint),
                checked = form.doomLoopGuard == true,
                onCheckedChange = { onForm(form.copy(doomLoopGuard = it)) },
            )
            Divider()
            SwitchRow(
                title = stringResource(R.string.runconfig_guard_rubric),
                subtitle = stringResource(R.string.runconfig_guard_rubric_hint),
                checked = form.rubricGuard == true,
                onCheckedChange = { onForm(form.copy(rubricGuard = it)) },
            )
        }
    }

    QwenSectionHeader(stringResource(R.string.runconfig_section_approval))
    QwenCard {
        Box {
            val current = APPROVAL_OPTIONS.firstOrNull { it.code == form.approvalLevel }
            val visual = approvalVisual(current?.code)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onApprovalMenu(true) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(visual.tint.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = visual.icon,
                        contentDescription = null,
                        tint = visual.tint,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(Modifier.size(11.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = current?.label
                            ?: stringResource(R.string.runconfig_approval_unknown),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = current?.hint
                            ?: stringResource(R.string.runconfig_approval_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = QwenIcons.chevronDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(
                expanded = approvalMenu,
                onDismissRequest = { onApprovalMenu(false) },
                modifier = Modifier.widthIn(max = 360.dp),
            ) {
                APPROVAL_OPTIONS.forEach { option ->
                    val itemVisual = approvalVisual(option.code)
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    text = option.hint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = itemVisual.icon,
                                contentDescription = null,
                                tint = itemVisual.tint,
                            )
                        },
                        trailingIcon = if (form.approvalLevel == option.code) {
                            {
                                Icon(
                                    imageVector = QwenIcons.check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        } else {
                            null
                        },
                        onClick = {
                            onForm(form.copy(approvalLevel = option.code))
                            onApprovalMenu(false)
                        },
                    )
                }
            }
        }
    }

}

private data class LoopOption(
    val id: String,
    val name: String,
    val description: String,
    val custom: Boolean,
)

private fun loopOptions(
    loops: kotlinx.serialization.json.JsonArray,
    customLoops: kotlinx.serialization.json.JsonArray,
): List<LoopOption> {
    fun parse(items: kotlinx.serialization.json.JsonArray, custom: Boolean): List<LoopOption> =
        items.mapNotNull { element ->
            val obj = element as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
            val id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (id.isBlank()) return@mapNotNull null
            LoopOption(
                id = id,
                name = obj["name"]?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() } ?: id,
                description = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                custom = custom,
            )
        }
    return parse(loops, custom = false) + parse(customLoops, custom = true)
}

@Composable
private fun FailureTab(form: RunningConfigForm, onForm: (RunningConfigForm) -> Unit) {
    QwenSectionHeader(stringResource(R.string.runconfig_section_model))
    QwenCard {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            SwitchRow(
                title = stringResource(R.string.runconfig_retry_title),
                subtitle = stringResource(R.string.runconfig_retry_hint),
                checked = form.llmRetryEnabled,
                onCheckedChange = { onForm(form.copy(llmRetryEnabled = it)) },
            )
            Divider()
            NumberField(
                label = stringResource(R.string.runconfig_max_retries),
                hint = stringResource(R.string.runconfig_max_retries_hint),
                value = form.llmMaxRetries,
                onValueChange = { onForm(form.copy(llmMaxRetries = it)) },
            )
            NumberField(
                label = stringResource(R.string.runconfig_backoff_base),
                hint = stringResource(R.string.runconfig_backoff_base_hint),
                value = form.llmBackoffBase,
                decimal = true,
                onValueChange = { onForm(form.copy(llmBackoffBase = it)) },
            )
            NumberField(
                label = stringResource(R.string.runconfig_backoff_cap),
                hint = stringResource(R.string.runconfig_backoff_cap_hint),
                value = form.llmBackoffCap,
                decimal = true,
                onValueChange = { onForm(form.copy(llmBackoffCap = it)) },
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
                    modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
                )
            }
        }
    }
    QwenSectionHeader(stringResource(R.string.runconfig_section_rate))
    QwenCard {
        Column(modifier = Modifier.padding(14.dp)) {
            NumberField(
                label = stringResource(R.string.runconfig_rate_concurrent),
                hint = stringResource(R.string.runconfig_rate_concurrent_hint),
                value = form.llmMaxConcurrent,
                onValueChange = { onForm(form.copy(llmMaxConcurrent = it)) },
            )
            NumberField(
                label = stringResource(R.string.runconfig_rate_qpm),
                hint = stringResource(R.string.runconfig_rate_qpm_hint),
                value = form.llmMaxQpm,
                onValueChange = { onForm(form.copy(llmMaxQpm = it)) },
            )
            NumberField(
                label = stringResource(R.string.runconfig_rate_pause),
                hint = stringResource(R.string.runconfig_rate_pause_hint),
                value = form.llmRateLimitPause,
                decimal = true,
                onValueChange = { onForm(form.copy(llmRateLimitPause = it)) },
            )
            NumberField(
                label = stringResource(R.string.runconfig_rate_jitter),
                hint = stringResource(R.string.runconfig_rate_jitter_hint),
                value = form.llmRateLimitJitter,
                decimal = true,
                onValueChange = { onForm(form.copy(llmRateLimitJitter = it)) },
            )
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
            Text(
                text = stringResource(R.string.runconfig_compact_threshold),
                style = MaterialTheme.typography.labelMedium,
            )
            FlowRow(
                modifier = Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("0.1", "0.5", "0.8", "0.9").forEach { ratio ->
                    io.qwenpaw.node.ui.design.QwenChip(
                        label = ratio,
                        selected = form.compactThresholdRatio == ratio,
                        onClick = { onForm(form.copy(compactThresholdRatio = ratio)) },
                    )
                }
            }
            Text(
                text = stringResource(R.string.runconfig_reserve),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 12.dp),
            )
            FlowRow(
                modifier = Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("0.01", "0.1", "0.15", "0.3").forEach { ratio ->
                    io.qwenpaw.node.ui.design.QwenChip(
                        label = stringResource(R.string.runconfig_context_reserve_chip, ratio),
                        selected = form.reserveThresholdRatio == ratio,
                        onClick = { onForm(form.copy(reserveThresholdRatio = ratio)) },
                    )
                }
            }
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
private fun MemoryStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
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
) {
    QwenSectionHeader(stringResource(R.string.runconfig_section_memory))
    QwenCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.runconfig_memory_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            val workerState = status.jsonText("runtime", "worker", "status") ?: "-"
            val pending = status.jsonText("runtime", "worker", "queue_pending") ?: "0"
            val running = status.jsonText("runtime", "worker", "tasks_running") ?: "0"
            val total = status.jsonText("components_total")
                ?: runtime.jsonText("components_total") ?: "-"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MemoryStat(workerState, stringResource(R.string.runconfig_memory_stat_status), Modifier.weight(1f))
                MemoryStat("$pending+$running", stringResource(R.string.runconfig_memory_stat_jobs), Modifier.weight(1f))
                MemoryStat(total, stringResource(R.string.runconfig_memory_stat_resources), Modifier.weight(1f))
            }
            FlowRow(
                modifier = Modifier.padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (!busy) {
                    QwenTextAction(
                        label = stringResource(R.string.debug_refresh),
                        onClick = onRefresh,
                    )
                    QwenTextAction(
                        label = stringResource(R.string.runconfig_memory_reindex_bm25),
                        onClick = { onReindex("bm25") },
                    )
                    QwenTextAction(
                        label = stringResource(R.string.runconfig_memory_reindex_undo),
                        onClick = onUndo,
                    )
                    QwenTextAction(
                        label = stringResource(R.string.runconfig_memory_test_embedding),
                        onClick = onTestEmbedding,
                    )
                    QwenTextAction(
                        label = stringResource(R.string.runconfig_memory_reindex_embedding),
                        onClick = { onReindex("embedding") },
                    )
                    if (status != null || error != null || notice != null) {
                        QwenTextAction(
                            label = stringResource(R.string.runconfig_action_clear_notice),
                            onClick = onDismiss,
                        )
                    }
                }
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
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                )
                OutlinedTextField(
                    value = mem.rerankerModel,
                    onValueChange = { value -> update { it.copy(rerankerModel = value) } },
                    label = { Text(stringResource(R.string.runconfig_memory_reranker_model)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                )
                OutlinedTextField(
                    value = mem.rerankerApiKey,
                    onValueChange = { value -> update { it.copy(rerankerApiKey = value) } },
                    label = { Text(stringResource(R.string.runconfig_memory_reranker_key)) },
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
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )
            OutlinedTextField(
                value = mem.embeddingApiKey,
                onValueChange = { value -> update { it.copy(embeddingApiKey = value) } },
                label = { Text(stringResource(R.string.runconfig_memory_embedding_key)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )
            OutlinedTextField(
                value = mem.embeddingBaseUrl,
                onValueChange = { value -> update { it.copy(embeddingBaseUrl = value) } },
                label = { Text(stringResource(R.string.runconfig_memory_embedding_base)) },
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
        }
    }

    QwenSectionHeader(stringResource(R.string.runconfig_memory_external_title))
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
            Divider()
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
                supportingText = { Text(stringResource(R.string.runconfig_memory_cron_hint)) },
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
            Text(
                text = value.takeIf { it.isNotBlank() } ?: hint,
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
