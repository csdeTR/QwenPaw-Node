package io.qwenpaw.node.ui.agents

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.data.model.PortabilityAssetDto
import io.qwenpaw.node.data.model.PortabilityJobDto
import io.qwenpaw.node.data.model.PortabilityProviderDto
import io.qwenpaw.node.ui.settings.Card
import io.qwenpaw.node.ui.settings.SectionHeader
import io.qwenpaw.node.ui.settings.SwitchRow

/**
 * 「从其他客户端导入」向导。
 *
 * 五步：选来源 → 扫描 → 选资产 → 导入 → 结果。扫描与导入都靠轮询，
 * 页面离开时停止；再次进入会通过 `jobs/current` 恢复未完成的任务。
 */
@Composable
fun PortabilityImportScreen(
    state: PortabilityUiState,
    /** 导入目标智能体的显示名；为空表示当前实例绑定的智能体。 */
    targetAgentName: String? = null,
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit,
    onToggleSource: (String) -> Unit,
    onCreateJob: () -> Unit,
    onToggleAsset: (String) -> Unit,
    onSessions: (String, Boolean) -> Unit,
    onAllowPluginExecution: (Boolean) -> Unit,
    onStartImport: () -> Unit,
    onRetryFailed: () -> Unit,
    onCancel: () -> Unit,
    onStopPolling: () -> Unit,
    onDismissNotice: () -> Unit,
) {
    LaunchedEffect(Unit) { onEnsureLoaded() }
    DisposableEffect(Unit) { onDispose { onStopPolling() } }
    BackHandler { onBack() }

    // 目标智能体名优先取服务端配置：调用方只在路由带 agentId 时才有名字可用。
    val targetName = state.targetAgentName?.takeIf { it.isNotBlank() }
        ?: targetAgentName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.import_target_agent_current)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.portability_title),
                subtitle = stringResource(R.string.import_target_agent, targetName),
                onBack = onBack,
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
            state.error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            state.notice?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            if (state.error != null || state.notice != null) {
                TextButton(onClick = onDismissNotice) {
                    Text(stringResource(R.string.portability_action_dismiss_notice))
                }
            }

            when (state.step) {
                ImportStep.SOURCES -> SourcesStep(
                    state = state,
                    onToggle = onToggleSource,
                    onStart = onCreateJob,
                )
                ImportStep.SCANNING -> ScanningStep(
                    state = state,
                    onRetry = onCreateJob,
                    onCancel = onCancel,
                )
                ImportStep.INVENTORY -> InventoryStep(
                    state = state,
                    onToggleAsset = onToggleAsset,
                    onSessions = onSessions,
                    onAllowPluginExecution = onAllowPluginExecution,
                    onStart = onStartImport,
                    onCancel = onCancel,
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
private fun SourcesStep(
    state: PortabilityUiState,
    onToggle: (String) -> Unit,
    onStart: () -> Unit,
) {
    SectionHeader(stringResource(R.string.portability_section_sources))
    if (state.backendBlocked) {
        // 已经知道具体后端时把名字写进提示，用户能直接对照智能体设置里的选项。
        val blockedText = state.targetBackend?.takeIf { it.isNotBlank() }
            ?.let { stringResource(R.string.import_backend_blocked_current, it) }
            ?: stringResource(R.string.import_backend_blocked)
        Card {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = blockedText,
                    style = MaterialTheme.typography.bodyLarge,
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
        Spacer(Modifier.height(8.dp))
    }
    Card {
        Column(modifier = Modifier.padding(8.dp)) {
            if (state.sources.isEmpty()) {
                Text(
                    text = stringResource(R.string.portability_empty_sources),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(8.dp),
                )
            }
            state.sources.forEach { source ->
                val selectable = source.detected && !state.backendBlocked
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = selectable) { onToggle(source.source) }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = source.source in state.selectedSources,
                        enabled = selectable,
                        onCheckedChange = { onToggle(source.source) },
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(source.name.ifBlank { source.source }, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = when {
                                !source.detected -> stringResource(R.string.portability_source_not_detected)
                                // 后端不匹配时不能只写「已检测到数据」：那会让用户以为下一行就能勾选。
                                state.backendBlocked -> stringResource(R.string.import_source_needs_qwenpaw)
                                else -> stringResource(R.string.portability_source_detected)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (source.detected && state.backendBlocked) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }
    Row(modifier = Modifier.padding(16.dp)) {
        TextButton(
            enabled = state.selectedSources.isNotEmpty() && !state.loading,
            onClick = onStart,
        ) { Text(stringResource(R.string.portability_action_start_scan)) }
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(modifier = Modifier.padding(end = 12.dp))
        Text(
            text = stringResource(R.string.portability_hint_scanning),
            style = MaterialTheme.typography.bodyMedium,
        )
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
private fun InventoryStep(
    state: PortabilityUiState,
    onToggleAsset: (String) -> Unit,
    onSessions: (String, Boolean) -> Unit,
    onAllowPluginExecution: (Boolean) -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
) {
    val job = state.job
    if (job == null) {
        Text(
            text = stringResource(R.string.portability_empty_job),
            modifier = Modifier.padding(20.dp),
        )
        return
    }
    val hasPlugins = job.providers.any { provider ->
        provider.assets.any {
            selectionField(it.assetType) == "plugins" && assetKey(provider.source, it) in state.selectedAssets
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
    Row(modifier = Modifier.padding(16.dp)) {
        TextButton(enabled = !state.loading, onClick = onStart) {
            Text(stringResource(R.string.portability_action_start_import))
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
                    // 全选只补未勾选项，反选逐项翻转：两者都复用单项开关，不另开批量端点。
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
                    ) + if (provider.error.isNotBlank()) " · ${provider.error}" else "",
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
    // 任务级失败但没有单项失败：原因同样只在来源或日志里，给一次重试与完成。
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
