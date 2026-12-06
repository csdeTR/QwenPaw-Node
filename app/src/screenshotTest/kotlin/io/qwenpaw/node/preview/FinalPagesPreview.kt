package io.qwenpaw.node.preview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.ui.checkpoint.CheckpointActions
import io.qwenpaw.node.ui.checkpoint.CheckpointScreen
import io.qwenpaw.node.ui.checkpoint.CheckpointUiState
import io.qwenpaw.node.ui.common.LocalSuppressWebEntryDialog
import io.qwenpaw.node.ui.git.GitActions
import io.qwenpaw.node.ui.git.GitScreen
import io.qwenpaw.node.ui.git.GitUiState
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.settings.AcpUiState
import io.qwenpaw.node.ui.settings.ModelsAdminScreen
import io.qwenpaw.node.ui.settings.ModelsAdminUiState
import io.qwenpaw.node.ui.settings.RuntimeScreen
import io.qwenpaw.node.ui.skills.PoolEditState
import io.qwenpaw.node.ui.skills.SkillPoolEditorScreen
import io.qwenpaw.node.ui.skills.SkillsScreen
import io.qwenpaw.node.ui.skills.SkillsUiState
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@Composable
private fun Shell(content: @Composable () -> Unit) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    CompositionLocalProvider(LocalSuppressWebEntryDialog provides true) {
        QwenPawTheme(mode = ThemeMode.LIGHT) { content() }
    }
}

@PreviewTest
@Preview(name = "Skills 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SkillsPreview() {
    Shell {
        SkillsScreen(
            state = SkillsUiState(loaded = true),
            onBack = {},
            onRefresh = {},
            onOpenSkill = {},
            onOpenPoolSkill = {},
            onCloseDetail = {},
            onSetEnabled = { _, _ -> },
            onBeginEdit = {},
            onUpdateDraft = {},
            onSaveEdit = {},
            onCancelEdit = {},
            onCreate = { _, _, _ -> },
            onDelete = {},
            onDismissNotice = {},
        )
    }
}

private val previewGitActions = GitActions(
    open = {},
    acknowledge = {},
    refresh = {},
    showDiff = {},
    showCommitDiff = {},
    stage = {},
    unstage = {},
    commit = {},
    updateMessage = {},
    selectTab = {},
    dismissDiff = {},
    dismissError = {},
    dismissNotice = {},
    openCommitSheet = {},
    dismissCommitSheet = {},
    requestCheckout = { _, _ -> },
    confirmCheckout = {},
    dismissCheckout = {},
    requestDiscard = {},
    confirmDiscard = {},
    dismissDiscard = {},
    requestRevert = {},
    confirmRevert = {},
    dismissRevert = {},
)

@PreviewTest
@Preview(name = "Git 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun GitPreview() {
    Shell {
        GitScreen(
            state = GitUiState(),
            actions = previewGitActions,
            onBack = {},
        )
    }
}

private val previewCheckpointActions = CheckpointActions(
    refresh = {},
    toggleAuto = {},
    openSnapshot = {},
    closeSnapshot = {},
    setSnapshotName = {},
    dismissSnapshot = {},
    submitSnapshot = {},
    openRestore = {},
    dismissRestore = {},
    setIncludeMemory = {},
    setIncludeFiles = {},
    toggleFile = {},
    selectAllFiles = {},
    clearFiles = {},
    loadPreview = {},
    applyRestore = {},
    updateGcDraft = {},
    saveGcSettings = {},
    previewGc = {},
    applyGc = {},
    requestReset = {},
    dismissReset = {},
    confirmReset = {},
    dismissNotice = {},
    dismissError = {},
)

@PreviewTest
@Preview(name = "Checkpoint 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun CheckpointPreview() {
    Shell {
        CheckpointScreen(
            state = CheckpointUiState(),
            actions = previewCheckpointActions,
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "Models admin 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ModelsAdminPreview() {
    Shell {
        ModelsAdminScreen(
            state = ModelsAdminUiState(providerName = "DashScope"),
            onBack = {},
            onRetry = {},
            onSetTab = {},
            onSave = {},
            onSetEnabled = {},
            onSetName = {},
            onSetBaseUrl = {},
            onSetAuthMode = {},
            onSetChatModel = {},
            onSetCustomHeaders = {},
            onSetGenerateKwargs = {},
            onBeginSecret = {},
            onSetSecret = {},
            onClearSecret = {},
            onCancelSecret = {},
            onTestModel = {},
            onDiscover = {},
            onDelete = {},
            onBeginAddModel = {},
            onBeginEditModel = {},
            onCancelEditModel = {},
            onSaveModel = {},
            onEditId = {},
            onEditName = {},
            onEditFree = {},
            onEditImage = {},
            onEditVideo = {},
            onEditType = {},
            onDeleteModel = {},
            onToggleVisibility = { _, _ -> },
            onProbe = {},
            onPoolSearch = {},
            onPoolFamily = {},
            onPoolTab = {},
            onPoolLoad = {},
            onSelectAllPool = {},
            onSelectPoolModel = { _, _ -> },
            onStartOAuth = {},
            onDismissOAuth = {},
            onDismissNotice = {},
            onOpenUrl = {},
        )
    }
}

@PreviewTest
@Preview(name = "Skill pool editor 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SkillPoolEditorPreview() {
    Shell {
        SkillPoolEditorScreen(
            editor = PoolEditState(
                name = "example-skill",
                savedName = "example-skill",
                content = "# Example skill\n\nDescribe when to use this skill.",
                savedContent = "# Example skill\n\nDescribe when to use this skill.",
            ),
            workspaces = emptyList(),
            onBack = {},
            onSave = {},
            onName = {},
            onContent = {},
            onConfig = {},
            onTagDraft = {},
            onAddTags = {},
            onRemoveTag = {},
            onSetAutoUpdate = {},
            onSetAutoSync = {},
            onToggleTarget = {},
        )
    }
}

@PreviewTest
@Preview(name = "Runtime 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RuntimePreview() {
    Shell {
        RuntimeScreen(
            acp = AcpUiState(),
            onBack = {},
            onEnsureLoaded = {},
            onSaveNodePath = {},
            onSaveAcpAgent = {},
            onDismissAcpNotice = {},
        )
    }
}
