package io.qwenpaw.node.ui.agents

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.AgentDto
import io.qwenpaw.node.ui.backup.AgentExportUiState
import io.qwenpaw.node.ui.common.DestructiveActionDialog
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenTextAction
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.settings.Card
import io.qwenpaw.node.ui.settings.SectionHeader
import io.qwenpaw.node.ui.settings.SwitchRow
import io.qwenpaw.node.ui.theme.QwenIcons
import io.qwenpaw.node.ui.workspace.DownloadSink
import io.qwenpaw.node.ui.workspace.SingleFileSink

/**
 * 智能体管理。
 *
 * 删除与禁用都由服务端兜底（default 不可删、不可禁用），界面按同样的规则置灰，
 * 避免用户点了才看到服务端报错。
 */
@Composable
fun AgentsScreen(
    state: AgentsUiState,
    exportState: AgentExportUiState?,
    portabilityReady: Boolean,
    defaultAgentAvatarFile: java.io.File? = null,
    /** 非空表示这是控制台里的管理子页；为空时作为底栏一级页显示。 */
    onBack: (() -> Unit)? = null,
    onOpenManage: () -> Unit = {},
    onEnsureLoaded: () -> Unit,
    /** 新建走独立页面，不再用三字段弹窗。 */
    onOpenCreate: () -> Unit,
    onCopy: (sourceId: String, name: String, copySkills: Boolean, copyJobs: Boolean, onResult: (Boolean) -> Unit) -> Unit,
    onRename: (agentId: String, name: String, description: String, onResult: (Boolean) -> Unit) -> Unit,
    onSetEnabled: (String, Boolean) -> Unit,
    onSetPinned: (String, Boolean) -> Unit,
    onMove: (String, Int) -> Unit,
    onDelete: (String) -> Unit,
    onUseAsCurrent: (String) -> Unit,
    /** 进入控制台的智能体配置；回调负责先把该智能体设为当前。 */
    onOpenConfig: (String) -> Unit = {},
    onOpenProfile: (String) -> Unit = {},
    /** 已是当前智能体时再次点击卡片：进入已设置的会话。 */
    chats: List<io.qwenpaw.node.data.model.ChatSpecDto> = emptyList(),
    onOpenChat: (String) -> Unit = {},
    onNewChat: () -> Unit = {},
    presentationStore: AgentPresentationStore? = null,
    darkTheme: Boolean = io.qwenpaw.node.ui.theme.LocalQwenDarkTheme.current,
    onExport: (AgentDto, DownloadSink) -> Unit,
    onDismissExport: () -> Unit,
    /** 为已有智能体导入数据；entry 由创建页底部的同一入口复用。 */
    onOpenPortability: (agentId: String) -> Unit,
    onDismissNotice: () -> Unit,
    onSaveBackend: (String, String) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    var backendTarget by remember { mutableStateOf<AgentDto?>(null) }
    var editing by remember { mutableStateOf<AgentDto?>(null) }
    var copying by remember { mutableStateOf<AgentDto?>(null) }
    var deleting by remember { mutableStateOf<AgentDto?>(null) }
    var exportTarget by remember { mutableStateOf<AgentDto?>(null) }
    var chatPickerAgent by remember { mutableStateOf<AgentDto?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        val target = exportTarget
        exportTarget = null
        if (uri != null && target != null) {
            onExport(target, SingleFileSink(context.contentResolver, uri))
        }
    }

    LaunchedEffect(Unit) { onEnsureLoaded() }
    LaunchedEffect(state.notice, state.error) {
        val message = state.notice ?: state.error
        if (message != null) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            onDismissNotice()
        }
    }

    val scrollState = rememberScrollState()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            io.qwenpaw.node.ui.design.CollapsibleHeader(
                // 管理页是二级页，顶栏直接收成单行，避免占掉首屏。
                collapsed = onBack != null || scrollState.value > 72,
                title = stringResource(
                    if (onBack != null) R.string.agents_title_manage else R.string.tab_agents,
                ),
                subtitle = pluralStringResource(
                    R.plurals.agents_count,
                    state.rows.size,
                    state.rows.size,
                ),
                onBack = onBack,
                actions = {
                    if (onBack == null) {
                        io.qwenpaw.node.ui.design.QwenTextAction(
                            label = stringResource(R.string.home_manage),
                            onClick = onOpenManage,
                        )
                    }
                    IconButton(
                        onClick = onOpenCreate,
                        enabled = !state.busy,
                    ) {
                        Icon(
                            imageVector = QwenIcons.plus,
                            contentDescription = stringResource(R.string.agents_action_new),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = if (onBack != null) {
                    stringResource(R.string.agents_manage_hint)
                } else {
                    stringResource(R.string.agents_list_hint)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 10.dp),
            )
            if (state.loading && !state.loaded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            exportState?.let { export ->
                SectionHeader(stringResource(R.string.agents_section_export))
                Card {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = when (export.stage) {
                                "creating" -> stringResource(R.string.agents_export_stage_creating)
                                "building" -> stringResource(
                                    R.string.agents_export_stage_building,
                                    export.agentName,
                                )
                                "exporting" -> stringResource(R.string.agents_export_stage_exporting)
                                "done" -> stringResource(R.string.agents_export_stage_done)
                                "cancelled" -> stringResource(R.string.agents_export_stage_cancelled)
                                else -> stringResource(R.string.agents_export_stage_failed)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        export.error?.let { message ->
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (export.stage == "failed" || export.stage == "done") {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        if (!export.busy) {
                            TextButton(onClick = onDismissExport) {
                                Text(stringResource(R.string.agents_action_got_it))
                            }
                        }
                    }
                }
            }

            SectionHeader(
                title = stringResource(R.string.agents_section_agents),
                trailing = pluralStringResource(
                    R.plurals.agents_count,
                    state.rows.size,
                    state.rows.size,
                ),
            )
            state.rows.forEach { row ->
                AgentCard(
                    row = row,
                    current = row.agent.id == state.currentAgentId,
                    busy = state.busy,
                    management = onBack != null,
                    defaultAgentAvatarFile = defaultAgentAvatarFile,
                    // 2.2.2 没有 agents/backends；只在本机确实有第三方后端时显示入口，
                    // 否则旧服务端上会出现一个空对话框。
                    showBackend = state.backends.size > 1,
                    portabilityReady = portabilityReady,
                    onSetEnabled = { onSetEnabled(row.agent.id, it) },
                    onSetPinned = { onSetPinned(row.agent.id, it) },
                    onMoveUp = { onMove(row.agent.id, -1) },
                    onMoveDown = { onMove(row.agent.id, 1) },
                    darkTheme = darkTheme,
                    presentationStore = presentationStore,
                    onUse = { onUseAsCurrent(row.agent.id) },
                    onEnterChat = {
                        val saved = presentationStore?.get(row.agent.id)
                        when {
                            saved?.enterNewChat == true -> onNewChat()
                            saved?.enterChatId != null -> onOpenChat(saved.enterChatId)
                            else -> chatPickerAgent = row.agent
                        }
                    },
                    onConfig = { onOpenConfig(row.agent.id) },
                    onProfile = { onOpenProfile(row.agent.id) },
                    onImport = { onOpenPortability(row.agent.id) },
                    onEdit = { editing = row.agent },
                    onBackend = { backendTarget = row.agent },
                    onCopy = { copying = row.agent },
                    onExport = {
                        exportTarget = row.agent
                        exportLauncher.launch("QwenPaw-agent-${row.agent.id}.zip")
                    },
                    onDelete = { deleting = row.agent },
                )
            }
            if (onBack != null) {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onOpenCreate,
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = QwenIcons.plus,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.agents_action_new))
                }
            }
        }
    }

    editing?.let { agent ->
        AgentEditDialog(
            initialName = agent.name,
            initialDescription = agent.description,
            busy = state.busy,
            onDismiss = { editing = null },
            onConfirm = { name, description, done ->
                onRename(agent.id, name, description) { ok ->
                    if (ok) editing = null
                    done(ok)
                }
            },
        )
    }

    copying?.let { agent ->
        CopyDialog(
            agent = agent,
            busy = state.busy,
            onDismiss = { copying = null },
            onConfirm = { name, skills, jobs, done ->
                onCopy(agent.id, name, skills, jobs) { ok ->
                    if (ok) copying = null
                    done(ok)
                }
            },
        )
    }

    backendTarget?.let { agent ->
        AlertDialog(
            onDismissRequest = { backendTarget = null },
            title = { Text(stringResource(R.string.agents_backend_title)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.agents_backend_hint),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    state.backends.forEach { backend ->
                        TextButton(
                            enabled = backend.isAvailable && !state.busy,
                            onClick = {
                                backendTarget = null
                                onSaveBackend(agent.id, backend.id)
                            },
                        ) {
                            val suffix = buildString {
                                if (backend.id == agent.backend) append(" ✓")
                                if (!backend.isAvailable) {
                                    append(" (")
                                    append(stringResource(R.string.agents_backend_unavailable))
                                    append(")")
                                }
                            }
                            Text(backend.label.ifBlank { backend.id } + suffix)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { backendTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    chatPickerAgent?.let { agent ->
        io.qwenpaw.node.ui.design.QwenActionSheet(
            title = stringResource(R.string.agents_action_enter_chat),
            actions = buildList {
                add(
                    io.qwenpaw.node.ui.design.QwenSheetAction(
                        label = stringResource(R.string.chatlist_new_chat),
                        icon = QwenIcons.plus,
                        onClick = {
                            presentationStore?.update(agent.id) { it.chooseNewChat() }
                            chatPickerAgent = null
                            onNewChat()
                        },
                    ),
                )
                chats.forEach { chat ->
                    add(
                        io.qwenpaw.node.ui.design.QwenSheetAction(
                            label = chat.name.ifBlank { chat.id },
                            icon = QwenIcons.messageSquare,
                            onClick = {
                                presentationStore?.update(agent.id) {
                                    it.chooseEnterChat(chat.id)
                                }
                                chatPickerAgent = null
                                onOpenChat(chat.id)
                            },
                        ),
                    )
                }
            },
            onDismiss = { chatPickerAgent = null },
        )
    }

    deleting?.let { agent ->
        val workspaceDefault = stringResource(R.string.agents_workspace_default)
        DestructiveActionDialog(
            title = stringResource(R.string.agents_dialog_delete),
            message = stringResource(
                R.string.agents_delete_message,
                agent.name.ifBlank { agent.id },
            ),
            impacts = listOf(
                stringResource(
                    R.string.agents_delete_impact_workspace,
                    agent.workspaceDir.ifBlank { workspaceDefault },
                ),
                stringResource(R.string.agents_delete_impact_data),
                stringResource(R.string.agents_delete_impact_no_trash),
            ),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = {
                onDelete(agent.id)
                deleting = null
            },
            onDismiss = { deleting = null },
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AgentCard(
    row: AgentRow,
    current: Boolean,
    busy: Boolean,
    management: Boolean,
    defaultAgentAvatarFile: java.io.File?,
    showBackend: Boolean,
    portabilityReady: Boolean,
    darkTheme: Boolean,
    presentationStore: AgentPresentationStore?,
    onSetEnabled: (Boolean) -> Unit,
    onSetPinned: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onUse: () -> Unit,
    onEnterChat: () -> Unit,
    onConfig: () -> Unit,
    onProfile: () -> Unit,
    onEdit: () -> Unit,
    onBackend: () -> Unit,
    onImport: () -> Unit,
    onCopy: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    val agent = row.agent
    val isDefault = agent.id == "default"
    var menuOpen by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    val surface = MaterialTheme.colorScheme.surface
    val avatarFile = remember(agent.id, defaultAgentAvatarFile) {
        presentationStore?.avatar(agent.id) ?: defaultAgentAvatarFile
    }
    val backgroundFile = remember(agent.id, darkTheme) {
        presentationStore?.background(agent.id, darkTheme)
    }
    val presentation = remember(agent.id) {
        presentationStore?.get(agent.id) ?: AgentPresentation()
    }
    val brightness = presentation.brightness.coerceIn(0.5f, 1.4f)
    val filter = remember(brightness) {
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    brightness, 0f, 0f, 0f, 0f,
                    0f, brightness, 0f, 0f, 0f,
                    0f, 0f, brightness, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
    }
    val status = statusText(row)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                        surface,
                    ),
                ),
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(enabled = !busy && !management) {
                if (current) onEnterChat() else onUse()
            },
    ) {
        if (backgroundFile != null) {
            AsyncImage(
                model = backgroundFile,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = if (brightness != 1f) filter else null,
                modifier = Modifier
                    .matchParentSize()
                    .then(
                        if (presentation.blurDp > 0f) {
                            Modifier.blur(presentation.blurDp.coerceIn(0f, 10f).dp)
                        } else {
                            Modifier
                        },
                    ),
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(surface.copy(alpha = 0.94f), surface.copy(alpha = 0.62f)),
                    ),
                ),
        )
        Column(modifier = Modifier.padding(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AgentAvatar(file = avatarFile, size = 46.dp)
                Spacer(Modifier.width(11.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = agent.name.ifBlank { agent.id },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (isDefault) {
                            Spacer(Modifier.width(6.dp))
                            AgentBadge(stringResource(R.string.agents_badge_default))
                        }
                        if (current) {
                            Spacer(Modifier.width(6.dp))
                            AgentBadge(stringResource(R.string.agents_badge_current_short))
                        }
                        if (agent.pinned) {
                            Spacer(Modifier.width(6.dp))
                            AgentBadge(stringResource(R.string.agents_badge_pinned))
                        }
                        if (agent.backend != "qwenpaw") {
                            Spacer(Modifier.width(6.dp))
                            AgentBadge(stringResource(R.string.agents_badge_third_party))
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = status,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val meta = listOfNotNull(
                        agent.backend.takeIf { it.isNotBlank() && it != "qwenpaw" },
                        agent.activeModel?.model?.takeIf { it.isNotBlank() },
                    ).joinToString("，")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (agent.description.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = agentSummary(agent.description),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box {
                    IconButton(
                        onClick = { menuOpen = true },
                        enabled = !busy,
                    ) {
                        Icon(
                            imageVector = QwenIcons.moreVertical,
                            contentDescription = stringResource(R.string.agents_action_more),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (menuOpen) {
                        io.qwenpaw.node.ui.design.QwenActionSheet(
                            title = agent.name.ifBlank { agent.id },
                            actions = buildList {
                                if (!current) {
                                    add(
                                        io.qwenpaw.node.ui.design.QwenSheetAction(
                                            label = stringResource(
                                                R.string.agents_action_use_current,
                                            ),
                                            onClick = onUse,
                                        ),
                                    )
                                }
                                add(
                                    io.qwenpaw.node.ui.design.QwenSheetAction(
                                        label = stringResource(R.string.console_scope_agent),
                                        icon = QwenIcons.blocks,
                                        onClick = onConfig,
                                    ),
                                )
                                add(
                                    io.qwenpaw.node.ui.design.QwenSheetAction(
                                        label = stringResource(R.string.agent_profile_open),
                                        icon = QwenIcons.pencil,
                                        onClick = onProfile,
                                    ),
                                )
                                if (management) {
                                    if (portabilityReady) {
                                        add(
                                            io.qwenpaw.node.ui.design.QwenSheetAction(
                                                label = stringResource(
                                                    R.string.agents_action_import_data,
                                                ),
                                                icon = QwenIcons.download,
                                                onClick = onImport,
                                            ),
                                        )
                                    }
                                    if (showBackend) {
                                        add(
                                            io.qwenpaw.node.ui.design.QwenSheetAction(
                                                label = stringResource(
                                                    R.string.agents_action_backend,
                                                ),
                                                icon = QwenIcons.server,
                                                onClick = onBackend,
                                            ),
                                        )
                                    }
                                    add(
                                        io.qwenpaw.node.ui.design.QwenSheetAction(
                                            label = stringResource(R.string.action_copy),
                                            icon = QwenIcons.copy,
                                            onClick = onCopy,
                                        ),
                                    )
                                    add(
                                        io.qwenpaw.node.ui.design.QwenSheetAction(
                                            label = stringResource(R.string.agents_section_export),
                                            icon = QwenIcons.share,
                                            onClick = onExport,
                                        ),
                                    )
                                    if (!isDefault) {
                                        add(
                                            io.qwenpaw.node.ui.design.QwenSheetAction(
                                                label = stringResource(R.string.action_delete),
                                                icon = QwenIcons.delete,
                                                danger = true,
                                                onClick = onDelete,
                                            ),
                                        )
                                    }
                                }
                            },
                            onDismiss = { menuOpen = false },
                        )
                    }
                }
            }
            if (!agent.enabled) {
                Spacer(Modifier.height(6.dp))
                AgentBadge(stringResource(R.string.agents_state_disabled))
            }
            if (management) {
                Spacer(Modifier.height(6.dp))
                androidx.compose.foundation.layout.FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (!isDefault) {
                        QwenTextAction(
                            label = if (agent.pinned) {
                                stringResource(R.string.agents_action_unpin)
                            } else {
                                stringResource(R.string.agents_action_pin)
                            },
                            onClick = { onSetPinned(!agent.pinned) },
                        )
                        QwenTextAction(
                            label = stringResource(R.string.agents_action_move_up),
                            onClick = onMoveUp,
                        )
                        QwenTextAction(
                            label = stringResource(R.string.agents_action_move_down),
                            onClick = onMoveDown,
                        )
                        QwenTextAction(
                            label = if (agent.enabled) {
                                stringResource(R.string.agents_action_disable)
                            } else {
                                stringResource(R.string.agents_label_enabled)
                            },
                            onClick = { onSetEnabled(!agent.enabled) },
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.weight(1f))
                if (management) {
                    QwenTextAction(
                        label = stringResource(R.string.console_scope_agent),
                        onClick = onConfig,
                    )
                } else if (current) {
                    QwenTextAction(
                        label = stringResource(R.string.agents_action_enter_chat),
                        onClick = onEnterChat,
                    )
                } else {
                    QwenTextAction(
                        label = stringResource(R.string.agents_action_use_current),
                        onClick = onUse,
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}

private fun agentSummary(raw: String, limit: Int = 80): String {
    val cleaned = raw
        .replace(Regex("[*_`#>|\\[\\]]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
    return if (cleaned.length <= limit) cleaned else cleaned.take(limit).trimEnd() + "…"
}

@Composable
private fun AgentAvatar(file: java.io.File?, size: androidx.compose.ui.unit.Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (file != null) {
            AsyncImage(
                model = file,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Image(
                painter = painterResource(R.drawable.agent_default),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun AgentBadge(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
        )
    }
}

@Composable
private fun SmallAction(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    TextButton(onClick = onClick, enabled = enabled) {
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun statusText(row: AgentRow): String {
    val agent = row.agent
    val status = row.status
    return when {
        !agent.enabled || status?.status == "disabled" ->
            stringResource(R.string.agents_state_disabled)
        status?.status == "running" -> pluralStringResource(
            R.plurals.agents_status_running,
            status.runningTaskCount,
            status.runningTaskCount,
        )
        status == null -> stringResource(R.string.agents_status_unknown)
        else -> stringResource(R.string.agents_status_idle)
    }
}

/** 已存在智能体的名称与描述编辑。新建走独立页面，不再复用这个弹窗。 */
@Composable
private fun AgentEditDialog(
    busy: Boolean,
    initialName: String = "",
    initialDescription: String = "",
    onDismiss: () -> Unit,
    onConfirm: (name: String, description: String, onResult: (Boolean) -> Unit) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf(initialDescription) }
    var error by remember { mutableStateOf<String?>(null) }
    // 提交回调不在组合上下文里，文案先在组合期取好。
    val operationFailedText = stringResource(R.string.agents_error_operation_failed)

    fun submit() {
        if (busy || name.isBlank()) return
        onConfirm(name, description) { ok ->
            if (!ok) error = operationFailedText
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                QwenTopBar(
                    title = stringResource(R.string.agents_dialog_edit),
                    onBack = onDismiss,
                    action = stringResource(R.string.action_save),
                    busy = busy,
                    onAction = { submit() },
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; error = null },
                        label = { Text(stringResource(R.string.agents_field_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text(stringResource(R.string.agents_field_description_optional)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    error?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CopyDialog(
    agent: AgentDto,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, skills: Boolean, jobs: Boolean, onResult: (Boolean) -> Unit) -> Unit,
) {
    val defaultName = stringResource(R.string.agents_copy_name_suffix, agent.name.ifBlank { agent.id })
    var name by remember { mutableStateOf(defaultName) }
    var skills by remember { mutableStateOf(false) }
    var jobs by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // 提交回调不在组合上下文里，文案先在组合期取好。
    val copyFailedText = stringResource(R.string.agents_error_copy_failed)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.agents_dialog_copy)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.agents_field_new_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                SwitchRow(
                    title = stringResource(R.string.agents_copy_skills_title),
                    subtitle = stringResource(R.string.agents_copy_skills_subtitle),
                    checked = skills,
                    onCheckedChange = { skills = it },
                )
                SwitchRow(
                    title = stringResource(R.string.agents_copy_jobs_title),
                    subtitle = stringResource(R.string.agents_copy_jobs_subtitle),
                    checked = jobs,
                    onCheckedChange = { jobs = it },
                )
                error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    onConfirm(name, skills, jobs) { ok ->
                        if (!ok) error = copyFailedText
                    }
                },
            ) { Text(stringResource(R.string.action_copy)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
