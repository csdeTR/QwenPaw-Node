package io.qwenpaw.node.ui.channels

import android.widget.Toast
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.channel.channelDisplayNameRes
import io.qwenpaw.node.ui.acl.AclUiState
import io.qwenpaw.node.ui.theme.QwenIcons
import io.qwenpaw.node.ui.common.ConsoleHint
import io.qwenpaw.node.ui.common.WebEntryDialog
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenSegmented
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSectionHeader

/**
 * 频道列表。
 *
 * 2.3.0 起频道实现是插件：`repair.action` 分安装/启用/修复三态。
 * 列表按已激活/未激活分组，行内显示待审批角标；配置与二维码授权仍在频道配置页。
 */
@Composable
fun ChannelScreen(
    state: ChannelUiState,
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit,
    onRefresh: () -> Unit,
    onRepairChannel: (String) -> Unit,
    onOpenConfig: (key: String, name: String) -> Unit,
    onOpenDetail: (key: String, name: String) -> Unit = { _, _ -> },
    onConsumeNotice: () -> Unit,
    onOpenConsole: (() -> Unit)? = null,
    acl: AclUiState = AclUiState(),
    onRefreshAcl: () -> Unit = {},
    aclActions: ChannelAclActions? = null,
    showWebNotice: Boolean = true,
) {
    val context = LocalContext.current
    var filter by rememberSaveable { mutableStateOf("all") }
    var aclSheet by rememberSaveable { mutableStateOf<ChannelAclSheet?>(null) }
    var aclChannel by rememberSaveable { mutableStateOf<String?>(null) }

    if (showWebNotice) WebEntryDialog(pageKey = "channels", onOpenConsole = onOpenConsole)
    LaunchedEffect(Unit) {
        onEnsureLoaded()
        onRefreshAcl()
    }
    LaunchedEffect(state.noticeRes) {
        val res = state.noticeRes ?: return@LaunchedEffect
        Toast.makeText(context, res, Toast.LENGTH_SHORT).show()
        onConsumeNotice()
    }

    val pendingByChannel = acl.chatPending.groupingBy { it.channel }.eachCount()
    val pendingTotal = acl.chatPending.size
    val visible = state.channels.filter { row ->
        when (filter) {
            "builtin" -> channelDisplayNameRes(row.key) != null
            "custom" -> channelDisplayNameRes(row.key) == null
            else -> true
        }
    }
    val active = visible.filter { it.enabled }
    val inactive = visible.filterNot { it.enabled }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.channels_title),
                onBack = onBack,
                action = stringResource(R.string.channels_refresh),
                busy = state.loading,
                onAction = onRefresh,
            )
        },
    ) { padding ->
        QwenPage(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            QwenSegmented(
                segments = listOf(
                    QwenSegment("all", stringResource(R.string.channels_filter_all)),
                    QwenSegment("builtin", stringResource(R.string.channels_filter_builtin)),
                    QwenSegment("custom", stringResource(R.string.channels_filter_custom)),
                ),
                selected = filter,
                onSelect = { filter = it },
                modifier = Modifier.padding(vertical = 6.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AclEntryButton(
                    icon = QwenIcons.clipboardList,
                    label = stringResource(R.string.channels_entry_pending),
                    count = pendingTotal,
                    enabled = aclActions != null,
                    modifier = Modifier.weight(1f),
                ) {
                    aclChannel = null
                    aclSheet = ChannelAclSheet.PENDING
                }
                AclEntryButton(
                    icon = QwenIcons.shield,
                    label = stringResource(R.string.channels_entry_access),
                    count = acl.chatChannels.values.sumOf { it.whitelist.size },
                    enabled = aclActions != null,
                    modifier = Modifier.weight(1f),
                ) {
                    aclChannel = null
                    aclSheet = ChannelAclSheet.ACCESS
                }
            }

            if (state.loading && !state.loaded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.Center,
                ) { CircularProgressIndicator() }
            }

            state.error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
            }

            if (state.loaded && state.channels.isEmpty()) {
                QwenSectionHeader(stringResource(R.string.channels_title))
                QwenCard {
                    Text(
                        text = stringResource(R.string.channels_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
                return@QwenPage
            }

            QwenSectionHeader(stringResource(R.string.channels_active_count, active.size))
            active.forEach { row ->
                ChannelRowView(
                    row = row,
                    pending = pendingByChannel[channelName(context, row, row.key)] ?: 0,
                    busy = state.busyChannel == row.key,
                    onRepair = { onRepairChannel(row.key) },
                    onConfig = { onOpenDetail(row.key, channelName(context, row, row.key)) },
                )
                Spacer(Modifier.height(4.dp))
            }
            if (active.isEmpty()) {
                EmptyRow(stringResource(R.string.channels_empty_active))
            }

            QwenSectionHeader(stringResource(R.string.channels_inactive_count, inactive.size))
            inactive.forEach { row ->
                ChannelRowView(
                    row = row,
                    pending = 0,
                    busy = state.busyChannel == row.key,
                    onRepair = { onRepairChannel(row.key) },
                    onConfig = { onOpenDetail(row.key, channelName(context, row, row.key)) },
                )
                Spacer(Modifier.height(4.dp))
            }
            if (inactive.isEmpty()) {
                EmptyRow(stringResource(R.string.channels_empty_inactive))
            }
        }
    }

    if (aclActions != null) {
        ChannelAclHost(
            sheet = aclSheet,
            initialChannel = aclChannel,
            channels = state.channels,
            state = acl,
            actions = aclActions,
            onDismiss = { aclSheet = null },
        )
    }
}

@Composable
private fun AclEntryButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    count: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.size(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.size(6.dp))
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
        )
    }
}

@Composable
private fun EmptyRow(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

/** 优先本地化名称，其次服务端显示名，最后原样显示键名。 */
private fun channelName(context: android.content.Context, row: ChannelRow?, key: String): String {
    channelDisplayNameRes(key)?.let { return context.getString(it) }
    row?.label?.takeIf { it.isNotBlank() }?.let { return it }
    return key
}

@Composable
private fun ChannelRowView(
    row: ChannelRow,
    pending: Int,
    busy: Boolean,
    onRepair: () -> Unit,
    onConfig: () -> Unit,
) {
    val builtin = channelDisplayNameRes(row.key) != null
    QwenCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onConfig)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = channelName(LocalContext.current, row, row.key),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(
                        text = stringResource(
                            if (builtin) R.string.channels_badge_builtin
                            else R.string.channels_badge_custom,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                    if (pending > 0) {
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = pending.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.error)
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
                Text(
                    text = statusText(row),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .size(14.dp),
                    strokeWidth = 2.dp,
                )
            }
            if (row.needsRepair && !busy) {
                CompactTextButton(text = repairActionLabel(row), onClick = onRepair)
            }
            Icon(
                imageVector = QwenIcons.chevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(18.dp),
            )
        }
    }
}

/** 卡片内的紧凑文字按钮：默认高度的按钮会让每张卡多占近二十 dp。 */
@Composable
private fun CompactTextButton(text: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.height(32.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun statusText(row: ChannelRow): String {
    val enabled = stringResource(
        if (row.enabled) R.string.channels_status_enabled else R.string.channels_status_disabled,
    )
    val plugin = when {
        row.availability == "missing_runtime" ->
            stringResource(R.string.channels_availability_missing_runtime)

        row.missingPlugin -> stringResource(R.string.channels_status_missing_code)
        row.repairAction == "enable" ->
            stringResource(R.string.channels_status_disabled_plugin)

        row.repairAction != null -> stringResource(R.string.channels_status_validation_pending)
        else -> null
    }
    return listOfNotNull(enabled.takeIf { it.isNotBlank() }, plugin).joinToString("，")
}

/** 缺插件时主操作是安装；已安装但停用或待修复时沿用原动作名。 */
@Composable
private fun repairActionLabel(row: ChannelRow): String = when {
    row.missingPlugin -> stringResource(R.string.channels_install_plugin)
    row.repairAction == "enable" -> stringResource(R.string.channels_action_enable)
    else -> stringResource(R.string.channels_action_repair)
}
