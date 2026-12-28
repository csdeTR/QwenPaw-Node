package io.qwenpaw.node.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.ui.console.ConsoleAgentOption
import io.qwenpaw.node.ui.console.ConsoleHomeScreen
import io.qwenpaw.node.ui.console.ConsoleScopeId
import io.qwenpaw.node.ui.console.ConsoleScopeScreen
import io.qwenpaw.node.ui.apps.AppCenterScreen
import io.qwenpaw.node.ui.apps.AppCenterUiState
import io.qwenpaw.node.data.model.LocalModelConfigDto
import io.qwenpaw.node.data.model.LocalModelServerDto
import io.qwenpaw.node.data.model.PawAppDto
import io.qwenpaw.node.ui.localmodels.LocalModelConfigDraft
import io.qwenpaw.node.ui.localmodels.LocalModelsScreen
import io.qwenpaw.node.ui.localmodels.LocalModelsUiState
import io.qwenpaw.node.ui.plugins.DependencyUpgradeScreen
import io.qwenpaw.node.ui.plugins.DependencyUpgradeUiState
import io.qwenpaw.node.ui.plugins.PluginManageScreen
import io.qwenpaw.node.ui.plugins.PluginManageUiState
import io.qwenpaw.node.ui.mcp.McpDraftState
import io.qwenpaw.node.ui.mcp.McpEditorScreen
import io.qwenpaw.node.ui.mcp.McpEditorState
import io.qwenpaw.node.ui.mcp.McpImportScreen
import io.qwenpaw.node.ui.mcp.McpImportUi
import io.qwenpaw.node.ui.market.MarketScreen
import io.qwenpaw.node.ui.market.MarketUiState
import io.qwenpaw.node.ui.ServerLinkState
import io.qwenpaw.node.ui.home.HomeActions
import io.qwenpaw.node.ui.home.HomeAgentUi
import io.qwenpaw.node.ui.home.HomeChatUi
import io.qwenpaw.node.ui.home.HomePreferences
import io.qwenpaw.node.ui.home.HomeScreen
import io.qwenpaw.node.ui.home.HomeServerUi
import io.qwenpaw.node.ui.home.HomeUiState
import io.qwenpaw.node.ui.home.HomeSettingsScreen
import io.qwenpaw.node.ui.home.HomeSubtitlesEditorScreen
import io.qwenpaw.node.ui.shell.AppTab
import io.qwenpaw.node.ui.shell.TabBarSettingsScreen
import io.qwenpaw.node.ui.shell.TabSlot
import java.time.LocalDateTime
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@Composable
private fun PreviewShell(uiScale: Float = 1f, content: @Composable () -> Unit) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT, uiScale = uiScale) {
        content()
    }
}

private val previewAgents = listOf(
    ConsoleAgentOption(id = "qa", name = "QA Agent"),
    ConsoleAgentOption(id = "coder", name = "Coder Agent"),
)

@PreviewTest
@Preview(name = "Console home 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ConsoleHomePreview() {
    PreviewShell {
        ConsoleHomeScreen(
            serverName = "qp-test",
            serverAddress = "10.10.0.211:8088",
            agentName = "QA Agent",
            agents = previewAgents,
            currentAgentId = "qa",
            onSwitchAgent = {},
            onOpenScope = {},
            onOpenLocalPlugins = {},
            onOpenAppSettings = {},
        )
    }
}

@PreviewTest
@Preview(name = "Home 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun HomePreview() {
    PreviewShell {
        HomeScreen(
            state = HomeUiState(
                preferences = HomePreferences(fixedGreeting = "你好"),
                server = HomeServerUi(
                    name = "qp-test",
                    address = "127.0.0.1:18091",
                    addressAlias = "EasyTier",
                    addressType = io.qwenpaw.node.data.local.AddressType.SSH,
                    version = "2.3.0.post1",
                    pluginVersion = "1.0.0",
                    connected = true,
                    link = ServerLinkState.ONLINE,
                ),
                agent = HomeAgentUi(
                    id = "qa",
                    name = "QA Agent",
                    role = "助手",
                    model = "qwen3-coder",
                    approvalLabel = "自动模式",
                    thinkingLabel = "中",
                    avatarFile = null,
                    backgroundFile = null,
                    opacity = 1f,
                    blurDp = 0f,
                ),
                recentChats = listOf(
                    HomeChatUi(
                        id = "c1",
                        title = "智能体默认模型设置位置变更",
                        preview = "入口已经搬到每个智能体的设置里。",
                        time = "昨天 08:06",
                    ),
                ),
                userName = "测试用户",
            ),
            actions = HomeActions(),
            nowProvider = { LocalDateTime.of(2026, 12, 7, 10, 0) },
        )
    }
}

@PreviewTest
@Preview(name = "Home 360 ui 1.6", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun HomeLargeFontPreview() {
    PreviewShell(uiScale = 1.6f) {
        HomeScreen(
            state = HomeUiState(
                preferences = HomePreferences(fixedGreeting = "你好"),
                server = HomeServerUi(
                    name = "qp-test",
                    address = "127.0.0.1:18091",
                    addressAlias = "EasyTier",
                    addressType = io.qwenpaw.node.data.local.AddressType.SSH,
                    version = "2.3.0.post1",
                    pluginVersion = "1.0.0",
                    connected = true,
                    link = ServerLinkState.ONLINE,
                ),
                agent = HomeAgentUi(
                    id = "qa",
                    name = "QA Agent",
                    role = "助手",
                    model = "qwen3-coder",
                    approvalLabel = "自动模式",
                    thinkingLabel = "中",
                    avatarFile = null,
                    backgroundFile = null,
                    opacity = 1f,
                    blurDp = 0f,
                ),
                recentChats = listOf(
                    HomeChatUi(
                        id = "c1",
                        title = "智能体默认模型设置位置变更",
                        preview = "入口已经搬到每个智能体的设置里。",
                        time = "昨天 08:06",
                    ),
                ),
                userName = "测试用户",
            ),
            actions = HomeActions(),
            nowProvider = { LocalDateTime.of(2026, 12, 7, 10, 0) },
        )
    }
}

@PreviewTest
@Preview(name = "Home scrim no image 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun HomeScrimNoImagePreview() {
    PreviewShell {
        HomeScreen(
            state = HomeUiState(
                preferences = HomePreferences(fixedGreeting = "你好"),
                server = HomeServerUi(
                    name = "qp-test",
                    address = "10.10.0.211:8088",
                    version = "2.3.1",
                    pluginVersion = "1.0.0",
                    connected = true,
                    link = ServerLinkState.ONLINE,
                ),
                agent = HomeAgentUi(
                    id = "qa",
                    name = "QA Agent",
                    role = "助手",
                    model = "qwen3-coder",
                    approvalLabel = "自动模式",
                    thinkingLabel = "中",
                    avatarFile = null,
                    backgroundFile = null,
                    opacity = 1f,
                    blurDp = 0f,
                ),
                userName = "测试用户",
            ),
            actions = HomeActions(),
            nowProvider = { LocalDateTime.of(2026, 12, 17, 10, 0) },
        )
    }
}

@PreviewTest
@Preview(name = "Home long model 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun HomeLongModelPreview() {
    PreviewShell {
        HomeScreen(
            state = HomeUiState(
                preferences = HomePreferences(fixedGreeting = "你好"),
                server = HomeServerUi(
                    name = "qp-test",
                    address = "10.10.0.211:8088",
                    version = "2.3.0.post1",
                    pluginVersion = "1.0.0",
                    connected = true,
                    link = ServerLinkState.ONLINE,
                ),
                agent = HomeAgentUi(
                    id = "qa",
                    name = "QA Agent",
                    role = "负责整理资料、核对配置并与服务端排查连接问题的助手",
                    model = "provider-with-a-very-long-name/model-with-a-very-long-id-2026-12",
                    approvalLabel = "自动模式",
                    thinkingLabel = "中",
                    avatarFile = null,
                    backgroundFile = null,
                    opacity = 1f,
                    blurDp = 0f,
                ),
                userName = "测试用户",
            ),
            actions = HomeActions(),
            nowProvider = { LocalDateTime.of(2026, 12, 8, 9, 0) },
        )
    }
}

@PreviewTest
@Preview(name = "Home settings 360", widthDp = 360, heightDp = 1000, showBackground = true)
@Composable
fun HomeSettingsPreview() {
    PreviewShell {
        HomeSettingsScreen(
            preferences = HomePreferences(),
            onPreferencesChange = {},
            onBack = {},
            subtitles = listOf("第一条", "第二条", "这是一条足够长的自定义副标题，用来检查只读展示时的换行与行距。"),
            nowProvider = { LocalDateTime.of(2026, 12, 7, 10, 0) },
        )
    }
}

@PreviewTest
@Preview(name = "Home subtitle editor 360", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
fun HomeSubtitlesEditorPreview() {
    PreviewShell {
        HomeSubtitlesEditorScreen(
            initialText = listOf(
                "第一条",
                "第二条",
                "",
                "这是一条足够长的自定义副标题句子，用来检查软换行后的续行不重复显示行号，并且行号与逻辑行首对齐。",
                "第五条",
            ).joinToString("\n"),
            onSave = {},
            onExit = {},
        )
    }
}

@PreviewTest
@Preview(name = "Tab bar settings 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun TabBarSettingsPreview() {
    PreviewShell {
        TabBarSettingsScreen(
            tabs = AppTab.entries.take(4).map { TabSlot.Builtin(it) },
            onTabsChange = {},
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "Market 360", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun MarketPreview() {
    PreviewShell {
        MarketScreen(
            state = MarketUiState(),
            onBack = {},
            onEnsureLoaded = {},
            onSetTab = {},
            onQuery = {},
            onCategory = {},
            onSearch = {},
            onPluginQuery = {},
            onSearchPlugins = {},
            onOpenResult = { _, _, _ -> },
        )
    }
}

@PreviewTest
@Preview(name = "MCP editor 360", widthDp = 360, heightDp = 1000, showBackground = true)
@Composable
fun McpEditorPreview() {
    val draft = McpDraftState(
        key = "filesystem",
        name = "Filesystem",
        command = "npx",
        argsText = "-y @modelcontextprotocol/server-filesystem /tmp",
    )
    PreviewShell {
        McpEditorScreen(
            editor = McpEditorState(draft = draft, initial = draft),
            onDraftChange = {},
            onSave = {},
            onExit = {},
        )
    }
}

@PreviewTest
@Preview(name = "MCP import 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun McpImportPreview() {
    PreviewShell {
        McpImportScreen(
            importing = McpImportUi(),
            onTextChange = {},
            onRun = {},
            onExit = {},
        )
    }
}

@PreviewTest
@Preview(name = "Plugin manage 360", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun PluginManagePreview() {
    PreviewShell {
        PluginManageScreen(
            state = PluginManageUiState(
                loaded = true,
                plugin = io.qwenpaw.node.data.model.PluginListItemDto(
                    id = "qwenpaw-mermaid",
                    name = "Mermaid Preview",
                    version = "1.3.0",
                    description = "Render Mermaid diagrams from chat code blocks.",
                    author = "QwenPaw",
                    enabled = true,
                ),
            ),
            onBack = {},
            onRefresh = {},
            onSetEnabled = {},
            onUnload = {},
            onDelete = {},
            onRepairDependencies = {},
            onBeginConfigEdit = {},
            onUpdateConfigDraft = {},
            onSaveConfig = {},
            onCancelConfigEdit = {},
            onConfirmInterrupt = {},
            onDismissInterrupt = {},
            onConfirmLegacy = {},
            onDismissLegacy = {},
            onDismissNotice = {},
        )
    }
}

@PreviewTest
@Preview(name = "Plugin config edit 360", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun PluginConfigEditPreview() {
    PreviewShell {
        PluginManageScreen(
            state = PluginManageUiState(
                loaded = true,
                pluginId = "qwenpaw-mermaid",
                config = io.qwenpaw.node.ui.plugins.PluginConfigUi(
                    draft = "{\n  \"theme\": \"light\",\n  \"maxWidth\": 900\n}",
                    savedText = "{}",
                ),
            ),
            onBack = {},
            onRefresh = {},
            onSetEnabled = {},
            onUnload = {},
            onDelete = {},
            onRepairDependencies = {},
            onBeginConfigEdit = {},
            onUpdateConfigDraft = {},
            onSaveConfig = {},
            onCancelConfigEdit = {},
            onConfirmInterrupt = {},
            onDismissInterrupt = {},
            onConfirmLegacy = {},
            onDismissLegacy = {},
            onDismissNotice = {},
        )
    }
}

@PreviewTest
@Preview(name = "Plugin config loaded 360", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun PluginConfigLoadedPreview() {
    PreviewShell {
        PluginManageScreen(
            state = PluginManageUiState(
                loaded = true,
                pluginId = "qwenpaw-mermaid",
                config = io.qwenpaw.node.ui.plugins.PluginConfigUi(
                    draft = "{\n  \"theme\": \"light\",\n  \"maxWidth\": 900\n}",
                    savedText = "{\n  \"theme\": \"light\",\n  \"maxWidth\": 900\n}",
                    serverLoaded = true,
                ),
            ),
            onBack = {},
            onRefresh = {},
            onSetEnabled = {},
            onUnload = {},
            onDelete = {},
            onRepairDependencies = {},
            onBeginConfigEdit = {},
            onUpdateConfigDraft = {},
            onSaveConfig = {},
            onCancelConfigEdit = {},
            onConfirmInterrupt = {},
            onDismissInterrupt = {},
            onConfirmLegacy = {},
            onDismissLegacy = {},
            onDismissNotice = {},
        )
    }
}

@PreviewTest
@Preview(name = "Plugin config empty 360", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun PluginConfigEmptyPreview() {
    PreviewShell {
        PluginManageScreen(
            state = PluginManageUiState(
                loaded = true,
                pluginId = "dingtalk",
                config = io.qwenpaw.node.ui.plugins.PluginConfigUi(
                    draft = "{}",
                    savedText = "{}",
                    serverLoaded = true,
                    serverEmpty = true,
                ),
            ),
            onBack = {},
            onRefresh = {},
            onSetEnabled = {},
            onUnload = {},
            onDelete = {},
            onRepairDependencies = {},
            onBeginConfigEdit = {},
            onUpdateConfigDraft = {},
            onSaveConfig = {},
            onCancelConfigEdit = {},
            onConfirmInterrupt = {},
            onDismissInterrupt = {},
            onConfirmLegacy = {},
            onDismissLegacy = {},
            onDismissNotice = {},
        )
    }
}

@PreviewTest
@Preview(name = "Dependency upgrade 360", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun DependencyUpgradePreview() {
    PreviewShell {
        DependencyUpgradeScreen(
            state = DependencyUpgradeUiState(loaded = true),
            onBack = {},
            onRefresh = {},
            onApply = {},
            onCancel = {},
        )
    }
}

@PreviewTest
@Preview(name = "Local models 360", widthDp = 360, heightDp = 1200, showBackground = true)
@Composable
fun LocalModelsPreview() {
    PreviewShell {
        LocalModelsScreen(
            state = LocalModelsUiState(loaded = true),
            onBack = {},
            onEnsureLoaded = {},
            onStopPolling = {},
            onInstallRuntime = {},
            onDownloadModel = {},
            onCancel = {},
            onConsumeMessage = {},
        )
    }
}

@PreviewTest
@Preview(name = "Local models switches 360", widthDp = 360, heightDp = 1200, showBackground = true)
@Composable
fun LocalModelsSwitchesPreview() {
    PreviewShell {
        LocalModelsScreen(
            state = LocalModelsUiState(
                loaded = true,
                server = LocalModelServerDto(available = true, installed = true, port = 8080),
                // 插件 1.1.1 起才会返回这两个键；original 同时决定开关是否渲染，
                // 只给 draft 上的布尔值而不给 original，开关仍然隐藏。
                configDraft = LocalModelConfigDraft(
                    contextText = "65536",
                    portText = "8080",
                    kwargsText = "",
                    gpuAcceleration = true,
                    autoUpdate = false,
                    original = LocalModelConfigDto(
                        maxContextLength = 65536,
                        port = 8080,
                        gpuAcceleration = true,
                        autoUpdate = false,
                    ),
                ),
            ),
            onBack = {},
            onEnsureLoaded = {},
            onStopPolling = {},
            onInstallRuntime = {},
            onDownloadModel = {},
            onCancel = {},
            onConsumeMessage = {},
        )
    }
}

@PreviewTest
@Preview(name = "Console scope 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ConsoleScopePreview() {
    PreviewShell {
        ConsoleScopeScreen(
            scopeId = ConsoleScopeId.AGENT,
            agentName = "QA Agent",
            agents = previewAgents,
            currentAgentId = "qa",
            onSwitchAgent = {},
            onOpenEntry = {},
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "App center 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun AppCenterPreview() {
    PreviewShell {
        AppCenterScreen(
            state = AppCenterUiState(
                apps = listOf(
                    PawAppDto(
                        id = "notes",
                        name = "Notes",
                        version = "1.2.0",
                        description = "在 Web 控制台中创建与查看笔记。",
                        author = "QwenPaw",
                    ),
                    PawAppDto(
                        id = "monitor",
                        name = "Server Monitor",
                        version = "0.9.1",
                        description = "查看服务端资源与进程状态。",
                        author = "QwenPaw",
                    ),
                ),
                loaded = true,
            ),
            baseUrl = "http://10.10.0.211:8088",
            onBack = {},
            onEnsureLoaded = {},
            onOpenConsole = {},
        )
    }
}
