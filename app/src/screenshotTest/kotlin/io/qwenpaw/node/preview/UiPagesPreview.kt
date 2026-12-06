package io.qwenpaw.node.preview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.ui.acl.AclScreen
import io.qwenpaw.node.ui.acl.AclUiState
import io.qwenpaw.node.ui.common.LocalSuppressWebEntryDialog
import io.qwenpaw.node.ui.i18n.Texts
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
    CompositionLocalProvider(LocalSuppressWebEntryDialog provides true) {
        QwenPawTheme(mode = ThemeMode.LIGHT) { content() }
    }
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
