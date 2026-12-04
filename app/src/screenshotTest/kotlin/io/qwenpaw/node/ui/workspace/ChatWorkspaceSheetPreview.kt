package io.qwenpaw.node.ui.workspace

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.ui.chat.ChatWorkspaceDir
import io.qwenpaw.node.ui.chat.ChatWorkspaceProject
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

private val previewUi = ChatWorkspaceUi(
    hasChat = true,
    sessionDirs = listOf(
        ChatWorkspaceDir("/home/csdetr/test", "test"),
        ChatWorkspaceDir("/home/csdetr/.qwenpaw/workspaces/default/testtest", "testtest"),
    ),
    agentDirs = listOf(ChatWorkspaceDir("/home/csdetr/.qwenpaw/workspaces/default/testtest")),
    pendingDirs = emptyList(),
    projects = listOf(ChatWorkspaceProject("日报", "/home/csdetr/projects/daily")),
    loading = false,
    loaded = true,
    busy = false,
    error = null,
    onLoad = {},
    onBrowse = { path, _ ->
        io.qwenpaw.node.data.model.BrowseDirsDto(
            current = path,
            parent = "/home",
            dirs = listOf(
                io.qwenpaw.node.data.model.BrowseDirDto("test", "/home/csdetr/test"),
                io.qwenpaw.node.data.model.BrowseDirDto("projects", "/home/csdetr/projects"),
            ),
        )
    },
    onApply = { _, _ -> true },
    onClear = { true },
)

@PreviewTest
@Preview(name = "Chat workspace sheet 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChatWorkspaceSheetPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        Surface(modifier = Modifier.fillMaxSize()) {
            ChatWorkspaceSheetContent(
                ui = previewUi,
                onDismiss = {},
                modifier = Modifier.padding(vertical = 16.dp),
            )
        }
    }
}
