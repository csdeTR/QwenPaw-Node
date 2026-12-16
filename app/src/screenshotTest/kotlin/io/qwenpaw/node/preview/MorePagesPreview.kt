package io.qwenpaw.node.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.data.channel.ChannelField
import io.qwenpaw.node.data.channel.ChannelFieldType
import io.qwenpaw.node.data.channel.ChannelFormValues
import io.qwenpaw.node.preview.fixtures.PreviewFixtures
import io.qwenpaw.node.ui.backup.BackupCreateScreen
import io.qwenpaw.node.ui.backup.BackupScreen
import io.qwenpaw.node.ui.backup.BackupUiState
import io.qwenpaw.node.ui.channels.ChannelConfigScreen
import io.qwenpaw.node.ui.channels.ChannelConfigUiState
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.skills.SkillConfigScreen
import io.qwenpaw.node.ui.skills.SkillConfigUiState
import io.qwenpaw.node.ui.skills.SkillPoolBuiltinScreen
import io.qwenpaw.node.ui.skills.SkillPoolImportScreen
import io.qwenpaw.node.ui.skills.SkillPoolScreen
import io.qwenpaw.node.ui.skills.SkillPoolUiState
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@Composable
private fun Shell(content: @Composable () -> Unit) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT) { content() }
}

@PreviewTest
@Preview(name = "Channel config 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelConfigPreview() {
    Shell {
        ChannelConfigScreen(
            state = ChannelConfigUiState(
                channelKey = "console",
                label = "控制台",
                fields = listOf(
                    ChannelField(
                        name = "dm_policy",
                        label = "私聊策略",
                        type = ChannelFieldType.SELECT,
                        options = listOf("open", "allowlist", "closed"),
                    ),
                    ChannelField(
                        name = "group_policy",
                        label = "群聊策略",
                        type = ChannelFieldType.SELECT,
                        options = listOf("open", "allowlist", "closed"),
                    ),
                ),
                values = ChannelFormValues(
                    text = mapOf(
                        "dm_policy" to "open",
                        "group_policy" to "allowlist",
                    ),
                ),
                loaded = true,
            ),
            onBack = {},
            onRetry = {},
            onSave = {},
            onSetText = { _, _ -> },
            onSetSwitch = { _, _ -> },
            onBeginSecret = {},
            onSetSecret = { _, _ -> },
            onClearSecret = {},
            onCancelSecret = {},
            onRefreshHealth = {},
            onRequestRestart = {},
            onConfirmRestart = {},
            onDismissRestart = {},
            onConfirmConflict = {},
            onDismissConflict = {},
            onDismissNotice = {},
        )
    }
}

@PreviewTest
@Preview(name = "Skill config 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SkillConfigPreview() {
    Shell {
        SkillConfigScreen(
            state = SkillConfigUiState(
                skillName = "make-skill",
                label = "make-skill",
                loaded = true,
            ),
            onBack = {},
            onRetry = {},
            onSave = {},
            onConfigChange = {},
            onSetPreload = {},
            onTagDraftChange = {},
            onAddTags = {},
            onRemoveTag = {},
            onToggleChannel = {},
            onRequestClear = {},
            onConfirmClear = {},
            onDismissClear = {},
            onFilePathChange = {},
            onReadFile = {},
            onDismissNotice = {},
        )
    }
}

@PreviewTest
@Preview(name = "Skill pool 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SkillPoolPreview() {
    Shell {
        SkillPoolScreen(
            state = SkillPoolUiState(loaded = true),
            onBack = {},
            onRefresh = {},
            onBeginCreate = {},
            onBeginEdit = {},
            onDelete = {},
            onToggleBatch = {},
            onToggleBatchSelected = {},
            onBatchDelete = {},
            onOpenBuiltin = {},
            onOpenDistribute = {},
            onCloseDistribute = {},
            onToggleDistributeTarget = {},
            onSetDistributeAll = {},
            onSetDistributeOverwrite = {},
            onStartDistribute = {},
            onCancelDownload = {},
            onDismissMessage = {},
            onUploadOpen = {},
            onReconcile = {},
            onUploadClose = {},
            onUploadWorkspace = {},
            onUploadSkill = {},
            onUploadOverwrite = {},
            onUploadConfirm = {},
            onImportZip = {},
        )
    }
}

@PreviewTest
@Preview(name = "Skill pool builtin 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SkillPoolBuiltinPreview() {
    Shell {
        SkillPoolBuiltinScreen(
            state = SkillPoolUiState(loaded = true),
            onBack = {},
            onToggle = {},
            onLanguage = { _, _ -> },
            onImport = {},
            onUpdateBuiltin = { _, _ -> },
        )
    }
}

@PreviewTest
@Preview(name = "Skill pool import 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SkillPoolImportPreview() {
    Shell {
        SkillPoolImportScreen(
            state = SkillPoolUiState(loaded = true),
            onBack = {},
            onWorkspace = {},
            onWorkspaceQuery = {},
            onSkillQuery = {},
            onToggleSkill = {},
            onSelectAllSkills = {},
            onClearSkills = {},
            onOverwrite = {},
            onConfirm = {},
        )
    }
}

@PreviewTest
@Preview(name = "Backup 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun BackupPreview() {
    Shell {
        BackupScreen(
            state = BackupUiState(loaded = true),
            actions = PreviewFixtures.backupActions(),
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "Backup create 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun BackupCreatePreview() {
    Shell {
        BackupCreateScreen(
            state = BackupUiState(loaded = true),
            actions = PreviewFixtures.backupActions(),
            onBack = {},
        )
    }
}
