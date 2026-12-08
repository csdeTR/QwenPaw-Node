package io.qwenpaw.node.ui.agents

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.data.model.AgentBackendDto
import io.qwenpaw.node.data.model.PoolSkillDto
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
    skills = listOf(
        PoolSkillDto(
            name = "docx",
            description = "创建、读取和编辑 Word 文档。",
            source = "builtin",
        ),
        PoolSkillDto(
            name = "mailbox",
            description = "处理邮箱与邮件操作。",
            source = "builtin",
        ),
        PoolSkillDto(
            name = "make_plan",
            description = "向更强的 Agent 请求执行计划。",
            source = "builtin",
        ),
    ),
    skillsLoaded = true,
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


@PreviewTest
@Preview(name = "Agent create mail page 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun AgentCreateMailPreview() {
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
            initialSubPage = AgentCreateSubPage.MAIL,
        )
    }
}

@PreviewTest
@Preview(name = "Agent create skills page 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun AgentCreateSkillsPreview() {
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
            initialSubPage = AgentCreateSubPage.SKILLS,
        )
    }
}

private val editPreviewState = AgentCreateUiState(
    editingAgentId = "test",
    draft = AgentCreateDraft(
        name = "test",
        description = "测试智能体",
        workspaceDir = "/home/csdetr/.qwenpaw/workspaces/test",
    ),
    skills = previewState.skills,
    skillsLoaded = true,
    backends = previewState.backends,
    mailTouched = true,
)

@PreviewTest
@Preview(name = "Agent edit 360", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun AgentEditScreenPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        AgentCreateScreen(
            state = editPreviewState,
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
@Preview(name = "Agent edit mail 360", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun AgentEditMailPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        AgentCreateScreen(
            state = editPreviewState.copy(
                draft = editPreviewState.draft.copy(
                    mailMode = AgentMailMode.PERSONAL,
                    mailAccount = "test",
                    mailDomain = "163.com",
                ),
            ),
            portabilityReady = false,
            onBack = {},
            onDraftChange = { it },
            onTouch = {},
            onEnsureOptions = {},
            onSave = {},
            onOpenPortability = {},
            initialSubPage = AgentCreateSubPage.MAIL,
            onOpenMailAcl = {},
        )
    }
}

@PreviewTest
@Preview(name = "Agent edit skills guard 360", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun AgentEditSkillsGuardPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        AgentCreateScreen(
            state = editPreviewState,
            portabilityReady = false,
            onBack = {},
            onDraftChange = { it },
            onTouch = {},
            onEnsureOptions = {},
            onSave = {},
            onOpenPortability = {},
            initialSubPage = AgentCreateSubPage.SKILLS,
        )
    }
}
