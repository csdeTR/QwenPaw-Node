package io.qwenpaw.node.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenSegmented
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.chat.APPROVAL_OPTIONS
import io.qwenpaw.node.ui.chat.approvalVisual
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.theme.QwenIcons
import kotlinx.serialization.json.contentOrNull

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
    onOpenLoops: () -> Unit,
    onDismissNotice: () -> Unit,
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
) {
    var form by remember(state.raw) { mutableStateOf(state.form) }
    var approvalMenu by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(RunningTab.WORKSPACE.key) }

    LaunchedEffect(Unit) { onEnsureLoaded() }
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
                action = stringResource(R.string.action_save),
                busy = state.saving,
                onAction = { onSave(form) },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            QwenSegmented(
                segments = RunningTab.entries.map {
                    QwenSegment(key = it.key, label = stringResource(it.labelRes))
                },
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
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
                    onOpenAgentModels = onOpenAgentModels,
                )

                RunningTab.EXECUTION -> ExecutionTab(
                    form = form,
                    onForm = { form = it },
                    approvalMenu = approvalMenu,
                    onApprovalMenu = { approvalMenu = it },
                    onOpenLoops = onOpenLoops,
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
}

@Composable
private fun ReactTab(
    form: RunningConfigForm,
    onForm: (RunningConfigForm) -> Unit,
    backends: List<MemoryBackendOption>,
    approvalMenu: Boolean,
    onApprovalMenu: (Boolean) -> Unit,
    onOpenAgentModels: (() -> Unit)? = null,
) {
    SectionHeader(stringResource(R.string.runconfig_section_react))
    Card {
        Column(modifier = Modifier.padding(14.dp)) {
            NumberField(
                label = stringResource(R.string.runconfig_max_iters),
                hint = stringResource(R.string.runconfig_max_iters_hint),
                value = form.maxIters,
                onValueChange = { onForm(form.copy(maxIters = it)) },
            )
            NumberField(
                label = stringResource(R.string.runconfig_max_input_length),
                hint = stringResource(R.string.runconfig_max_input_length_hint),
                value = form.maxInputLength,
                onValueChange = { onForm(form.copy(maxInputLength = it)) },
            )
            NumberField(
                label = stringResource(R.string.runconfig_history_length),
                hint = stringResource(R.string.runconfig_history_length_hint),
                value = form.historyMaxLength,
                onValueChange = { onForm(form.copy(historyMaxLength = it)) },
            )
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
            Spacer(Modifier.size(4.dp))
            SwitchRow(
                title = stringResource(R.string.runconfig_auto_title),
                subtitle = stringResource(R.string.runconfig_auto_title_hint),
                checked = form.autoTitleEnabled,
                onCheckedChange = { onForm(form.copy(autoTitleEnabled = it)) },
            )
            onOpenAgentModels?.let { open ->
                Divider()
                TextButton(onClick = open) {
                    Text(stringResource(R.string.runconfig_agent_models_open))
                }
            }
        }
    }

    SectionHeader(stringResource(R.string.runconfig_section_memory))
    Card {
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
    onOpenLoops: () -> Unit,
) {
    SectionHeader(stringResource(R.string.runconfig_section_approval))
    Card {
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

    SectionHeader(stringResource(R.string.runconfig_section_loop_tab))
    Card {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.runconfig_loop_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onOpenLoops) {
                Text(stringResource(R.string.runconfig_loop_open))
            }
        }
    }
}

@Composable
private fun FailureTab(form: RunningConfigForm, onForm: (RunningConfigForm) -> Unit) {
    SectionHeader(stringResource(R.string.runconfig_section_model))
    Card {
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
        }
    }
    SectionHeader(stringResource(R.string.runconfig_section_rate))
    Card {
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
    SectionHeader(stringResource(R.string.runconfig_section_compact))
    Card {
        Column(modifier = Modifier.padding(14.dp)) {
            NumberField(
                label = stringResource(R.string.runconfig_compact_threshold),
                hint = stringResource(R.string.runconfig_compact_threshold_hint),
                value = form.compactThresholdRatio,
                decimal = true,
                onValueChange = { onForm(form.copy(compactThresholdRatio = it)) },
            )
        }
    }
}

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
    SectionHeader(stringResource(R.string.runconfig_section_memory))
    Card {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.runconfig_memory_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            fun pairs(obj: kotlinx.serialization.json.JsonObject?): List<Pair<String, String>> =
                obj?.entries.orEmpty()
                    .mapNotNull { (key, value) ->
                        (value as? kotlinx.serialization.json.JsonPrimitive)
                            ?.contentOrNull
                            ?.let { key to it }
                    }
                    .take(12)
            pairs(status).forEach { (key, value) ->
                Text(
                    text = "$key: $value",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            if (runtime != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.runconfig_memory_runtime),
                    style = MaterialTheme.typography.labelMedium,
                )
                pairs(runtime).forEach { (key, value) ->
                    Text(
                        text = "$key: $value",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(enabled = !busy, onClick = onRefresh) {
                    Text(stringResource(R.string.debug_refresh))
                }
                TextButton(enabled = !busy, onClick = { onReindex("bm25") }) {
                    Text(stringResource(R.string.runconfig_memory_reindex_bm25))
                }
                TextButton(enabled = !busy, onClick = onUndo) {
                    Text(stringResource(R.string.runconfig_memory_reindex_undo))
                }
                TextButton(enabled = !busy, onClick = onTestEmbedding) {
                    Text(stringResource(R.string.runconfig_memory_test_embedding))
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
            if (status != null || error != null || notice != null) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.runconfig_action_clear_notice))
                }
            }
            TextButton(enabled = !busy, onClick = { onReindex("embedding") }) {
                Text(stringResource(R.string.runconfig_memory_reindex_embedding))
            }
        }
    }

    val mem = form.memory
    fun update(block: (MemoryConfigForm) -> MemoryConfigForm) {
        onForm(form.copy(memory = block(mem)))
    }

    SectionHeader(stringResource(R.string.runconfig_memory_auto_title))
    Card {
        Column(modifier = Modifier.padding(14.dp)) {
            NumberField(
                label = stringResource(R.string.runconfig_memory_auto_interval),
                hint = stringResource(R.string.runconfig_memory_auto_interval_hint),
                value = mem.autoMemoryInterval,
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

    SectionHeader(stringResource(R.string.runconfig_memory_search_title))
    Card {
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

    SectionHeader(stringResource(R.string.runconfig_memory_reranker_title))
    Card {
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

    SectionHeader(stringResource(R.string.runconfig_memory_embedding_title))
    Card {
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

    SectionHeader(stringResource(R.string.runconfig_memory_external_title))
    Card {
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

    SectionHeader(stringResource(R.string.runconfig_memory_dream_title))
    Card {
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
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        supportingText = { Text(hint) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    )
}
