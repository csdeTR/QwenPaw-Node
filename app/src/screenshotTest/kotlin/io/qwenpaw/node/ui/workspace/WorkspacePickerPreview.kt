package io.qwenpaw.node.ui.workspace

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.ui.chat.ChatUiState
import io.qwenpaw.node.ui.chat.ChatWorkspaceDir
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

private val agentPickerState = WorkspaceUiState(
    projectDirs = buildJsonObject {
        put("workspace_dir", "/home/csdetr/.qwenpaw/workspaces/default")
        putJsonArray("project_dirs") {
            add(buildJsonObject { put("path", "/home/csdetr/test") })
            add(
                buildJsonObject {
                    put("path", "/home/csdetr/.qwenpaw/workspaces/default/testtest")
                },
            )
        }
    },
)

private val chatPickerState = ChatUiState(
    currentChatId = "chat-1",
    sessionProjectDirs = listOf(ChatWorkspaceDir("/home/csdetr/test")),
    workspacePickerDraft = listOf(
        ChatWorkspaceDir("/home/csdetr/test"),
        ChatWorkspaceDir("/home/csdetr/.qwenpaw/workspaces/default/testtest"),
    ),
    workspacePickerLoaded = true,
    workspacePickerDraftPrepared = true,
)

@PreviewTest
@Preview(name = "Workspace picker agent 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun WorkspacePickerAgentPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        WorkspacePickerAgentScreen(
            state = agentPickerState,
            remoteStore = RemotePathPickerStore(),
            onBack = {},
            onLoad = {},
            onSetDefault = {},
            onReset = {},
            onCreate = {},
            onImport = {},
            onUploadZip = {},
            onClone = {},
            onDismissMessage = {},
            onOpenRemote = {},
        )
    }
}

@PreviewTest
@Preview(name = "Workspace picker chat 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun WorkspacePickerChatPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        WorkspacePickerChatScreen(
            state = chatPickerState,
            remoteStore = RemotePathPickerStore(),
            onBack = {},
            onLoad = {},
            onEnsureDraft = {},
            onDraftDirs = {},
            onDraftSync = {},
            onAddRemoteDir = {},
            onApply = { _, _ -> true },
            onClear = { true },
            onApplied = {},
            onOpenRemote = {},
        )
    }
}
