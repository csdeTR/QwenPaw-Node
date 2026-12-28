package io.qwenpaw.node.ui.extensions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.market.compatWarning
import io.qwenpaw.node.data.model.MarketResultDto
import io.qwenpaw.node.data.model.PluginCatalogEntryDto
import io.qwenpaw.node.data.model.PluginMarketEntryDto
import io.qwenpaw.node.data.remote.SafZipSource
import io.qwenpaw.node.ui.apps.AppCenterUiState
import io.qwenpaw.node.ui.common.DestructiveActionDialog
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.common.rememberBrowserConfirm
import io.qwenpaw.node.ui.i18n.AppLocale
import io.qwenpaw.node.ui.design.QwenSegmented
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.market.MarketTab
import io.qwenpaw.node.ui.market.MarketUiState
import io.qwenpaw.node.ui.market.PluginMarket
import io.qwenpaw.node.ui.market.SkillMarket
import kotlinx.coroutines.launch

/**
 * 「扩展」页：应用 / 插件 / 技能三个顶级页签。
 *
 * 页面只保留一个 Scaffold；三个页签共享同一套对话框、文件选择器与安装状态，
 * 切换页签不会丢失正在进行的安装或技能导入。
 */
@Composable
fun ExtensionsScreen(
    marketState: MarketUiState,
    appState: AppCenterUiState,
    serverVersion: String?,
    initialTab: ExtensionsTab = ExtensionsTab.APPS,
    onBack: () -> Unit,
    onEnsureMarketLoaded: () -> Unit,
    onSetMarketTab: (MarketTab) -> Unit,
    onQuery: (String) -> Unit,
    onCategory: (String?) -> Unit,
    onSearch: () -> Unit,
    onPluginQuery: (String) -> Unit,
    onSearchPlugins: () -> Unit,
    onOpenResult: (MarketResultDto, onOpen: (String) -> Unit, onNote: (String) -> Unit) -> Unit,
    onInstallPluginFile: (SafZipSource) -> Unit,
    onInstallPluginUrl: (String) -> Unit,
    /** 官方目录条目：带 `plugin_id` 安装，进度显示在对应分组卡片里。 */
    onInstallCatalogPlugin: (PluginCatalogEntryDto) -> Unit = {},
    onForcePluginInstall: () -> Unit,
    onDismissPluginInstall: () -> Unit,
    onImportSkill: (MarketResultDto) -> Unit,
    onCancelHubInstall: () -> Unit,
    onDismissHubInstall: () -> Unit,
    onDismissNotice: () -> Unit,
    onStopHubPolling: () -> Unit,
    onConsumePrefill: () -> Unit,
    onManagePlugin: (String) -> Unit,
    onOpenDependency: (String) -> Unit,
    onDismissDependency: () -> Unit,
    onRefreshPlugins: () -> Unit,
    onAppsSetTab: (AppsTab) -> Unit,
    onAppsQuery: (String) -> Unit,
    onSearchOfficialApps: () -> Unit,
    onSearchAppMarket: () -> Unit,
    onAppsCategory: (String?) -> Unit,
    onAppsMarketFilter: (AppMarketFilter) -> Unit,
    onAppsMarketSort: (MarketSort) -> Unit,
    onLoadMoreApps: () -> Unit,
    onOpenPawApp: (String) -> Unit,
    onInstallApp: (PluginMarketEntryDto) -> Unit,
    onRequestUninstallApp: (String) -> Unit,
    onConfirmUninstallApp: (Boolean) -> Unit,
    onDismissUninstallApp: () -> Unit,
    onDismissAppNotice: () -> Unit,
    onPluginsSetTab: (PluginsTab) -> Unit = {},
    onPluginsViewMode: (PluginViewMode) -> Unit = {},
    onInstalledQuery: (String) -> Unit = {},
    onOfficialQuery: (String) -> Unit = {},
    onPluginKindFilter: (String?) -> Unit = {},
    onPluginMarketCategory: (String?) -> Unit = {},
    onPluginMarketFilter: (AppMarketFilter) -> Unit = {},
    onPluginMarketSort: (MarketSort) -> Unit = {},
    onLoadMorePlugins: () -> Unit = {},
    onUpdateAllPlugins: () -> Unit = {},
    onSetPluginEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onUninstallPlugin: (String) -> Unit = {},
    onRepairPlugin: (String) -> Unit = {},
    onInstallMarketPlugin: (PluginMarketEntryDto) -> Unit = {},
    onSetSources: (Set<String>) -> Unit = {},
    onLoadMoreSkills: () -> Unit = {},
    onInstallSkill: (MarketResultDto, SkillInstallTarget) -> Unit = { _, _ -> },
    onCancelSkillTask: (String) -> Unit = {},
    onRetrySkillTask: (String) -> Unit = {},
    onClearFinishedSkillTasks: () -> Unit = {},
    onRefreshApps: () -> Unit = {},
    onRefreshPluginsTab: () -> Unit = {},
    onRefreshSkills: () -> Unit = {},
    installBusy: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val languageTag = remember(context) { AppLocale.currentTag(context) }
    val openPlatform = rememberBrowserConfirm()
    var selectedTab by rememberSaveable { mutableStateOf(initialTab.name) }
    val activeTab = ExtensionsTab.entries.firstOrNull { it.name == selectedTab } ?: initialTab
    var detail by remember { mutableStateOf<ExtensionDetailUi?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var pluginUrlDialog by remember { mutableStateOf(false) }
    var pluginUrl by remember { mutableStateOf("") }
    var pendingAppInstall by remember { mutableStateOf<PluginMarketEntryDto?>(null) }
    var pendingPluginUninstall by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(marketState.prefillInstallUrl) {
        marketState.prefillInstallUrl?.let { url ->
            pluginUrl = url
            pluginUrlDialog = true
            onConsumePrefill()
        }
    }
    LaunchedEffect(activeTab) {
        when (activeTab) {
            ExtensionsTab.APPS -> if (!appState.loaded) onAppsSetTab(appState.tab)
            ExtensionsTab.PLUGINS, ExtensionsTab.SKILLS -> onEnsureMarketLoaded()
        }
    }
    DisposableEffect(Unit) { onDispose { onStopHubPolling() } }

    val pluginFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val prepared = runCatching { SafZipSource.prepare(context, uri, "plugin.zip") }.getOrNull()
                if (prepared != null) onInstallPluginFile(prepared)
                else note = context.getString(R.string.market_error_file_unreadable)
            }
        }
    }

    val topTabBar: @Composable () -> Unit = {
        QwenSegmented(
            segments = listOf(
                QwenSegment(ExtensionsTab.APPS.name, stringResource(R.string.extensions_tab_apps)),
                QwenSegment(ExtensionsTab.PLUGINS.name, stringResource(R.string.extensions_tab_plugins)),
                QwenSegment(ExtensionsTab.SKILLS.name, stringResource(R.string.extensions_tab_skills)),
            ),
            selected = activeTab.name,
            onSelect = { selectedTab = it },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = pageContentInsets(),
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.extensions_title),
                subtitle = stringResource(R.string.extensions_subtitle),
                onBack = onBack,
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (activeTab) {
                ExtensionsTab.APPS -> AppsTabContent(
                    state = appState,
                    topTabBar = topTabBar,
                    languageTag = languageTag,
                    onShowDetail = { detail = it },
                    onSetTab = onAppsSetTab,
                    onQuery = onAppsQuery,
                    onSearchOfficial = onSearchOfficialApps,
                    onSearchMarket = onSearchAppMarket,
                    onCategory = onAppsCategory,
                    onMarketFilter = onAppsMarketFilter,
                    onMarketSort = onAppsMarketSort,
                    onLoadMore = onLoadMoreApps,
                    onOpen = onOpenPawApp,
                    onRequestInstall = { entry ->
                        if (compatWarning(entry.compatLabels, serverVersion)) pendingAppInstall = entry
                        else onInstallApp(entry)
                    },
                    onRequestUninstall = onRequestUninstallApp,
                    installBusy = installBusy,
                    isRefreshing = when (appState.tab) {
                        AppsTab.INSTALLED -> appState.loading
                        AppsTab.OFFICIAL -> appState.officialLoading
                        AppsTab.MARKET -> appState.marketLoading
                    },
                    onRefresh = onRefreshApps,
                )
                ExtensionsTab.PLUGINS -> PluginsTabContent(
                    state = marketState,
                    topTabBar = topTabBar,
                    languageTag = languageTag,
                    onShowDetail = { detail = it },
                    onSetTab = onPluginsSetTab,
                    onSetViewMode = onPluginsViewMode,
                    onInstalledQuery = onInstalledQuery,
                    onOfficialQuery = onOfficialQuery,
                    onPluginQuery = onPluginQuery,
                    onKindFilter = onPluginKindFilter,
                    onMarketCategory = onPluginMarketCategory,
                    onMarketFilter = onPluginMarketFilter,
                    onMarketSort = onPluginMarketSort,
                    onSearchMarket = onSearchPlugins,
                    onLoadMoreMarket = onLoadMorePlugins,
                    onInstallCatalog = onInstallCatalogPlugin,
                    onInstallMarket = onInstallMarketPlugin,
                    onManage = onManagePlugin,
                    onSetEnabled = onSetPluginEnabled,
                    onUpdateAll = onUpdateAllPlugins,
                    onRefresh = onRefreshPlugins,
                    onInstallFile = { if (!installBusy) pluginFileLauncher.launch("application/zip") },
                    onInstallUrl = { pluginUrlDialog = true },
                    installBusy = installBusy,
                    serverVersion = serverVersion,
                    isRefreshing = when (marketState.pluginsTab) {
                        PluginsTab.INSTALLED -> marketState.installedLoading
                        PluginsTab.OFFICIAL -> marketState.catalogLoading
                        PluginsTab.MARKET -> marketState.pluginSearching
                    },
                    onPullRefresh = onRefreshPluginsTab,
                )
                ExtensionsTab.SKILLS -> SkillsTabContent(
                    state = marketState,
                    topTabBar = topTabBar,
                    onQuery = onQuery,
                    onCategory = onCategory,
                    onSetSources = onSetSources,
                    onSearch = onSearch,
                    onLoadMore = onLoadMoreSkills,
                    onOpenResult = { result, _, _ -> note = result.sourceUrl },
                    onInstall = onInstallSkill,
                    onCancelTask = onCancelSkillTask,
                    onRetryTask = onRetrySkillTask,
                    onClearFinished = onClearFinishedSkillTasks,
                    isRefreshing = marketState.searching || marketState.metaLoading,
                    onRefresh = onRefreshSkills,
                )
            }
        }
    }

    ExtensionDetailDialog(
        detail = detail,
        onDismiss = { detail = null },
        onOpenDetails = openPlatform,
        onOpenApp = onOpenPawApp,
        onManagePlugin = onManagePlugin,
        onSetPluginEnabled = onSetPluginEnabled,
        onRequestUninstallPlugin = { pendingPluginUninstall = it },
        onRepairPlugin = onRepairPlugin,
    )

    if (pluginUrlDialog) {
        AlertDialog(
            onDismissRequest = { pluginUrlDialog = false },
            title = { Text(stringResource(R.string.market_dialog_install_url)) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = pluginUrl,
                    onValueChange = { pluginUrl = it },
                    label = { Text(stringResource(R.string.market_field_zip_url)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !installBusy && pluginUrl.trim().startsWith("http"),
                    onClick = {
                        pluginUrlDialog = false
                        onInstallPluginUrl(pluginUrl)
                        pluginUrl = ""
                    },
                ) { Text(stringResource(R.string.market_action_install)) }
            },
            dismissButton = {
                TextButton(onClick = { pluginUrlDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    marketState.pluginInstall?.let { install ->
        // 安装进度画在条目卡片里（没有对应条目时画在按钮行下方），这里只保留
        // 同名冲突的覆盖确认。进度弹窗在请求进行中不可关闭，用户只能看着
        // 所有按钮变灰而没有可操作的东西，已移除。
        if (install.conflictSource != null) {
            DestructiveActionDialog(
                title = stringResource(R.string.market_install_conflict_title),
                message = install.label + "\n" + stringResource(R.string.market_install_conflict_message),
                impacts = listOf(stringResource(R.string.market_install_conflict_impact)),
                confirmLabel = stringResource(R.string.market_action_overwrite),
                undoable = false,
                onConfirm = onForcePluginInstall,
                onDismiss = onDismissPluginInstall,
            )
        }
    }

    marketState.dependencyOperationId?.let { operationId ->
        AlertDialog(
            onDismissRequest = onDismissDependency,
            title = { Text(stringResource(R.string.plugin_admin_market_dependency_title)) },
            text = { Text(marketState.dependencyMessage ?: stringResource(R.string.plugin_admin_market_dependency_message)) },
            confirmButton = {
                TextButton(onClick = { onDismissDependency(); onOpenDependency(operationId) }) {
                    Text(stringResource(R.string.plugin_admin_market_dependency_action_open))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDependency) { Text(stringResource(R.string.plugin_admin_market_dependency_action_later)) }
            },
        )
    }

    marketState.hubInstall?.let { task ->
        AlertDialog(
            onDismissRequest = onDismissHubInstall,
            title = { Text(stringResource(if (task.isTerminal) R.string.market_hub_result_title else R.string.market_hub_running_title)) },
            text = {
                Column {
                    Text(task.bundleUrl, style = MaterialTheme.typography.labelSmall)
                    Text(stringResource(R.string.market_hub_status, task.status), style = MaterialTheme.typography.bodyMedium)
                    task.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                if (!task.isTerminal) TextButton(onClick = onCancelHubInstall) { Text(stringResource(R.string.market_action_cancel_task)) }
                else TextButton(onClick = onDismissHubInstall) { Text(stringResource(R.string.action_close)) }
            },
        )
    }

    pendingAppInstall?.let { entry ->
        DestructiveActionDialog(
            title = stringResource(R.string.extensions_compat_title),
            message = stringResource(R.string.extensions_compat_message, entry.compatLabels.joinToString(", "), serverVersion.orEmpty()),
            impacts = listOf(stringResource(R.string.extensions_compat_impact)),
            confirmLabel = stringResource(R.string.extensions_compat_confirm),
            undoable = false,
            confirmEnabled = !installBusy,
            onConfirm = { pendingAppInstall = null; onInstallApp(entry) },
            onDismiss = { pendingAppInstall = null },
        )
    }

    pendingPluginUninstall?.let { pluginId ->
        DestructiveActionDialog(
            title = stringResource(R.string.plugin_admin_delete_title, pluginId),
            message = stringResource(R.string.plugin_admin_delete_message),
            impacts = listOf(
                stringResource(R.string.plugin_admin_delete_impact_files),
                stringResource(R.string.plugin_admin_delete_impact_config),
                stringResource(R.string.plugin_admin_delete_impact_tasks),
            ),
            confirmLabel = stringResource(R.string.plugin_admin_action_delete),
            undoable = false,
            onConfirm = {
                pendingPluginUninstall = null
                onUninstallPlugin(pluginId)
            },
            onDismiss = { pendingPluginUninstall = null },
        )
    }

    appState.pendingUninstallId?.let { appId ->
        DestructiveActionDialog(
            title = stringResource(R.string.extensions_app_uninstall_title),
            message = stringResource(R.string.extensions_app_uninstall_message),
            impacts = listOf(stringResource(R.string.extensions_app_uninstall_impact)),
            confirmLabel = stringResource(R.string.extensions_app_uninstall_confirm),
            undoable = false,
            onConfirm = {
                if (appState.pendingUninstallInterrupt) onConfirmUninstallApp(true)
                else onConfirmUninstallApp(false)
            },
            onDismiss = onDismissUninstallApp,
        )
    }

    val notice = marketState.notice ?: appState.notice
    if (notice != null) {
        AlertDialog(
            onDismissRequest = { onDismissNotice(); onDismissAppNotice() },
            title = { Text(stringResource(R.string.market_notice_title)) },
            text = { Text(notice) },
            confirmButton = {
                TextButton(onClick = { onDismissNotice(); onDismissAppNotice() }) {
                    Text(stringResource(R.string.market_action_got_it))
                }
            },
        )
    }

    note?.let { text ->
        AlertDialog(
            onDismissRequest = { note = null },
            title = { Text(stringResource(R.string.market_note_title)) },
            text = { Text(stringResource(R.string.market_note_message, text)) },
            confirmButton = {
                Text(
                    text = stringResource(R.string.market_action_got_it),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.clickable { note = null }.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            },
        )
    }
}
