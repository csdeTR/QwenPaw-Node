package io.qwenpaw.node.ui.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.channel.channelDisplayNameRes
import io.qwenpaw.node.ui.acl.AclUiState
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.theme.QwenIcons

/** 频道详情：状态、访问控制与待审批入口。 */
@Composable
fun ChannelDetailScreen(
    title: String,
    row: ChannelRow?,
    pending: Int,
    aclCount: Int,
    onBack: () -> Unit,
    onOpenConfig: () -> Unit,
    acl: AclUiState = AclUiState(),
    aclActions: ChannelAclActions? = null,
    channels: List<ChannelRow> = emptyList(),
) {
    var aclSheet by rememberSaveable { mutableStateOf<ChannelAclSheet?>(null) }
    val builtin = row?.let { channelDisplayNameRes(it.key) != null } == true
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            QwenTopBar(
                title = title,
                subtitle = stringResource(
                    if (builtin) R.string.channels_badge_builtin else R.string.channels_badge_custom,
                ),
                onBack = onBack,
                action = stringResource(R.string.channels_action_config),
                onAction = onOpenConfig,
            )
        },
    ) { padding ->
        QwenPage(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            QwenSectionHeader(stringResource(R.string.channels_detail_status))
            QwenCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = QwenIcons.blocks,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = row?.let { statusText(it) }
                                ?: stringResource(R.string.channels_status_disabled),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            QwenSectionHeader(stringResource(R.string.channels_detail_access))
            QwenCard {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = aclActions != null) {
                                aclSheet = ChannelAclSheet.ACCESS
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.channels_entry_access),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = stringResource(R.string.channels_detail_access_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = if (aclCount > 0) {
                                stringResource(R.string.channels_detail_people, aclCount)
                            } else {
                                stringResource(R.string.channels_detail_not_configured)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.size(4.dp))
                        Icon(
                            imageVector = QwenIcons.chevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = aclActions != null) {
                                aclSheet = ChannelAclSheet.PENDING
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.channels_detail_pending),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = stringResource(R.string.channels_detail_pending_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (pending > 0) {
                            Text(
                                text = pending.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(MaterialTheme.colorScheme.error)
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.channels_detail_none),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.size(4.dp))
                        Icon(
                            imageVector = QwenIcons.chevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Text(
                text = stringResource(R.string.channels_detail_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }
    }

    if (aclActions != null) {
        ChannelAclHost(
            sheet = aclSheet,
            initialChannel = row?.key,
            channels = channels.ifEmpty { listOfNotNull(row) },
            state = acl,
            actions = aclActions,
            onDismiss = { aclSheet = null },
        )
    }
}

@Composable
private fun statusText(row: ChannelRow): String {
    val enabled = stringResource(
        if (row.enabled) R.string.channels_status_enabled else R.string.channels_status_disabled,
    )
    return enabled
}
