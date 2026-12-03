package io.qwenpaw.node.ui.backup

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.BackupMetaDto
import io.qwenpaw.node.data.model.BackupScopeDto
import io.qwenpaw.node.data.remote.SafZipSource
import io.qwenpaw.node.ui.TimeLabels
import io.qwenpaw.node.ui.common.DestructiveActionDialog
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.design.QwenSearchField
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenSegmented
import io.qwenpaw.node.ui.settings.Card
import io.qwenpaw.node.ui.settings.SectionHeader
import io.qwenpaw.node.ui.theme.QwenIcons
import io.qwenpaw.node.ui.workspace.DownloadPolicy
import io.qwenpaw.node.ui.workspace.DownloadSink
import io.qwenpaw.node.ui.workspace.IconCircle
import io.qwenpaw.node.ui.workspace.SingleFileSink
import kotlinx.coroutines.launch
import okhttp3.RequestBody

/** 备份页面的动作集合。参数过多时逐条平铺会淹没状态，这里统一打包。 */
data class BackupActions(
    val refresh: () -> Unit,
    val retryJob: () -> Unit,
    val cancelJob: () -> Unit,
    val setCreateName: (String) -> Unit,
    val setCreateDescription: (String) -> Unit,
    val toggleCreateAgent: (String) -> Unit,
    val setCreateScope: (BackupScopeDto) -> Unit,
    val startCreate: () -> Unit,
    val openDetail: (String) -> Unit,
    val dismissDetail: () -> Unit,
    val requestDelete: (BackupMetaDto) -> Unit,
    val dismissDelete: () -> Unit,
    val confirmDelete: () -> Unit,
    val export: (String, DownloadSink) -> Unit,
    val beginImport: (String, () -> RequestBody) -> Unit,
    val reportImportProgress: (Long, Long?) -> Unit,
    val confirmImportOverwrite: () -> Unit,
    val trustImport: () -> Unit,
    val dismissImport: () -> Unit,
    val prepareRestore: (String) -> Unit,
    val updateRestore: (RestoreDraft) -> Unit,
    val dismissRestore: () -> Unit,
    val confirmRestore: () -> Unit,
    val dismissNotice: () -> Unit,
    val dismissError: () -> Unit,
    val dismissExportError: () -> Unit,
)

/** 列表一页的条数。`GET /api/backups` 一次返回全部备份，翻页只在界面内做。 */
private const val BACKUP_PAGE_SIZE = 10

/**
 * 备份：列表、创建、导出、导入、删除与恢复。
 *
 * 列表是默认视图；创建表单收进弹窗，导入入口放在顶栏，两者不再占用列表高度。
 * 搜索与翻页是纯界面状态（[query] 与 [pageIndex]），不改动服务端请求。
 * SAF 的选择器必须由界面启动，因此两个 launcher 放在本文件内；请求体由
 * [SafZipSource] 生成，确认覆盖与信任确认时由 `newBody` 重新打开输入流。
 */
@Composable
fun BackupScreen(
    state: BackupUiState,
    actions: BackupActions,
    onBack: () -> Unit,
    onOpenCreate: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var importSource by remember { mutableStateOf<SafZipSource?>(null) }
    var pendingExport by remember { mutableStateOf<BackupMetaDto?>(null) }
    var createOpen by remember { mutableStateOf(false) }
    var createSubmitted by remember { mutableStateOf(false) }
    var createBaseJobId by remember { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var pageIndex by rememberSaveable { mutableStateOf(0) }

    LaunchedEffect(state.notice) {
        val notice = state.notice ?: return@LaunchedEffect
        android.widget.Toast.makeText(context, notice, android.widget.Toast.LENGTH_SHORT).show()
        actions.dismissNotice()
    }
    LaunchedEffect(state.import) {
        val importing = state.import
        if (importing is ImportState.Idle || importing is ImportState.Done) {
            importSource?.cleanup()
            importSource = null
        }
    }
    // 任务一开始就收起表单：以打开弹窗时的任务 id 为基线，旧的终态任务不会误触发。
    LaunchedEffect(state.job?.jobId, state.creating) {
        if (!createOpen || !createSubmitted || state.creating) return@LaunchedEffect
        val jobId = state.job?.jobId
        if (state.createError == null && jobId != null && jobId != createBaseJobId) {
            createOpen = false
            createSubmitted = false
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        val target = pendingExport
        pendingExport = null
        if (uri != null && target != null) {
            actions.export(target.id, SingleFileSink(context.contentResolver, uri))
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val prepared = runCatching { SafZipSource.prepare(context, uri, "backup.zip") }
                .getOrElse {
                    android.widget.Toast.makeText(
                        context,
                        context.getString(
                            R.string.backup_error_read_file,
                            it.message.orEmpty(),
                        ),
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                    return@launch
                }
            importSource?.cleanup()
            importSource = prepared
            actions.beginImport(prepared.fileName) {
                prepared.newBody { read, total -> actions.reportImportProgress(read, total) }
            }
        }
    }

    val trimmedQuery = query.trim()
    val filtered = remember(state.backups, trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            state.backups
        } else {
            state.backups.filter { backup ->
                backup.name.contains(trimmedQuery, ignoreCase = true) ||
                    backup.id.contains(trimmedQuery, ignoreCase = true)
            }
        }
    }
    val pageCount = maxOf(1, (filtered.size + BACKUP_PAGE_SIZE - 1) / BACKUP_PAGE_SIZE)
    val currentPage = pageIndex.coerceIn(0, pageCount - 1)
    val pageItems = remember(filtered, currentPage) {
        filtered.drop(currentPage * BACKUP_PAGE_SIZE).take(BACKUP_PAGE_SIZE)
    }

    BackHandler(onBack = onBack)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = pageContentInsets(),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconCircle(
                        icon = QwenIcons.arrowLeft,
                        description = stringResource(R.string.action_back),
                        onClick = onBack,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.backup_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    IconCircle(
                        icon = QwenIcons.download,
                        description = stringResource(R.string.backup_import_section),
                        enabled = state.import is ImportState.Idle ||
                            state.import is ImportState.Done,
                        onClick = {
                            importLauncher.launch(
                                arrayOf("application/zip", "application/octet-stream"),
                            )
                        },
                    )
                    IconCircle(
                        icon = QwenIcons.plus,
                        description = stringResource(R.string.backup_create_section),
                        onClick = {
                            if (onOpenCreate != null) {
                                onOpenCreate()
                            } else {
                                createBaseJobId = state.job?.jobId
                                createSubmitted = false
                                createOpen = true
                            }
                        },
                    )
                    IconCircle(
                        icon = QwenIcons.refresh,
                        description = stringResource(R.string.action_refresh),
                        onClick = actions.refresh,
                    )
                }
            }
        },
    ) { padding ->
        if (state.loading && !state.loaded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 18.dp),
        ) {
            item {
                Text(
                    text = stringResource(R.string.backup_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            state.error?.let { message ->
                item {
                    NoticeCard(message = message, danger = true, onDismiss = actions.dismissError)
                }
            }
            state.exportError?.let { message ->
                item {
                    NoticeCard(message = message, danger = true, onDismiss = actions.dismissExportError)
                }
            }
            state.detailError?.let { message ->
                item {
                    NoticeCard(message = message, danger = true, onDismiss = actions.dismissDetail)
                }
            }
            state.job?.let { job ->
                item { JobCard(state, actions) }
            }

            state.export?.let { transfer ->
                item {
                    val total = transfer.total
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                        Text(
                            text = if (total != null && total > 0) {
                                stringResource(
                                    R.string.backup_export_progress_total,
                                    DownloadPolicy.formatBytes(transfer.read),
                                    DownloadPolicy.formatBytes(total),
                                )
                            } else {
                                stringResource(
                                    R.string.backup_export_progress,
                                    DownloadPolicy.formatBytes(transfer.read),
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        if (total != null && total > 0) {
                            LinearProgressIndicator(
                                progress = { (transfer.read.toFloat() / total).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    stringResource(R.string.backup_list_section),
                    pluralStringResource(
                        R.plurals.backup_list_count,
                        filtered.size,
                        filtered.size,
                    ),
                )
            }
            item {
                QwenSearchField(
                    value = query,
                    onValueChange = {
                        query = it
                        pageIndex = 0
                    },
                    placeholder = stringResource(R.string.backup_search_hint),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
            when {
                state.backups.isEmpty() -> item {
                    ListHint(stringResource(R.string.backup_list_empty))
                }
                filtered.isEmpty() -> item {
                    ListHint(stringResource(R.string.backup_search_empty))
                }
            }
            items(pageItems, key = { it.id }) { backup ->
                BackupRow(
                    backup = backup,
                    state = state,
                    onDetail = { actions.openDetail(backup.id) },
                    onExport = {
                        pendingExport = backup
                        exportLauncher.launch("${backup.id}.zip")
                    },
                    onRestore = { actions.prepareRestore(backup.id) },
                    onDelete = { actions.requestDelete(backup) },
                )
            }
            if (pageCount > 1) {
                item {
                    BackupPager(
                        page = currentPage,
                        pageCount = pageCount,
                        onPrevious = { pageIndex = (currentPage - 1).coerceAtLeast(0) },
                        onNext = { pageIndex = (currentPage + 1).coerceAtMost(pageCount - 1) },
                    )
                }
            }
        }
    }

    state.deleteTarget?.let { target ->
        val unknown = stringResource(R.string.backup_unknown_value)
        DestructiveActionDialog(
            title = stringResource(R.string.backup_delete_title),
            message = stringResource(
                R.string.backup_delete_message,
                target.name.ifBlank { target.id },
            ),
            impacts = listOf(
                stringResource(
                    R.string.backup_delete_impact_created,
                    TimeLabels.fullStamp(target.createdAt).orEmpty().ifBlank { unknown },
                ),
                stringResource(R.string.backup_delete_impact_agents, target.agentCount),
                stringResource(R.string.backup_delete_impact_irreversible),
            ),
            confirmLabel = if (state.deleting) {
                stringResource(R.string.backup_deleting)
            } else {
                stringResource(R.string.action_delete)
            },
            onConfirm = { if (!state.deleting) actions.confirmDelete() },
            onDismiss = actions.dismissDelete,
        )
    }

    if (createOpen) {
        CreateBackupDialog(
            state = state,
            actions = actions,
            showError = createSubmitted,
            onSubmit = {
                createSubmitted = true
                createBaseJobId = state.job?.jobId
                actions.startCreate()
            },
            onDismiss = {
                createOpen = false
                createSubmitted = false
            },
        )
    }

    if (state.detailVisible) {
        DetailDialog(state = state, actions = actions)
    }

    state.restore?.let { draft ->
        RestoreDialog(state = state, draft = draft, actions = actions)
    }

    ImportDialogs(state = state, actions = actions)
}

@Composable
private fun ListHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    )
}

@Composable
private fun BackupPager(
    page: Int,
    pageCount: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        TextButton(onClick = onPrevious, enabled = page > 0) {
            Text(stringResource(R.string.backup_pager_prev))
        }
        Text(
            text = stringResource(R.string.backup_pager_status, page + 1, pageCount),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        TextButton(onClick = onNext, enabled = page < pageCount - 1) {
            Text(stringResource(R.string.backup_pager_next))
        }
    }
}

@Composable
private fun JobCard(state: BackupUiState, actions: BackupActions) {
    val job = state.job ?: return
    SectionHeader(stringResource(R.string.backup_job_section))
    Card {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            val statusText = when (job.status) {
                "pending" -> stringResource(R.string.backup_job_pending)
                "running" -> stringResource(R.string.backup_job_running)
                "cancel_requested" -> stringResource(R.string.backup_job_cancelling)
                "completed" -> stringResource(R.string.backup_job_completed)
                "failed" -> stringResource(R.string.backup_job_failed)
                "cancelled" -> stringResource(R.string.action_cancelled)
                else -> job.status
            }
            val phaseText = if (job.phase.isNotBlank()) phaseLabel(job.phase) else ""
            Text(
                text = if (phaseText.isNotEmpty()) "$statusText · $phaseText" else statusText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            if (job.totalAgents > 0) {
                Text(
                    text = "${job.agentIndex} / ${job.totalAgents}" +
                        (job.currentAgent?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (job.percent.coerceIn(0, 100) / 100f) },
                modifier = Modifier.fillMaxWidth(),
            )
            job.error?.takeIf { it.isNotBlank() }?.let { message ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            state.jobError?.let { message ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!job.isTerminal) {
                    TextButton(onClick = actions.cancelJob) {
                        Text(stringResource(R.string.backup_job_cancel))
                    }
                }
                if (!state.jobStreaming && !job.isTerminal) {
                    TextButton(onClick = actions.retryJob) {
                        Text(stringResource(R.string.backup_job_retry))
                    }
                }
                if (state.jobStreaming) {
                    Text(
                        text = stringResource(R.string.backup_job_streaming),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }
}

/**
 * 列表行。范围、描述与创建时间各占一行，动作只保留恢复、导出、详情与删除；
 * 详情不再在本卡内展开，避免长列表里逐条拉长。
 */
@Composable
private fun BackupRow(
    backup: BackupMetaDto,
    state: BackupUiState,
    onDetail: () -> Unit,
    onExport: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    Card {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                text = backup.name.ifBlank { backup.id },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = stringResource(R.string.backup_list_id, backup.id),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = listOf(scopeLabel(backup.scope), scopeSummary(backup.scope))
                    .joinToString("，"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = listOfNotNull(
                    TimeLabels.fullStamp(backup.createdAt)?.takeIf { it.isNotBlank() },
                    pluralStringResource(
                        R.plurals.backup_meta_agent_count,
                        backup.agentCount,
                        backup.agentCount,
                    ),
                    backup.qwenpawVersion.takeIf { it.isNotBlank() }?.let {
                        stringResource(R.string.backup_meta_server_version, it)
                    },
                    if (backup.acceptedViaTrust == true) {
                        stringResource(R.string.backup_meta_trusted)
                    } else {
                        null
                    },
                ).joinToString("，"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            backup.description.takeIf { it.isNotBlank() }?.let { text ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row {
                TextButton(onClick = onRestore) { Text(stringResource(R.string.backup_restore)) }
                TextButton(onClick = onExport, enabled = state.exportId == null) {
                    Text(stringResource(R.string.backup_export))
                }
                TextButton(onClick = onDetail, enabled = state.detailLoadingId != backup.id) {
                    Text(
                        if (state.detailLoadingId == backup.id) {
                            stringResource(R.string.backup_detail_loading)
                        } else {
                            stringResource(R.string.backup_detail)
                        },
                    )
                }
                TextButton(onClick = onDelete) {
                    Text(
                        stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

/** 创建备份页。以全屏对话框承载，字段与 console 的「创建备份」一致。 */
@Composable
private fun CreateBackupDialog(
    state: BackupUiState,
    actions: BackupActions,
    showError: Boolean,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val agentIds = remember(state.agents) { state.agents.map { agent -> agent.id }.toSet() }
    val selectedAgents = state.createAgentIds.count { it in agentIds }
    val full = state.createScope.isFullBackup()
    val fullLabel = stringResource(R.string.backup_scope_full)
    val partialLabel = stringResource(R.string.backup_scope_partial)
    // 服务端没有智能体时工作区不可能进入范围，把默认勾选收敛掉，避免提交被拦。
    LaunchedEffect(state.agents.size) {
        if (state.agents.isEmpty() && state.createScope.includeAgents) {
            actions.setCreateScope(state.createScope.copy(includeAgents = false))
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 24.dp),
        title = {
            Text(
                stringResource(R.string.backup_create_section),
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(
                    value = state.createName,
                    onValueChange = actions.setCreateName,
                    label = { Text(stringResource(R.string.backup_create_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = state.createDescription,
                    onValueChange = actions.setCreateDescription,
                    label = { Text(stringResource(R.string.backup_create_description_label)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (showError) {
                    state.createError?.let { message ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                QwenSegmented(
                    segments = listOf(
                        QwenSegment("full", fullLabel),
                        QwenSegment("partial", partialLabel),
                    ),
                    selected = if (full) "full" else "partial",
                    onSelect = { key ->
                        if (key == "full") {
                            actions.setCreateScope(
                                BackupScopeDto(
                                    // 服务端没有智能体时不能勾选工作区，否则 ViewModel
                                    // 会以「请至少选择一个智能体」拒绝提交。
                                    includeAgents = state.agents.isNotEmpty(),
                                    includeGlobalConfig = true,
                                    includeSecrets = true,
                                    includeSkillPool = true,
                                ),
                            )
                            state.agents.map { agent -> agent.id }
                                .filter { id -> id !in state.createAgentIds }
                                .forEach(actions.toggleCreateAgent)
                        } else {
                            actions.setCreateScope(
                                BackupScopeDto(
                                    includeAgents = state.createAgentIds.isNotEmpty(),
                                ),
                            )
                        }
                    },
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(
                        if (full) {
                            R.string.backup_create_full_subtitle
                        } else {
                            R.string.backup_create_partial_subtitle
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!full) {
                    Spacer(Modifier.height(8.dp))
                    ScopeSwitch(
                        title = if (state.createScope.includeAgents) {
                            stringResource(
                                R.string.backup_create_agents_selected,
                                selectedAgents,
                                state.agents.size,
                            )
                        } else {
                            stringResource(R.string.backup_create_agents_title)
                        },
                        subtitle = stringResource(R.string.backup_create_agents_subtitle),
                        checked = state.createScope.includeAgents,
                        enabled = state.agents.isNotEmpty(),
                        onCheckedChange = { checked ->
                            if (checked && state.createAgentIds.isEmpty()) {
                                state.agents.forEach { agent ->
                                    actions.toggleCreateAgent(agent.id)
                                }
                            }
                            actions.setCreateScope(
                                state.createScope.copy(includeAgents = checked),
                            )
                        },
                    )
                    if (state.createScope.includeAgents) {
                        if (state.agents.isEmpty()) {
                            Text(
                                text = stringResource(R.string.backup_create_no_agents),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        state.agents.forEach { agent ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        // 一个都不选时把工作区从范围里去掉；否则请求仍会带上
                                        // 空列表并被 ViewModel 拦下。
                                        val checked = agent.id in state.createAgentIds
                                        val nextIds = if (checked) {
                                            state.createAgentIds - agent.id
                                        } else {
                                            state.createAgentIds + agent.id
                                        }
                                        actions.setCreateScope(
                                            state.createScope.copy(
                                                includeAgents = nextIds.isNotEmpty(),
                                            ),
                                        )
                                        actions.toggleCreateAgent(agent.id)
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = agent.id in state.createAgentIds,
                                    onCheckedChange = null,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = agent.name.ifBlank { agent.id },
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                    }
                    ScopeSwitch(
                        title = stringResource(R.string.backup_create_global_title),
                        subtitle = stringResource(R.string.backup_create_global_subtitle),
                        checked = state.createScope.includeGlobalConfig,
                        onCheckedChange = {
                            actions.setCreateScope(
                                state.createScope.copy(includeGlobalConfig = it),
                            )
                        },
                    )
                    ScopeSwitch(
                        title = stringResource(R.string.backup_create_skill_title),
                        subtitle = stringResource(R.string.backup_create_skill_pool_subtitle),
                        checked = state.createScope.includeSkillPool,
                        onCheckedChange = {
                            actions.setCreateScope(state.createScope.copy(includeSkillPool = it))
                        },
                    )
                    ScopeSwitch(
                        title = stringResource(R.string.backup_create_secrets_title),
                        subtitle = stringResource(R.string.backup_create_secrets_subtitle),
                        checked = state.createScope.includeSecrets,
                        onCheckedChange = {
                            actions.setCreateScope(state.createScope.copy(includeSecrets = it))
                        },
                    )
                }
                Spacer(Modifier.height(10.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.backup_create_warning_local_models),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.backup_create_warning_secrets),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onSubmit, enabled = !state.creating) {
                if (state.creating) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(R.string.backup_create_start))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

/** 备份详情。以独立弹窗呈现，列表行不再就地展开。 */
@Composable
private fun DetailDialog(state: BackupUiState, actions: BackupActions) {
    val detail = state.detail ?: return
    AlertDialog(
        onDismissRequest = actions.dismissDetail,
        title = {
            Text(stringResource(R.string.backup_detail_title), fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = detail.name.ifBlank { detail.id },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = stringResource(R.string.backup_list_id, detail.id),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = listOf(scopeLabel(detail.scope), scopeSummary(detail.scope))
                        .joinToString("，"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = listOfNotNull(
                        TimeLabels.fullStamp(detail.createdAt)?.takeIf { it.isNotBlank() }?.let {
                            stringResource(R.string.backup_detail_created, it)
                        },
                        pluralStringResource(
                            R.plurals.backup_meta_agent_count,
                            detail.agentCount,
                            detail.agentCount,
                        ),
                        detail.qwenpawVersion.takeIf { it.isNotBlank() }?.let {
                            stringResource(R.string.backup_meta_server_version, it)
                        },
                        if (detail.acceptedViaTrust == true) {
                            stringResource(R.string.backup_meta_trusted)
                        } else {
                            null
                        },
                    ).joinToString("，"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                detail.description.takeIf { it.isNotBlank() }?.let { text ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(10.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.backup_create_agents_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (detail.workspaceStats.isEmpty()) {
                    Text(
                        text = stringResource(R.string.backup_detail_no_workspace),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                } else {
                    detail.workspaceStats.forEach { (agentId, stats) ->
                        val agentName = state.agents.firstOrNull { it.id == agentId }
                            ?.name?.takeIf { it.isNotBlank() } ?: agentId
                        Text(
                            text = pluralStringResource(
                                R.plurals.backup_detail_workspace_stats,
                                stats.files,
                                agentName,
                                stats.files,
                                DownloadPolicy.formatBytes(stats.size),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = actions.dismissDetail) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}

@Composable
private fun RestoreDialog(state: BackupUiState, draft: RestoreDraft, actions: BackupActions) {
    val trustAllowed = draft.trustCode == null || draft.trustMode() != null
    AlertDialog(
        onDismissRequest = actions.dismissRestore,
        title = {
            Column {
                Text(
                    stringResource(R.string.backup_restore_title),
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(
                        R.string.backup_restore_target,
                        draft.backup.name.ifBlank { draft.backup.id },
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RestoreMode.entries.forEach { mode ->
                        val selected = draft.mode == mode
                        Text(
                            text = stringResource(mode.labelRes),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (selected) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                )
                                .clickable { actions.updateRestore(draft.withMode(mode)) }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }
                if (draft.mode == RestoreMode.CUSTOM) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.backup_create_agents_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    draft.backup.workspaceStats.keys.forEach { id ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { actions.updateRestore(draft.toggleAgent(id)) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Switch(
                                checked = id in draft.agentIds,
                                onCheckedChange = { actions.updateRestore(draft.toggleAgent(id)) },
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = state.agents.firstOrNull { it.id == id }?.name?.takeIf { it.isNotBlank() } ?: id,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                ScopeSwitch(
                    title = stringResource(R.string.backup_scope_global_config),
                    checked = draft.includeGlobalConfig,
                    onCheckedChange = { actions.updateRestore(draft.copy(includeGlobalConfig = it)) },
                )
                ScopeSwitch(
                    title = stringResource(R.string.backup_scope_secrets),
                    subtitle = if (draft.secretsAvailable) {
                        null
                    } else {
                        stringResource(R.string.backup_restore_secrets_unavailable)
                    },
                    checked = draft.includeSecrets && draft.secretsAvailable,
                    enabled = draft.secretsAvailable,
                    onCheckedChange = { actions.updateRestore(draft.copy(includeSecrets = it)) },
                )
                ScopeSwitch(
                    title = stringResource(R.string.backup_scope_skill_pool),
                    checked = draft.includeSkillPool,
                    onCheckedChange = { actions.updateRestore(draft.copy(includeSkillPool = it)) },
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.backup_restore_impacts_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (draft.mode == RestoreMode.FULL) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                draft.impacts().forEach { line ->
                    Text(
                        text = "· $line",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 1.dp),
                    )
                }
                state.restoreError?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = actions.confirmRestore,
                enabled = !state.restoreApplying && trustAllowed,
            ) {
                Text(
                    text = when {
                        state.restoreApplying -> stringResource(R.string.backup_restore_applying)
                        draft.trustMode() != null -> stringResource(R.string.backup_restore_trust)
                        else -> stringResource(R.string.backup_restore)
                    },
                    color = if (trustAllowed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        },
        dismissButton = {
            TextButton(onClick = actions.dismissRestore) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun ImportDialogs(state: BackupUiState, actions: BackupActions) {
    when (val importing = state.import) {
        ImportState.Idle -> Unit
        is ImportState.Uploading -> AlertDialog(
            onDismissRequest = { },
            title = { Text(stringResource(R.string.backup_import_uploading_title)) },
            text = {
                Column {
                    Text(
                        text = importing.fileName.ifBlank {
                            stringResource(R.string.backup_import_file_fallback)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    val total = importing.total
                    if (total != null && total > 0) {
                        LinearProgressIndicator(
                            progress = { (importing.read.toFloat() / total).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${DownloadPolicy.formatBytes(importing.read)} / ${DownloadPolicy.formatBytes(total)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(
                                R.string.backup_import_uploaded,
                                DownloadPolicy.formatBytes(importing.read),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = actions.dismissImport) {
                    Text(stringResource(R.string.backup_import_cancel))
                }
            },
        )

        is ImportState.Saving -> AlertDialog(
            onDismissRequest = { },
            title = { Text(stringResource(R.string.backup_import_saving_title)) },
            text = { Text(stringResource(R.string.backup_import_saving_message)) },
            confirmButton = { },
        )

        is ImportState.Conflict -> DestructiveActionDialog(
            title = stringResource(R.string.backup_import_conflict_title),
            message = stringResource(
                R.string.backup_import_conflict_message,
                importing.existing.id,
            ),
            impacts = listOf(
                stringResource(
                    R.string.backup_import_conflict_existing,
                    importing.existing.name.ifBlank { importing.existing.id },
                ),
                stringResource(
                    R.string.backup_import_conflict_created,
                    TimeLabels.fullStamp(importing.existing.createdAt).orEmpty()
                        .ifBlank { stringResource(R.string.backup_unknown_value) },
                ),
                stringResource(R.string.backup_import_conflict_irreversible),
            ),
            confirmLabel = stringResource(R.string.backup_import_overwrite),
            onConfirm = actions.confirmImportOverwrite,
            onDismiss = actions.dismissImport,
        )

        is ImportState.TrustRequired -> AlertDialog(
            onDismissRequest = actions.dismissImport,
            title = {
                Text(
                    if (importing.canTrust) {
                        stringResource(R.string.backup_import_trust_title)
                    } else {
                        stringResource(R.string.backup_import_blocked_title)
                    },
                )
            },
            text = {
                Column {
                    Text(
                        text = importing.message.ifBlank {
                            stringResource(R.string.backup_import_signature_unknown)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (importing.canTrust) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.backup_import_trust_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                if (importing.canTrust) {
                    TextButton(onClick = actions.trustImport) {
                        Text(stringResource(R.string.backup_import_trust))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = actions.dismissImport) {
                    Text(
                        if (importing.canTrust) {
                            stringResource(R.string.action_cancel)
                        } else {
                            stringResource(R.string.action_close)
                        },
                    )
                }
            },
        )

        is ImportState.Done -> AlertDialog(
            onDismissRequest = actions.dismissImport,
            title = { Text(stringResource(R.string.backup_import_done_title)) },
            text = {
                Text(
                    text = stringResource(
                        R.string.backup_import_done_message,
                        importing.backup.name.ifBlank { importing.backup.id },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = actions.dismissImport) {
                    Text(stringResource(R.string.backup_import_done_confirm))
                }
            },
        )
    }
}

@Composable
private fun ScopeSwitch(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun NoticeCard(message: String, danger: Boolean, onDismiss: () -> Unit) {
    Card {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = if (danger) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        }
    }
}

@Composable
private fun phaseLabel(phase: String): String = when (phase) {
    "preparing" -> stringResource(R.string.backup_phase_preparing)
    "agents" -> stringResource(R.string.backup_phase_agents)
    "finalizing" -> stringResource(R.string.backup_phase_finalizing)
    else -> phase
}

@Composable
private fun scopeLabel(scope: BackupScopeDto): String = stringResource(
    if (scope.isFullBackup()) R.string.backup_scope_full else R.string.backup_scope_partial,
)

@Composable
private fun scopeSummary(scope: BackupScopeDto): String {
    val parts = mutableListOf<String>()
    if (scope.includeAgents) parts += stringResource(R.string.backup_scope_agents)
    if (scope.includeGlobalConfig) parts += stringResource(R.string.backup_scope_global_config)
    if (scope.includeSecrets) parts += stringResource(R.string.backup_scope_secrets)
    if (scope.includeSkillPool) parts += stringResource(R.string.backup_scope_skill_pool)
    return if (parts.isEmpty()) {
        stringResource(R.string.backup_scope_empty)
    } else {
        parts.joinToString(stringResource(R.string.backup_list_separator))
    }
}
