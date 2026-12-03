package io.qwenpaw.node.ui.channels

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.AclPendingDto
import io.qwenpaw.node.ui.acl.AclUiState
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenSegmented
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.settings.Card
import io.qwenpaw.node.ui.settings.SectionHeader

/** 频道访问控制：待审批、白名单与黑名单，按频道隔离。 */
@Composable
fun ChannelAclScreen(
    channelKey: String,
    title: String,
    state: AclUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onApprove: (String, String) -> Unit,
    onRemove: (String, String, Boolean) -> Unit,
    onAdd: (String, String, Boolean) -> Unit,
    onDismissNotice: () -> Unit,
) {
    LaunchedEffect(Unit) { onRefresh() }
    var tab by rememberSaveable { mutableStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var addingBlacklist by remember { mutableStateOf(false) }
    val pending = remember(state.chatPending, channelKey) {
        state.chatPending.filter { it.channel == channelKey }
    }
    val channel = state.chatChannels[channelKey]
    val whitelist = channel?.whitelist.orEmpty()
    val blacklist = channel?.blacklist.orEmpty()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.channels_acl_title),
                subtitle = title,
                onBack = onBack,
                action = stringResource(R.string.action_refresh),
                onAction = onRefresh,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            QwenSegmented(
                segments = listOf(
                    QwenSegment("pending", stringResource(R.string.channels_acl_pending, pending.size)),
                    QwenSegment("whitelist", stringResource(R.string.channels_acl_whitelist, whitelist.size)),
                    QwenSegment("blacklist", stringResource(R.string.channels_acl_blacklist, blacklist.size)),
                ),
                selected = when (tab) {
                    1 -> "whitelist"
                    2 -> "blacklist"
                    else -> "pending"
                },
                onSelect = {
                    tab = when (it) {
                        "whitelist" -> 1
                        "blacklist" -> 2
                        else -> 0
                    }
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            state.error?.let { message ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(R.string.portability_action_dismiss_notice),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onDismissNotice)
                            .padding(6.dp),
                    )
                }
            }

            when (tab) {
                0 -> {
                    SectionHeader(stringResource(R.string.channels_acl_pending_title))
                    if (pending.isEmpty()) {
                        EmptyLine(stringResource(R.string.acl_pending_empty))
                    }
                    pending.forEach { entry ->
                        PendingRow(
                            entry = entry,
                            busy = state.busy,
                            onApprove = { onApprove(entry.key, "approve") },
                            onDeny = { onApprove(entry.key, "deny") },
                        )
                    }
                }
                1 -> {
                    SectionHeader(stringResource(R.string.channels_acl_whitelist_title))
                    Text(
                        text = stringResource(R.string.channels_acl_add),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .padding(horizontal = 20.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                addingBlacklist = false
                                adding = true
                            }
                            .padding(6.dp),
                    )
                    if (whitelist.isEmpty()) EmptyLine(stringResource(R.string.acl_whitelist_empty))
                    whitelist.forEach { (userId, info) ->
                        MemberRow(
                            userId = userId,
                            name = info.username.ifBlank { info.remark },
                            busy = state.busy,
                            onRemove = { onRemove(channelKey, userId, false) },
                        )
                    }
                }
                else -> {
                    SectionHeader(stringResource(R.string.channels_acl_blacklist_title))
                    Text(
                        text = stringResource(R.string.channels_acl_add),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .padding(horizontal = 20.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                addingBlacklist = true
                                adding = true
                            }
                            .padding(6.dp),
                    )
                    if (blacklist.isEmpty()) EmptyLine(stringResource(R.string.acl_blacklist_empty))
                    blacklist.forEach { (userId, info) ->
                        MemberRow(
                            userId = userId,
                            name = info.username.ifBlank { info.remark },
                            busy = state.busy,
                            onRemove = { onRemove(channelKey, userId, true) },
                        )
                    }
                }
            }
        }
    }

    if (adding) {
        var userId by remember { mutableStateOf("") }
        var remark by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = {
                Text(
                    stringResource(
                        if (addingBlacklist) R.string.channels_acl_add_blacklist
                        else R.string.channels_acl_add_whitelist,
                    ),
                )
            },
            text = {
                Column {
                    OutlinedTextField(
                        value = userId,
                        onValueChange = { userId = it },
                        label = { Text(stringResource(R.string.acl_add_user)) },
                        singleLine = true,
                    )
                    Spacer(Modifier.padding(4.dp))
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
                    enabled = userId.isNotBlank() && !state.busy,
                    onClick = {
                        onAdd(userId.trim(), remark.trim(), addingBlacklist)
                        adding = false
                    },
                ) { Text(stringResource(R.string.acl_add_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { adding = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun PendingRow(
    entry: AclPendingDto,
    busy: Boolean,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
) {
    Card {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = entry.username.ifBlank { entry.userId },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.firstMessage.isNotBlank()) {
                Text(
                    text = entry.firstMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(enabled = !busy, onClick = onApprove) {
                    Text(stringResource(R.string.acl_action_approve))
                }
                TextButton(enabled = !busy, onClick = onDeny) {
                    Text(stringResource(R.string.acl_action_deny))
                }
            }
        }
    }
}

@Composable
private fun MemberRow(
    userId: String,
    name: String,
    busy: Boolean,
    onRemove: () -> Unit,
) {
    Card {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name.ifBlank { userId },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = userId,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            TextButton(enabled = !busy, onClick = onRemove) {
                Text(stringResource(R.string.acl_action_remove))
            }
        }
    }
}

@Composable
private fun EmptyLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
    )
}
