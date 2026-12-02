package io.qwenpaw.node.ui.console

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import io.qwenpaw.node.data.model.CronJobSpecDto
import io.qwenpaw.node.ui.settings.CronUiState
import io.qwenpaw.node.ui.settings.EnvsUiState
import io.qwenpaw.node.ui.settings.HeartbeatActiveHours
import io.qwenpaw.node.ui.settings.HeartbeatUiState
import io.qwenpaw.node.ui.settings.OffloadUiState
import io.qwenpaw.node.ui.settings.ToolsUiState

enum class ConsolePage {
    HOME,
    AGENT,
    GLOBAL,
    EXTENSIONS,
    TOOLS,
    ENVIRONMENTS,
    OFFLOAD,
    CRON,
    CRON_EDIT,
    HEARTBEAT,
}

data class ConsoleRouteCallbacks(
    val onSwitchAgent: (String) -> Unit = {},
    val onOpenScope: (ConsoleScopeId) -> Unit = {},
    val onOpenEntry: (ConsoleEntryId) -> Unit = {},
    val onOpenAppSettings: () -> Unit = {},
    val onBackHome: () -> Unit = {},
    val onBackScope: () -> Unit = {},
    val onBackAgentList: () -> Unit = {},
    val onBackAgentScope: () -> Unit = {},
    val onBackGlobalScope: () -> Unit = {},
    val onBackCron: () -> Unit = {},
    val onEnsureAgents: () -> Unit = {},
    val onLoadTools: () -> Unit = {},
    val onToggleTool: (String) -> Unit = {},
    val onToolAsync: (String, Boolean) -> Unit = { _, _ -> },
    val onSaveToolConfig: (String, Map<String, String>) -> Unit = { _, _ -> },
    val onBulkTools: ((Boolean) -> Unit)? = null,
    val onLoadEnvs: () -> Unit = {},
    val onSaveEnvs: (Map<String, String>) -> Unit = {},
    val onSaveAuthEnabled: (String) -> Unit = {},
    val onDeleteEnv: (String) -> Unit = {},
    val onResetEnv: (String) -> Unit = {},
    val onLoadOffload: () -> Unit = {},
    val onSetOffload: (String) -> Unit = {},
    val onLoadCron: () -> Unit = {},
    val onToggleCron: (String, Boolean) -> Unit = { _, _ -> },
    val onRunCron: (String) -> Unit = {},
    val onPromoteCron: (String) -> Unit = {},
    val onDeleteCron: (String) -> Unit = {},
    val onLoadCronHistory: (String) -> Unit = {},
    val dismissCronRowError: (String) -> Unit = {},
    val dismissCronError: () -> Unit = {},
    val onSetCronTimezone: (String) -> Unit = {},
    val onLoadHeartbeat: () -> Unit = {},
    val onHeartbeatEnabled: (Boolean) -> Unit = {},
    val onHeartbeatEvery: (String) -> Unit = {},
    val onHeartbeatTarget: (String) -> Unit = {},
    val onHeartbeatActiveHours: (HeartbeatActiveHours?) -> Unit = {},
    val onHeartbeatTimeout: (Int) -> Unit = {},
    val onRunHeartbeat: () -> Unit = {},
    val onNewCron: () -> Unit = {},
    val onNewCronTemplate: (CronJobSpecDto) -> Unit = {},
    val onEditCron: (CronJobSpecDto) -> Unit = {},
    val onLoadCronTargets: () -> Unit = {},
    val onSaveCron: (CronJobSpecDto, String?) -> Unit = { _, _ -> },
)

/**
 * 控制台全部页面的组合入口。
 *
 * 控制台分支单独成组合项：NavHost 的内容 lambda 已接近 JVM 方法上限，
 * 新增页面时不要再把整段页面代码塞回主导航。
 */
@Composable
fun ConsoleRoute(
    page: ConsolePage,
    serverName: String,
    serverAddress: String,
    agentName: String,
    agents: List<ConsoleAgentOption>,
    currentAgentId: String?,
    toolsState: ToolsUiState,
    envsState: EnvsUiState,
    offloadState: OffloadUiState,
    cronState: CronUiState,
    heartbeatState: HeartbeatUiState,
    callbacks: ConsoleRouteCallbacks,
) {
    when (page) {
        ConsolePage.HOME -> {
            LaunchedEffect(currentAgentId) { callbacks.onEnsureAgents() }
            ConsoleHomeScreen(
                serverName = serverName,
                serverAddress = serverAddress,
                agentName = agentName,
                agents = agents,
                currentAgentId = currentAgentId,
                onSwitchAgent = callbacks.onSwitchAgent,
                onOpenScope = callbacks.onOpenScope,
                onOpenAppSettings = callbacks.onOpenAppSettings,
            )
        }

        ConsolePage.AGENT -> ConsoleScopeScreen(
            scopeId = ConsoleScopeId.AGENT,
            agentName = agentName,
            agents = agents,
            currentAgentId = currentAgentId,
            onSwitchAgent = callbacks.onSwitchAgent,
            onOpenEntry = callbacks.onOpenEntry,
            onBack = callbacks.onBackAgentList,
        )

        ConsolePage.GLOBAL -> ConsoleScopeScreen(
            scopeId = ConsoleScopeId.GLOBAL,
            agentName = agentName,
            agents = agents,
            currentAgentId = currentAgentId,
            onSwitchAgent = callbacks.onSwitchAgent,
            onOpenEntry = callbacks.onOpenEntry,
            onBack = callbacks.onBackScope,
        )

        ConsolePage.EXTENSIONS -> ConsoleScopeScreen(
            scopeId = ConsoleScopeId.EXTENSIONS,
            agentName = agentName,
            agents = agents,
            currentAgentId = currentAgentId,
            onSwitchAgent = callbacks.onSwitchAgent,
            onOpenEntry = callbacks.onOpenEntry,
            onBack = callbacks.onBackScope,
        )

        ConsolePage.TOOLS -> ToolsScreen(
            state = toolsState,
            onBack = callbacks.onBackAgentScope,
            onEnsureLoaded = callbacks.onLoadTools,
            onToggleTool = callbacks.onToggleTool,
            onToolAsync = callbacks.onToolAsync,
            onSaveToolConfig = callbacks.onSaveToolConfig,
            onBulkToggle = callbacks.onBulkTools,
        )

        ConsolePage.ENVIRONMENTS -> EnvironmentsScreen(
            state = envsState,
            onBack = callbacks.onBackGlobalScope,
            onEnsureLoaded = callbacks.onLoadEnvs,
            onSaveEnvs = callbacks.onSaveEnvs,
            onSaveAuthEnabled = callbacks.onSaveAuthEnabled,
            onDeleteEnv = callbacks.onDeleteEnv,
            onResetEnv = callbacks.onResetEnv,
        )

        ConsolePage.OFFLOAD -> OffloadScreen(
            state = offloadState,
            onBack = callbacks.onBackGlobalScope,
            onEnsureLoaded = callbacks.onLoadOffload,
            onSetOffload = callbacks.onSetOffload,
        )

        ConsolePage.CRON -> CronScreen(
            state = cronState,
            onBack = callbacks.onBackAgentScope,
            onEnsureLoaded = callbacks.onLoadCron,
            onToggle = callbacks.onToggleCron,
            onRun = callbacks.onRunCron,
            onPromote = callbacks.onPromoteCron,
            onDelete = callbacks.onDeleteCron,
            onLoadHistory = callbacks.onLoadCronHistory,
            dismissRowError = callbacks.dismissCronRowError,
            dismissError = callbacks.dismissCronError,
            onSetTimezone = callbacks.onSetCronTimezone,
            onNew = callbacks.onNewCron,
            onEdit = callbacks.onEditCron,
            onCreateFromTemplate = callbacks.onNewCronTemplate,
        )

        ConsolePage.HEARTBEAT -> HeartbeatScreen(
            state = heartbeatState,
            onBack = callbacks.onBackAgentScope,
            onEnsureLoaded = callbacks.onLoadHeartbeat,
            onEnabled = callbacks.onHeartbeatEnabled,
            onEvery = callbacks.onHeartbeatEvery,
            onTarget = callbacks.onHeartbeatTarget,
            onActiveHours = callbacks.onHeartbeatActiveHours,
            onTimeout = callbacks.onHeartbeatTimeout,
            onRun = callbacks.onRunHeartbeat,
        )

        ConsolePage.CRON_EDIT -> CronEditScreen(
            initial = cronState.draft,
            targets = cronState.targets,
            targetChannels = cronState.targetChannels,
            chatNames = cronState.chatNames,
            serverTimezone = cronState.serverTimezone,
            saving = cronState.saving,
            error = cronState.error,
            onBack = callbacks.onBackCron,
            onLoadTargets = callbacks.onLoadCronTargets,
            onSave = callbacks.onSaveCron,
        )
    }
}
