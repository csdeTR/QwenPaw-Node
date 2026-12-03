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

private val previewChannels = listOf(
    ChannelRow(
        key = "console",
        enabled = true,
        qrAvailable = false,
        label = "控制台",
        availability = "running",
        repairAction = null,
        pluginId = "console",
        repairSource = null,
        diagnostic = null,
    ),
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
)

private val previewState = AclUiState(
    chatPending = listOf(
        AclPendingDto(
            userId = "wefd",
            channel = "qwr",
            firstMessage = "你好，我想加入这个频道",
            remark = "来自群聊",
            username = "wffdf",
        ),
    ),
    chatChannels = mapOf(
        "qwr" to AclChannelDto(
            whitelist = mapOf(
                "wefd" to AclUserInfoDto(username = "wffdf", remark = "老成员"),
                "xg" to AclUserInfoDto(username = "g"),
            ),
            blacklist = mapOf("bx" to AclUserInfoDto(username = "hhfcg", remark = "spam")),
        ),
    ),
)

private val previewActions = ChannelAclActions(
    refresh = {},
    clearSelection = {},
    toggleSelected = {},
    act = {},
    actSingle = { _, _ -> },
    remark = { _, _ -> },
    addMember = { _, _, _, _, _ -> },
    removeMember = { _, _, _ -> },
    editEntry = { _, _, _, _, _ -> },
)

@PreviewTest
@Preview(name = "Pending 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelAclPendingPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        ChannelAclPendingContent(
            state = previewState,
            channels = previewChannels,
            initialChannel = null,
            actions = previewActions,
        )
    }
}

@PreviewTest
@Preview(name = "Access 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelAclAccessPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        ChannelAclAccessContent(
            state = previewState,
            channels = previewChannels,
            initialChannel = "qwr",
            actions = previewActions,
        )
    }
}

@PreviewTest
@Preview(name = "Pending empty 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelAclPendingEmptyPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        ChannelAclPendingContent(
            state = AclUiState(),
            channels = previewChannels,
            initialChannel = null,
            actions = previewActions,
        )
    }
}

@PreviewTest
@Preview(name = "Access empty 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelAclAccessEmptyPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        ChannelAclAccessContent(
            state = AclUiState(),
            channels = previewChannels,
            initialChannel = "qwr",
            actions = previewActions,
        )
    }
}

@PreviewTest
@Preview(name = "Pending 600", widthDp = 600, heightDp = 800, showBackground = true)
@Composable
fun ChannelAclPendingWidePreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        ChannelAclPendingContent(
            state = previewState,
            channels = previewChannels,
            initialChannel = null,
            actions = previewActions,
        )
    }
}

@PreviewTest
@Preview(name = "Access 600", widthDp = 600, heightDp = 800, showBackground = true)
@Composable
fun ChannelAclAccessWidePreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        ChannelAclAccessContent(
            state = previewState,
            channels = previewChannels,
            initialChannel = "qwr",
            actions = previewActions,
        )
    }
}
