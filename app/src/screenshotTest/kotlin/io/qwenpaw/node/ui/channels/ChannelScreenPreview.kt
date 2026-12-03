package io.qwenpaw.node.ui.channels

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

private val previewRows = listOf(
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
            showWebNotice = false,
        )
    }
}

@PreviewTest
@Preview(name = "Channel detail 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelDetailScreenPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        ChannelDetailScreen(
            title = "控制台",
            row = previewRows.first(),
            pending = 1,
            aclCount = 2,
            onBack = {},
            onOpenConfig = {},
            channels = previewRows,
        )
    }
}
