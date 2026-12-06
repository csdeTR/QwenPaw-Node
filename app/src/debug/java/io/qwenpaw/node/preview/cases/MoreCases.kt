package io.qwenpaw.node.preview.cases

import io.qwenpaw.node.data.model.ChatSpecDto
import io.qwenpaw.node.log.LogEntry
import io.qwenpaw.node.log.LogKind
import io.qwenpaw.node.preview.PreviewCase
import io.qwenpaw.node.preview.fixtures.PreviewFixtures
import io.qwenpaw.node.ui.acl.AclScreen
import io.qwenpaw.node.ui.acl.AclUiState
import io.qwenpaw.node.ui.backup.BackupActions
import io.qwenpaw.node.ui.backup.BackupScreen
import io.qwenpaw.node.ui.backup.BackupUiState
import io.qwenpaw.node.ui.channels.ChannelConfigScreen
import io.qwenpaw.node.ui.channels.ChannelConfigUiState
import io.qwenpaw.node.ui.chat.ArchivedScreen
import io.qwenpaw.node.ui.chat.MessageSourceScreen
import io.qwenpaw.node.ui.chat.SearchScreen
import io.qwenpaw.node.ui.chat.SearchUiState
import io.qwenpaw.node.ui.console.DebugScreen
import io.qwenpaw.node.ui.console.DebugUiState
import io.qwenpaw.node.ui.log.RunLogScreen
import io.qwenpaw.node.ui.mcp.McpActions
import io.qwenpaw.node.ui.mcp.McpScreen
import io.qwenpaw.node.ui.mcp.McpUiState
import io.qwenpaw.node.ui.settings.ModelsScreen
import io.qwenpaw.node.ui.settings.ModelsUiState
import io.qwenpaw.node.ui.skills.SkillConfigScreen
import io.qwenpaw.node.ui.skills.SkillConfigUiState
import io.qwenpaw.node.ui.skills.SkillPoolScreen
import io.qwenpaw.node.ui.skills.SkillPoolUiState
import io.qwenpaw.node.ui.skills.SkillsScreen
import io.qwenpaw.node.ui.skills.SkillsUiState
import io.qwenpaw.node.ui.stats.UsageScreen
import io.qwenpaw.node.ui.stats.UsageUiState
import kotlinx.coroutines.flow.MutableStateFlow

private val backupActions = BackupActions(
    refresh = {},
    retryJob = {},
    cancelJob = {},
    setCreateName = {},
    setCreateDescription = {},
    toggleCreateAgent = {},
    setCreateScope = {},
    startCreate = {},
    openDetail = {},
    dismissDetail = {},
    requestDelete = {},
    dismissDelete = {},
    confirmDelete = {},
    export = { _, _ -> },
    beginImport = { _, _ -> },
    reportImportProgress = { _, _ -> },
    confirmImportOverwrite = {},
    trustImport = {},
    dismissImport = {},
    prepareRestore = {},
    updateRestore = {},
    dismissRestore = {},
    confirmRestore = {},
    dismissNotice = {},
    dismissError = {},
    dismissExportError = {},
)

val channelConfigCase = PreviewCase(
    id = "channels/config",
    group = "频道",
    title = "频道配置",
) { log ->
    ChannelConfigScreen(
        state = ChannelConfigUiState(channelKey = "console", label = "控制台", loaded = true),
        onBack = { log.event("返回") },
        onRetry = { log.event("重试") },
        onSave = { log.event("保存") },
        onSetText = { key, _ -> log.event("字段 $key") },
        onSetSwitch = { key, value -> log.event("开关 $key=$value") },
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

val skillConfigCase = PreviewCase(
    id = "skills/config",
    group = "技能",
    title = "技能配置",
) { log ->
    SkillConfigScreen(
        state = SkillConfigUiState(skillName = "make-skill", label = "make-skill", loaded = true),
        onBack = { log.event("返回") },
        onRetry = { log.event("重试") },
        onSave = { log.event("保存") },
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

val skillPoolCase = PreviewCase(
    id = "skills/pool",
    group = "技能",
    title = "技能池",
) { log ->
    SkillPoolScreen(
        state = SkillPoolUiState(loaded = true),
        onBack = { log.event("返回") },
        onRefresh = { log.event("刷新") },
        onBeginCreate = { log.event("新建") },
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

val backupCase = PreviewCase(
    id = "backup/list",
    group = "全局",
    title = "备份",
) { log ->
    BackupScreen(
        state = BackupUiState(loaded = true),
        actions = backupActions,
        onBack = { log.event("返回") },
    )
}

val usageCase = PreviewCase(
    id = "stats/usage",
    group = "全局",
    title = "用量统计",
) { log ->
    UsageScreen(
        state = UsageUiState(),
        onBack = { log.event("返回") },
        onRange = { log.event("区间 $it") },
        onRetry = { log.event("重试") },
    )
}

val debugCase = PreviewCase(
    id = "console/debug",
    group = "全局",
    title = "调试",
) { log ->
    DebugScreen(
        state = DebugUiState(
            lines = listOf("2026-12-06 10:00:00 INFO server started"),
            loaded = true,
        ),
        onBack = { log.event("返回") },
        onRefresh = { log.event("刷新") },
    )
}

val runLogCase = PreviewCase(
    id = "settings/run-log",
    group = "本机",
    title = "运行日志",
) { log ->
    RunLogScreen(
        entries = MutableStateFlow(
            listOf(LogEntry("10:00:00.000", LogKind.NETWORK, "http", "GET /api/version 200")),
        ),
        enabled = true,
        kinds = LogKind.entries.toSet(),
        onToggleEnabled = { log.event("日志开关 $it") },
        onToggleKind = {},
        onClear = { log.event("清空") },
        onExport = {},
        onImport = {},
        onBack = { log.event("返回") },
    )
}

val archivedCase = PreviewCase(
    id = "chat/archived",
    group = "对话",
    title = "已归档",
) { log ->
    ArchivedScreen(
        chats = listOf(ChatSpecDto(id = "c1", name = "旧会话一")),
        onBack = { log.event("返回") },
        onUnarchive = { log.event("恢复 $it") },
        onDelete = { log.event("删除 $it") },
    )
}

val searchCase = PreviewCase(
    id = "chat/search",
    group = "对话",
    title = "会话搜索",
) { log ->
    SearchScreen(
        state = SearchUiState(),
        chatNames = emptyMap(),
        onBack = { log.event("返回") },
        onSearch = { log.event("搜索 $it") },
        onLoadMore = {},
        onOpenHit = {},
    )
}

val messageSourceCase = PreviewCase(
    id = "chat/message-source",
    group = "对话",
    title = "消息来源",
) { log ->
    MessageSourceScreen(
        text = "{\n  \"model\": \"qwen\"\n}",
        onBack = { log.event("返回") },
    )
}

val aclCase = PreviewCase(
    id = "settings/acl",
    group = "本机",
    title = "访问控制",
) { log ->
    AclScreen(
        state = AclUiState(),
        onBack = { log.event("返回") },
        onRefresh = { log.event("刷新") },
        onSetTab = {},
        onToggleSelected = {},
        onAct = { _, _ -> },
        onRemark = { _, _ -> },
        onRemoveMember = { _, _, _ -> },
        onDismissNotice = {},
        currentAgentId = "main",
    )
}

val modelsCase = PreviewCase(
    id = "settings/models",
    group = "全局",
    title = "模型与提供商",
) { log ->
    ModelsScreen(
        state = ModelsUiState(loaded = true),
        onBack = { log.event("返回") },
        onPickDefault = { _, _, _ -> },
        onRetry = { log.event("刷新") },
        onDismissNotice = {},
    )
}

val mcpCase = PreviewCase(
    id = "agent/mcp",
    group = "智能体",
    title = "MCP",
) { log ->
    McpScreen(
        state = McpUiState(),
        actions = McpActions(onRefresh = { log.event("刷新") }),
        onBack = { log.event("返回") },
    )
}

val skillsCase = PreviewCase(
    id = "agent/skills",
    group = "智能体",
    title = "技能",
) { log ->
    SkillsScreen(
        state = SkillsUiState(loaded = true),
        onBack = { log.event("返回") },
        onRefresh = { log.event("刷新") },
        onOpenSkill = {},
        onOpenPoolSkill = {},
        onCloseDetail = {},
        onSetEnabled = { name, enabled -> log.event("启停 $name=$enabled") },
        onBeginEdit = {},
        onUpdateDraft = {},
        onSaveEdit = {},
        onCancelEdit = {},
        onCreate = { _, _, _ -> },
        onDelete = {},
        onDismissNotice = {},
    )
}
