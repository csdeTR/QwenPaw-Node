package io.qwenpaw.node.ui.localplugin

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.localplugin.registry.PluginPageRef
import io.qwenpaw.node.localplugin.runtime.PluginPayload
import io.qwenpaw.node.ui.theme.QwenIcons

/**
 * 聊天内容「发送到插件」的宿主接口。
 *
 * 匹配方法声明为 @Composable：宿主内部订阅插件注册表，安装或禁用插件后按钮与
 * 目标列表能立即更新。聊天组件只拿到当前可用目标，不直接依赖 PluginRegistry。
 */
interface PluginSendHost {
    @Composable
    fun codeTargets(language: String): List<PluginPageRef>

    @Composable
    fun attachmentTargets(mime: String): List<PluginPageRef>

    fun send(target: PluginPageRef, payload: PluginPayload)
}

val LocalPluginSendHost = compositionLocalOf<PluginSendHost?> { null }

/** 目标选择器：一个页面一行，点击后把 payload 交给宿主并关闭。 */
@Composable
fun PluginSendTargetDialog(
    targets: List<PluginPageRef>,
    onPick: (PluginPageRef) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.local_plugin_send_title)) },
        text = {
            if (targets.isEmpty()) {
                Text(stringResource(R.string.local_plugin_send_empty))
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    targets.forEach { target ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(target) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = QwenIcons.blocks,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = target.pluginName.ifBlank { target.pluginId },
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    text = target.title.ifBlank { target.pageId },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}
