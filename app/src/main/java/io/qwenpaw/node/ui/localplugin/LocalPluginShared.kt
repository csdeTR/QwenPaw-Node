package io.qwenpaw.node.ui.localplugin

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import io.qwenpaw.node.R
import io.qwenpaw.node.localplugin.install.PluginInstaller
import io.qwenpaw.node.localplugin.registry.PluginPageRef
import io.qwenpaw.node.ui.common.DestructiveActionDialog
import io.qwenpaw.node.ui.theme.QwenIcons
import java.io.File

/**
 * 插件图标：本地文件路径不是 URL，用 Coil 按 [File] 加载。
 *
 * 图标背后先铺一个 [QwenIcons.blocks] 兜底块，图片要么盖住它，要么（加载失败 / 无图标）
 * 露出它——不需要在读 `painter.state` 之外多做一层状态判断。
 */
@Composable
internal fun PluginIcon(path: String?, size: Dp) {
    val file = remember(path) { path?.let(::File)?.takeIf { it.isFile } }
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = QwenIcons.blocks,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(size / 2),
        )
        if (file != null) {
            Image(
                painter = rememberAsyncImagePainter(model = file),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(10.dp)),
            )
        }
    }
}

/** 单个权限 wire 对应的中文说明。 */
@Composable
internal fun permissionLabel(wire: String): String = when (wire) {
    "storage" -> stringResource(R.string.local_plugin_permission_storage)
    "network" -> stringResource(R.string.local_plugin_permission_network)
    "clipboard" -> stringResource(R.string.local_plugin_permission_clipboard)
    "qwenpawApi" -> stringResource(R.string.local_plugin_permission_qwenpaw_api)
    else -> stringResource(R.string.local_plugin_permission_unknown, wire)
}

/** 安装前的权限确认对话框；列出 manifest 声明的权限，用户同意后才安装。 */
@Composable
internal fun PluginPermissionDialog(
    prompt: PermissionPrompt,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.local_plugin_permission_title, prompt.pluginName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                prompt.permissions.forEach { wire ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = QwenIcons.shieldCheck,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = permissionLabel(wire),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.local_plugin_permission_accept))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

/**
 * 安装进度 / 冲突对话框。
 *
 * [InstallProgress.conflict] 非空时展示覆盖确认（复用破坏性操作弹窗，但可撤销为 false）；
 * 否则展示下载或安装进度，失败时显示错误与关闭按钮。
 */
@Composable
internal fun PluginInstallProgressDialog(
    progress: InstallProgress,
    onConfirmOverwrite: () -> Unit,
    onDismiss: () -> Unit,
) {
    val conflict = progress.conflict
    if (conflict != null) {
        val sameVersion = progress.conflictCode == PluginInstaller.CONFIRM_SAME_VERSION
        DestructiveActionDialog(
            title = stringResource(
                if (sameVersion) R.string.local_plugin_install_same_version
                else R.string.local_plugin_install_conflict,
            ),
            message = conflict.name.ifBlank { conflict.id },
            impacts = listOf(
                if (sameVersion) stringResource(R.string.local_plugin_install_same_version_impact, conflict.version)
                else stringResource(R.string.local_plugin_status_update_available, conflict.version),
            ),
            confirmLabel = stringResource(R.string.local_plugin_action_update),
            undoable = false,
            onConfirm = onConfirmOverwrite,
            onDismiss = onDismiss,
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.local_plugin_install_progress, progress.label)) },
        text = {
            Column {
                if (progress.error == null) {
                    Spacer(Modifier.height(4.dp))
                    val total = progress.total
                    if (total != null && total > 0) {
                        LinearProgressIndicator(
                            progress = { (progress.read.toFloat() / total).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                } else {
                    Text(
                        text = stringResource(R.string.local_plugin_install_failed, progress.error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}

/** 多 placement 会让同一页面重复出现，按 pageId 去重后才是用户可选的页面。 */
internal fun distinctPluginPages(pages: List<PluginPageRef>): List<PluginPageRef> =
    pages.distinctBy { it.pageId }

/** 单页插件直接打开；多页时只有默认页有效才直接打开，否则返回 null 交给页面选择器。 */
internal fun resolveDefaultPluginPage(
    pages: List<PluginPageRef>,
    defaultPageId: String,
): PluginPageRef? {
    val distinct = distinctPluginPages(pages)
    if (distinct.size == 1) return distinct.single()
    return distinct.firstOrNull { it.pageId == defaultPageId }
}

/** 多页面插件的页面选择器；默认页带标记，但不在这里修改默认值。 */
@Composable
internal fun PluginPagePickerDialog(
    pages: List<PluginPageRef>,
    defaultPageId: String,
    onPick: (PluginPageRef) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.local_plugin_page_picker_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                distinctPluginPages(pages).forEach { ref ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(ref) }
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
                        Text(
                            text = ref.title.ifBlank { ref.pageId },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        if (ref.pageId == defaultPageId) {
                            Text(
                                text = stringResource(R.string.local_plugin_status_default),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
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

/** 添加索引来源的输入对话框。 */
@Composable
internal fun AddSourceDialog(
    onConfirm: (title: String, url: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.local_plugin_action_add_source)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.local_plugin_source_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.local_plugin_source_url_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = url.trim().startsWith("http"),
                onClick = {
                    onConfirm(title, url)
                    onDismiss()
                },
            ) { Text(stringResource(R.string.local_plugin_action_add_source)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

/** 从 URL 安装 zip 的输入对话框。 */
@Composable
internal fun InstallUrlDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.local_plugin_action_install_url)) },
        text = {
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("https://…/plugin.zip") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                enabled = url.trim().startsWith("http"),
                onClick = {
                    onConfirm(url)
                    onDismiss()
                },
            ) { Text(stringResource(R.string.local_plugin_action_install_url)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

/** 字节数的简短展示，用于数据体积与市场条目的包大小。 */
internal fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    return if (unit == 0) "$bytes B" else "%.1f %s".format(value, units[unit])
}
