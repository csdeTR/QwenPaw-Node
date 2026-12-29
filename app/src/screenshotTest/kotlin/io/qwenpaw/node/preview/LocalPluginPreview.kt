package io.qwenpaw.node.preview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.localplugin.index.PluginIndexEntry
import io.qwenpaw.node.localplugin.index.PluginSource
import io.qwenpaw.node.localplugin.registry.PluginPageRef
import io.qwenpaw.node.localplugin.store.InstalledPlugin
import io.qwenpaw.node.ui.chat.LocalChatWebViewEnabled
import io.qwenpaw.node.ui.chat.MermaidBlock
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.localplugin.InstallProgress
import io.qwenpaw.node.ui.localplugin.LocalPluginManageScreen
import io.qwenpaw.node.ui.localplugin.LocalPluginMarketScreen
import io.qwenpaw.node.ui.localplugin.LocalPluginUiState
import io.qwenpaw.node.ui.localplugin.PermissionPrompt
import io.qwenpaw.node.ui.localplugin.PluginDetailsDialog
import io.qwenpaw.node.ui.localplugin.PluginPagePickerDialog
import io.qwenpaw.node.ui.localplugin.PluginSendTargetDialog
import io.qwenpaw.node.ui.localplugin.SourceMarketState
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode
import io.qwenpaw.node.localplugin.model.Placement

@Composable
private fun PluginPreviewShell(content: @Composable () -> Unit) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT, uiScale = 1f) { content() }
}

private val previewSource = PluginSource(
    id = "official",
    title = "QwenPaw",
    url = "https://example.com/plugins/index.json",
    official = true,
)

private val previewInstalled = listOf(
    InstalledPlugin(
        id = "io.qwenpaw.plantuml",
        name = "PlantUML",
        version = "1.0.0",
        activeVersion = "1.0.0",
        sourceId = "official",
        grantedPermissions = listOf("network"),
    ),
    InstalledPlugin(
        id = "io.example.notes",
        name = "Notes",
        version = "0.4.0",
        activeVersion = "0.4.0",
        sourceId = "official",
    ),
)

private val previewEntries = listOf(
    PluginIndexEntry(
        id = "io.qwenpaw.plantuml",
        name = "PlantUML",
        description = "在插件页中渲染 PlantUML 图表，并可接收聊天代码块。",
        version = "1.0.0",
        author = "QwenPaw Node",
        size = 3689,
    ),
    PluginIndexEntry(
        id = "io.example.notes",
        name = "Notes",
        description = "把聊天附件发送到自建笔记服务。",
        version = "0.5.0",
        author = "Example",
        size = 18432,
    ),
)

private val previewPage = PluginPageRef(
    pluginId = "io.qwenpaw.plantuml",
    pluginName = "PlantUML",
    pageId = "index",
    title = "PlantUML",
    iconFile = null,
    placement = Placement.HOME,
    sourceId = "official",
)

private val previewPageDocs = previewPage.copy(pageId = "docs", title = "文档")

@PreviewTest
@Preview(name = "Local plugin manage 360", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun LocalPluginManagePreview() {
    PluginPreviewShell {
        LocalPluginManageScreen(
            state = LocalPluginUiState(
                installed = previewInstalled,
                sources = listOf(previewSource),
                market = mapOf("official" to SourceMarketState("official", loaded = true, entries = previewEntries)),
                dataSizes = mapOf("io.qwenpaw.plantuml" to 2048),
            ),
            devMode = false,
            onToggleDevMode = {},
            onBack = {},
            onOpenMarket = {},
            onOpenPluginPage = { _, _ -> },
            pagesFor = { id -> if (id == "io.qwenpaw.plantuml") listOf(previewPage, previewPageDocs) else emptyList() },
            onSetEnabled = { _, _ -> },
            onUninstall = {},
            onInstallIndex = { _, _ -> },
            onInstallZip = {},
            onInstallUrl = {},
            onConfirmInstall = {},
            onDismissPrompt = {},
            onDismissInstall = {},
            onDismissNotice = {},
            onDismissError = {},
            onSetDefaultPage = { _, _ -> },
        )
    }
}

@PreviewTest
@Preview(name = "Local plugin market 360", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun LocalPluginMarketPreview() {
    PluginPreviewShell {
        LocalPluginMarketScreen(
            state = LocalPluginUiState(
                installed = previewInstalled.take(1),
                sources = listOf(previewSource),
                market = mapOf(
                    "official" to SourceMarketState(
                        sourceId = "official",
                        loaded = true,
                        entries = previewEntries,
                    ),
                ),
            ),
            onBack = {},
            onRefreshSource = {},
            onAddSource = { _, _ -> },
            onRemoveSource = {},
            onInstall = { _, _ -> },
            onConfirmInstall = {},
            onDismissPrompt = {},
            onDismissInstall = {},
            onDismissNotice = {},
            onDismissError = {},
        )
    }
}

@PreviewTest
@Preview(name = "Plugin permission dialog 360", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
fun PluginPermissionPreview() {
    PluginPreviewShell {
        LocalPluginManageScreen(
            state = LocalPluginUiState(
                permissionPrompt = PermissionPrompt("PlantUML", listOf("storage", "network", "clipboard")),
            ),
            devMode = false,
            onToggleDevMode = {},
            onBack = {},
            onOpenMarket = {},
            onOpenPluginPage = { _, _ -> },
            pagesFor = { emptyList() },
            onSetEnabled = { _, _ -> },
            onUninstall = {},
            onInstallIndex = { _, _ -> },
            onInstallZip = {},
            onInstallUrl = {},
            onConfirmInstall = {},
            onDismissPrompt = {},
            onDismissInstall = {},
            onDismissNotice = {},
            onDismissError = {},
            onSetDefaultPage = { _, _ -> },
        )
    }
}

@PreviewTest
@Preview(name = "Plugin page picker 360", widthDp = 360, heightDp = 560, showBackground = true)
@Composable
fun PluginPagePickerPreview() {
    PluginPreviewShell {
        PluginPagePickerDialog(
            pages = listOf(previewPage, previewPageDocs),
            defaultPageId = previewPage.pageId,
            onPick = {},
            onDismiss = {},
        )
    }
}

@PreviewTest
@Preview(name = "Plugin details default page 360", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
fun PluginDetailsDefaultPreview() {
    PluginPreviewShell {
        PluginDetailsDialog(
            plugin = previewInstalled.first(),
            sourceLabel = "QwenPaw",
            dataSize = 2048,
            pages = listOf(previewPage, previewPageDocs),
            defaultPageId = previewPage.pageId,
            onSetDefaultPage = {},
            onOpenPage = {},
            onUninstall = {},
            onDismiss = {},
        )
    }
}

@PreviewTest
@Preview(name = "Send to plugin 360", widthDp = 360, heightDp = 560, showBackground = true)
@Composable
fun PluginSendPreview() {
    PluginPreviewShell {
        PluginSendTargetDialog(
            targets = listOf(previewPage),
            onPick = {},
            onDismiss = {},
        )
    }
}

@PreviewTest
@Preview(name = "Mermaid disabled 360", widthDp = 360, heightDp = 420, showBackground = true)
@Composable
fun MermaidDisabledPreview() {
    PluginPreviewShell {
        CompositionLocalProvider(LocalChatWebViewEnabled provides false) {
            MermaidBlock("graph TD\n  A[开始] --> B[结束]")
        }
    }
}
