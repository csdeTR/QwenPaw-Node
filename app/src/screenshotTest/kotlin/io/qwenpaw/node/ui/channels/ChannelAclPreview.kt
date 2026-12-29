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

private val previewRepairChannel = ChannelRow(
    key = "feishu",
    enabled = false,
    qrAvailable = false,
    label = "Feishu",
    availability = "validation_pending",
    repairAction = "repair",
    pluginId = "feishu-plugin",
    repairSource = null,
    diagnostic = null,
)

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
    previewRepairChannel,
)

private val previewPending = AclPendingDto(
    userId = "wefd",
    channel = "qwr",
    firstMessage = "你好，我想加入这个频道",
    remark = "来自群聊",
    username = "wffdf",
)

private val previewWhitelist = (1..12).associate { index ->
    "user$index" to AclUserInfoDto(
        username = "成员$index",
        remark = if (index == 1) "老成员" else "第 $index 位成员",
    )
}

private val previewState = AclUiState(
    chatPending = listOf(previewPending),
    chatChannels = mapOf(
        "qwr" to AclChannelDto(
            whitelist = previewWhitelist,
            blacklist = mapOf(
                "bx" to AclUserInfoDto(username = "hhfcg", remark = "spam"),
            ),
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
    repairChannel = {},
)

@Composable
private fun PreviewShell(content: @Composable () -> Unit) {
    QwenPawTheme(mode = ThemeMode.LIGHT) { content() }
}

@PreviewTest
@Preview(name = "Pending 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelAclPendingPreview() {
    PreviewShell {
        ChannelAclPendingScreen(
            state = previewState,
            channels = previewChannels,
            initialChannel = null,
            actions = previewActions,
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "Pending selected 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelAclPendingSelectedPreview() {
    PreviewShell {
        ChannelAclPendingScreen(
            state = previewState.copy(selected = setOf(previewPending.key)),
            channels = previewChannels,
            initialChannel = "qwr",
            actions = previewActions,
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "Pending empty 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelAclPendingEmptyPreview() {
    PreviewShell {
        ChannelAclPendingScreen(
            state = AclUiState(),
            channels = previewChannels,
            initialChannel = null,
            actions = previewActions,
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "Pending loading 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelAclPendingLoadingPreview() {
    PreviewShell {
        ChannelAclPendingScreen(
            state = AclUiState(loading = true),
            channels = previewChannels,
            initialChannel = null,
            actions = previewActions,
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "Pending 600", widthDp = 600, heightDp = 800, showBackground = true)
@Composable
fun ChannelAclPendingWidePreview() {
    PreviewShell {
        ChannelAclPendingScreen(
            state = previewState,
            channels = previewChannels,
            initialChannel = null,
            actions = previewActions,
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "Access 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelAclAccessPreview() {
    PreviewShell {
        ChannelAclAccessScreen(
            state = previewState,
            channels = previewChannels,
            initialChannel = "qwr",
            actions = previewActions,
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "Access empty 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelAclAccessEmptyPreview() {
    PreviewShell {
        ChannelAclAccessScreen(
            state = AclUiState(),
            channels = previewChannels,
            initialChannel = "qwr",
            actions = previewActions,
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "Access repair 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelAclAccessRepairPreview() {
    PreviewShell {
        ChannelAclAccessScreen(
            state = AclUiState(),
            channels = listOf(previewRepairChannel),
            initialChannel = "feishu",
            actions = previewActions,
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "Access 600", widthDp = 600, heightDp = 800, showBackground = true)
@Composable
fun ChannelAclAccessWidePreview() {
    PreviewShell {
        ChannelAclAccessScreen(
            state = previewState,
            channels = previewChannels,
            initialChannel = "qwr",
            actions = previewActions,
            onBack = {},
        )
    }
}
