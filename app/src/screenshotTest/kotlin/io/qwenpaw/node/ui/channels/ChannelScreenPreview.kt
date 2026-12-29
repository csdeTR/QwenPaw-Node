package io.qwenpaw.node.ui.channels

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.data.model.AclChannelDto
import io.qwenpaw.node.data.model.AclPendingDto
import io.qwenpaw.node.data.model.AclUserInfoDto
import io.qwenpaw.node.ui.acl.AclUiState
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

private val previewRows = listOf(
    ChannelRow(
        key = "qwr",
        enabled = false,
        qrAvailable = false,
        label = "Qwr",
        availability = "validated",
        repairAction = null,
        pluginId = "qwr",
        repairSource = null,
        diagnostic = null,
    ),
    ChannelRow(
        key = "telegram",
        enabled = false,
        qrAvailable = false,
        label = "Telegram",
        availability = "disabled",
        repairAction = "enable",
        pluginId = "telegram-plugin",
        repairSource = null,
        diagnostic = null,
    ),
    ChannelRow(
        key = "slack",
        enabled = false,
        qrAvailable = false,
        label = "Slack",
        availability = "missing_code",
        repairAction = "install",
        pluginId = "slack",
        repairSource = "bundled:slack",
        diagnostic = null,
    ),
)

private val previewAcl = AclUiState(
    chatPending = listOf(AclPendingDto(userId = "wefd", channel = "qwr")),
    chatChannels = mapOf(
        "qwr" to AclChannelDto(
            whitelist = mapOf("wefd" to AclUserInfoDto(username = "wffdf")),
        ),
    ),
)

@PreviewTest
@Preview(name = "Channels 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelScreenPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        ChannelScreen(
            state = ChannelUiState(channels = previewRows, loaded = true),
            onBack = {},
            onEnsureLoaded = {},
            onRefresh = {},
            onRepairChannel = {},
            onOpenConfig = { _, _ -> },
            onOpenDetail = { _, _ -> },
            onConsumeNotice = {},
            acl = previewAcl,
            onOpenAclPending = {},
            onOpenAclAccess = {},
        )
    }
}

@PreviewTest
@Preview(name = "Channel detail 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelDetailScreenPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        ChannelDetailScreen(
            title = "Telegram",
            row = previewRows.first { it.key == "telegram" },
            pending = 1,
            aclCount = 2,
            onBack = {},
            onOpenConfig = {},
            onOpenAclPending = {},
            onOpenAclAccess = {},
        )
    }
}
