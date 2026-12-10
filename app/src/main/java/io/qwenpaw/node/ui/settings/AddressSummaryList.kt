package io.qwenpaw.node.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.AddressType
import io.qwenpaw.node.data.local.SshTunnelSpec
import io.qwenpaw.node.ui.common.DestructiveActionDialog
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.theme.LocalCaptionColor
import io.qwenpaw.node.ui.theme.QwenIcons

/** 地址汇总列表：序号、拖拽排序、点击进入子页、右侧删除。 */
@Composable
internal fun AddressSummaryList(
    entries: List<AddressEntry>,
    onOpen: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onDelete: (Int) -> Unit,
) {
    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    var rowHeight by remember { mutableStateOf(0f) }
    var pendingDelete by remember { mutableStateOf<Int?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        entries.forEachIndexed { index, entry ->
            val dragging = draggingIndex == index
            QwenCard(
                modifier = Modifier
                    .height(64.dp)
                    .graphicsLayer {
                        translationY = if (dragging) dragOffset else 0f
                        shadowElevation = if (dragging) 6.dp.toPx() else 0f
                    }
                    .onGloballyPositioned {
                        if (index == 0) rowHeight = it.size.height.toFloat()
                    },
                onClick = { onOpen(index) },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = (index + 1).toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .pointerInput(entries.size, rowHeight) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        draggingIndex = index
                                        dragOffset = 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragOffset += amount.y
                                    },
                                    onDragEnd = {
                                        val target = dragTargetIndex(
                                            from = index,
                                            dragPx = dragOffset,
                                            rowPx = rowHeight,
                                            size = entries.size,
                                        )
                                        draggingIndex = null
                                        dragOffset = 0f
                                        if (target != index) onMove(index, target)
                                    },
                                    onDragCancel = {
                                        draggingIndex = null
                                        dragOffset = 0f
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = QwenIcons.moreVertical,
                            contentDescription = stringResource(R.string.address_drag_hint),
                            tint = LocalCaptionColor.current,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = entry.alias?.takeIf { it.isNotBlank() }
                                    ?: stringResource(R.string.address_item_title, index + 1),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(Modifier.width(6.dp))
                            AddressTypeLabel(entry.type)
                        }
                        Text(
                            text = addressSummary(entry),
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalCaptionColor.current,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = { pendingDelete = index },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = QwenIcons.delete,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { index ->
        val entry = entries.getOrNull(index) ?: return@let
        val label = entry.alias?.takeIf { it.isNotBlank() }
            ?: addressSummary(entry)
        DestructiveActionDialog(
            title = stringResource(R.string.address_delete_title),
            message = stringResource(R.string.address_delete_message, label),
            confirmLabel = stringResource(R.string.action_delete),
            undoable = false,
            onConfirm = {
                pendingDelete = null
                onDelete(index)
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

/** 行内摘要：直连给 URL，隧道给「用户@主机 → 远端」。 */
@Composable
internal fun addressSummary(entry: AddressEntry): String = when (entry.type) {
    AddressType.DIRECT -> entry.url.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.address_not_filled)
    AddressType.SSH -> {
        val tunnel = entry.tunnel ?: SshTunnelSpec()
        if (tunnel.host.isBlank() && tunnel.user.isBlank()) {
            stringResource(R.string.address_not_filled)
        } else {
            stringResource(
                R.string.address_ssh_summary,
                tunnel.user.ifBlank { "?" },
                tunnel.host.ifBlank { "?" },
                tunnel.port,
                tunnel.remoteHost,
                tunnel.remotePort,
            )
        }
    }
}