package io.qwenpaw.node.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@Composable
private fun SheetPreview(content: @Composable () -> Unit) {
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
            content()
        }
    }
}

@PreviewTest
@Preview(name = "Runconfig timezone sheet", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunconfigTimezoneSheetPreview() {
    SheetPreview {
        TimezoneSheetContent(current = "Asia/Shanghai", onPick = {}, onDismiss = {})
    }
}

@PreviewTest
@Preview(name = "Runconfig language sheet", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunconfigLanguageSheetPreview() {
    SheetPreview {
        LanguageSheetContent(current = "zh", onPick = {}, onDismiss = {})
    }
}

@PreviewTest
@Preview(name = "Runconfig workspace sheet", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunconfigWorkspaceSheetPreview() {
    SheetPreview {
        WorkspaceSheetContent(
            current = "/home/csdetr/.qwenpaw/workspaces/test",
            onApply = {},
            onDismiss = {},
        )
    }
}

@PreviewTest
@Preview(name = "Runconfig model sheet", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunconfigModelSheetPreview() {
    SheetPreview {
        ModelPickerSheetContent(
            title = "主模型",
            options = listOf(
                ModelPickerOption("", "跟随全局模型", selected = true),
                ModelPickerOption("a", "Qwen3.8-Flash", "DashScope"),
                ModelPickerOption("b", "Qwen3-Max", "DashScope"),
            ),
            onPick = {},
            onDismiss = {},
        )
    }
}

@PreviewTest
@Preview(name = "Runconfig approval sheet", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunconfigApprovalSheetPreview() {
    SheetPreview {
        ApprovalSheetContent(current = "AUTO", onPick = {}, onDismiss = {})
    }
}
