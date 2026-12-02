package io.qwenpaw.node.ui.skills

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.PoolSkillDto
import io.qwenpaw.node.data.remote.SafZipSource
import io.qwenpaw.node.ui.common.DestructiveActionDialog
import io.qwenpaw.node.ui.common.WebEntryDialog
import io.qwenpaw.node.ui.design.QwenActionSheet
import io.qwenpaw.node.ui.design.QwenBatchBar
import io.qwenpaw.node.ui.design.QwenChip
import io.qwenpaw.node.ui.design.QwenSearchField
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenSegmented
import io.qwenpaw.node.ui.design.QwenSheetAction
import io.qwenpaw.node.ui.design.QwenTextAction
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.theme.QwenIcons
import kotlinx.coroutines.launch

/** 广播弹窗的两个页签：目标来源不同，预检与下载都走同一组端点。 */
private enum class PoolBroadcastTab { AGENT, WORKSPACE }

/**
 * 技能池首页。
 *
 * 顶栏只放返回、标题、批量、添加与「更多操作」，导入、更新内置、重建都收进动作面板；
 * 列表按名称搜索、按标签筛选，单条广播与删除收进行内的动作面板。
 * 广播按控制台的形状做成两页签弹窗：先选池内技能，再选目标与覆盖选项。
 */
@Composable
fun SkillPoolScreen(
    state: SkillPoolUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onBeginCreate: () -> Unit,
    onBeginEdit: (String) -> Unit,
    onDelete: (String) -> Unit,
    onToggleBatch: () -> Unit,
    onToggleBatchSelected: (String) -> Unit,
    onBatchDelete: () -> Unit,
    onOpenBuiltin: () -> Unit,
    // 以下六个参数是 1.0.1 的单技能「分发」入口，已由两页签广播弹窗取代；
    // 保留是为了让调用方无需同步改动即可编译，接线换成 onBroadcast 后可以删除。
    onOpenDistribute: (String) -> Unit,
    onCloseDistribute: () -> Unit,
    onToggleDistributeTarget: (String) -> Unit,
    onSetDistributeAll: (Boolean) -> Unit,
    onSetDistributeOverwrite: (Boolean) -> Unit,
    onStartDistribute: () -> Unit,
    onCancelDownload: () -> Unit,
    onDismissMessage: () -> Unit,
    onUploadOpen: () -> Unit,
    onReconcile: () -> Unit,
    // 以下五个参数来自旧的导入弹窗，现已改为独立页面（SkillPoolImportScreen），
    // 保留是为了让调用方无需同步改动即可编译；后续接线时可以删除。
    onUploadClose: () -> Unit,
    onUploadWorkspace: (String) -> Unit,
    onUploadSkill: (String) -> Unit,
    onUploadOverwrite: (Boolean) -> Unit,
    onUploadConfirm: () -> Unit,
    onImportZip: (SafZipSource) -> Unit,
    onOpenConsole: (() -> Unit)? = null,
    onSelectAllSkills: () -> Unit = {},
    onInvertSelection: () -> Unit = {},
    onClearSelection: () -> Unit = {},
    /** 从 URL（bundle_url）导入技能池。 */
    onImportUrl: (String) -> Unit = {},
    // 五个旧的「分发」回调由新的广播弹窗取代：弹窗的选择留在页面里，
    // 执行时把技能、目标与覆盖三项交给宿主，由 ViewModel 预检后逐条广播。
    /** 广播：技能名清单、目标工作区清单、是否覆盖同名技能。 */
    onBroadcast: (List<String>, List<String>, Boolean) -> Unit = { _, _, _ -> },
    /** 关掉广播弹窗里的冲突提示，保留已选目标便于改选或覆盖重试。 */
    onDismissBroadcastConflicts: () -> Unit = {},
) {
    var deleting by remember { mutableStateOf<PoolSkillDto?>(null) }
    var batchDeleting by remember { mutableStateOf(false) }
    var rowSheet by remember { mutableStateOf<PoolSkillDto?>(null) }
    var moreOpen by remember { mutableStateOf(false) }
    var urlDialog by remember { mutableStateOf(false) }
    var urlDraft by remember { mutableStateOf("") }
    // 搜索与标签筛选是纯显示条件，与选中集无关，留在页面里即可。
    var query by remember { mutableStateOf("") }
    var tagFilter by remember { mutableStateOf<String?>(null) }
    // 广播弹窗的选择同样留在页面里：关掉再打开不该残留上一次的目标。
    var broadcastOpen by remember { mutableStateOf(false) }
    var broadcastTab by remember { mutableStateOf(PoolBroadcastTab.AGENT) }
    var broadcastSkills by remember { mutableStateOf<Set<String>>(emptySet()) }
    var broadcastTargets by remember { mutableStateOf<Set<String>>(emptySet()) }
    var broadcastOverwrite by remember { mutableStateOf(false) }
    var broadcastSkillTag by remember { mutableStateOf<String?>(null) }
    var broadcastTargetQuery by remember { mutableStateOf("") }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val zipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val source = runCatching {
                    SafZipSource.prepare(context, uri, "skill.zip")
                }.getOrNull()
                if (source != null) onImportZip(source)
            }
        }
    }
    val exitBatchToast = stringResource(R.string.skills_batch_exit_toast)
    // 退出批量有两个入口（顶栏与批量条），提示只写一处，避免两条路径文案分叉。
    val exitBatch: () -> Unit = {
        onToggleBatch()
        android.widget.Toast.makeText(context, exitBatchToast, android.widget.Toast.LENGTH_SHORT).show()
    }
    // 打开广播弹窗时清掉上一次的目标与冲突：目标换了页签就对不上，留着只会误发。
    val openBroadcast: (Collection<String>) -> Unit = { names ->
        broadcastSkills = names.toSet()
        broadcastTargets = emptySet()
        broadcastOverwrite = false
        broadcastSkillTag = null
        broadcastTargetQuery = ""
        broadcastTab = PoolBroadcastTab.AGENT
        onDismissBroadcastConflicts()
        broadcastOpen = true
    }

    val visiblePool = filterPoolSkills(state.pool, query, tagFilter)
    val tagOptions = poolTagOptions(state.pool)
    val filtered = query.isNotBlank() || tagFilter != null

    WebEntryDialog(pageKey = "skill_pool", onOpenConsole = onOpenConsole)
    if (urlDialog) {
        AlertDialog(
            onDismissRequest = { if (!state.urlImporting) urlDialog = false },
            title = { Text(stringResource(R.string.skill_pool_url_dialog_title)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = urlDraft,
                        onValueChange = { urlDraft = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.skill_pool_url_import)) },
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.skill_pool_url_dialog_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = urlDraft.isNotBlank() && !state.urlImporting,
                    onClick = {
                        onImportUrl(urlDraft)
                        urlDialog = false
                    },
                ) {
                    Text(stringResource(R.string.skill_pool_url_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { urlDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
    LaunchedEffect(Unit) { onRefresh() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.skill_pool_title),
                subtitle = if (state.pool.isEmpty()) {
                    null
                } else {
                    stringResource(R.string.pool_count, state.pool.size)
                },
                onBack = onBack,
                actions = {
                    if (state.pool.isNotEmpty()) {
                        QwenTextAction(
                            label = if (state.batchSelecting) {
                                stringResource(R.string.skills_batch_exit)
                            } else {
                                stringResource(R.string.skills_batch_action)
                            },
                            active = state.batchSelecting,
                            onClick = { if (state.batchSelecting) exitBatch() else onToggleBatch() },
                        )
                    }
                    if (!state.batchSelecting) {
                        QwenTextAction(
                            label = stringResource(R.string.skill_pool_new),
                            onClick = onBeginCreate,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable { moreOpen = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = QwenIcons.moreVertical,
                            contentDescription = stringResource(R.string.pool_more_actions),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
            )
        },
        bottomBar = {
            if (state.batchSelecting) {
                val hasSelection = state.batchSelected.isNotEmpty() && !state.broadcastRunning
                QwenBatchBar(
                    selectedCount = state.batchSelected.size,
                    busy = state.broadcastRunning,
                    onSelectAll = {
                        // 有筛选时只选中的是眼前这一批，避免把隐藏的行无声地一起选上。
                        if (filtered) {
                            visiblePool.forEach { skill ->
                                if (skill.name !in state.batchSelected) onToggleBatchSelected(skill.name)
                            }
                        } else {
                            onSelectAllSkills()
                        }
                    },
                    onInvert = {
                        if (filtered) {
                            visiblePool.forEach { onToggleBatchSelected(it.name) }
                        } else {
                            onInvertSelection()
                        }
                    },
                    onClear = onClearSelection,
                    onExit = exitBatch,
                ) {
                    TextButton(
                        onClick = { openBroadcast(state.batchSelected) },
                        enabled = hasSelection,
                    ) {
                        Text(
                            stringResource(
                                R.string.pool_broadcast_count,
                                state.batchSelected.size,
                            ),
                        )
                    }
                    TextButton(
                        onClick = { batchDeleting = true },
                        enabled = hasSelection,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.skills_batch_delete_count,
                                state.batchSelected.size,
                            ),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // 结果与错误提示是操作后的即时反馈，固定在列表上方；下载进度带取消按钮，同样固定。
            state.message?.let { NoticeBanner(it, false, onDismissMessage) }
            state.error?.let { NoticeBanner(it, true, onDismissMessage) }
            state.download?.let { download ->
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.skill_pool_download_running) +
                                " " + download.skillName,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onCancelDownload) {
                            Text(stringResource(R.string.skill_pool_download_cancel))
                        }
                    }
                }
            }
            if (state.loading && !state.loaded) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item {
                        PoolFilters(
                            query = query,
                            onQueryChange = { query = it },
                            tagOptions = tagOptions,
                            tagFilter = tagFilter,
                            onTagFilter = { tagFilter = it },
                        )
                    }
                    if (visiblePool.isEmpty()) {
                        item {
                            Text(
                                text = if (filtered) {
                                    stringResource(R.string.skills_filter_empty)
                                } else {
                                    stringResource(R.string.skill_pool_empty)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 40.dp),
                            )
                        }
                    } else {
                        items(visiblePool, key = { it.name }) { skill ->
                            PoolRow(
                                skill = skill,
                                batchSelecting = state.batchSelecting,
                                selected = skill.name in state.batchSelected,
                                onRowClick = {
                                    if (state.batchSelecting) {
                                        onToggleBatchSelected(skill.name)
                                    } else {
                                        onBeginEdit(skill.name)
                                    }
                                },
                                onMore = { rowSheet = skill },
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (moreOpen) {
        // 文案先取出来：buildList 的 lambda 不是 @Composable 上下文，里面不能调 stringResource。
        val broadcastLabel = stringResource(R.string.skill_pool_distribute)
        val updateBuiltinLabel = stringResource(R.string.pool_update_builtin)
        val importWorkspaceLabel = stringResource(R.string.skill_pool_import_from_workspace)
        val importZipLabel = stringResource(R.string.skill_pool_import_zip)
        val importUrlLabel = stringResource(R.string.skill_pool_url_import)
        val reconcileLabel = stringResource(R.string.skill_pool_reconcile)
        val moreActions = buildList {
            add(
                QwenSheetAction(
                    label = broadcastLabel,
                    icon = QwenIcons.send,
                    onClick = { openBroadcast(state.batchSelected) },
                ),
            )
            // 批量态下导入、新建、更新内置都不参与批量，面板里同样收起来。
            if (!state.batchSelecting) {
                add(
                    QwenSheetAction(
                        label = updateBuiltinLabel,
                        icon = QwenIcons.library,
                        onClick = onOpenBuiltin,
                    ),
                )
                add(
                    QwenSheetAction(
                        label = importWorkspaceLabel,
                        icon = QwenIcons.folder,
                        onClick = onUploadOpen,
                    ),
                )
                add(
                    QwenSheetAction(
                        label = importZipLabel,
                        icon = QwenIcons.archive,
                        enabled = !state.zipImporting,
                        onClick = { zipLauncher.launch("application/zip") },
                    ),
                )
                add(
                    QwenSheetAction(
                        label = importUrlLabel,
                        icon = QwenIcons.globe,
                        enabled = !state.urlImporting,
                        onClick = { urlDialog = true },
                    ),
                )
                add(
                    QwenSheetAction(
                        label = reconcileLabel,
                        icon = QwenIcons.refresh,
                        enabled = !state.reconciling,
                        onClick = onReconcile,
                    ),
                )
            }
        }
        QwenActionSheet(
            title = stringResource(R.string.pool_more_actions),
            actions = moreActions,
            onDismiss = { moreOpen = false },
        )
    }

    rowSheet?.let { skill ->
        QwenActionSheet(
            title = skill.name,
            message = skill.description.takeIf { it.isNotBlank() },
            actions = listOf(
                QwenSheetAction(
                    label = stringResource(R.string.skill_pool_distribute),
                    icon = QwenIcons.send,
                    onClick = { openBroadcast(listOf(skill.name)) },
                ),
                QwenSheetAction(
                    label = stringResource(R.string.skill_pool_delete),
                    icon = QwenIcons.delete,
                    danger = true,
                    onClick = { deleting = skill },
                ),
            ),
            onDismiss = { rowSheet = null },
        )
    }

    deleting?.let { skill ->
        DestructiveActionDialog(
            title = stringResource(R.string.skill_pool_delete_title),
            message = stringResource(R.string.skill_pool_delete_message, skill.name),
            impacts = if (skill.external) {
                listOf(stringResource(R.string.skill_pool_external_warning))
            } else {
                emptyList()
            },
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = {
                deleting = null
                onDelete(skill.name)
            },
            onDismiss = { deleting = null },
        )
    }

    if (batchDeleting) {
        DestructiveActionDialog(
            title = stringResource(R.string.skills_batch_delete_title),
            message = stringResource(
                R.string.pool_batch_delete_message,
                state.batchSelected.size,
            ),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = {
                batchDeleting = false
                onBatchDelete()
            },
            onDismiss = { batchDeleting = false },
        )
    }

    if (broadcastOpen) {
        BroadcastDialog(
            tab = broadcastTab,
            onTabChange = { tab ->
                broadcastTab = tab
                // 换页签等于换目标清单，旧目标在新页签里可能不存在。
                broadcastTargets = emptySet()
                broadcastTargetQuery = ""
                onDismissBroadcastConflicts()
            },
            poolSkills = state.pool,
            selectedSkills = broadcastSkills,
            onToggleSkill = { name ->
                broadcastSkills = if (name in broadcastSkills) {
                    broadcastSkills - name
                } else {
                    broadcastSkills + name
                }
            },
            onSelectAllSkills = { names -> broadcastSkills = broadcastSkills + names },
            onClearSkills = { broadcastSkills = emptySet() },
            skillTag = broadcastSkillTag,
            onSkillTag = { broadcastSkillTag = it },
            targets = when (broadcastTab) {
                // 服务端按 workspace_id 接收，智能体与工作区是同一个键；
                // `/api/agents` 拉不到时退回技能工作区清单，两个页签都不至于空白。
                PoolBroadcastTab.AGENT -> state.agents
                    .map { it.id to it.name.ifBlank { it.id } }
                    .ifEmpty { state.workspaces.map { it.agentId to it.agentName.ifBlank { it.agentId } } }

                PoolBroadcastTab.WORKSPACE -> state.workspaces
                    .map { it.agentId to it.agentName.ifBlank { it.agentId } }
            },
            selectedTargets = broadcastTargets,
            onToggleTarget = { id ->
                broadcastTargets = if (id in broadcastTargets) {
                    broadcastTargets - id
                } else {
                    broadcastTargets + id
                }
            },
            onSelectAllTargets = { ids -> broadcastTargets = broadcastTargets + ids },
            onClearTargets = { broadcastTargets = emptySet() },
            targetQuery = broadcastTargetQuery,
            onTargetQuery = { broadcastTargetQuery = it },
            overwrite = broadcastOverwrite,
            onOverwrite = { broadcastOverwrite = it },
            conflicts = state.broadcastConflicts,
            onDismissConflicts = onDismissBroadcastConflicts,
            running = state.broadcastRunning,
            onStart = {
                onBroadcast(
                    broadcastSkills.toList(),
                    broadcastTargets.toList(),
                    broadcastOverwrite,
                )
            },
            onDismiss = { broadcastOpen = false },
        )
    }
}

/** 列表第一项：名称搜索与标签筛选，跟随列表滚动，不占固定高度。 */
@Composable
private fun PoolFilters(
    query: String,
    onQueryChange: (String) -> Unit,
    tagOptions: List<String>,
    tagFilter: String?,
    onTagFilter: (String?) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        QwenSearchField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = stringResource(R.string.skills_filter_search),
        )
        if (tagOptions.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QwenChip(
                    label = stringResource(R.string.skills_filter_all_tags),
                    selected = tagFilter == null,
                    onClick = { onTagFilter(null) },
                )
                tagOptions.forEach { tag ->
                    QwenChip(
                        label = tag,
                        selected = tagFilter == tag,
                        onClick = { onTagFilter(if (tagFilter == tag) null else tag) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PoolRow(
    skill: PoolSkillDto,
    batchSelecting: Boolean,
    selected: Boolean,
    onRowClick: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val autoSyncBadge = stringResource(R.string.skill_pool_auto_sync_badge)
    val autoUpdateBadge = stringResource(R.string.skill_pool_auto_update_badge)
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onRowClick),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (batchSelecting) {
                Checkbox(checked = selected, onCheckedChange = null)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = skill.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append(SkillCopy.sourceLabel(skill.source))
                        SkillCopy.syncStatusLabel(skill.syncStatus).takeIf { it.isNotBlank() }
                            ?.let { append(" $it") }
                        if (skill.autoSync) append(" $autoSyncBadge")
                        if (skill.autoUpdate) append(" $autoUpdateBadge")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (skill.tags.isNotEmpty()) {
                    Text(
                        text = skill.tags.joinToString("、"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (skill.description.isNotBlank()) {
                    Text(
                        text = skill.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // 单行动作收进行内面板：广播与删除都不常用，平铺两个按钮只会挤占名称。
            if (!batchSelecting) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onMore),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = QwenIcons.moreVertical,
                        contentDescription = stringResource(R.string.pool_more_actions),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/**
 * 广播弹窗：两个页签共用「技能池技能 + 目标 + 覆盖」三段。
 *
 * 技能段按标签收窄，目标段按搜索词收窄；两个全选都只作用于当前可见的条目。
 */
@Composable
private fun BroadcastDialog(
    tab: PoolBroadcastTab,
    onTabChange: (PoolBroadcastTab) -> Unit,
    poolSkills: List<PoolSkillDto>,
    selectedSkills: Set<String>,
    onToggleSkill: (String) -> Unit,
    onSelectAllSkills: (List<String>) -> Unit,
    onClearSkills: () -> Unit,
    skillTag: String?,
    onSkillTag: (String?) -> Unit,
    targets: List<Pair<String, String>>,
    selectedTargets: Set<String>,
    onToggleTarget: (String) -> Unit,
    onSelectAllTargets: (List<String>) -> Unit,
    onClearTargets: () -> Unit,
    targetQuery: String,
    onTargetQuery: (String) -> Unit,
    overwrite: Boolean,
    onOverwrite: (Boolean) -> Unit,
    conflicts: List<String>,
    onDismissConflicts: () -> Unit,
    running: Boolean,
    onStart: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tagOptions = poolTagOptions(poolSkills)
    val visibleSkills = filterPoolSkills(poolSkills, "", skillTag)
    val visibleTargets = targets.filter { SkillSelection.matches(targetQuery, it.second, it.first) }
    val agentTab = tab == PoolBroadcastTab.AGENT
    val canStart = selectedSkills.isNotEmpty() && selectedTargets.isNotEmpty() && !running
    Dialog(
        onDismissRequest = { if (!running) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .heightIn(max = 620.dp),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.pool_broadcast_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !running, onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = QwenIcons.close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                QwenSegmented(
                    segments = listOf(
                        QwenSegment(
                            PoolBroadcastTab.AGENT.name,
                            stringResource(R.string.pool_broadcast_tab_agents),
                        ),
                        QwenSegment(
                            PoolBroadcastTab.WORKSPACE.name,
                            stringResource(R.string.pool_broadcast_tab_workspaces),
                        ),
                    ),
                    selected = tab.name,
                    onSelect = { key ->
                        PoolBroadcastTab.entries.firstOrNull { it.name == key }?.let(onTabChange)
                    },
                )

                BroadcastSectionHeader(
                    title = stringResource(R.string.pool_broadcast_skills),
                    selectedCount = selectedSkills.size,
                ) {
                    QwenTextAction(
                        label = stringResource(R.string.skills_batch_select_all),
                        onClick = { onSelectAllSkills(visibleSkills.map { it.name }) },
                    )
                    QwenTextAction(
                        label = stringResource(R.string.pool_broadcast_builtin),
                        onClick = {
                            onSelectAllSkills(visibleSkills.filter { it.isBuiltin }.map { it.name })
                        },
                    )
                    QwenTextAction(
                        label = stringResource(R.string.skills_batch_clear),
                        onClick = onClearSkills,
                    )
                }
                if (tagOptions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QwenChip(
                            label = stringResource(R.string.skills_filter_all_tags),
                            selected = skillTag == null,
                            onClick = { onSkillTag(null) },
                        )
                        tagOptions.forEach { tag ->
                            QwenChip(
                                label = tag,
                                selected = skillTag == tag,
                                onClick = { onSkillTag(if (skillTag == tag) null else tag) },
                            )
                        }
                    }
                }
                if (visibleSkills.isEmpty()) {
                    DialogEmptyLine(stringResource(R.string.skill_pool_empty))
                } else {
                    visibleSkills.forEach { skill ->
                        CheckRow(
                            label = skill.name,
                            caption = skill.tags.takeIf { it.isNotEmpty() }?.joinToString("、"),
                            checked = skill.name in selectedSkills,
                            enabled = !running,
                            onToggle = { onToggleSkill(skill.name) },
                        )
                    }
                }

                BroadcastSectionHeader(
                    title = stringResource(
                        if (agentTab) {
                            R.string.pool_broadcast_targets_agents
                        } else {
                            R.string.pool_broadcast_targets_workspaces
                        },
                    ),
                    selectedCount = selectedTargets.size,
                ) {
                    QwenTextAction(
                        label = stringResource(R.string.skills_batch_select_all),
                        onClick = { onSelectAllTargets(visibleTargets.map { it.first }) },
                    )
                    QwenTextAction(
                        label = stringResource(R.string.skills_batch_clear),
                        onClick = onClearTargets,
                    )
                }
                QwenSearchField(
                    value = targetQuery,
                    onValueChange = onTargetQuery,
                    placeholder = stringResource(
                        if (agentTab) {
                            R.string.pool_search_agent
                        } else {
                            R.string.skill_pool_import_workspace_search
                        },
                    ),
                )
                if (visibleTargets.isEmpty()) {
                    DialogEmptyLine(stringResource(R.string.pool_broadcast_no_targets))
                } else {
                    visibleTargets.forEach { (id, name) ->
                        CheckRow(
                            label = name,
                            caption = id.takeIf { it != name },
                            checked = id in selectedTargets,
                            enabled = !running,
                            onToggle = { onToggleTarget(id) },
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !running) { onOverwrite(!overwrite) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = overwrite,
                        onCheckedChange = { onOverwrite(it) },
                        enabled = !running,
                    )
                    Text(
                        text = stringResource(R.string.skill_pool_distribute_overwrite),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                if (conflicts.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = stringResource(R.string.skill_pool_distribute_conflict_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Text(
                                text = stringResource(R.string.skill_pool_distribute_conflict_message),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            conflicts.forEach { name ->
                                Text(
                                    text = "- $name",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            QwenTextAction(
                                label = stringResource(R.string.action_close),
                                onClick = onDismissConflicts,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (running) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .size(16.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                    TextButton(onClick = onDismiss, enabled = !running) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    TextButton(onClick = onStart, enabled = canStart) {
                        Text(stringResource(R.string.skill_pool_distribute_start))
                    }
                }
            }
        }
    }
}

/** 弹窗内的小节标题：左侧标题与已选计数，右侧动作。 */
@Composable
private fun BroadcastSectionHeader(
    title: String,
    selectedCount: Int,
    actions: @Composable () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.skills_batch_selected, selectedCount),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        actions()
    }
}

/** 勾选行：名称 + 可选的次要说明，整行可点。 */
@Composable
private fun CheckRow(
    label: String,
    caption: String?,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onToggle)
            .padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!caption.isNullOrBlank()) {
                Text(
                    text = caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DialogEmptyLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

/** 结果与错误提示条，技能池各页共用。 */
@Composable
internal fun NoticeBanner(text: String, error: Boolean, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (error) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.surface,
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (error) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
    }
}
