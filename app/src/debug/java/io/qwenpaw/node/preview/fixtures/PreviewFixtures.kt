package io.qwenpaw.node.preview.fixtures

import io.qwenpaw.node.data.model.AgentDto
import io.qwenpaw.node.data.model.ToolDto
import io.qwenpaw.node.ui.agents.AgentRow
import io.qwenpaw.node.ui.agents.AgentsUiState
import io.qwenpaw.node.ui.backup.BackupActions
import io.qwenpaw.node.ui.channels.ChannelRow
import io.qwenpaw.node.ui.channels.ChannelUiState
import io.qwenpaw.node.ui.checkpoint.CheckpointActions
import io.qwenpaw.node.ui.git.GitActions
import io.qwenpaw.node.ui.settings.ToolsUiState
import io.qwenpaw.node.ui.workspace.WorkspaceWriteActions

/** 预览容器与截图测试共用的假数据。 */
object PreviewFixtures {

    fun channels(): ChannelUiState = ChannelUiState(
        channels = listOf(
            ChannelRow(
                key = "telegram",
                enabled = true,
                qrAvailable = false,
                label = "Telegram",
                availability = "validated",
                repairAction = null,
                pluginId = "telegram",
                repairSource = null,
                diagnostic = null,
            ),
            ChannelRow(
                key = "discord",
                enabled = false,
                qrAvailable = true,
                label = "Discord",
                availability = "disabled",
                repairAction = "enable",
                pluginId = "discord",
                repairSource = null,
                diagnostic = null,
            ),
        ),
        loading = false,
        loaded = true,
    )

    fun tools(): ToolsUiState = ToolsUiState(
        tools = listOf(
            ToolDto(
                name = "shell",
                enabled = true,
                category = "code_execution",
                description = "在服务端执行 shell 命令",
            ),
            ToolDto(
                name = "web_search",
                enabled = false,
                category = "network",
                description = "搜索网页",
            ),
        ),
        loading = false,
        loaded = true,
    )

    fun backupActions(): BackupActions = BackupActions(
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

    fun gitActions(): GitActions = GitActions(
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

    fun checkpointActions(): CheckpointActions = CheckpointActions(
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

    fun workspaceWriteActions(): WorkspaceWriteActions = WorkspaceWriteActions(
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

    fun agents(): AgentsUiState = AgentsUiState(
        rows = listOf(
            AgentRow(
                agent = AgentDto(
                    id = "main",
                    name = "主智能体",
                    description = "默认智能体 | - **名字**: QwenPaw\n- **角色**: 测试 profile.md",
                    pinned = true,
                    activeModel = io.qwenpaw.node.data.model.ActiveModelDto(
                        providerId = "qwen",
                        model = "qwen3.8-flash",
                    ),
                ),
            ),
            AgentRow(
                agent = AgentDto(
                    id = "research",
                    name = "研究助手",
                    description = "资料整理与检索 | - profile.md 内容不应展示",
                    activeModel = io.qwenpaw.node.data.model.ActiveModelDto(
                        providerId = "qwen",
                        model = "qwen3.8-max",
                    ),
                ),
            ),
        ),
        loaded = true,
        currentAgentId = "main",
        descriptions = mapOf(
            "main" to "默认智能体",
            "research" to "资料整理与检索",
        ),
    )
}
