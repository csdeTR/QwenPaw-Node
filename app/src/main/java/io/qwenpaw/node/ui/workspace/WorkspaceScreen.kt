package io.qwenpaw.node.ui.workspace

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.remote.UploadConflictPolicy
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenTabs
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.common.GetMultipleContent
import io.qwenpaw.node.ui.theme.QwenIcons
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.launch

/**
 * 写入侧回调集合。
 *
 * 编辑与上传的动作数量已经超过读侧，逐条平铺会让页面参数表继续膨胀；
 * 这里打包成一个对象，`MainActivity` 只需组装一次。
 */
data class WorkspaceWriteActions(
    val beginEdit: () -> Unit,
    val updateDraft: (String) -> Unit,
    val saveEdit: () -> Unit,
    val cancelEdit: () -> Unit,
    val reloadConflict: () -> Unit,
    val forceOverwrite: () -> Unit,
    val dismissConflict: () -> Unit,
    val beginUpload: () -> Unit,
    val upload: (List<StagedUpload>) -> Unit,
    val resolveUploadConflict: (UploadConflictPolicy) -> Unit,
    val cancelUpload: () -> Unit,
    val dismissUpload: () -> Unit,
)

/**
 * 工作区文件：浏览、预览与下载服务端文件。
 *
 * 三个根（工作区 / 项目目录 / 记忆）共用一套列表；记忆根是平铺的 Markdown 列表，
 * 没有子目录，也不提供下载，这些差异由 `WorkspaceViewModel` 统一处理，
 * 这里只按 `state` 呈现。
 *
 * SAF 的选择器必须由界面启动，因此两个 launcher 放在本文件内；
 * `MainActivity` 只负责导航与状态转发。
 */
@Composable
fun WorkspaceScreen(
    state: WorkspaceUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenRoot: (WorkspaceRoot) -> Unit,
    onOpenGit: () -> Unit = {},
    onOpenCheckpoint: () -> Unit = {},
    /** 智能体级设置（系统提示、语言、编码与顾问模式、Loop）。 */
    onOpenAgentSettings: () -> Unit = {},
    onLoadProjects: () -> Unit = {},
    onSetDefaultProject: (String) -> Unit = {},
    onResetProjectDirs: () -> Unit = {},
    onCreateProject: (String) -> Unit = {},
    onImportLocalProject: (String) -> Unit = {},
    onDismissProjectMessage: () -> Unit = {},
    onUploadProjectZip: (io.qwenpaw.node.data.remote.SafZipSource) -> Unit = {},
    onCloneProject: (String) -> Unit = {},
    onBinaryFile: suspend (WorkspaceEntry) -> ByteArray? = { null },
    onLoadMemoryStatus: () -> Unit = {},
    onTestMemoryEmbedding: () -> Unit = {},
    onDismissMemoryStatusMessage: () -> Unit = {},
    onReindexMemory: () -> Unit = {},
    onUndoMemoryReindex: () -> Unit = {},
    onLoadMemoryTags: () -> Unit = {},
    onLoadMemoryTagFiles: (String) -> Unit = {},
    onLoadMemoryGraph: () -> Unit = {},
    /** 标签来源：点标签取该标签下的文件，空串回到标签列表。 */
    onOpenTag: (String) -> Unit = {},
    /** 档案页 Prompt 开关。 */
    onTogglePrompt: (String, Boolean) -> Unit = { _, _ -> },
    onEnter: (WorkspaceEntry) -> Unit,
    onUp: () -> Unit,
    onOpenFile: (WorkspaceEntry) -> Unit,
    onClosePreview: () -> Unit,
    onLoadMoreContent: () -> Unit,
    onRequestDownload: (WorkspaceEntry) -> Unit,
    onRequestDirectoryDownload: () -> Unit,
    onPlanCancel: () -> Unit,
    onStartDownload: (DownloadSink) -> Unit,
    onStartDirectoryDownload: (DirectorySink) -> Unit,
    onCancelDownload: () -> Unit,
    onDismissDownload: () -> Unit,
    write: WorkspaceWriteActions,
    /** 聊天入口的工作区弹层；null 表示智能体配置入口。 */
    chatWorkspace: ChatWorkspaceUi? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 预览页需要「下载当前文件」，而预览模型只带标题与体积，因此记住打开它的条目。
    var openedEntry by remember { mutableStateOf<WorkspaceEntry?>(null) }
    var showProjects by remember { mutableStateOf(false) }
    var showChatWorkspace by remember { mutableStateOf(false) }
    var showMemoryStatus by remember { mutableStateOf(false) }
    // 选中文件到开始上传之间要复制到 cacheDir；期间用模态提示挡住重复触发。
    var staging by remember { mutableStateOf(false) }

    val uploadLauncher = rememberLauncherForActivityResult(GetMultipleContent()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            staging = true
            val result = stageWorkspaceUploads(context, uris, state.uploadLimitMb)
            staging = false
            if (result.skipped.isNotEmpty()) {
                android.widget.Toast.makeText(
                    context,
                    context.resources.getQuantityString(
                        R.plurals.workspace_upload_skipped_toast,
                        result.skipped.size,
                        result.skipped.size,
                    ),
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
            if (result.staged.isNotEmpty()) write.upload(result.staged)
        }
    }

    val projectZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val source = runCatching {
                io.qwenpaw.node.data.remote.SafZipSource.prepare(context, uri)
            }.getOrNull()
            if (source != null) onUploadProjectZip(source)
        }
    }

    val singleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        // 用户在选择器里取消时不改计划，界面仍停在确认框上，可再次选择。
        if (uri != null) onStartDownload(SingleFileSink(context.contentResolver, uri))
    }
    val treeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) onStartDirectoryDownload(TreeSink(context, uri))
    }

    // 先注册目录级返回，再注册预览级：Compose 中后注册者优先，
    // 预览打开时返回键先关预览，而不是退回上一级目录。编辑态的返回由编辑器自己处理。
    BackHandler(enabled = state.path.isNotEmpty() && state.preview == null && state.edit == null) { onUp() }
    BackHandler(enabled = state.preview != null && state.edit == null) {
        openedEntry = null
        onClosePreview()
    }

    val manageProjects = {
        if (state.fromChat) {
            showChatWorkspace = true
        } else {
            showProjects = true
            onLoadProjects()
        }
    }
    val openUpload = {
        write.beginUpload()
        uploadLauncher.launch(Unit)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.workspace_title),
                subtitle = stringResource(
                    if (state.fromChat) R.string.workspace_subtitle_from_chat
                    else R.string.workspace_subtitle,
                ),
                onBack = onBack,
                actions = {
                    if (!state.fromChat && state.root == WorkspaceRoot.WORKSPACE) {
                        IconCircle(
                            icon = QwenIcons.settings,
                            description = stringResource(R.string.workspace_agent_settings),
                            onClick = onOpenAgentSettings,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            val edit = state.edit
            val preview = state.preview
            when {
                edit != null -> WorkspaceEditor(edit = edit, actions = write)

                preview != null -> PreviewContent(
                    preview = preview,
                    entry = openedEntry,
                    canEdit = state.canEdit,
                    editBlockedReason = state.editBlockedReason,
                    onBack = {
                        openedEntry = null
                        onClosePreview()
                    },
                    onLoadMore = onLoadMoreContent,
                    onDownload = { entry -> entry?.let(onRequestDownload) },
                    onEdit = write.beginEdit,
                    onOpenExternal = openedEntry?.let { entry ->
                        {
                            scope.launch {
                                val bytes = onBinaryFile(entry) ?: return@launch
                                val mime = android.webkit.MimeTypeMap.getSingleton()
                                    .getMimeTypeFromExtension(
                                        entry.name.substringAfterLast('.', "").lowercase(),
                                    )
                                    ?: "application/octet-stream"
                                val file = kotlinx.coroutines.withContext(
                                    kotlinx.coroutines.Dispatchers.IO,
                                ) {
                                    val dir = java.io.File(context.cacheDir, "external")
                                        .apply { mkdirs() }
                                    java.io.File(dir, entry.name).also { it.writeBytes(bytes) }
                                }
                                val uri = androidx.core.content.FileProvider.getUriForFile(
                                    context,
                                    context.packageName + ".fileprovider",
                                    file,
                                )
                                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW)
                                    .setDataAndType(uri, mime)
                                    .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                runCatching { context.startActivity(intent) }
                            }
                        }
                    },
                )

                else -> QwenPage(modifier = Modifier.fillMaxSize()) {
                    FileNavigatorCard(
                        state = state,
                        onUp = onUp,
                        onSwitchDirectory = manageProjects,
                        onRefresh = onRefresh,
                        onUpload = if (state.canUpload) openUpload else null,
                    )
                    FileSourceTabs(state = state, onOpenRoot = onOpenRoot)
                    Box(modifier = Modifier.weight(1f)) {
                        when {
                            state.loading && state.entries.isEmpty() -> Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) { CircularProgressIndicator() }

                            state.root == WorkspaceRoot.TAGS -> TagList(
                                tags = state.sourceTags,
                                onOpenTag = onOpenTag,
                                onRefresh = onRefresh,
                            )

                            state.entries.isEmpty() -> EmptyContent(state)

                            else -> WorkspaceList(
                                state = state,
                                promptFiles = state.promptFiles,
                                onEnter = onEnter,
                                onOpenFile = { entry ->
                                    openedEntry = entry
                                    onOpenFile(entry)
                                },
                                onDownload = onRequestDownload,
                                onLoadMore = onLoadMore,
                                onTogglePrompt = onTogglePrompt,
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.workspace_files_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, bottom = 10.dp),
                    )
                }
            }

            state.error?.let { message ->
                ErrorStrip(message = message, onRetry = onRefresh)
            }
        }
    }

    if (staging) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.workspace_preparing_title)) },
            text = { Text(stringResource(R.string.workspace_preparing_message)) },
            confirmButton = {},
        )
    }

    state.upload?.let { upload ->
        UploadDialog(
            upload = upload,
            onCancel = write.cancelUpload,
            onDismiss = write.dismissUpload,
            onConflict = write.resolveUploadConflict,
        )
    }

    if (showChatWorkspace && chatWorkspace != null) {
        ChatWorkspaceSheet(
            ui = chatWorkspace,
            onDismiss = { showChatWorkspace = false },
        )
    }

    if (showProjects) {
        ProjectAdminDialog(
            state = state,
            onSetDefault = onSetDefaultProject,
            onReset = onResetProjectDirs,
            onCreate = onCreateProject,
            onImport = onImportLocalProject,
            onUploadZip = { projectZipLauncher.launch("application/zip") },
            onClone = onCloneProject,
            onDismissMessage = onDismissProjectMessage,
            onDismiss = { showProjects = false },
        )
    }

    if (showMemoryStatus) {
        MemoryStatusDialog(
            state = state,
            onTestEmbedding = onTestMemoryEmbedding,
            onDismissMessage = onDismissMemoryStatusMessage,
            onReindex = onReindexMemory,
            onUndoReindex = onUndoMemoryReindex,
            onLoadTagFiles = onLoadMemoryTagFiles,
            onLoadGraph = onLoadMemoryGraph,
            onDismiss = { showMemoryStatus = false },
        )
    }

    // 目录下载先枚举体积，枚举期间不可重复触发。
    if (state.preparing) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.workspace_scanning_title)) },
            text = { Text(stringResource(R.string.workspace_scanning_message)) },
            confirmButton = {},
        )
    }

    state.plan?.let { plan ->
        AlertDialog(
            onDismissRequest = onPlanCancel,
            title = { Text(stringResource(R.string.workspace_download_confirm_title)) },
            text = {
                Column {
                    Text(plan.subtitle, style = MaterialTheme.typography.bodyMedium)
                    plan.warning?.let { warning ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = warning,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        when (plan) {
                            is DownloadPlan.Single -> singleLauncher.launch(plan.entry.name)
                            is DownloadPlan.Directory -> treeLauncher.launch(null)
                        }
                    },
                ) { Text(stringResource(R.string.workspace_download_pick_location)) }
            },
            dismissButton = {
                TextButton(onClick = onPlanCancel) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    state.download?.let { download ->
        DownloadDialog(
            download = download,
            onCancel = onCancelDownload,
            onDismiss = onDismissDownload,
        )
    }
}

@Composable
private fun FileNavigatorCard(
    state: WorkspaceUiState,
    onUp: () -> Unit,
    onSwitchDirectory: () -> Unit,
    onRefresh: () -> Unit,
    onUpload: (() -> Unit)?,
) {
    QwenCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.scopeName.takeIf { it.isNotBlank() }?.let {
                        stringResource(R.string.workspace_navigator_project, it)
                    } ?: stringResource(R.string.workspace_navigator_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val rootPath = state.scopePath.takeIf { it.isNotBlank() }
                Text(
                    text = if (rootPath != null) {
                        if (state.path.isBlank()) {
                            rootPath
                        } else {
                            rootPath.trimEnd('/') + "/" + state.path
                        }
                    } else {
                        stringResource(state.root.titleRes) +
                            state.path.takeIf { it.isNotBlank() }?.let { " / $it" }.orEmpty()
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (state.path.isNotEmpty()) {
                IconCircle(
                    icon = QwenIcons.arrowUp,
                    description = stringResource(R.string.workspace_parent),
                    onClick = onUp,
                )
            }
            IconCircle(
                icon = QwenIcons.folder,
                description = stringResource(R.string.workspace_navigator_switch),
                onClick = onSwitchDirectory,
            )
            IconCircle(
                icon = QwenIcons.refresh,
                description = stringResource(R.string.action_refresh),
                onClick = onRefresh,
            )
            if (onUpload != null) {
                IconCircle(
                    icon = QwenIcons.filePlus,
                    description = stringResource(R.string.workspace_upload),
                    onClick = onUpload,
                )
            }
        }
    }
}

@Composable
private fun FileSourceTabs(
    state: WorkspaceUiState,
    onOpenRoot: (WorkspaceRoot) -> Unit,
) {
    val roots = listOf(
        WorkspaceRoot.WORKSPACE,
        WorkspaceRoot.PROFILE,
        WorkspaceRoot.DAILY,
        WorkspaceRoot.DIGEST,
        WorkspaceRoot.TAGS,
    )
    QwenTabs(
        segments = roots.map { QwenSegment(it.name, stringResource(it.titleRes)) },
        selected = state.root.name,
        onSelect = { name ->
            roots.firstOrNull { it.name == name }?.let(onOpenRoot)
        },
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

@Composable
private fun WorkspaceTopBar(
    state: WorkspaceUiState,
    onBack: () -> Unit,
    onUp: () -> Unit,
    onRefresh: () -> Unit,
    onOpenRoot: (WorkspaceRoot) -> Unit,
    onOpenGit: () -> Unit,
    onOpenCheckpoint: () -> Unit,
    onOpenAgentSettings: () -> Unit,
    onManageProjects: () -> Unit,
    onMemoryStatus: () -> Unit,
    onRequestDirectoryDownload: () -> Unit,
    onUpload: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        QwenTopBar(
            title = stringResource(R.string.workspace_title),
            subtitle = stringResource(R.string.workspace_subtitle),
            onBack = onBack,
            statusBarsPadding = false,
            showDivider = false,
            actions = {
                if (state.path.isNotEmpty() && state.preview == null) {
                    Text(
                        text = stringResource(R.string.workspace_parent),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onUp)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                IconCircle(
                    icon = QwenIcons.refresh,
                    description = stringResource(R.string.action_refresh),
                    onClick = onRefresh,
                )
                if (state.root == WorkspaceRoot.WORKSPACE) {
                    IconCircle(
                        icon = QwenIcons.workflow,
                        description = stringResource(R.string.workspace_git_commit),
                        onClick = onOpenGit,
                    )
                    IconCircle(
                        icon = QwenIcons.clock,
                        description = stringResource(R.string.workspace_checkpoint),
                        onClick = onOpenCheckpoint,
                    )
                    IconCircle(
                        icon = QwenIcons.settings,
                        description = stringResource(R.string.workspace_agent_settings),
                        onClick = onOpenAgentSettings,
                    )
                }
                if (state.root == WorkspaceRoot.PROJECT) {
                    IconCircle(
                        icon = QwenIcons.folder,
                        description = stringResource(R.string.workspace_project_manage),
                        onClick = onManageProjects,
                    )
                }
                if (state.root == WorkspaceRoot.MEMORY) {
                    IconCircle(
                        icon = QwenIcons.info,
                        description = stringResource(R.string.workspace_memory_status),
                        onClick = onMemoryStatus,
                    )
                }
                if (state.canUpload) {
                    IconCircle(
                        icon = QwenIcons.filePlus,
                        description = stringResource(R.string.workspace_upload),
                        onClick = onUpload,
                    )
                }
                if (state.canDownloadDirectory) {
                    IconCircle(
                        icon = QwenIcons.download,
                        description = stringResource(R.string.workspace_download_directory),
                        onClick = onRequestDirectoryDownload,
                    )
                }
            },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.workspace_navigator_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(state.root.titleRes) +
                        state.path.takeIf { it.isNotBlank() }?.let { " / $it" }.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = stringResource(R.string.workspace_navigator_switch),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onManageProjects)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                WorkspaceRoot.WORKSPACE,
                WorkspaceRoot.PROFILE,
                WorkspaceRoot.DAILY,
                WorkspaceRoot.DIGEST,
                WorkspaceRoot.TAGS,
            ).forEach { root ->
                WorkspaceChip(
                    label = stringResource(root.titleRes),
                    selected = state.root == root,
                    onClick = { onOpenRoot(root) },
                )
            }
        }
        if (state.root == WorkspaceRoot.PROJECT) {
            Text(
                text = stringResource(R.string.workspace_project_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }
        if (state.path.isNotEmpty()) {
            Text(
                text = state.path,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
    }
}

@Composable
private fun WorkspaceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun WorkspaceList(
    state: WorkspaceUiState,
    promptFiles: Set<String>,
    onEnter: (WorkspaceEntry) -> Unit,
    onOpenFile: (WorkspaceEntry) -> Unit,
    onDownload: (WorkspaceEntry) -> Unit,
    onLoadMore: () -> Unit,
    onTogglePrompt: (String, Boolean) -> Unit,
) {
    val listState = rememberLazyListState()
    val entries = remember(state.entries) {
        state.entries.sortedWith(compareBy({ !it.isDir }, { it.name.lowercase() }))
    }
    val digestOtherGroup = stringResource(R.string.workspace_digest_group_other)

    // 触底前两屏开始取下一页；用可见项而不是 entries.size 直接触发，
    // 否则首屏渲染完就会一页接一页地把整个目录拉完。
    LaunchedEffect(listState, entries.size, state.hasMore) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collect { last ->
                if (state.hasMore && !state.loadingMore && last >= entries.size - 3) onLoadMore()
            }
    }

    var showAddPrompt by remember { mutableStateOf(false) }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (state.root == WorkspaceRoot.PROFILE) {
            item(key = "add-prompt") {
                Text(
                    text = stringResource(R.string.workspace_prompt_add),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { showAddPrompt = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        if (state.root == WorkspaceRoot.DIGEST) {
            item {
                Text(
                    text = stringResource(R.string.workspace_digest_graph_later),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
        }
        if (state.root == WorkspaceRoot.DAILY) {
            var lastDate = ""
            entries.forEach { entry ->
                val date = entry.name.substringBefore('/').removeSuffix(".md")
                if (date != lastDate) {
                    lastDate = date
                    item(key = "date:$date") {
                        Text(
                            text = date,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                        )
                    }
                }
                item(key = entry.path) {
                    EntryRow(
                        entry = entry,
                        onClick = { if (entry.isDir) onEnter(entry) else onOpenFile(entry) },
                        onDownload = if (entry.isDir || state.root.isReadOnlyList) {
                            null
                        } else {
                            ({ onDownload(entry) })
                        },
                        promptLabel = null,
                        subtitlePath = entry.path,
                    )
                }
            }
        } else if (state.root == WorkspaceRoot.DIGEST) {
            var lastGroup = ""
            entries.forEach { entry ->
                val group = entry.path.substringBefore('/', "").ifBlank { digestOtherGroup }
                if (group != lastGroup) {
                    lastGroup = group
                    item(key = "digest-group:$group") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = group,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.workspace_digest_graph_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
                item(key = entry.path) {
                    EntryRow(
                        entry = entry,
                        onClick = { if (entry.isDir) onEnter(entry) else onOpenFile(entry) },
                        onDownload = null,
                        promptLabel = null,
                    )
                }
            }
        } else {
            items(entries, key = { it.path }) { entry ->
                val isProfile = state.root == WorkspaceRoot.PROFILE
                EntryRow(
                    entry = entry,
                    onClick = { if (entry.isDir) onEnter(entry) else onOpenFile(entry) },
                    onDownload = if (entry.isDir || state.root.isReadOnlyList) {
                        null
                    } else {
                        ({ onDownload(entry) })
                    },
                    promptLabel = if (isProfile) {
                        if (entry.name in promptFiles) {
                            stringResource(R.string.workspace_prompt_on)
                        } else {
                            stringResource(R.string.workspace_prompt_off)
                        }
                    } else {
                        null
                    },
                    promptChecked = if (isProfile) entry.name in promptFiles else null,
                    onTogglePrompt = if (isProfile) {
                        { enabled -> onTogglePrompt(entry.name, enabled) }
                    } else {
                        null
                    },
                )
            }
        }
        if (state.loadingMore) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator(modifier = Modifier.size(20.dp)) }
            }
        }
    }

    if (showAddPrompt) {
        val candidates = entries.filter { !it.isDir && it.name !in promptFiles }
        AlertDialog(
            onDismissRequest = { showAddPrompt = false },
            title = { Text(stringResource(R.string.workspace_prompt_add)) },
            text = {
                if (candidates.isEmpty()) {
                    Text(stringResource(R.string.workspace_prompt_empty))
                } else {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        candidates.forEach { entry ->
                            Text(
                                text = entry.name,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onTogglePrompt(entry.name, true)
                                        showAddPrompt = false
                                    }
                                    .padding(vertical = 10.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddPrompt = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun EntryRow(
    entry: WorkspaceEntry,
    onClick: () -> Unit,
    onDownload: (() -> Unit)?,
    promptLabel: String? = null,
    promptChecked: Boolean? = null,
    onTogglePrompt: ((Boolean) -> Unit)? = null,
    subtitlePath: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = entry.icon(),
            contentDescription = null,
            tint = if (entry.isDir) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            promptLabel?.let { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            subtitlePath?.takeIf { it.isNotBlank() }?.let { path ->
                Text(
                    text = path,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val meta = listOfNotNull(
                entry.size?.takeIf { !entry.isDir }?.let { DownloadPolicy.formatBytes(it) },
                entry.modifiedAt?.let { prettyTime(it) },
            ).joinToString("，")
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        if (promptChecked != null && onTogglePrompt != null) {
            Switch(
                checked = promptChecked,
                onCheckedChange = onTogglePrompt,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        if (onDownload != null) {
            IconCircle(
                icon = QwenIcons.download,
                description = stringResource(R.string.workspace_entry_download, entry.name),
                onClick = onDownload,
            )
        }
    }
}

@Composable
private fun TagList(
    tags: List<Pair<String, Int>>,
    onOpenTag: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.workspace_tags_refresh),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable(onClick = onRefresh)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        if (tags.isEmpty()) {
            Text(
                text = stringResource(R.string.workspace_tags_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(tags, key = { it.first }) { (tag, count) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenTag(tag) }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(R.string.workspace_tag_files, count),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Icon(
                            imageVector = QwenIcons.chevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewContent(
    preview: WorkspacePreview,
    entry: WorkspaceEntry?,
    canEdit: Boolean,
    editBlockedReason: String?,
    onBack: () -> Unit,
    onLoadMore: () -> Unit,
    onDownload: (WorkspaceEntry?) -> Unit,
    onEdit: () -> Unit,
    onOpenExternal: (() -> Unit)? = null,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconCircle(
                icon = QwenIcons.arrowLeft,
                description = stringResource(R.string.workspace_back_to_directory),
                onClick = onBack,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = preview.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (preview is WorkspacePreview.Text) {
                IconCircle(
                    icon = QwenIcons.pencil,
                    description = stringResource(R.string.action_edit),
                    onClick = onEdit,
                    enabled = canEdit,
                )
            }
            if (entry != null) {
                IconCircle(
                    icon = QwenIcons.download,
                    description = stringResource(R.string.workspace_download),
                    onClick = { onDownload(entry) },
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
        when (preview) {
            is WorkspacePreview.Text -> TextPreview(
                preview = preview,
                onLoadMore = onLoadMore,
                blockedReason = editBlockedReason,
            )
            is WorkspacePreview.Image -> ImagePreview(preview = preview, onDownload = { onDownload(entry) })
            is WorkspacePreview.Unsupported -> UnsupportedPreview(
                preview = preview,
                onDownload = { onDownload(entry) },
                onOpenExternal = onOpenExternal,
            )
        }
    }
}

@Composable
private fun TextPreview(
    preview: WorkspacePreview.Text,
    onLoadMore: () -> Unit,
    blockedReason: String?,
) {
    if (preview.loading && preview.content.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            SelectionContainer {
                Text(
                    text = preview.content.ifEmpty { stringResource(R.string.workspace_empty_file) },
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        preview.error?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        if (!preview.eof && preview.error == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (preview.loadingMore) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.workspace_loading),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    TextButton(onClick = onLoadMore) {
                        Text(stringResource(R.string.workspace_load_more))
                    }
                }
            }
        } else if (preview.eof) {
            Text(
                text = stringResource(R.string.workspace_end_of_file),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        blockedReason?.let { reason ->
            Text(
                text = reason,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun ImagePreview(preview: WorkspacePreview.Image, onDownload: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val bitmap = preview.bitmap
        when {
            bitmap != null -> Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = preview.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
            )

            preview.loading -> CircularProgressIndicator()

            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = preview.error ?: stringResource(R.string.workspace_image_unavailable),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onDownload) { Text(stringResource(R.string.workspace_download)) }
            }
        }
    }
}

@Composable
private fun UnsupportedPreview(
    preview: WorkspacePreview.Unsupported,
    onDownload: () -> Unit,
    onOpenExternal: (() -> Unit)? = null,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = QwenIcons.fileCode,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.workspace_preview_unsupported),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            preview.size?.let { size ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = DownloadPolicy.formatBytes(size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onDownload) { Text(stringResource(R.string.workspace_download)) }
            onOpenExternal?.let { open ->
                TextButton(onClick = open) {
                    Text(stringResource(R.string.workspace_open_external))
                }
            }
        }
    }
}

@Composable
private fun EmptyContent(state: WorkspaceUiState) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (state.loaded) {
                    stringResource(R.string.workspace_directory_empty)
                } else {
                    stringResource(R.string.workspace_loading)
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (state.loaded && state.root == WorkspaceRoot.MEMORY) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.workspace_memory_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ErrorStrip(message: String, onRetry: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.action_retry),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onRetry)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun DownloadDialog(
    download: DownloadState,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    val running = download.phase == DownloadPhase.RUNNING
    AlertDialog(
        onDismissRequest = { if (!running) onDismiss() },
        title = { Text(download.title) },
        text = {
            Column {
                if (download.fileCount > 1) {
                    Text(
                        text = pluralStringResource(
                            R.plurals.workspace_download_file_index,
                            download.fileCount,
                            download.fileIndex,
                            download.fileCount,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    text = progressText(download),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                val total = download.total
                if (total != null && total > 0) {
                    LinearProgressIndicator(
                        progress = { (download.read.toFloat() / total).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                download.message?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            if (running) {
                TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
            }
        },
    )
}

@Composable
internal fun IconCircle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .then(
                when {
                    !enabled -> Modifier
                    onLongClick != null -> Modifier.combinedClickable(
                        onClick = onClick,
                        onLongClick = onLongClick,
                    )
                    else -> Modifier.clickable(onClick = onClick)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
            },
            modifier = Modifier.size(20.dp),
        )
    }
}

private fun WorkspaceEntry.icon(): androidx.compose.ui.graphics.vector.ImageVector = when {
    isDir -> QwenIcons.folder
    previewKind == "image" -> QwenIcons.image
    previewKind == "text" -> QwenIcons.fileText
    else -> QwenIcons.fileCode
}

/** `2026-11-10T04:51:00Z` → `2026-11-10 04:51`；不像时间就原样返回。 */
private fun prettyTime(raw: String): String {
    val normalized = raw.replace('T', ' ')
    return if (normalized.length >= 16) normalized.take(16) else normalized
}

@Composable
private fun ProjectAdminDialog(
    state: WorkspaceUiState,
    onSetDefault: (String) -> Unit,
    onReset: () -> Unit,
    onCreate: (String) -> Unit,
    onImport: (String) -> Unit,
    onUploadZip: () -> Unit,
    onClone: (String) -> Unit,
    onDismissMessage: () -> Unit,
    onDismiss: () -> Unit,
) {
    var createDraft by remember { mutableStateOf("") }
    var importDraft by remember { mutableStateOf("") }
    var cloneDraft by remember { mutableStateOf("") }
    val dirs = state.projectDirs?.get("project_dirs")?.jsonArray
        ?.mapNotNull { element ->
            element.jsonObject["path"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        }
        .orEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workspace_project_dialog_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.workspace_project_current_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (dirs.isEmpty()) {
                    Text(
                        text = stringResource(R.string.workspace_project_none),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    dirs.forEach { path ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = path,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                enabled = !state.projectBusy,
                                onClick = { onSetDefault(path) },
                            ) {
                                Text(stringResource(R.string.workspace_project_use))
                            }
                        }
                    }
                    TextButton(
                        enabled = !state.projectBusy,
                        onClick = onReset,
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Text(stringResource(R.string.workspace_project_reset))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.workspace_project_list_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.projects.forEach { element ->
                    val obj = element.jsonObject
                    val path = obj["path"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: path
                    val active = obj["is_active"]?.jsonPrimitive?.booleanOrNull == true
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (active) {
                                stringResource(R.string.workspace_project_active, name)
                            } else {
                                name
                            },
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            enabled = !state.projectBusy && path.isNotBlank(),
                            onClick = { onSetDefault(path) },
                        ) {
                            Text(stringResource(R.string.workspace_project_use))
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = createDraft,
                    onValueChange = { createDraft = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.workspace_project_create_hint)) },
                )
                TextButton(
                    enabled = createDraft.isNotBlank() && !state.projectBusy,
                    onClick = {
                        onCreate(createDraft)
                        createDraft = ""
                    },
                ) {
                    Text(stringResource(R.string.workspace_project_create_action))
                }
                OutlinedTextField(
                    value = importDraft,
                    onValueChange = { importDraft = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.workspace_project_import_hint)) },
                )
                TextButton(
                    enabled = importDraft.isNotBlank() && !state.projectBusy,
                    onClick = {
                        onImport(importDraft)
                        importDraft = ""
                    },
                ) {
                    Text(stringResource(R.string.workspace_project_import_action))
                }
                Spacer(Modifier.height(4.dp))
                TextButton(
                    enabled = !state.projectBusy,
                    onClick = onUploadZip,
                ) {
                    Text(stringResource(R.string.workspace_project_upload_zip))
                }
                Text(
                    text = stringResource(R.string.workspace_project_upload_zip_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = cloneDraft,
                    onValueChange = { cloneDraft = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.workspace_project_clone_hint)) },
                )
                TextButton(
                    enabled = cloneDraft.isNotBlank() && !state.projectCloning && !state.projectBusy,
                    onClick = { onClone(cloneDraft) },
                ) {
                    Text(
                        stringResource(
                            if (state.projectCloning) {
                                R.string.workspace_project_cloning
                            } else {
                                R.string.workspace_project_clone_action
                            },
                        ),
                    )
                }
                state.projectCloneLog?.takeIf { it.isNotBlank() }?.let { log ->
                    Text(
                        text = log,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                state.projectError?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onDismissMessage),
                    )
                }
                state.projectNotice?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onDismissMessage),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}

@Composable
private fun MemoryStatusDialog(
    state: WorkspaceUiState,
    onTestEmbedding: () -> Unit,
    onDismissMessage: () -> Unit,
    onReindex: () -> Unit,
    onUndoReindex: () -> Unit,
    onLoadTagFiles: (String) -> Unit,
    onLoadGraph: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workspace_memory_status_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.workspace_memory_status_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.memoryStatusBusy) {
                    Spacer(Modifier.height(8.dp))
                    CircularProgressIndicator()
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.workspace_memory_backends_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = state.memoryBackends.takeIf { it.isNotEmpty() }?.toString()
                        ?: stringResource(R.string.workspace_memory_status_empty),
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.workspace_memory_status_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = state.memoryStatus?.toString()
                        ?: stringResource(R.string.workspace_memory_status_empty),
                    style = MaterialTheme.typography.bodySmall,
                )
                state.memoryRuntime?.let { runtime ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = runtime.toString(),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.height(8.dp))
                TextButton(
                    enabled = !state.memoryStatusBusy,
                    onClick = onTestEmbedding,
                ) {
                    Text(stringResource(R.string.workspace_memory_embedding_test))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        enabled = !state.memoryStatusBusy,
                        onClick = onReindex,
                    ) {
                        Text(stringResource(R.string.workspace_memory_reindex))
                    }
                    TextButton(
                        enabled = !state.memoryStatusBusy,
                        onClick = onUndoReindex,
                    ) {
                        Text(stringResource(R.string.workspace_memory_reindex_undo_action))
                    }
                    TextButton(
                        enabled = !state.memoryStatusBusy,
                        onClick = onLoadGraph,
                    ) {
                        Text(stringResource(R.string.workspace_memory_graph_load))
                    }
                }
                val tags = state.memoryTags?.get("items")?.jsonArray.orEmpty()
                if (tags.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.workspace_memory_tags_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    tags.forEach { element ->
                        val obj = element.jsonObject
                        val tag = obj["tag"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val count = obj["file_count"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        if (tag.isNotBlank()) {
                            TextButton(onClick = { onLoadTagFiles(tag) }) {
                                Text("$tag ($count)")
                            }
                        }
                    }
                }
                state.memoryTagFiles?.let { files ->
                    Text(
                        text = stringResource(R.string.workspace_memory_tag_files_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = files.toString(),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                state.memoryGraph?.let { graph ->
                    Text(
                        text = stringResource(R.string.workspace_memory_graph_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = graph.toString(),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                state.memoryNotice?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onDismissMessage),
                    )
                }
                state.embeddingTestResult?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onDismissMessage),
                    )
                }
                state.memoryStatusError?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onDismissMessage),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}

@Composable
private fun progressText(download: DownloadState): String {
    val read = DownloadPolicy.formatBytes(download.read)
    val total = download.total?.let { DownloadPolicy.formatBytes(it) }
    return when (download.phase) {
        DownloadPhase.RUNNING -> if (total != null) {
            "$read / $total"
        } else {
            stringResource(R.string.workspace_download_progress_read, read)
        }
        DownloadPhase.DONE -> stringResource(R.string.workspace_download_complete)
        DownloadPhase.CANCELLED -> stringResource(R.string.workspace_download_cancelled)
        DownloadPhase.FAILED -> stringResource(R.string.workspace_download_failed)
    }
}
