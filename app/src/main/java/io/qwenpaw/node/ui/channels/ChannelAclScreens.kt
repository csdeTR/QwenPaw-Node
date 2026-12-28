package io.qwenpaw.node.ui.channels

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.channel.channelDisplayNameRes
import io.qwenpaw.node.data.model.AclPendingDto
import io.qwenpaw.node.data.model.AclUserInfoDto
import io.qwenpaw.node.ui.acl.AclUiState
import io.qwenpaw.node.ui.chat.OptionDialog
import io.qwenpaw.node.ui.chat.OptionItem
import io.qwenpaw.node.ui.design.QwenDivider
import io.qwenpaw.node.ui.design.QwenActionChip
import io.qwenpaw.node.ui.design.QwenEmptyState
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenTabs
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.theme.QwenIcons

/** 频道页与频道详情共用的 ACL 动作，全部显式按聊天渠道路由。 */
data class ChannelAclActions(
    val refresh: () -> Unit,
    val clearSelection: () -> Unit,
    val toggleSelected: (String) -> Unit,
    val act: (String) -> Unit,
    val actSingle: (String, String) -> Unit,
    val remark: (String, String) -> Unit,
    val addMember: (String, String, String, String, Boolean) -> Unit,
    val removeMember: (String, String, Boolean) -> Unit,
    val editEntry: (String, String, String, String, Boolean) -> Unit,
    val repairChannel: (String) -> Unit,
)

@Composable
fun ChannelAclPendingScreen(
    state: AclUiState,
    channels: List<ChannelRow>,
    initialChannel: String?,
    actions: ChannelAclActions,
    onBack: () -> Unit,
) {
    LaunchedEffect(Unit) {
        actions.clearSelection()
        actions.refresh()
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.channels_acl_pending_title),
                onBack = onBack,
            )
        },
    ) { padding ->
        QwenPage(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(bottom = 24.dp),
        ) {
            if (state.loading && state.chatPending.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
            } else {
                ChannelAclPendingBody(state, channels, initialChannel, actions)
            }
        }
    }
}

/** 访问控制按频道隔离，没有「全部」视图；从频道列表进入时落到频道选项的第一项。 */
@Composable
fun ChannelAclAccessScreen(
    state: AclUiState,
    channels: List<ChannelRow>,
    initialChannel: String?,
    actions: ChannelAclActions,
    onBack: () -> Unit,
) {
    LaunchedEffect(Unit) {
        actions.clearSelection()
        actions.refresh()
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.channels_acl_title),
                onBack = onBack,
            )
        },
    ) { padding ->
        QwenPage(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(bottom = 24.dp),
        ) {
            ChannelAclAccessBody(state, channels, initialChannel, actions)
        }
    }
}

@Composable
private fun channelOptions(
    channels: List<ChannelRow>,
    state: AclUiState,
): List<Pair<String, String>> {
    val context = LocalContext.current
    fun name(key: String): String {
        val row = channels.firstOrNull { it.key == key }
        return row?.let {
            channelDisplayNameRes(it.key)?.let { res -> context.getString(res) }
                ?: it.label?.takeIf { label -> label.isNotBlank() }
        } ?: channelDisplayNameRes(key)?.let { context.getString(it) } ?: key
    }
    return buildList {
        channels.forEach { add(it.key to name(it.key)) }
        state.chatChannels.keys.forEach { add(it to name(it)) }
        state.chatPending.map { it.channel }.forEach { add(it to name(it)) }
    }.filter { it.first.isNotBlank() }.distinctBy { it.first }
}

/**
 * 访问控制列出配置里的全部频道，并补上 `/api/access-control` 独有渠道。
 *
 * 待修复的频道可能还没有 ACL 数据，只按 ACL 结果取选项会看不到它，
 * 修复入口也就无从选中；因此与待审批页一样合并配置频道。
 */
@Composable
private fun accessChannelOptions(
    channels: List<ChannelRow>,
    state: AclUiState,
): List<Pair<String, String>> {
    val context = LocalContext.current
    fun name(key: String): String {
        val row = channels.firstOrNull { it.key == key }
        return row?.let {
            channelDisplayNameRes(it.key)?.let { res -> context.getString(res) }
                ?: it.label?.takeIf { label -> label.isNotBlank() }
        } ?: channelDisplayNameRes(key)?.let { context.getString(it) } ?: key
    }
    return buildList {
        channels.forEach { add(it.key to name(it.key)) }
        state.chatChannels.keys.forEach { add(it to name(it)) }
    }.filter { it.first.isNotBlank() }.distinctBy { it.first }
}

@Composable
private fun pendingFor(
    state: AclUiState,
    filter: String?,
): List<AclPendingDto> = remember(state.chatPending, filter) {
    state.chatPending
        .filter { filter == null || it.channel == filter }
        .sortedByDescending { it.timestamp }
}

@Composable
private fun ColumnScope.ChannelAclPendingBody(
    state: AclUiState,
    channels: List<ChannelRow>,
    initialChannel: String?,
    actions: ChannelAclActions,
) {
    var filter by rememberSaveable(initialChannel) { mutableStateOf(initialChannel) }
    var filterOpen by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<AclPendingDto?>(null) }
    val options = channelOptions(channels, state)
    val pending = pendingFor(state, filter)
    val selectable = pending.map { it.key }
    val allSelected = selectable.isNotEmpty() && selectable.all { it in state.selected }
    val selectedCount = selectable.count { it in state.selected }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        OutlinedButton(
            onClick = { filterOpen = true },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = 10.dp,
                vertical = 4.dp,
            ),
        ) {
            Text(
                text = options.firstOrNull { it.first == filter }?.second
                    ?: stringResource(R.string.channels_acl_filter_all),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (filterOpen) {
            val allKey = "__all__"
            OptionDialog(
                title = stringResource(R.string.channels_acl_filter_by_channel),
                leading = OptionItem(
                    key = allKey,
                    label = stringResource(R.string.channels_acl_filter_all),
                    selected = filter == null,
                ),
                items = options.map { (key, name) ->
                    OptionItem(key = key, label = name, selected = filter == key)
                },
                onPick = { key ->
                    filter = if (key == allKey) null else key
                    filterOpen = false
                },
                onDismiss = { filterOpen = false },
            )
        }
        Spacer(Modifier.weight(1f))
        BatchAction(
            label = stringResource(R.string.channels_acl_batch_approve),
            enabled = selectedCount > 0 && !state.busy,
        ) { actions.act("pending/approve") }
        BatchAction(
            label = stringResource(R.string.channels_acl_batch_deny),
            enabled = selectedCount > 0 && !state.busy,
        ) { actions.act("pending/deny") }
        BatchAction(
            label = stringResource(R.string.channels_acl_batch_dismiss),
            enabled = selectedCount > 0 && !state.busy,
        ) { actions.act("pending/dismiss") }
    }

    BoxWithConstraints(modifier = Modifier.weight(1f)) {
        val wide = maxWidth >= 480.dp
        Column(modifier = Modifier.fillMaxSize()) {
            if (wide) {
                PendingHeaderRow(
                    checked = allSelected,
                    onCheckedChange = {
                        if (allSelected) {
                            selectable.filter { it in state.selected }.forEach(actions.toggleSelected)
                        } else {
                            selectable.filter { it !in state.selected }.forEach(actions.toggleSelected)
                        }
                    },
                )
            }
            if (pending.isEmpty()) {
                QwenEmptyState(stringResource(R.string.channels_acl_empty_pending))
            } else {
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(pending, key = { it.key }) { entry ->
                        if (wide) {
                            PendingTableRow(
                                entry = entry,
                                checked = entry.key in state.selected,
                                onChecked = { actions.toggleSelected(entry.key) },
                                busy = state.busy,
                                onApprove = { actions.actSingle(entry.key, "pending/approve") },
                                onDeny = { actions.actSingle(entry.key, "pending/deny") },
                                onRemark = { editTarget = entry },
                            )
                        } else {
                            PendingStackedRow(
                                entry = entry,
                                checked = entry.key in state.selected,
                                onChecked = { actions.toggleSelected(entry.key) },
                                onApprove = { actions.actSingle(entry.key, "pending/approve") },
                                onDeny = { actions.actSingle(entry.key, "pending/deny") },
                                onRemark = { editTarget = entry },
                            )
                        }
                    }
                }
            }
        }
    }

    editTarget?.let { entry ->
        var remark by remember(entry.key) { mutableStateOf(entry.remark) }
        AlertDialog(
            onDismissRequest = { editTarget = null },
            title = { Text(stringResource(R.string.acl_action_remark)) },
            text = {
                OutlinedTextField(
                    value = remark,
                    onValueChange = { remark = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.acl_remark_field)) },
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !state.busy,
                    onClick = {
                        actions.remark(entry.key, remark.trim())
                        editTarget = null
                    },
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { editTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun BatchAction(label: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = 6.dp,
            vertical = 2.dp,
        ),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun PendingHeaderRow(checked: Boolean, onCheckedChange: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = { onCheckedChange() })
        HeaderCell(stringResource(R.string.channels_acl_column_channel), 1f)
        HeaderCell(stringResource(R.string.channels_acl_column_username), 1f)
        HeaderCell(stringResource(R.string.channels_acl_column_user_id), 1.1f)
        HeaderCell(stringResource(R.string.channels_acl_column_message), 1.6f)
        HeaderCell(stringResource(R.string.channels_acl_column_remark), 1f)
        HeaderCell(stringResource(R.string.channels_acl_column_action), 1.8f)
    }
}

@Composable
private fun RowScope.HeaderCell(text: String, weight: Float) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.weight(weight),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun PendingTableRow(
    entry: AclPendingDto,
    checked: Boolean,
    onChecked: () -> Unit,
    busy: Boolean,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
    onRemark: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = { onChecked() })
        Cell(channelLabel(entry.channel), 1f)
        Cell(entry.label, 1f)
        Cell(entry.userId, 1.1f)
        Cell(entry.effectiveFirstMessage, 1.6f)
        Cell(entry.remark, 1f)
        Row(modifier = Modifier.weight(1.8f)) {
            IconButton(onClick = onApprove, enabled = !busy, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = QwenIcons.check,
                    contentDescription = stringResource(R.string.acl_action_approve),
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(onClick = onDeny, enabled = !busy, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = QwenIcons.close,
                    contentDescription = stringResource(R.string.acl_action_deny),
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(onClick = onRemark, enabled = !busy, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = QwenIcons.pencil,
                    contentDescription = stringResource(R.string.acl_action_remark),
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
private fun RowScope.Cell(text: String, weight: Float) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier
            .weight(weight)
            .padding(end = 4.dp),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun PendingStackedRow(
    entry: AclPendingDto,
    checked: Boolean,
    onChecked: () -> Unit,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
    onRemark: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Checkbox(checked = checked, onCheckedChange = { onChecked() })
        Column(modifier = Modifier.weight(1f)) {
            Text(entry.label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = listOf(channelLabel(entry.channel), entry.userId)
                    .filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (entry.effectiveFirstMessage.isNotBlank()) {
                Text(
                    text = entry.effectiveFirstMessage,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (entry.remark.isNotBlank()) {
                Text(
                    text = entry.remark,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QwenActionChip(text = stringResource(R.string.acl_action_approve), onClick = onApprove)
                QwenActionChip(text = stringResource(R.string.acl_action_deny), onClick = onDeny, danger = true)
                QwenActionChip(text = stringResource(R.string.acl_action_remark), onClick = onRemark)
            }
        }
    }
}

@Composable
private fun ColumnScope.ChannelAclAccessBody(
    state: AclUiState,
    channels: List<ChannelRow>,
    initialChannel: String?,
    actions: ChannelAclActions,
) {
    val options = accessChannelOptions(channels, state)
    var channel by rememberSaveable(initialChannel) {
        mutableStateOf(initialChannel.orEmpty())
    }
    LaunchedEffect(options, initialChannel) {
        if (options.none { it.first == channel }) {
            val keys = options.map { it.first }
            channel = when {
                options.isEmpty() -> ""
                initialChannel == null -> keys.first()
                initialChannel in keys -> initialChannel
                else -> ""
            }
        }
    }
    var blacklist by rememberSaveable { mutableStateOf(false) }
    var channelMenu by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Pair<String, AclUserInfoDto>?>(null) }
    var removing by remember { mutableStateOf<Pair<String, AclUserInfoDto>?>(null) }
    val list = if (blacklist) {
        state.chatChannels[channel]?.blacklist.orEmpty()
    } else {
        state.chatChannels[channel]?.whitelist.orEmpty()
    }
    val entries = list.entries.toList()
    val pageSize = 10
    val pageCount = maxOf(1, (entries.size + pageSize - 1) / pageSize)
    val currentPage = page.coerceIn(0, pageCount - 1)
    val visible = entries.drop(currentPage * pageSize).take(pageSize)
    val channelName = options.firstOrNull { it.first == channel }?.second ?: channel
    val selectedRow = channels.firstOrNull { it.key == channel }
    var confirmRepair by remember { mutableStateOf(false) }

    LaunchedEffect(channel, blacklist) { page = 0 }

    QwenTabs(
        segments = listOf(
            QwenSegment("white", stringResource(R.string.channels_acl_whitelist_title)),
            QwenSegment("black", stringResource(R.string.channels_acl_blacklist_title)),
        ),
        selected = if (blacklist) "black" else "white",
        onSelect = { blacklist = it == "black" },
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(
            onClick = { if (options.isNotEmpty()) channelMenu = true },
            enabled = options.isNotEmpty(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = 10.dp,
                vertical = 4.dp,
            ),
        ) {
            Text(
                text = channelName.ifBlank {
                    stringResource(R.string.channels_acl_filter_by_channel)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (channelMenu && options.isNotEmpty()) {
            OptionDialog(
                title = stringResource(R.string.channels_acl_filter_by_channel),
                items = options.map { (key, name) ->
                    OptionItem(key = key, label = name, selected = channel == key)
                },
                onPick = { key ->
                    channel = key
                    channelMenu = false
                },
                onDismiss = { channelMenu = false },
            )
        }
        Spacer(Modifier.weight(1f))
        OutlinedButton(onClick = { adding = true }, enabled = channel.isNotBlank()) {
            Text(stringResource(R.string.channels_acl_add_user))
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.channels_acl_plugin_row),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = { confirmRepair = true },
            enabled = selectedRow?.repairAction == "repair" && !state.busy,
        ) {
            Text(stringResource(R.string.channels_action_repair))
        }
    }
    QwenDivider()

    BoxWithConstraints(modifier = Modifier.weight(1f)) {
        val wide = maxWidth >= 480.dp
        Column(modifier = Modifier.fillMaxSize()) {
            if (wide) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                ) {
                    HeaderCell(stringResource(R.string.channels_acl_column_username), 1f)
                    HeaderCell(stringResource(R.string.channels_acl_column_user_id), 1.1f)
                    HeaderCell(stringResource(R.string.channels_acl_column_remark), 1.5f)
                    HeaderCell(stringResource(R.string.channels_acl_column_action), 1.2f)
                }
            }
            if (visible.isEmpty()) {
                QwenEmptyState(stringResource(R.string.channels_acl_empty_list))
            } else {
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(visible, key = { it.key }) { (userId, info) ->
                        if (wide) {
                            AccessTableRow(
                                userId = userId,
                                info = info,
                                onEdit = { editing = userId to info },
                                onRemove = { removing = userId to info },
                            )
                        } else {
                            AccessStackedRow(
                                userId = userId,
                                info = info,
                                onEdit = { editing = userId to info },
                                onRemove = { removing = userId to info },
                            )
                        }
                    }
                }
            }
            if (entries.size > pageSize) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        enabled = currentPage > 0,
                        onClick = { page = currentPage - 1 },
                    ) { Text(stringResource(R.string.channels_acl_prev)) }
                    Text(
                        text = stringResource(R.string.channels_acl_page, currentPage + 1, pageCount),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    TextButton(
                        enabled = currentPage < pageCount - 1,
                        onClick = { page = currentPage + 1 },
                    ) { Text(stringResource(R.string.channels_acl_next)) }
                }
            }
        }
    }

    if (adding) {
        AddMemberDialog(
            blacklist = blacklist,
            busy = state.busy,
            onDismiss = { adding = false },
            onAdd = { username, userId, remark ->
                actions.addMember(channel, userId, remark, username, blacklist)
                adding = false
            },
        )
    }
    editing?.let { (userId, info) ->
        EditMemberDialog(
            initialName = info.username,
            initialRemark = info.remark,
            busy = state.busy,
            onDismiss = { editing = null },
            onSave = { username, remark ->
                actions.editEntry(channel, userId, remark, username, blacklist)
                editing = null
            },
        )
    }
    removing?.let { (userId, info) ->
        io.qwenpaw.node.ui.common.DestructiveActionDialog(
            title = stringResource(R.string.acl_action_remove),
            message = stringResource(
                R.string.channels_acl_remove_confirm,
                info.username.ifBlank { userId },
            ),
            impacts = listOf(stringResource(R.string.channels_acl_remove_impact)),
            confirmLabel = stringResource(R.string.acl_action_remove),
            undoable = false,
            confirmEnabled = !state.busy,
            onConfirm = {
                actions.removeMember(channel, userId, blacklist)
                removing = null
            },
            onDismiss = { removing = null },
        )
    }
    if (confirmRepair) {
        io.qwenpaw.node.ui.common.DestructiveActionDialog(
            title = stringResource(R.string.channels_acl_repair_confirm_title),
            message = stringResource(R.string.channels_acl_repair_confirm_message),
            impacts = emptyList(),
            confirmLabel = stringResource(R.string.channels_action_repair),
            undoable = false,
            confirmDanger = false,
            confirmEnabled = !state.busy,
            onConfirm = {
                confirmRepair = false
                actions.repairChannel(channel)
            },
            onDismiss = { confirmRepair = false },
        )
    }
}

@Composable
private fun AccessTableRow(
    userId: String,
    info: AclUserInfoDto,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cell(info.username.ifBlank { userId }, 1f)
        Cell(userId, 1.1f)
        Cell(info.remark, 1.5f)
        Row(modifier = Modifier.weight(1.2f)) {
            IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = QwenIcons.pencil,
                    contentDescription = stringResource(R.string.acl_action_edit),
                    modifier = Modifier.size(15.dp),
                )
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = QwenIcons.delete,
                    contentDescription = stringResource(R.string.acl_action_remove),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun AccessStackedRow(
    userId: String,
    info: AclUserInfoDto,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(info.username.ifBlank { userId }, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = userId,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (info.remark.isNotBlank()) {
                Text(
                    text = info.remark,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        QwenActionChip(text = stringResource(R.string.acl_action_edit), onClick = onEdit)
        QwenActionChip(
            text = stringResource(R.string.acl_action_remove),
            onClick = onRemove,
            danger = true,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
private fun AddMemberDialog(
    blacklist: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onAdd: (username: String, userId: String, remark: String) -> Unit,
) {
    var username by remember { mutableStateOf("") }
    var userId by remember { mutableStateOf("") }
    var remark by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (blacklist) R.string.channels_acl_add_blacklist
                    else R.string.channels_acl_add_whitelist,
                ),
            )
        },
        text = {
            Column {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(stringResource(R.string.acl_add_username)) },
                    singleLine = true,
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = userId,
                    onValueChange = { userId = it },
                    label = { Text(stringResource(R.string.acl_add_user)) },
                    singleLine = true,
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = remark,
                    onValueChange = { remark = it },
                    label = { Text(stringResource(R.string.acl_add_remark)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = userId.isNotBlank() && !busy,
                onClick = { onAdd(username.trim(), userId.trim(), remark.trim()) },
            ) { Text(stringResource(R.string.acl_action_add)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun EditMemberDialog(
    initialName: String,
    initialRemark: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (username: String, remark: String) -> Unit,
) {
    var username by remember { mutableStateOf(initialName) }
    var remark by remember { mutableStateOf(initialRemark) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.acl_edit_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(stringResource(R.string.acl_edit_username)) },
                    singleLine = true,
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = remark,
                    onValueChange = { remark = it },
                    label = { Text(stringResource(R.string.acl_edit_remark)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = { onSave(username.trim(), remark.trim()) },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun channelLabel(key: String): String {
    val context = LocalContext.current
    return channelDisplayNameRes(key)?.let { context.getString(it) } ?: key
}
