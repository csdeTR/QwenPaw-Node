package io.qwenpaw.node.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.design.QwenSheetSurface
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@Composable
private fun SheetPreview(
    title: @Composable () -> String,
    content: @Composable () -> Unit,
) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .padding(16.dp),
        ) {
            QwenSheetSurface(
                title = title(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                content()
            }
        }
    }
}

@PreviewTest
@Preview(name = "Runconfig timezone sheet", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunconfigTimezoneSheetPreview() {
    SheetPreview(title = { stringResource(R.string.runconfig_env_timezone) }) {
        TimezoneSheetContent(current = "Asia/Shanghai", onPick = {})
    }
}

@PreviewTest
@Preview(name = "Runconfig language sheet", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunconfigLanguageSheetPreview() {
    SheetPreview(title = { stringResource(R.string.runconfig_env_language) }) {
        LanguageSheetContent(current = "zh", onPick = {})
    }
}

@PreviewTest
@Preview(name = "Runconfig workspace sheet", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunconfigWorkspaceSheetPreview() {
    SheetPreview(title = { stringResource(R.string.runconfig_workspace_sheet_title) }) {
        WorkspaceSheetContent(
            current = "/home/user/.qwenpaw/workspaces/test",
            onApply = {},
            onDismiss = {},
        )
    }
}

@PreviewTest
@Preview(name = "Runconfig memory status sheet", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunconfigMemoryStatusSheetPreview() {
    SheetPreview(title = { stringResource(R.string.runconfig_memory_stat_status) }) {
        MemoryOverviewSheetContent(
            kind = "status",
            statusJson = """
                {
                  "runtime": {
                    "worker": {"status": "idle", "queue_pending": 0, "tasks_running": 0},
                    "recent": {"last_error": null},
                    "auto_memory": {"interval": 5}
                  }
                }
            """.trimIndent(),
        )
    }
}

@PreviewTest
@Preview(name = "Runconfig model sheet", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunconfigModelSheetPreview() {
    SheetPreview(title = { "主模型" }) {
        ModelPickerSheetContent(
            options = listOf(
                ModelPickerOption("", "跟随全局模型", selected = true),
                ModelPickerOption("a", "Qwen3.8-Flash", "DashScope"),
                ModelPickerOption("b", "Qwen3-Max", "DashScope"),
            ),
            onPick = {},
        )
    }
}

@PreviewTest
@Preview(name = "Runconfig approval sheet", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunconfigApprovalSheetPreview() {
    SheetPreview(title = { stringResource(R.string.runconfig_section_approval) }) {
        ApprovalSheetContent(current = "AUTO", onPick = {})
    }
}
