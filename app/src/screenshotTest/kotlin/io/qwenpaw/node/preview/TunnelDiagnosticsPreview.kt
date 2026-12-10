package io.qwenpaw.node.preview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.data.NetworkMonitor
import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.AddressType
import io.qwenpaw.node.data.local.InstanceConfig
import io.qwenpaw.node.data.local.SshTunnelSpec
import io.qwenpaw.node.data.terminal.SshAuthType
import io.qwenpaw.node.font.FontState
import io.qwenpaw.node.font.MiSansSource
import io.qwenpaw.node.ui.chat.ActionStyle
import io.qwenpaw.node.ui.chat.AssistantCollapse
import io.qwenpaw.node.ui.chat.ToolDisplay
import io.qwenpaw.node.ui.diagnostics.ConnectionDiagnosticsScreen
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.settings.AppearanceOnboardingScreen
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

private val previewTunnelInstance = InstanceConfig(
    id = "preview-instance",
    name = "本地测试",
    agentId = "default",
    addresses = listOf(
        AddressEntry(url = "https://10.10.0.211:8088", alias = "局域网"),
        AddressEntry(
            type = AddressType.SSH,
            alias = "公网隧道",
            tunnel = SshTunnelSpec(
                host = "ssh.example.com",
                user = "qwen",
                auth = SshAuthType.PASSWORD,
            ),
        ),
        AddressEntry(
            type = AddressType.SSH,
            alias = "EasyTier",
            tunnel = SshTunnelSpec(
                host = "10.43.1.3",
                user = "qwen",
                keyId = "key-preview",
            ),
        ),
    ),
)

@Composable
private fun PreviewTheme(content: @Composable () -> Unit) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    CompositionLocalProvider {
        QwenPawTheme(mode = ThemeMode.LIGHT, pagePadding = 16.dp, cardRadius = 16.dp) {
            content()
        }
    }
}

@PreviewTest
@Preview(name = "Diagnostics ssh entries 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun DiagnosticsSshPreview() {
    PreviewTheme {
        ConnectionDiagnosticsScreen(
            instance = previewTunnelInstance,
            repository = null,
            network = NetworkMonitor.Snapshot(kind = "WiFi", ssid = null),
            online = true,
            onBack = {},
        )
    }
}

@Composable
private fun AppearanceOnboardingPreviewAt(
    step: Int,
    chatScale: Float = 1f,
    collapse: AssistantCollapse = AssistantCollapse.RESULT_COLLAPSED,
    showReasoning: Boolean = true,
    toolDisplay: ToolDisplay = ToolDisplay.CARD,
    showStats: Boolean = true,
    actionStyle: ActionStyle = ActionStyle.TEXT,
) {
    PreviewTheme {
        AppearanceOnboardingScreen(
            themeMode = ThemeMode.LIGHT,
            uiScale = 1f,
            chatScale = chatScale,
            pagePadding = 16,
            cardRadius = 16,
            useMiSans = false,
            miSansSource = MiSansSource.SYSTEM,
            fontState = FontState.NotInstalled,
            lockPortrait = false,
            assistantCollapse = collapse,
            showReasoning = showReasoning,
            toolDisplay = toolDisplay,
            showMessageStats = showStats,
            actionStyle = actionStyle,
            initialStep = step,
            onThemeMode = {},
            onUiScale = {},
            onChatScale = {},
            onPagePadding = {},
            onCardRadius = {},
            onUseMiSans = {},
            onMiSansSource = {},
            onDownloadFont = {},
            onRemoveFont = {},
            onLockPortrait = {},
            onAssistantCollapse = {},
            onShowReasoning = {},
            onToolDisplay = {},
            onShowMessageStats = {},
            onActionStyle = {},
            onFinish = {},
            onSkip = {},
        )
    }
}

@PreviewTest
@Preview(name = "Appearance step 1", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun AppearanceOnboardingStep1Preview() = AppearanceOnboardingPreviewAt(1)

@PreviewTest
@Preview(name = "Appearance step 2 result", widthDp = 360, heightDp = 2200, showBackground = true)
@Composable
fun AppearanceOnboardingStep2Preview() = AppearanceOnboardingPreviewAt(2, chatScale = 1f)

@PreviewTest
@Preview(name = "Appearance step 2 expanded", widthDp = 360, heightDp = 2200, showBackground = true)
@Composable
fun AppearanceOnboardingStep2ExpandedPreview() = AppearanceOnboardingPreviewAt(
    2,
    collapse = AssistantCollapse.EXPANDED,
)

@PreviewTest
@Preview(name = "Appearance step 2 process no reasoning", widthDp = 360, heightDp = 1800, showBackground = true)
@Composable
fun AppearanceOnboardingStep2ProcessPreview() = AppearanceOnboardingPreviewAt(
    2,
    collapse = AssistantCollapse.PROCESS_COLLAPSED,
    showReasoning = false,
)

@PreviewTest
@Preview(name = "Appearance step 2 raw params", widthDp = 360, heightDp = 3400, showBackground = true)
@Composable
fun AppearanceOnboardingStep2RawPreview() = AppearanceOnboardingPreviewAt(
    2,
    collapse = AssistantCollapse.EXPANDED,
    toolDisplay = ToolDisplay.RAW,
)

@PreviewTest
@Preview(name = "Appearance step 2 chat 60", widthDp = 360, heightDp = 1600, showBackground = true)
@Composable
fun AppearanceOnboardingStep2SmallChatPreview() = AppearanceOnboardingPreviewAt(2, chatScale = 0.6f)

@PreviewTest
@Preview(name = "Appearance step 2 chat 220", widthDp = 360, heightDp = 3600, showBackground = true)
@Composable
fun AppearanceOnboardingStep2LargeChatPreview() = AppearanceOnboardingPreviewAt(2, chatScale = 2.2f)

@PreviewTest
@Preview(name = "Appearance step 2 icon actions", widthDp = 360, heightDp = 2200, showBackground = true)
@Composable
fun AppearanceOnboardingStep2IconPreview() = AppearanceOnboardingPreviewAt(
    2,
    actionStyle = ActionStyle.ICON,
)

@PreviewTest
@Preview(name = "Appearance step 3", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun AppearanceOnboardingStep3Preview() = AppearanceOnboardingPreviewAt(3)