package io.qwenpaw.node.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.data.model.MarketCategoryDto
import io.qwenpaw.node.data.model.MarketProviderDto
import io.qwenpaw.node.data.model.MarketResultDto
import io.qwenpaw.node.data.model.PawAppDto
import io.qwenpaw.node.data.model.PluginCatalogEntryDto
import io.qwenpaw.node.data.model.PluginListItemDto
import io.qwenpaw.node.data.model.PluginMarketEntryDto
import io.qwenpaw.node.data.model.PluginMarketLocaleDto
import io.qwenpaw.node.ui.apps.AppCenterUiState
import io.qwenpaw.node.ui.extensions.AppsTab
import io.qwenpaw.node.ui.extensions.ExtensionDetailDialog
import io.qwenpaw.node.ui.extensions.ExtensionDetailUi
import io.qwenpaw.node.ui.extensions.ExtensionKind
import io.qwenpaw.node.ui.extensions.ExtensionsScreen
import io.qwenpaw.node.ui.extensions.ExtensionsTab
import io.qwenpaw.node.ui.extensions.PluginsTab
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.market.MarketUiState
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@Composable
private fun ExtensionsPreviewShell(content: @Composable () -> Unit) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT, uiScale = 1f) {
        content()
    }
}

private fun previewAppState() = AppCenterUiState(
    apps = listOf(
        PawAppDto(
            id = "notes",
            name = "Quick Notes",
            version = "1.2.0",
            description = "Capture notes and send them to the current chat.",
            author = "QwenPaw",
            category = "Productivity",
        ),
        PawAppDto(
            id = "dashboard",
            name = "Server Dashboard",
            version = "0.9.1",
            description = "Live server metrics and task status.",
            author = "QwenPaw",
            category = "Monitoring",
        ),
    ),
    loaded = true,
    tab = AppsTab.INSTALLED,
)

private fun previewPluginState() = MarketUiState(
    pluginsTab = PluginsTab.MARKET,
    pluginQuery = "mermaid",
    pluginSearched = true,
    pluginResults = listOf(
        PluginMarketEntryDto(
            id = "qwenpaw/mermaid",
            developer = "QwenPaw",
            owner = "qwenpaw",
            version = "1.4.0",
            downloads = 8123,
            displayName = "Mermaid Preview",
            locales = mapOf("zh" to PluginMarketLocaleDto(description = "在聊天中预览 Mermaid 图表。", category = "ui_extension")),
        ),
    ),
    pluginMarketTotal = 1,
    installedPlugins = listOf(
        PluginListItemDto(
            id = "qwenpaw-mermaid",
            name = "Mermaid Preview",
            version = "1.3.0",
            description = "Render Mermaid diagrams from chat code blocks.",
            author = "QwenPaw",
            enabled = true,
        ),
    ),
    catalog = io.qwenpaw.node.data.model.PluginCatalogDto(
        plugins = listOf(
            PluginCatalogEntryDto(
                id = "qwenpaw/mermaid/1.4.0",
                pluginId = "qwenpaw/mermaid",
                name = "Mermaid Preview",
                description = "Render Mermaid diagrams from chat code blocks.",
                version = "1.4.0",
                author = "QwenPaw",
                kind = "ui",
                installed = true,
                installedVersion = "1.3.0",
                upgradeAvailable = true,
            ),
        ),
    ),
)

private fun previewSkillState() = MarketUiState(
    providers = listOf(
        MarketProviderDto(key = "qwenpaw", label = "QwenPaw"),
        MarketProviderDto(key = "clawhub", label = "ClawHub"),
    ),
    categories = listOf(
        MarketCategoryDto(id = "office", label = "办公"),
        MarketCategoryDto(id = "design", label = "设计"),
    ),
    searched = true,
    results = listOf(
        MarketResultDto(
            source = "qwenpaw",
            sourceLabel = "QwenPaw",
            slug = "pdf",
            name = "PDF Toolkit",
            description = "Extract text, merge and split PDF files.",
            sourceUrl = "https://example.com/skills/pdf",
            version = "2.1.0",
            author = "QwenPaw",
        ),
        MarketResultDto(
            source = "clawhub",
            sourceLabel = "ClawHub",
            slug = "poster",
            name = "Poster Studio",
            description = "Generate posters from a short brief.",
            sourceUrl = "https://example.com/skills/poster",
            version = "1.0.3",
        ),
    ),
)

private fun previewInstalledPluginState() = MarketUiState(
    pluginsTab = PluginsTab.INSTALLED,
    installedPlugins = listOf(
        PluginListItemDto(
            id = "qwenpaw-mermaid",
            name = "Mermaid Preview",
            version = "1.3.0",
            description = "Render Mermaid diagrams from chat code blocks.",
            author = "QwenPaw",
            enabled = true,
        ),
        PluginListItemDto(
            id = "qwenpaw-weather",
            name = "Weather Briefing",
            version = "0.6.2",
            description = "Adds a weather summary command.",
            author = "QwenPaw",
            enabled = false,
        ),
    ),
)

@PreviewTest
@Preview(name = "Extensions installed plugins 360", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun ExtensionsInstalledPluginsPreview() {
    ExtensionsPreviewShell {
        ExtensionsScreen(
            marketState = previewInstalledPluginState(),
            appState = AppCenterUiState(loaded = true),
            serverVersion = "2.3.1",
            initialTab = ExtensionsTab.PLUGINS,
            onBack = {},
            onEnsureMarketLoaded = {},
            onSetMarketTab = {},
            onQuery = {},
            onCategory = {},
            onSearch = {},
            onPluginQuery = {},
            onSearchPlugins = {},
            onOpenResult = { _, _, _ -> },
            onInstallPluginFile = {},
            onInstallPluginUrl = {},
            onForcePluginInstall = {},
            onDismissPluginInstall = {},
            onImportSkill = {},
            onCancelHubInstall = {},
            onDismissHubInstall = {},
            onDismissNotice = {},
            onStopHubPolling = {},
            onConsumePrefill = {},
            onManagePlugin = {},
            onOpenDependency = {},
            onDismissDependency = {},
            onRefreshPlugins = {},
            onAppsSetTab = {},
            onAppsQuery = {},
            onSearchOfficialApps = {},
            onSearchAppMarket = {},
            onAppsCategory = {},
            onAppsMarketFilter = {},
            onAppsMarketSort = {},
            onLoadMoreApps = {},
            onOpenPawApp = {},
            onInstallApp = {},
            onRequestUninstallApp = {},
            onConfirmUninstallApp = {},
            onDismissUninstallApp = {},
            onDismissAppNotice = {},
        )
    }
}

@PreviewTest
@Preview(name = "Extensions apps 360", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun ExtensionsAppsPreview() {
    ExtensionsPreviewShell {
        ExtensionsScreen(
            marketState = MarketUiState(),
            appState = previewAppState(),
            serverVersion = "2.3.1",
            initialTab = ExtensionsTab.APPS,
            onBack = {},
            onEnsureMarketLoaded = {},
            onSetMarketTab = {},
            onQuery = {},
            onCategory = {},
            onSearch = {},
            onPluginQuery = {},
            onSearchPlugins = {},
            onOpenResult = { _, _, _ -> },
            onInstallPluginFile = {},
            onInstallPluginUrl = {},
            onForcePluginInstall = {},
            onDismissPluginInstall = {},
            onImportSkill = {},
            onCancelHubInstall = {},
            onDismissHubInstall = {},
            onDismissNotice = {},
            onStopHubPolling = {},
            onConsumePrefill = {},
            onManagePlugin = {},
            onOpenDependency = {},
            onDismissDependency = {},
            onRefreshPlugins = {},
            onAppsSetTab = {},
            onAppsQuery = {},
            onSearchOfficialApps = {},
            onSearchAppMarket = {},
            onAppsCategory = {},
            onAppsMarketFilter = {},
            onAppsMarketSort = {},
            onLoadMoreApps = {},
            onOpenPawApp = {},
            onInstallApp = {},
            onRequestUninstallApp = {},
            onConfirmUninstallApp = {},
            onDismissUninstallApp = {},
            onDismissAppNotice = {},
        )
    }
}

@PreviewTest
@Preview(name = "Extension detail 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ExtensionDetailPreview() {
    ExtensionsPreviewShell {
        ExtensionDetailDialog(
            detail = ExtensionDetailUi(
                title = "Mermaid Preview",
                subtitle = "QwenPaw，1.4.0",
                description = "在聊天中预览 Mermaid 图表。",
                facts = listOf(
                    "标识" to "qwenpaw/mermaid",
                    "版本" to "1.4.0",
                    "作者" to "QwenPaw",
                    "分类" to "UI 扩展",
                    "来源" to "@qwenpaw/mermaid",
                ),
                platformUrl = "https://platform.agentscope.io/plugins/mermaid",
                kind = ExtensionKind.PLUGIN,
                id = "qwenpaw-mermaid",
                enabled = true,
            ),
            onDismiss = {},
            onOpenDetails = {},
        )
    }
}

@PreviewTest
@Preview(name = "Extensions plugins 360", widthDp = 360, heightDp = 1000, showBackground = true)
@Composable
fun ExtensionsPluginsPreview() {
    ExtensionsPreviewShell {
        ExtensionsScreen(
            marketState = previewPluginState(),
            appState = AppCenterUiState(loaded = true),
            serverVersion = "2.3.1",
            initialTab = ExtensionsTab.PLUGINS,
            onBack = {},
            onEnsureMarketLoaded = {},
            onSetMarketTab = {},
            onQuery = {},
            onCategory = {},
            onSearch = {},
            onPluginQuery = {},
            onSearchPlugins = {},
            onOpenResult = { _, _, _ -> },
            onInstallPluginFile = {},
            onInstallPluginUrl = {},
            onForcePluginInstall = {},
            onDismissPluginInstall = {},
            onImportSkill = {},
            onCancelHubInstall = {},
            onDismissHubInstall = {},
            onDismissNotice = {},
            onStopHubPolling = {},
            onConsumePrefill = {},
            onManagePlugin = {},
            onOpenDependency = {},
            onDismissDependency = {},
            onRefreshPlugins = {},
            onAppsSetTab = {},
            onAppsQuery = {},
            onSearchOfficialApps = {},
            onSearchAppMarket = {},
            onAppsCategory = {},
            onAppsMarketFilter = {},
            onAppsMarketSort = {},
            onLoadMoreApps = {},
            onOpenPawApp = {},
            onInstallApp = {},
            onRequestUninstallApp = {},
            onConfirmUninstallApp = {},
            onDismissUninstallApp = {},
            onDismissAppNotice = {},
        )
    }
}

@PreviewTest
@Preview(name = "Extensions skills 360", widthDp = 360, heightDp = 1000, showBackground = true)
@Composable
fun ExtensionsSkillsPreview() {
    ExtensionsPreviewShell {
        ExtensionsScreen(
            marketState = previewSkillState(),
            appState = AppCenterUiState(loaded = true),
            serverVersion = "2.3.1",
            initialTab = ExtensionsTab.SKILLS,
            onBack = {},
            onEnsureMarketLoaded = {},
            onSetMarketTab = {},
            onQuery = {},
            onCategory = {},
            onSearch = {},
            onPluginQuery = {},
            onSearchPlugins = {},
            onOpenResult = { _, _, _ -> },
            onInstallPluginFile = {},
            onInstallPluginUrl = {},
            onForcePluginInstall = {},
            onDismissPluginInstall = {},
            onImportSkill = {},
            onCancelHubInstall = {},
            onDismissHubInstall = {},
            onDismissNotice = {},
            onStopHubPolling = {},
            onConsumePrefill = {},
            onManagePlugin = {},
            onOpenDependency = {},
            onDismissDependency = {},
            onRefreshPlugins = {},
            onAppsSetTab = {},
            onAppsQuery = {},
            onSearchOfficialApps = {},
            onSearchAppMarket = {},
            onAppsCategory = {},
            onAppsMarketFilter = {},
            onAppsMarketSort = {},
            onLoadMoreApps = {},
            onOpenPawApp = {},
            onInstallApp = {},
            onRequestUninstallApp = {},
            onConfirmUninstallApp = {},
            onDismissUninstallApp = {},
            onDismissAppNotice = {},
        )
    }
}
