package io.qwenpaw.node.ui.agents

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.AgentDto
import io.qwenpaw.node.data.model.PortabilityAssetDto
import io.qwenpaw.node.data.model.PortabilityJobDto
import io.qwenpaw.node.data.model.PortabilityProviderDto
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.settings.Card
import io.qwenpaw.node.ui.settings.SectionHeader
import io.qwenpaw.node.ui.settings.SwitchRow

/**
 * 「导入」向导。
 *
 * 三步：选择应用 → 选择内容 → 开始导入。扫描与导入仍靠轮询，
 * 内部状态只在第 2、3 步之间切换；页面离开时停止轮询。
 */
@Composable
fun PortabilityImportScreen(
    state: PortabilityUiState,
    /** 导入目标智能体的显示名；为空表示当前实例绑定的智能体。 */
    targetAgentName: String? = null,
    agents: List<AgentDto> = emptyList(),
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit,
    onSelectTargetAgent: (String) -> Unit = {},
    onToggleSource: (String) -> Unit,
    onCreateJob: () -> Unit,
    onToggleAsset: (String) -> Unit,
    onSessions: (String, Boolean) -> Unit,
    onAllowPluginExecution: (Boolean) -> Unit,
    onToReview: () -> Unit,
    onBackToInventory: () -> Unit = {},
    onBackToSources: () -> Unit = {},
    onStartImport: () -> Unit,
    onRetryFailed: () -> Unit,
    onCancel: () -> Unit,
    onStopPolling: () -> Unit,
    onDismissNotice: () -> Unit,
) {
    LaunchedEffect(Unit) { onEnsureLoaded() }
    DisposableEffect(Unit) { onDispose { onStopPolling() } }
    BackHandler { onBack() }

    val targetName = state.targetAgentName?.takeIf { it.isNotBlank() }
        ?: targetAgentName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.import_target_agent_current)
    val active = when (state.step) {
        ImportStep.SOURCES -> 1
        ImportStep.SCANNING, ImportStep.INVENTORY -> 2
        ImportStep.REVIEW, ImportStep.RUNNING, ImportStep.RESULT -> 3
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.import_title),
                subtitle = targetName,
                onBack = onBack,
            )
        },
        bottomBar = {
            ImportFooter(
                step = state.step,
                loading = state.loading,
                canNext = state.selectedSources.isNotEmpty(),
                onBackToSources = onBackToSources,
                onBackToInventory = onBackToInventory,
                onNext = when (state.step) {
                    ImportStep.SOURCES -> onCreateJob
                    ImportStep.INVENTORY -> onToReview
                    ImportStep.REVIEW -> onStartImport
                    else -> null
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
        ) {
            ImportStepBar(active = active)
            state.error?.let { message ->
                NoticeText(message = message, error = true, onDismiss = onDismissNotice)
            }
            state.notice?.let { message ->
                NoticeText(message = message, error = false, onDismiss = onDismissNotice)
            }

            when (state.step) {
                ImportStep.SOURCES -> AppsStep(
                    state = state,
                    targetName = targetName,
                    agents = agents,
                    onSelectTargetAgent = onSelectTargetAgent,
                    onToggleSource = onToggleSource,
                )
                ImportStep.SCANNING -> ScanningStep(
                    state = state,
                    onRetry = onCreateJob,
                    onCancel = onCancel,
                )
                ImportStep.INVENTORY -> ContentStep(
                    state = state,
                    onToggleAsset = onToggleAsset,
                    onSessions = onSessions,
                )
                ImportStep.REVIEW -> ReviewStep(
                    state = state,
                    targetName = targetName,
                    onAllowPluginExecution = onAllowPluginExecution,
                )
                ImportStep.RUNNING -> RunningStep(state = state, onCancel = onCancel)
                ImportStep.RESULT -> ResultStep(
                    state = state,
                    onRetryScan = onCreateJob,
                    onRetry = onRetryFailed,
                    onDone = onBack,
                )
            }
        }
    }
}

@Composable
private fun ImportStepBar(active: Int) {
    val labels = listOf(
        stringResource(R.string.import_step_apps),
        stringResource(R.string.import_step_content),
        stringResource(R.string.import_step_start),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        labels.forEachIndexed { index, label ->
            val step = index + 1
            val selected = step == active
            val done = step < active
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected || done) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surface,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = step.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected || done) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 第 1 步：目标智能体与来源应用。 */
@Composable
private fun AppsStep(
    state: PortabilityUiState,
    targetName: String,
    agents: List<AgentDto>,
    onSelectTargetAgent: (String) -> Unit,
    onToggleSource: (String) -> Unit,
) {
    var pickingAgent by remember { mutableStateOf(false) }
    val candidates = agents.filter { it.backend == "qwenpaw" }
    SectionHeader(stringResource(R.string.import_target_title))
    QwenCard(
        onClick = if (candidates.isNotEmpty()) {
            { pickingAgent = true }
        } else {
            null
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(targetName, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = stringResource(R.string.import_target_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (candidates.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.import_target_pick),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }

    if (state.backendBlocked) {
        Spacer(Modifier.height(8.dp))
        val blockedText = state.targetBackend?.takeIf { it.isNotBlank() }
            ?.let { stringResource(R.string.import_backend_blocked_current, it) }
            ?: stringResource(R.string.import_backend_blocked)
        Card {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = blockedText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.import_backend_blocked_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    SectionHeader(stringResource(R.string.import_apps_title))
    if (state.sources.isEmpty()) {
        Text(
            text = stringResource(R.string.portability_empty_sources),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
    }
    state.sources.forEach { source ->
        val selected = source.source in state.selectedSources
        val selectable = source.detected && !state.backendBlocked
        QwenCard(
            onClick = if (selectable) {
                { onToggleSource(source.source) }
            } else {
                null
            },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = source.name.ifBlank { source.source }.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = source.name.ifBlank { source.source },
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        if (selected) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.import_app_selected),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Text(
                        text = when {
                            !source.detected -> stringResource(R.string.portability_source_not_detected)
                            state.backendBlocked -> stringResource(R.string.import_source_needs_qwenpaw)
                            else -> stringResource(R.string.import_app_sub)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (source.detected && state.backendBlocked) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                Checkbox(
                    checked = selected,
                    enabled = selectable,
                    onCheckedChange = { onToggleSource(source.source) },
                )
            }
        }
    }

    if (pickingAgent) {
        AlertDialog(
            onDismissRequest = { pickingAgent = false },
            title = { Text(stringResource(R.string.import_target_pick)) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    candidates.forEach { agent ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    pickingAgent = false
                                    onSelectTargetAgent(agent.id)
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = agent.name.ifBlank { agent.id },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickingAgent = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

/** 第 2 步：内容勾选。扫描中也停在这一步。 */
@Composable
private fun ContentStep(
    state: PortabilityUiState,
    onToggleAsset: (String) -> Unit,
    onSessions: (String, Boolean) -> Unit,
) {
    val job = state.job
    if (job == null) {
        Text(
            text = stringResource(R.string.portability_empty_job),
            modifier = Modifier.padding(20.dp),
        )
        return
    }
    val selectableKeys = job.providers.flatMap { provider ->
        provider.assets.filter(::isSelectableAsset).map { assetKey(provider.source, it) }
    }
    val allSelected = selectableKeys.isNotEmpty() && selectableKeys.all { it in state.selectedAssets }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.import_content_selected, state.selectedAssets.size),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            enabled = selectableKeys.isNotEmpty(),
            onClick = {
                if (allSelected) {
                    selectableKeys.forEach(onToggleAsset)
                } else {
                    selectableKeys.filter { it !in state.selectedAssets }.forEach(onToggleAsset)
                }
            },
        ) {
            Text(
                stringResource(
                    if (allSelected) R.string.import_asset_invert
                    else R.string.import_asset_select_all,
                ),
            )
        }
    }
    job.providers.forEach { provider ->
        ProviderInventory(
            provider = provider,
            selected = state.selectedAssets,
            sessions = state.sessions[provider.source] ?: true,
            onToggleAsset = onToggleAsset,
            onSessions = { onSessions(provider.source, it) },
        )
    }
}

/** 第 3 步：摘要与写入警告。 */
@Composable
private fun ReviewStep(
    state: PortabilityUiState,
    targetName: String,
    onAllowPluginExecution: (Boolean) -> Unit,
) {
    val job = state.job ?: return
    val selectedProviders = job.providers.filter { provider ->
        provider.assets.any { assetKey(provider.source, it) in state.selectedAssets } ||
            (state.sessions[provider.source] ?: true)
    }
    val typeCounts = job.providers
        .flatMap { provider ->
            provider.assets.filter { assetKey(provider.source, it) in state.selectedAssets }
        }
        .groupingBy { selectionField(it.assetType) ?: it.assetType }
        .eachCount()
    val parts = buildList {
        if (state.sessions.values.any { it }) add(stringResource(R.string.import_content_sessions))
        typeCounts.forEach { (type, count) -> add("${assetTypeLabel(type)} $count") }
    }
    val hasPlugins = typeCounts.containsKey("plugins")

    SectionHeader(stringResource(R.string.import_summary_title))
    Card {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryLine(
                label = stringResource(R.string.import_summary_sources),
                value = selectedProviders.joinToString("，") { it.source }.ifBlank {
                    stringResource(R.string.import_summary_none)
                },
            )
            SummaryLine(
                label = stringResource(R.string.import_summary_target),
                value = targetName,
            )
            SummaryLine(
                label = stringResource(R.string.import_summary_content),
                value = parts.joinToString("，").ifBlank {
                    stringResource(R.string.import_summary_none)
                },
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    Card {
        Text(
            text = stringResource(R.string.import_summary_warning),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(14.dp),
        )
    }
    if (hasPlugins) {
        SectionHeader(stringResource(R.string.portability_section_plugin_execution))
        Card {
            SwitchRow(
                title = stringResource(R.string.portability_allow_plugin_title),
                subtitle = stringResource(R.string.portability_allow_plugin_subtitle),
                checked = state.allowPluginExecution,
                onCheckedChange = onAllowPluginExecution,
            )
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(84.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun NoticeText(message: String, error: Boolean, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = if (error) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.secondary,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDismiss) {
            Text(stringResource(R.string.portability_action_dismiss_notice))
        }
    }
}

@Composable
private fun ImportFooter(
    step: ImportStep,
    loading: Boolean,
    canNext: Boolean,
    onBackToSources: () -> Unit,
    onBackToInventory: () -> Unit,
    onNext: (() -> Unit)?,
) {
    if (step != ImportStep.SOURCES && step != ImportStep.INVENTORY && step != ImportStep.REVIEW) {
        return
    }
    Surface(
        color = MaterialTheme.colorScheme.background,
        tonalElevation = 2.dp,
        modifier = Modifier.navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (step) {
                ImportStep.SOURCES -> Unit
                ImportStep.INVENTORY -> OutlinedButton(
                    onClick = onBackToSources,
                    enabled = !loading,
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.import_step_back)) }
                ImportStep.REVIEW -> OutlinedButton(
                    onClick = onBackToInventory,
                    enabled = !loading,
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.import_step_back)) }
                else -> Unit
            }
            Button(
                onClick = { onNext?.invoke() },
                enabled = onNext != null && !loading && (step != ImportStep.SOURCES || canNext),
                modifier = Modifier.weight(if (step == ImportStep.SOURCES) 1f else 1.4f),
            ) {
                Text(
                    stringResource(
                        if (step == ImportStep.REVIEW) R.string.portability_action_start_import
                        else R.string.import_step_next,
                    ),
                )
            }
        }
    }
}

/**
 * 扫描阶段。
 *
 * 每个来源单独一行：后端扫描会话要遍历全部会话文件，只转圈会让用户以为卡死，
 * 来源自己失败时也只会得到一个总任务的 `failed`，原因必须就地显示。
 */
@Composable
private fun ScanningStep(
    state: PortabilityUiState,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    val job = state.job
    Card {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = stringResource(R.string.import_scanning_title),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(R.string.import_scanning_sub),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    job?.providers?.forEach { provider ->
        Card {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(provider.source, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = stringResource(R.string.import_provider_state, provider.state),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (provider.sessionsTotal > 0) {
                    Text(
                        text = stringResource(
                            R.string.import_provider_sessions,
                            provider.sessionsProcessed,
                            provider.sessionsTotal,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (provider.error.isNotBlank()) {
                    Text(
                        text = stringResource(
                            R.string.import_scan_reason,
                            provider.source,
                            provider.error,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    Row(modifier = Modifier.padding(horizontal = 16.dp)) {
        if (job == null || job.state == "failed") {
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.import_action_retry_scan))
            }
        }
        TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
    }
}

@Composable
private fun ProviderInventory(
    provider: PortabilityProviderDto,
    selected: Set<String>,
    sessions: Boolean,
    onToggleAsset: (String) -> Unit,
    onSessions: (Boolean) -> Unit,
) {
    SectionHeader(provider.source)
    Card {
        Column(modifier = Modifier.padding(8.dp)) {
            if (provider.error.isNotBlank()) {
                Text(
                    text = provider.error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(8.dp),
                )
            }
            SwitchRow(
                title = stringResource(R.string.portability_sessions_title),
                subtitle = pluralStringResource(
                    R.plurals.portability_sessions_total,
                    provider.sessionsTotal,
                    provider.sessionsTotal,
                ),
                checked = sessions,
                onCheckedChange = onSessions,
            )
            provider.assets.groupBy { selectionField(it.assetType) ?: it.assetType }.forEach { (type, assets) ->
                val keys = assets.filter(::isSelectableAsset).map { assetKey(provider.source, it) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = assetTypeLabel(type),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        enabled = keys.isNotEmpty(),
                        onClick = { keys.filter { it !in selected }.forEach(onToggleAsset) },
                    ) { Text(stringResource(R.string.import_asset_select_all)) }
                    TextButton(
                        enabled = keys.isNotEmpty(),
                        onClick = { keys.forEach(onToggleAsset) },
                    ) { Text(stringResource(R.string.import_asset_invert)) }
                }
                assets.forEach { asset ->
                    val key = assetKey(provider.source, asset)
                    val selectable = isSelectableAsset(asset)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = selectable) { onToggleAsset(key) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = key in selected,
                            enabled = selectable,
                            onCheckedChange = { onToggleAsset(key) },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(asset.name.ifBlank { asset.sourceId }, style = MaterialTheme.typography.bodyMedium)
                            val hint = when {
                                asset.blockedReason.isNotBlank() -> asset.blockedReason
                                asset.state == "existing" -> stringResource(R.string.portability_asset_exists)
                                else -> asset.message
                            }
                            if (hint.isNotBlank()) {
                                Text(
                                    text = hint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RunningStep(state: PortabilityUiState, onCancel: () -> Unit) {
    val job = state.job
    if (job == null) {
        Text(
            text = stringResource(R.string.portability_empty_running),
            modifier = Modifier.padding(20.dp),
        )
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(modifier = Modifier.padding(end = 12.dp))
        Text(
            text = if (job.state == "cancelling") {
                stringResource(R.string.portability_running_cancelling)
            } else {
                stringResource(R.string.portability_running_importing)
            },
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    job.providers.forEach { provider ->
        Card {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(provider.source, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = stringResource(
                        R.string.portability_provider_progress,
                        provider.sessionsImported,
                        provider.sessionsTotal,
                        provider.state,
                    ) + if (provider.error.isNotBlank()) "，${provider.error}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    if (job.logs.isNotEmpty()) {
        SectionHeader(stringResource(R.string.portability_section_recent_logs))
        Card {
            Column(modifier = Modifier.padding(14.dp)) {
                job.logs.takeLast(6).forEach { line ->
                    Text(line, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
    TextButton(onClick = onCancel, modifier = Modifier.padding(16.dp)) {
        Text(stringResource(R.string.portability_action_cancel_import))
    }
}

@Composable
private fun ResultStep(
    state: PortabilityUiState,
    onRetryScan: () -> Unit,
    onRetry: () -> Unit,
    onDone: () -> Unit,
) {
    val job = state.job ?: return
    SectionHeader(stringResource(R.string.portability_section_result))
    Card {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(resultNotice(job), style = MaterialTheme.typography.bodyLarge)
            job.providers.forEach { provider ->
                Text(
                    text = stringResource(
                        R.string.portability_result_provider,
                        provider.source,
                        provider.sessionsImported,
                        provider.sessionsTotal,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    // 扫描阶段失败时没有失败的资产，只有任务级的 failed；原因在来源的 error 里，
    // 重试应该重新扫描，而不是走只对已开始任务有效的「重试失败项」。
    val scanFailed = job.state == "failed" && job.providers.all { it.assets.isEmpty() }
    if (scanFailed) {
        SectionHeader(stringResource(R.string.portability_section_failures))
        FailureReasonsCard(job)
        Row(modifier = Modifier.padding(16.dp)) {
            TextButton(enabled = !state.loading, onClick = onRetryScan) {
                Text(stringResource(R.string.import_action_retry_scan))
            }
            TextButton(onClick = onDone) { Text(stringResource(R.string.action_done)) }
        }
        return
    }
    val failures = job.providers.flatMap { provider ->
        provider.assets.filter { it.state == "failed" }.map { provider.source to it }
    }
    if (job.state == "failed" && failures.isEmpty()) {
        SectionHeader(stringResource(R.string.portability_section_failures))
        FailureReasonsCard(job)
        Row(modifier = Modifier.padding(16.dp)) {
            TextButton(enabled = !state.loading, onClick = onRetry) {
                Text(stringResource(R.string.action_retry))
            }
            TextButton(onClick = onDone) { Text(stringResource(R.string.action_done)) }
        }
        return
    }
    if (failures.isNotEmpty()) {
        SectionHeader(
            title = stringResource(R.string.portability_section_failures),
            trailing = pluralStringResource(
                R.plurals.portability_failures_count,
                failures.size,
                failures.size,
            ),
        )
        Card {
            Column(modifier = Modifier.padding(14.dp)) {
                failures.take(20).forEach { (source, asset) ->
                    val typeLabel = assetTypeLabel(asset.assetType)
                    Text(
                        text = stringResource(
                            R.string.portability_result_failure_item,
                            typeLabel,
                            asset.name.ifBlank { asset.sourceId },
                            source,
                            asset.message,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }
        }
        Row(modifier = Modifier.padding(16.dp)) {
            TextButton(enabled = !state.loading, onClick = onRetry) {
                Text(stringResource(R.string.portability_action_retry_failed))
            }
            TextButton(onClick = onDone) { Text(stringResource(R.string.action_done)) }
        }
    } else {
        TextButton(onClick = onDone, modifier = Modifier.padding(16.dp)) {
            Text(stringResource(R.string.action_done))
        }
    }
}

@Composable
private fun assetTypeLabel(type: String): String = when (type) {
    "memory" -> stringResource(R.string.portability_asset_memory)
    "cron", "scheduled_task" -> stringResource(R.string.portability_asset_cron)
    "skill", "skills" -> stringResource(R.string.portability_asset_skill)
    "mcp" -> "MCP"
    "plugin", "plugins" -> stringResource(R.string.portability_asset_plugin)
    else -> type
}

/** 可勾选的资产：未被阻止，且不是已存在的同名项。全选与单项共用这一条判据。 */
private fun isSelectableAsset(asset: PortabilityAssetDto): Boolean =
    asset.blockedReason.isBlank() && asset.state != "existing"

/** 任务级失败的说明卡：逐来源列出错误，没有错误时退回最后一条日志。 */
@Composable
private fun FailureReasonsCard(job: PortabilityJobDto) {
    Card {
        Column(modifier = Modifier.padding(14.dp)) {
            val reasons = scanFailureReasons(job)
            if (reasons.isEmpty()) {
                Text(
                    text = stringResource(R.string.portability_notice_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            reasons.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 2.dp),
                )
            }
        }
    }
}

/** 扫描失败的原因行：来源错误优先；来源没有错误时退回任务日志的最后一行。 */
@Composable
private fun scanFailureReasons(job: PortabilityJobDto): List<String> {
    val errors = job.providers.mapNotNull { provider ->
        provider.error.takeIf { it.isNotBlank() }?.let {
            stringResource(R.string.import_scan_reason, provider.source, it)
        }
    }
    if (errors.isNotEmpty()) return errors
    return job.logs.lastOrNull()?.takeIf { it.isNotBlank() }?.let { listOf(it) }.orEmpty()
}
