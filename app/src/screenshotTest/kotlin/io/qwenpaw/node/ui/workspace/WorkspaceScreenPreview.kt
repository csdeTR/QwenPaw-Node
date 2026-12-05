package io.qwenpaw.node.ui.workspace

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

private val previewEntries = listOf(
    WorkspaceEntry("AGENTS.md", "AGENTS.md", false, "text", 12_480, "2026-12-03T10:00:00Z"),
    WorkspaceEntry("SOUL.md", "SOUL.md", false, "text", 8_200, "2026-12-02T09:00:00Z"),
    WorkspaceEntry("scripts", "scripts", true, "directory", null, "2026-12-01T08:00:00Z"),
)

private val previewWrite = WorkspaceWriteActions(
    beginEdit = {},
    updateDraft = {},
    saveEdit = {},
    cancelEdit = {},
    reloadConflict = {},
    forceOverwrite = {},
    dismissConflict = {},
    beginUpload = {},
    upload = {},
    resolveUploadConflict = {},
    cancelUpload = {},
    dismissUpload = {},
)

@PreviewTest
@Preview(name = "Files workspace 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun WorkspaceScreenPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        WorkspaceScreen(
            state = WorkspaceUiState(
                loaded = true,
                entries = previewEntries,
                uploadLimitMb = 20,
            ),
            onBack = {},
            onRefresh = {},
            onLoadMore = {},
            onOpenRoot = {},
            onEnter = {},
            onUp = {},
            onOpenFile = {},
            onClosePreview = {},
            onLoadMoreContent = {},
            onRequestDownload = {},
            onRequestDirectoryDownload = {},
            onPlanCancel = {},
            onStartDownload = {},
            onStartDirectoryDownload = {},
            onCancelDownload = {},
            onDismissDownload = {},
            write = previewWrite,
        )
    }
}

@PreviewTest
@Preview(name = "Files profile 480", widthDp = 480, heightDp = 800, showBackground = true)
@Composable
fun WorkspaceProfilePreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        WorkspaceScreen(
            state = WorkspaceUiState(
                root = WorkspaceRoot.PROFILE,
                loaded = true,
                entries = previewEntries,
                promptFiles = setOf("AGENTS.md"),
            ),
            onBack = {},
            onRefresh = {},
            onLoadMore = {},
            onOpenRoot = {},
            onEnter = {},
            onUp = {},
            onOpenFile = {},
            onClosePreview = {},
            onLoadMoreContent = {},
            onRequestDownload = {},
            onRequestDirectoryDownload = {},
            onPlanCancel = {},
            onStartDownload = {},
            onStartDirectoryDownload = {},
            onCancelDownload = {},
            onDismissDownload = {},
            write = previewWrite,
        )
    }
}

@PreviewTest
@Preview(name = "Files from chat 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun WorkspaceChatPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        WorkspaceScreen(
            state = WorkspaceUiState(
                fromChat = true,
                scopeChatId = "chat-1",
                scopePath = "/home/csdetr/test",
                scopeName = "test",
                loaded = true,
                entries = previewEntries,
                uploadLimitMb = 20,
            ),
            onBack = {},
            onRefresh = {},
            onLoadMore = {},
            onOpenRoot = {},
            onEnter = {},
            onUp = {},
            onOpenFile = {},
            onClosePreview = {},
            onLoadMoreContent = {},
            onRequestDownload = {},
            onRequestDirectoryDownload = {},
            onPlanCancel = {},
            onStartDownload = {},
            onStartDirectoryDownload = {},
            onCancelDownload = {},
            onDismissDownload = {},
            write = previewWrite,
        )
    }
}

@PreviewTest
@Preview(name = "Files long path 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun WorkspaceLongPathPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        WorkspaceScreen(
            state = WorkspaceUiState(
                fromChat = true,
                scopeChatId = "chat-1",
                scopePath = "/home/csdetr/.qwenpaw/workspaces/default/a-very-long-project-name/another/nested/directory/for/checking/path-wrapping",
                scopeName = "path-wrapping",
                loaded = true,
                entries = previewEntries,
                uploadLimitMb = 20,
            ),
            onBack = {},
            onRefresh = {},
            onLoadMore = {},
            onOpenRoot = {},
            onEnter = {},
            onUp = {},
            onOpenFile = {},
            onClosePreview = {},
            onLoadMoreContent = {},
            onRequestDownload = {},
            onRequestDirectoryDownload = {},
            onPlanCancel = {},
            onStartDownload = {},
            onStartDirectoryDownload = {},
            onCancelDownload = {},
            onDismissDownload = {},
            write = previewWrite,
        )
    }
}
