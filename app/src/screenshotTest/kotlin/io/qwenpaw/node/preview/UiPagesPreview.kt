package io.qwenpaw.node.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import androidx.compose.runtime.remember
import io.qwenpaw.node.data.model.AgentDto
import io.qwenpaw.node.ui.acl.AclScreen
import io.qwenpaw.node.ui.acl.AclUiState
import io.qwenpaw.node.ui.agents.AgentPresentationStore
import io.qwenpaw.node.ui.agents.AgentProfileScreen
import io.qwenpaw.node.ui.agents.PortabilityImportScreen
import io.qwenpaw.node.ui.agents.PortabilityUiState
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.data.model.McpClientDto
import io.qwenpaw.node.ui.mcp.McpActions
import io.qwenpaw.node.ui.mcp.McpScreen
import io.qwenpaw.node.ui.mcp.McpUiState
import io.qwenpaw.node.ui.settings.ModelDefaultsScreen
import io.qwenpaw.node.ui.settings.ModelDefaultsUiState
import io.qwenpaw.node.ui.settings.ModelsScreen
import io.qwenpaw.node.ui.settings.ModelsUiState
import io.qwenpaw.node.ui.settings.ProviderAddScreen
import io.qwenpaw.node.ui.settings.ProviderAddUiState
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@Composable
private fun Shell(content: @Composable () -> Unit) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT) { content() }
}

@PreviewTest
@Preview(name = "Acl 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun AclPreview() {
    Shell {
        AclScreen(
            state = AclUiState(),
            onBack = {},
            onRefresh = {},
            onSetTab = {},
            onToggleSelected = {},
            onAct = { _, _ -> },
            onRemark = { _, _ -> },
            onRemoveMember = { _, _, _ -> },
            onDismissNotice = {},
            currentAgentId = "main",
        )
    }
}

@PreviewTest
@Preview(name = "Models 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ModelsPreview() {
    Shell {
        ModelsScreen(
            state = ModelsUiState(loaded = true),
            onBack = {},
            onPickDefault = { _, _, _ -> },
            onRetry = {},
            onDismissNotice = {},
        )
    }
}

@PreviewTest
@Preview(name = "Model defaults 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ModelDefaultsPreview() {
    Shell {
        ModelDefaultsScreen(
            state = ModelDefaultsUiState(loaded = true),
            onBack = {},
            onSelectTab = {},
            onRetry = {},
            onGlobalChat = { _, _ -> },
            onGlobalDecision = { _, _ -> },
            onAgentPrimary = { _, _ -> },
            onAgentDecision = {},
            onAgentSubagent = {},
            onFallbackEnabled = {},
            onAddFallback = { _, _ -> },
            onRemoveFallback = {},
            onThinking = { _, _ -> },
            onSave = {},
            onDismissNotice = {},
        )
    }
}

@PreviewTest
@Preview(name = "Provider add 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ProviderAddPreview() {
    Shell {
        ProviderAddScreen(
            state = ProviderAddUiState(),
            onBack = {},
            onId = {},
            onName = {},
            onBaseUrl = {},
            onApiKey = {},
            onProtocol = {},
            onSave = {},
            onSaved = {},
        )
    }
}

@PreviewTest
@Preview(name = "Agent profile 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun AgentProfilePreview() {
    Shell {
        val context = LocalContext.current
        val store = remember(context) { AgentPresentationStore(context) }
        AgentProfileScreen(
            agent = AgentDto(id = "main", name = "主智能体", description = "默认智能体"),
            presentationStore = store,
            instanceId = "preview",
            instanceName = "10.43.1.3:8088",
            instanceAddress = "http://10.43.1.3:8088",
            previewModelLabel = "CodeArts/deepseek-v4.1-flash-1017",
            previewApprovalLevel = "AUTO",
            previewServer = io.qwenpaw.node.ui.home.HomeServerUi(
                name = "10.43.1.3:8088",
                address = "10.43.1.3:8088",
                version = "2.3.1",
                pluginVersion = "1.0.2",
                connected = true,
                link = io.qwenpaw.node.ui.ServerLinkState.ONLINE,
            ),
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "Agent profile home card 360", widthDp = 360, heightDp = 1800, showBackground = true)
@Composable
fun AgentProfileHomeCardPreview() {
    Shell {
        val context = LocalContext.current
        val store = remember(context) { AgentPresentationStore(context) }
        AgentProfileScreen(
            agent = AgentDto(id = "main", name = "主智能体", description = "默认智能体"),
            presentationStore = store,
            instanceId = "preview",
            instanceName = "10.43.1.3:8088",
            instanceAddress = "http://10.43.1.3:8088",
            previewModelLabel = "CodeArts/deepseek-v4.1-flash-1017",
            previewApprovalLevel = "AUTO",
            connection = io.qwenpaw.node.data.remote.Connection(
                "http://10.43.1.3:8088",
                "preview",
                "default",
            ),
            agentDataSupported = true,
            previewServer = io.qwenpaw.node.ui.home.HomeServerUi(
                name = "10.43.1.3:8088",
                address = "10.43.1.3:8088",
                version = "2.3.1",
                pluginVersion = "1.0.2",
                connected = true,
                link = io.qwenpaw.node.ui.ServerLinkState.ONLINE,
            ),
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "Portability import 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun PortabilityImportPreview() {
    Shell {
        PortabilityImportScreen(
            state = PortabilityUiState(),
            onBack = {},
            onEnsureLoaded = {},
            onToggleSource = {},
            onCreateJob = {},
            onToggleAsset = {},
            onSessions = { _, _ -> },
            onAllowPluginExecution = {},
            onToReview = {},
            onStartImport = {},
            onRetryFailed = {},
            onCancel = {},
            onStopPolling = {},
            onDismissNotice = {},
        )
    }
}

@PreviewTest
@Preview(name = "Mcp 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun McpPreview() {
    Shell {
        McpScreen(
            state = McpUiState(),
            actions = McpActions(),
            onBack = {},
        )
    }
}

/** 失败态：连不上时行内显示原因与「重连」，这是 2.3.1.post1 新增的一档。 */
@PreviewTest
@Preview(name = "Mcp failed 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun McpFailedPreview() {
    Shell {
        McpScreen(
            state = McpUiState(
                loaded = true,
                clients = listOf(
                    McpClientDto(
                        key = "anysearch",
                        name = "anysearch_mcp",
                        enabled = true,
                        transport = "http",
                        url = "https://api.anysearch.com/mcp",
                        connectionStatus = "failed",
                        connectionError = "Connection refused after 3 retries",
                    ),
                    McpClientDto(
                        key = "local-fs",
                        name = "local_files",
                        enabled = true,
                        transport = "stdio",
                        command = "npx",
                        connectionStatus = "active",
                    ),
                ),
            ),
            actions = McpActions(),
            onBack = {},
        )
    }
}
