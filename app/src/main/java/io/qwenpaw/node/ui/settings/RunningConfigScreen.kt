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
) {
    var form by remember(state.raw) { mutableStateOf(state.form) }
    var approvalMenu by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(RunningTab.REACT.key) }

    LaunchedEffect(Unit) { onEnsureLoaded() }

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

            when (RunningTab.entries.firstOrNull { it.key == tab } ?: RunningTab.REACT) {
                RunningTab.REACT -> ReactTab(
                    form = form,
                    onForm = { form = it },
                    backends = state.memoryBackends,
                    approvalMenu = approvalMenu,
                    onApprovalMenu = { approvalMenu = it },
                )

                RunningTab.RETRY -> {
                    SectionHeader(stringResource(R.string.runconfig_section_model))
                    Card {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                            SwitchRow(
                                title = stringResource(R.string.runconfig_retry_title),
                                subtitle = stringResource(R.string.runconfig_retry_hint),
                                checked = form.llmRetryEnabled,
                                onCheckedChange = { form = form.copy(llmRetryEnabled = it) },
                            )
                            Divider()
                            NumberField(
                                label = stringResource(R.string.runconfig_max_retries),
                                hint = stringResource(R.string.runconfig_max_retries_hint),
                                value = form.llmMaxRetries,
                                onValueChange = { form = form.copy(llmMaxRetries = it) },
                            )
                            NumberField(
                                label = stringResource(R.string.runconfig_backoff_base),
                                hint = stringResource(R.string.runconfig_backoff_base_hint),
                                value = form.llmBackoffBase,
                                decimal = true,
                                onValueChange = { form = form.copy(llmBackoffBase = it) },
                            )
                            NumberField(
                                label = stringResource(R.string.runconfig_backoff_cap),
                                hint = stringResource(R.string.runconfig_backoff_cap_hint),
                                value = form.llmBackoffCap,
                                decimal = true,
                                onValueChange = { form = form.copy(llmBackoffCap = it) },
                            )
                        }
                    }
                }

                RunningTab.RATE -> {
                    SectionHeader(stringResource(R.string.runconfig_section_rate))
                    Card {
                        Column(modifier = Modifier.padding(14.dp)) {
                            NumberField(
                                label = stringResource(R.string.runconfig_rate_concurrent),
                                hint = stringResource(R.string.runconfig_rate_concurrent_hint),
                                value = form.llmMaxConcurrent,
                                onValueChange = { form = form.copy(llmMaxConcurrent = it) },
                            )
                            NumberField(
                                label = stringResource(R.string.runconfig_rate_qpm),
                                hint = stringResource(R.string.runconfig_rate_qpm_hint),
                                value = form.llmMaxQpm,
                                onValueChange = { form = form.copy(llmMaxQpm = it) },
                            )
                            NumberField(
                                label = stringResource(R.string.runconfig_rate_pause),
                                hint = stringResource(R.string.runconfig_rate_pause_hint),
                                value = form.llmRateLimitPause,
                                decimal = true,
                                onValueChange = { form = form.copy(llmRateLimitPause = it) },
                            )
                            NumberField(
                                label = stringResource(R.string.runconfig_rate_jitter),
                                hint = stringResource(R.string.runconfig_rate_jitter_hint),
                                value = form.llmRateLimitJitter,
                                decimal = true,
                                onValueChange = { form = form.copy(llmRateLimitJitter = it) },
                            )
                            NumberField(
                                label = stringResource(R.string.runconfig_rate_acquire),
                                hint = stringResource(R.string.runconfig_rate_acquire_hint),
                                value = form.llmAcquireTimeout,
                                decimal = true,
                                onValueChange = { form = form.copy(llmAcquireTimeout = it) },
                            )
                        }
                    }
                }

                RunningTab.LOOP -> {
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

                RunningTab.TOOL -> {
                    SectionHeader(stringResource(R.string.runconfig_section_tool))
                    Card {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = stringResource(R.string.runconfig_tool_note),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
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

private enum class RunningTab(val key: String, @StringRes val labelRes: Int) {
    REACT("react", R.string.runconfig_tab_react),
    RETRY("retry", R.string.runconfig_tab_retry),
    RATE("rate", R.string.runconfig_tab_rate),
    LOOP("loop", R.string.runconfig_tab_loop),
    TOOL("tool", R.string.runconfig_tab_tool),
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
