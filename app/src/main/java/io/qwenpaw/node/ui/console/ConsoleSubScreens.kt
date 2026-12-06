package io.qwenpaw.node.ui.console

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.data.model.CronDispatchTargetItemDto
import io.qwenpaw.node.data.model.CronJobSpecDto
import io.qwenpaw.node.ui.settings.CronEditorSection
import io.qwenpaw.node.ui.settings.CronSection
import io.qwenpaw.node.ui.settings.CronUiState
import io.qwenpaw.node.ui.settings.EnvironmentsSection
import io.qwenpaw.node.ui.settings.EnvsUiState
import io.qwenpaw.node.ui.settings.HeartbeatActiveHours
import io.qwenpaw.node.ui.settings.HeartbeatSection
import io.qwenpaw.node.ui.settings.HeartbeatUiState
import io.qwenpaw.node.ui.settings.OffloadPolicySection
import io.qwenpaw.node.ui.settings.OffloadUiState
import io.qwenpaw.node.ui.settings.ToolsSection
import io.qwenpaw.node.ui.settings.ToolsUiState

@Composable
private fun ConsoleSubPage(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = pageContentInsets(),
        topBar = { QwenTopBar(title = title, onBack = onBack) },
    ) { padding ->
        QwenPage(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            content()
        }
    }
}

@Composable
fun ToolsScreen(
    state: ToolsUiState,
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit,
    onToggleTool: (String) -> Unit,
    onToolAsync: (String, Boolean) -> Unit,
    onSaveToolConfig: (String, Map<String, String>) -> Unit,
    onBulkToggle: ((Boolean) -> Unit)? = null,
) {
    LaunchedEffect(Unit) { onEnsureLoaded() }
    ConsoleSubPage(
        title = stringResource(R.string.console_entry_tools),
        onBack = onBack,
    ) {
        ToolsSection(
            tools = state.tools,
            loading = state.loading,
            error = state.error,
            onToggle = onToggleTool,
            onAsync = onToolAsync,
            onSaveConfig = onSaveToolConfig,
            bulk = state.bulk,
            onBulkToggle = onBulkToggle,
        )
    }
}

@Composable
fun EnvironmentsScreen(
    state: EnvsUiState,
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit,
    onSaveEnvs: (Map<String, String>) -> Unit,
    onSaveAuthEnabled: (String) -> Unit,
    onDeleteEnv: (String) -> Unit,
    onResetEnv: (String) -> Unit,
) {
    LaunchedEffect(Unit) { onEnsureLoaded() }
    ConsoleSubPage(
        title = stringResource(R.string.console_entry_envs),
        onBack = onBack,
    ) {
        EnvironmentsSection(
            vars = state.vars,
            catalog = state.catalog,
            loading = state.loading,
            error = state.error,
            onSave = onSaveEnvs,
            onSaveAuthEnabled = onSaveAuthEnabled,
            onDelete = onDeleteEnv,
            onReset = onResetEnv,
        )
    }
}

@Composable
fun OffloadScreen(
    state: OffloadUiState,
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit,
    onSetOffload: (String) -> Unit,
) {
    LaunchedEffect(Unit) { onEnsureLoaded() }
    ConsoleSubPage(
        title = stringResource(R.string.console_entry_offload),
        onBack = onBack,
    ) {
        OffloadPolicySection(
            action = state.action,
            loading = state.loading,
            error = state.error,
            onAction = onSetOffload,
        )
    }
}

@Composable
fun HeartbeatScreen(
    state: HeartbeatUiState,
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit,
    onEnabled: (Boolean) -> Unit,
    onEvery: (String) -> Unit,
    onTarget: (String) -> Unit,
    onActiveHours: (HeartbeatActiveHours?) -> Unit,
    onTimeout: (Int) -> Unit,
    onRun: () -> Unit,
) {
    LaunchedEffect(Unit) { onEnsureLoaded() }
    ConsoleSubPage(
        title = stringResource(R.string.console_entry_heartbeat),
        onBack = onBack,
    ) {
        HeartbeatSection(
            state = state,
            onEnabled = onEnabled,
            onEvery = onEvery,
            onTarget = onTarget,
            onActiveHours = onActiveHours,
            onTimeout = onTimeout,
            onRun = onRun,
            onRetry = onEnsureLoaded,
        )
    }
}

@Composable
fun CronScreen(
    state: CronUiState,
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onRun: (String) -> Unit,
    onPromote: (String) -> Unit,
    onDelete: (String) -> Unit,
    onLoadHistory: (String) -> Unit,
    dismissRowError: (String) -> Unit,
    dismissError: () -> Unit,
    onSetTimezone: (String) -> Unit,
    onNew: () -> Unit,
    onEdit: (CronJobSpecDto) -> Unit,
    onCreateFromTemplate: (CronJobSpecDto) -> Unit = {},
) {
    LaunchedEffect(Unit) { onEnsureLoaded() }
    ConsoleSubPage(
        title = stringResource(R.string.console_entry_cron),
        onBack = onBack,
    ) {
        CronSection(
            state = state,
            onToggle = onToggle,
            onRun = onRun,
            onPromote = onPromote,
            onDelete = onDelete,
            onLoadHistory = onLoadHistory,
            dismissRowError = dismissRowError,
            dismissError = dismissError,
            onNew = onNew,
            onEdit = onEdit,
            onCreateFromTemplate = onCreateFromTemplate,
            onSetTimezone = onSetTimezone,
        )
    }
}

@Composable
fun CronEditScreen(
    initial: CronJobSpecDto?,
    targets: List<CronDispatchTargetItemDto>,
    targetChannels: List<String>,
    chatNames: Map<String, String>,
    serverTimezone: String?,
    saving: Boolean,
    error: String?,
    onBack: () -> Unit,
    onLoadTargets: () -> Unit,
    onSave: (CronJobSpecDto, String?) -> Unit,
) {
    ConsoleSubPage(
        title = stringResource(R.string.settings_section_cron_edit),
        onBack = onBack,
    ) {
        CronEditorSection(
            initial = initial,
            targets = targets,
            targetChannels = targetChannels,
            chatNames = chatNames,
            serverTimezone = serverTimezone,
            saving = saving,
            error = error,
            onLoadTargets = onLoadTargets,
            onSave = onSave,
        )
    }
}
