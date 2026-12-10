package io.qwenpaw.node.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.ui.theme.QwenIcons

/**
 * 编辑实例页的「选择地址」对话框。
 *
 * 只列已保存的地址：临时选择最终要写进请求链，地址必须先存在于配置里才会生效。
 * 「自动选择」同时清掉本次选择与长期偏好，与旧入口语义一致。
 */
@Composable
internal fun AddressPickerDialog(
    addresses: List<AddressEntry>,
    sessionPick: String?,
    preferredBaseUrl: String?,
    onChooseSession: (String?) -> Unit,
    onChoosePreferred: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    // 只有直连条目有可写进解析顺序的 URL；SSH 条目的本地端口随隧道生命周期变化，
    // 不能作为长期/本次指定的键。列出它们只会得到一个点了没用的空选项。
    val selectable = addresses.filter { it.url.isNotBlank() }
    val chosen = preferredBaseUrl?.takeIf { url -> selectable.any { it.url == url } }
    val current = sessionPick?.takeIf { url -> selectable.any { it.url == url } } ?: chosen
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_instance_address_choose)) },
        text = {
            Column {
                AddressChoice(
                    label = stringResource(R.string.settings_instance_address_auto_ordered),
                    selected = sessionPick.isNullOrBlank() && chosen == null,
                    onClick = {
                        onChooseSession(null)
                        onChoosePreferred(null)
                        onDismiss()
                    },
                )
                selectable.forEach { entry ->
                    Spacer(Modifier.height(6.dp))
                    AddressChoice(
                        label = if (entry.label == entry.url) {
                            compactUrl(entry.url)
                        } else {
                            "${entry.label}  ${compactUrl(entry.url)}"
                        },
                        selected = entry.url == current,
                        onClick = {
                            onChooseSession(entry.url)
                            onDismiss()
                        },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.settings_session_address_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}

/** 地址选择行：整行点选，行尾勾选标记。 */
@Composable
internal fun AddressChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
            )
            .border(
                1.dp,
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = QwenIcons.check,
                contentDescription = stringResource(R.string.settings_address_selected_desc),
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}
