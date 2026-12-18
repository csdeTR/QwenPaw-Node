package io.qwenpaw.node.preview.cases

import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.qwenpaw.node.data.model.AgentBackendDto
import io.qwenpaw.node.data.model.AgentDto
import io.qwenpaw.node.data.model.PoolSkillDto
import io.qwenpaw.node.preview.PreviewCase
import io.qwenpaw.node.preview.fixtures.PreviewFixtures
import io.qwenpaw.node.ui.agents.AgentCreateDraft
import io.qwenpaw.node.ui.agents.AgentCreateScreen
import io.qwenpaw.node.ui.agents.AgentCreateUiState
import io.qwenpaw.node.ui.agents.AgentPresentationStore
import io.qwenpaw.node.ui.agents.AgentProfileScreen
import io.qwenpaw.node.ui.agents.PortabilityImportScreen
import io.qwenpaw.node.ui.agents.PortabilityUiState
import io.qwenpaw.node.ui.backup.BackupCreateScreen
import io.qwenpaw.node.ui.backup.BackupUiState
import io.qwenpaw.node.ui.checkpoint.CheckpointScreen
import io.qwenpaw.node.ui.checkpoint.CheckpointUiState
import io.qwenpaw.node.ui.git.GitScreen
import io.qwenpaw.node.ui.git.GitUiState
import io.qwenpaw.node.ui.mcp.McpDraftState
import io.qwenpaw.node.ui.mcp.McpEditorScreen
import io.qwenpaw.node.ui.mcp.McpEditorState
import io.qwenpaw.node.ui.settings.AcpUiState
import io.qwenpaw.node.ui.settings.ModelDefaultsScreen
import io.qwenpaw.node.ui.settings.ModelDefaultsUiState
import io.qwenpaw.node.ui.settings.ModelsAdminScreen
import io.qwenpaw.node.ui.settings.ModelsAdminUiState
import io.qwenpaw.node.ui.settings.ProviderAddScreen
import io.qwenpaw.node.ui.settings.ProviderAddUiState
import io.qwenpaw.node.ui.settings.RuntimeScreen
import io.qwenpaw.node.ui.skills.PoolEditState
import io.qwenpaw.node.ui.skills.SkillEditState
import io.qwenpaw.node.ui.skills.SkillPoolBuiltinScreen
import io.qwenpaw.node.ui.skills.SkillPoolEditorScreen
import io.qwenpaw.node.ui.skills.SkillPoolImportScreen
import io.qwenpaw.node.ui.skills.SkillPoolUiState
import io.qwenpaw.node.ui.skills.SkillsScreen
import io.qwenpaw.node.ui.skills.SkillsUiState
import io.qwenpaw.node.ui.workspace.RemotePathPickerScreen
import io.qwenpaw.node.ui.workspace.RemotePathRequest
import io.qwenpaw.node.ui.workspace.WorkspaceEntry
import io.qwenpaw.node.ui.workspace.WorkspacePreview
import io.qwenpaw.node.ui.workspace.WorkspaceScreen
import io.qwenpaw.node.ui.workspace.WorkspaceUiState

val modelDefaultsCase = PreviewCase(
    id = "settings/model-defaults",
    group = "模型",
    title = "默认模型",
) { log ->
    ModelDefaultsScreen(
        state = ModelDefaultsUiState(loaded = true),
        onBack = { log.event("返回") },
        onSelectTab = { log.event("页签 $it") },
        onRetry = {},
        onGlobalChat = { _, _ -> log.event("全局对话模型") },
        onGlobalDecision = { _, _ -> log.event("全局决策模型") },
        onAgentPrimary = { _, _ -> log.event("主模型") },
        onAgentDecision = { log.event("决策模型") },
        onAgentSubagent = { log.event("子智能体模型") },
        onFallbackEnabled = { log.event("备用模型 $it") },
        onAddFallback = { _, _ -> log.event("添加备用模型") },
        onRemoveFallback = { log.event("移除备用模型 $it") },
        onThinking = { _, _ -> log.event("思考模式") },
        onSave = { log.event("保存") },
        onDismissNotice = {},
    )
}

val providerAddCase = PreviewCase(
    id = "settings/provider-add",
    group = "模型",
    title = "添加提供商",
) { log ->
    ProviderAddScreen(
        state = ProviderAddUiState(),
        onBack = { log.event("返回") },
        onId = { log.event("ID $it") },
        onName = { log.event("名称 $it") },
        onBaseUrl = { log.event("地址 $it") },
        onApiKey = { log.event("密钥") },
        onProtocol = { log.event("协议 $it") },
        onSave = { log.event("保存") },
        onSaved = {},
    )
}

val agentProfileCase = PreviewCase(
    id = "agents/profile",
    group = "智能体",
    title = "智能体资料",
) { log ->
    val context = LocalContext.current
    val store = remember(context) { AgentPresentationStore(context) }
    AgentProfileScreen(
        agent = AgentDto(id = "main", name = "主智能体", description = "默认智能体"),
        presentationStore = store,
        instanceId = "preview",
        instanceName = "10.43.1.3:8088",
        instanceAddress = "http://10.43.1.3:8088",
        previewModelLabel = "CodeArts/deepseek-v4.1-flash-1017",
        previewApprovalLevel = "AUTO",
        previewServer = io.qwenpaw.node.ui.home.HomeServerUi(
            name = "10.43.1.3:8088",
            address = "10.43.1.3:8088",
            version = "2.3.1",
            pluginVersion = "1.0.2",
            connected = true,
            link = io.qwenpaw.node.ui.ServerLinkState.ONLINE,
        ),
        onBack = { log.event("返回") },
    )
}

val portabilityImportCase = PreviewCase(
    id = "agents/portability",
    group = "智能体",
    title = "导入数据",
) { log ->
    PortabilityImportScreen(
        state = PortabilityUiState(),
        onBack = { log.event("返回") },
        onEnsureLoaded = {},
        onToggleSource = { log.event("来源 $it") },
        onCreateJob = { log.event("创建导入任务") },
        onToggleAsset = { log.event("资产 $it") },
        onSessions = { _, _ -> log.event("会话选择") },
        onAllowPluginExecution = { log.event("插件执行 $it") },
        onToReview = { log.event("复核") },
        onStartImport = { log.event("开始导入") },
        onRetryFailed = { log.event("重试失败项") },
        onCancel = { log.event("取消") },
        onStopPolling = {},
        onDismissNotice = {},
    )
}

val skillPoolBuiltinCase = PreviewCase(
    id = "skills/pool-builtin",
    group = "技能",
    title = "内置技能",
) { log ->
    SkillPoolBuiltinScreen(
        state = SkillPoolUiState(loaded = true),
        onBack = { log.event("返回") },
        onToggle = { log.event("切换 $it") },
        onLanguage = { _, _ -> log.event("语言") },
        onImport = { log.event("导入") },
        onUpdateBuiltin = { name, _ -> log.event("更新内置 $name") },
    )
}

val skillPoolImportCase = PreviewCase(
    id = "skills/pool-import",
    group = "技能",
    title = "导入技能",
) { log ->
    SkillPoolImportScreen(
        state = SkillPoolUiState(loaded = true),
        onBack = { log.event("返回") },
        onWorkspace = { log.event("工作区 $it") },
        onWorkspaceQuery = { log.event("搜索工作区 $it") },
        onSkillQuery = { log.event("搜索技能 $it") },
        onToggleSkill = { log.event("选择 $it") },
        onSelectAllSkills = {},
        onClearSkills = {},
        onOverwrite = { log.event("覆盖 $it") },
        onConfirm = { log.event("确认导入") },
    )
}

val backupCreateCase = PreviewCase(
    id = "backup/create",
    group = "备份",
    title = "创建备份",
) { log ->
    BackupCreateScreen(
        state = BackupUiState(loaded = true),
        actions = PreviewFixtures.backupActions(),
        onBack = { log.event("返回") },
    )
}

val gitCase = PreviewCase(
    id = "git/main",
    group = "Git",
    title = "Git 变更",
) { log ->
    GitScreen(
        state = GitUiState(),
        actions = PreviewFixtures.gitActions(),
        onBack = { log.event("返回") },
    )
}

val checkpointCase = PreviewCase(
    id = "checkpoint/main",
    group = "检查点",
    title = "检查点",
) { log ->
    CheckpointScreen(
        state = CheckpointUiState(),
        actions = PreviewFixtures.checkpointActions(),
        onBack = { log.event("返回") },
    )
}

val modelsAdminCase = PreviewCase(
    id = "models/admin",
    group = "模型",
    title = "模型管理",
) { log ->
    ModelsAdminScreen(
        state = ModelsAdminUiState(providerName = "DashScope"),
        onBack = { log.event("返回") },
        onRetry = {},
        onSetTab = { log.event("页签 $it") },
        onSave = { log.event("保存") },
        onSetEnabled = { log.event("启用 $it") },
        onSetName = { log.event("名称 $it") },
        onSetBaseUrl = { log.event("地址 $it") },
        onSetAuthMode = { log.event("认证 $it") },
        onSetChatModel = { log.event("对话模型 $it") },
        onSetCustomHeaders = { log.event("请求头") },
        onSetGenerateKwargs = { log.event("生成参数") },
        onBeginSecret = {},
        onSetSecret = { log.event("密钥") },
        onClearSecret = { log.event("清除密钥") },
        onCancelSecret = {},
        onTestModel = { log.event("测试模型 $it") },
        onDiscover = { log.event("探测模型") },
        onDelete = { log.event("删除提供商") },
        onBeginAddModel = { log.event("添加模型") },
        onBeginEditModel = { log.event("编辑模型 $it") },
        onCancelEditModel = {},
        onSaveModel = { log.event("保存模型") },
        onEditId = { log.event("模型 ID $it") },
        onEditName = { log.event("模型名称 $it") },
        onEditFree = { log.event("免费 $it") },
        onEditImage = { log.event("图像 $it") },
        onEditVideo = { log.event("视频 $it") },
        onEditType = { log.event("类型 $it") },
        onDeleteModel = { log.event("删除模型 $it") },
        onToggleVisibility = { _, _ -> log.event("可见性") },
        onProbe = { log.event("探测") },
        onPoolSearch = { log.event("池搜索 $it") },
        onPoolFamily = { log.event("池家族 $it") },
        onPoolTab = { log.event("池页签 $it") },
        onPoolLoad = { log.event("加载池") },
        onSelectAllPool = {},
        onSelectPoolModel = { _, _ -> log.event("池模型") },
        onStartOAuth = { log.event("OAuth") },
        onDismissOAuth = {},
        onDismissNotice = {},
        onOpenUrl = { log.event("打开链接") },
    )
}

val skillPoolEditorCase = PreviewCase(
    id = "skills/pool-editor",
    group = "技能",
    title = "编辑技能池",
) { log ->
    SkillPoolEditorScreen(
        editor = PoolEditState(
            name = "example-skill",
            savedName = "example-skill",
            content = "# Example skill\n\nDescribe when to use this skill.",
            savedContent = "# Example skill\n\nDescribe when to use this skill.",
        ),
        workspaces = emptyList(),
        onBack = { log.event("返回") },
        onSave = { log.event("保存") },
        onName = { log.event("名称 $it") },
        onContent = {},
        onConfig = {},
        onTagDraft = {},
        onAddTags = {},
        onRemoveTag = { log.event("移除标签 $it") },
        onSetAutoUpdate = { log.event("自动更新 $it") },
        onSetAutoSync = { log.event("自动同步 $it") },
        onToggleTarget = { log.event("目标 $it") },
    )
}

val runtimeCase = PreviewCase(
    id = "settings/runtime",
    group = "设置",
    title = "运行环境",
) { log ->
    RuntimeScreen(
        acp = AcpUiState(),
        onBack = { log.event("返回") },
        onEnsureLoaded = {},
        onSaveNodePath = { log.event("保存 Node 路径") },
        onSaveAcpAgent = { log.event("保存 ACP 智能体") },
        onDismissAcpNotice = {},
    )
}

val remotePathCase = PreviewCase(
    id = "workspace/remote-picker",
    group = "工作区",
    title = "选择远端目录",
) { log ->
    RemotePathPickerScreen(
        request = RemotePathRequest(initialPath = "/home/user/test"),
        onBack = { log.event("返回") },
        onBrowseDir = { _, _ -> null },
        onLoadTree = { _, _, _ -> null },
        onPicked = { log.event("选择 $it") },
    )
}

private val previewWorkspaceEntries = listOf(
    WorkspaceEntry("AGENTS.md", "AGENTS.md", false, "text", 12_480, "2026-12-03T10:00:00Z"),
    WorkspaceEntry("SOUL.md", "SOUL.md", false, "text", 8_200, "2026-12-02T09:00:00Z"),
    WorkspaceEntry("scripts", "scripts", true, "directory", null, "2026-12-01T08:00:00Z"),
)

val workspaceCase = PreviewCase(
    id = "workspace/list",
    group = "工作区",
    title = "工作区文件",
) { log ->
    WorkspaceScreen(
        state = WorkspaceUiState(
            loaded = true,
            entries = previewWorkspaceEntries,
            uploadLimitMb = 20,
        ),
        onBack = { log.event("返回") },
        onRefresh = { log.event("刷新") },
        onLoadMore = {},
        onOpenRoot = { log.event("根 $it") },
        onOpenGit = { log.event("Git") },
        onOpenCheckpoint = { log.event("检查点") },
        onEnter = { log.event("进入 ${it.name}") },
        onUp = { log.event("上一级") },
        onOpenFile = { log.event("打开 ${it.name}") },
        onClosePreview = {},
        onLoadMoreContent = {},
        onRequestDownload = { log.event("下载 ${it.name}") },
        onRequestDirectoryDownload = {},
        onPlanCancel = {},
        onStartDownload = {},
        onStartDirectoryDownload = {},
        onCancelDownload = {},
        onDismissDownload = {},
        write = PreviewFixtures.workspaceWriteActions(),
    )
}

val workspacePreviewCase = PreviewCase(
    id = "workspace/preview",
    group = "工作区",
    title = "文件预览",
) { log ->
    WorkspaceScreen(
        state = WorkspaceUiState(
            loaded = true,
            entries = previewWorkspaceEntries,
            uploadLimitMb = 20,
            preview = WorkspacePreview.Text(
                title = "AGENTS.md",
                content = "# AGENTS.md\n\n本文件说明每轮都要遵守的约定。",
                eof = true,
                loading = false,
            ),
        ),
        onBack = { log.event("返回") },
        onRefresh = {},
        onLoadMore = {},
        onOpenRoot = {},
        onOpenGit = {},
        onOpenCheckpoint = {},
        onEnter = {},
        onUp = {},
        onOpenFile = {},
        onClosePreview = { log.event("关闭预览") },
        onLoadMoreContent = {},
        onRequestDownload = {},
        onRequestDirectoryDownload = {},
        onPlanCancel = {},
        onStartDownload = {},
        onStartDirectoryDownload = {},
        onCancelDownload = {},
        onDismissDownload = {},
        write = PreviewFixtures.workspaceWriteActions(),
    )
}

private val previewAgentCreateDraft = AgentCreateDraft(
    name = "写作助手",
    description = "负责整理文档与生成摘要。",
    workspaceDir = "workspaces/writer",
)

private val previewAgentCreateState = AgentCreateUiState(
    backends = listOf(
        AgentBackendDto(id = "qwenpaw", label = "QwenPaw", status = "available"),
        AgentBackendDto(id = "qoder", label = "Qoder", pluginId = "qoder", status = "available"),
    ),
    draft = previewAgentCreateDraft,
    skills = listOf(
        PoolSkillDto(name = "docx", description = "创建、读取和编辑 Word 文档。", source = "builtin"),
        PoolSkillDto(name = "mailbox", description = "处理邮箱与邮件操作。", source = "builtin"),
    ),
    skillsLoaded = true,
)

val agentCreateCase = PreviewCase(
    id = "agents/create",
    group = "智能体",
    title = "新建智能体",
) { log ->
    AgentCreateScreen(
        state = previewAgentCreateState,
        portabilityReady = false,
        onBack = { log.event("返回") },
        onDraftChange = { it },
        onTouch = {},
        onEnsureOptions = {},
        onSave = { log.event("保存") },
        onOpenPortability = { log.event("导入数据") },
    )
}

val skillsEditorCase = PreviewCase(
    id = "skills/editor",
    group = "技能",
    title = "编辑技能",
) { log ->
    SkillsScreen(
        state = SkillsUiState(
            loaded = true,
            edit = SkillEditState(
                name = "make-skill",
                draft = "# make-skill\n\nDescribe when to use this skill.",
                savedText = "# make-skill\n\nDescribe when to use this skill.",
            ),
        ),
        onBack = { log.event("返回") },
        onRefresh = {},
        onOpenSkill = {},
        onOpenPoolSkill = {},
        onCloseDetail = {},
        onSetEnabled = { _, _ -> },
        onBeginEdit = {},
        onUpdateDraft = {},
        onSaveEdit = { log.event("保存") },
        onCancelEdit = { log.event("取消编辑") },
        onCreate = { _, _, _ -> },
        onDelete = {},
        onDismissNotice = {},
    )
}

val mcpEditorCase = PreviewCase(
    id = "mcp/editor",
    group = "MCP",
    title = "编辑 MCP 客户端",
) { log ->
    val draft = McpDraftState(
        key = "local-tools",
        name = "本地工具",
        description = "本机文件系统工具",
        command = "npx",
        argsText = "-y @modelcontextprotocol/server-filesystem /tmp",
    )
    McpEditorScreen(
        editor = McpEditorState(draft = draft, initial = draft),
        onDraftChange = {},
        onSave = { log.event("保存") },
        onExit = { log.event("退出编辑") },
    )
}
