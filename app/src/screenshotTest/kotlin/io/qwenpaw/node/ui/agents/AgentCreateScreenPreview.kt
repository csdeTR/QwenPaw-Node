package io.qwenpaw.node.ui.agents

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.data.model.AgentBackendDto
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

private val previewState = AgentCreateUiState(
    backends = listOf(
        AgentBackendDto(id = "qwenpaw", label = "QwenPaw", status = "available"),
        AgentBackendDto(
            id = "qoder",
            label = "Qoder",
            pluginId = "qoder",
            status = "available",
        ),
    ),
    draft = AgentCreateDraft(
        name = "写作助手",
        description = "负责整理文档与生成摘要。",
        workspaceDir = "workspaces/writer",
    ),
)

@PreviewTest
@Preview(name = "Agent create 360", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun AgentCreateScreenPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        AgentCreateScreen(
            state = previewState,
            portabilityReady = false,
            onBack = {},
            onDraftChange = { it },
            onTouch = {},
            onEnsureOptions = {},
            onSave = {},
            onOpenPortability = {},
        )
    }
}

@PreviewTest
@Preview(name = "Agent create 480", widthDp = 480, heightDp = 900, showBackground = true)
@Composable
fun AgentCreateScreenWidePreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        AgentCreateScreen(
            state = previewState,
            portabilityReady = false,
            onBack = {},
            onDraftChange = { it },
            onTouch = {},
            onEnsureOptions = {},
            onSave = {},
            onOpenPortability = {},
        )
    }
}

@PreviewTest
@Preview(name = "Agent create third party 360", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun AgentCreateThirdPartyPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        AgentCreateScreen(
            state = previewState.copy(
                draft = previewState.draft.copy(backend = "qoder"),
            ),
            portabilityReady = false,
            onBack = {},
            onDraftChange = { it },
            onTouch = {},
            onEnsureOptions = {},
            onSave = {},
            onOpenPortability = {},
        )
    }
}
