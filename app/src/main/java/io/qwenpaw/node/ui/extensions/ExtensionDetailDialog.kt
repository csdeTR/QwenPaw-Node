package io.qwenpaw.node.ui.extensions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.design.QwenActionChip
import io.qwenpaw.node.ui.design.QwenDialog

internal enum class ExtensionKind { APP, PLUGIN }

internal data class ExtensionDetailUi(
    val title: String,
    val subtitle: String? = null,
    val description: String? = null,
    val facts: List<Pair<String, String>> = emptyList(),
    val platformUrl: String? = null,
    /** 已安装项才带身份与操作；市场与官方条目为 null，不显示操作区。 */
    val kind: ExtensionKind? = null,
    val id: String? = null,
    val enabled: Boolean? = null,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExtensionDetailDialog(
    detail: ExtensionDetailUi?,
    onDismiss: () -> Unit,
    onOpenDetails: (String) -> Unit,
    onOpenApp: (String) -> Unit = {},
    onManagePlugin: (String) -> Unit = {},
    onSetPluginEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onRequestUninstallPlugin: (String) -> Unit = {},
    onRepairPlugin: (String) -> Unit = {},
) {
    if (detail == null) return
    val id = detail.id
    QwenDialog(
        onDismissRequest = onDismiss,
        title = detail.title,
        subtitle = detail.subtitle,
        maxHeight = 520.dp,
        scrollable = true,
        footer = {
            if (id != null && detail.kind != null) {
                // 操作放在弹窗固定区：实例的事实行较长时，不用滚动才能看到按钮。
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.extensions_detail_actions_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        when (detail.kind) {
                            ExtensionKind.APP -> {
                                QwenActionChip(
                                    text = stringResource(R.string.extensions_app_open),
                                    onClick = {
                                        onDismiss()
                                        onOpenApp(id)
                                    },
                                )
                            }
                            ExtensionKind.PLUGIN -> {
                                QwenActionChip(
                                    text = stringResource(
                                        if (detail.enabled == true) R.string.extensions_plugins_action_disable
                                        else R.string.extensions_plugins_action_enable,
                                    ),
                                    onClick = {
                                        onDismiss()
                                        onSetPluginEnabled(id, detail.enabled != true)
                                    },
                                )
                                QwenActionChip(
                                    text = stringResource(R.string.extensions_plugins_action_manage),
                                    onClick = {
                                        onDismiss()
                                        onManagePlugin(id)
                                    },
                                )
                                QwenActionChip(
                                    text = stringResource(R.string.extensions_plugins_action_repair),
                                    onClick = {
                                        onDismiss()
                                        onRepairPlugin(id)
                                    },
                                )
                                QwenActionChip(
                                    text = stringResource(R.string.extensions_plugins_action_uninstall),
                                    danger = true,
                                    onClick = {
                                        onDismiss()
                                        onRequestUninstallPlugin(id)
                                    },
                                )
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_close))
                }
                detail.platformUrl?.let { url ->
                    TextButton(
                        onClick = {
                            onDismiss()
                            onOpenDetails(url)
                        },
                    ) {
                        Text(stringResource(R.string.extensions_detail_action))
                    }
                }
            }
        },
    ) {
        detail.description?.takeIf { it.isNotBlank() }?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (detail.facts.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                detail.facts.forEach { (label, value) ->
                    if (value.isNotBlank()) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = value,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(2f),
                            )
                        }
                    }
                }
            }
        }
    }
}
