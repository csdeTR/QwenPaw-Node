package io.qwenpaw.node.ui.workspace

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@PreviewTest
@Preview(name = "Remote path dirs 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RemotePathDirsPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        RemotePathPickerScreen(
            request = RemotePathRequest(initialPath = "/home/csdetr/test"),
            onBack = {},
            onBrowseDir = { _, _ -> null },
            onLoadTree = { _, _, _ -> null },
            onPicked = {},
        )
    }
}

@PreviewTest
@Preview(name = "Remote path files 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RemotePathFilesPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        RemotePathPickerScreen(
            request = RemotePathRequest(
                allowDir = false,
                allowFile = true,
                root = "project",
                rootAbsolutePath = "/home/csdetr/test",
            ),
            onBack = {},
            onBrowseDir = { _, _ -> null },
            onLoadTree = { _, _, _ -> null },
            onPicked = {},
        )
    }
}
