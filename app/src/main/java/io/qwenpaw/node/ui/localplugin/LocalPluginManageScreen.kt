package io.qwenpaw.node.ui.localplugin

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.localplugin.index.PluginIndexEntry
import io.qwenpaw.node.localplugin.index.compareVersions
import io.qwenpaw.node.localplugin.registry.PluginPageRef
import io.qwenpaw.node.localplugin.store.InstalledPlugin
import io.qwenpaw.node.ui.common.DestructiveActionDialog
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenEmptyState
import io.qwenpaw.node.ui.design.QwenGroupCard
import io.qwenpaw.node.ui.design.QwenActionChip
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.design.QwenSwitchRow
import io.qwenpaw.node.ui.design.QwenTextAction
import io.qwenpaw.node.ui.design.QwenTopBar

/**
 * 插件管理页：已安装列表、启停、更新、卸载，以及本地 / URL 安装入口和开发者模式开关。
 *
 * 状态完全由 [LocalPluginUiState] 驱动，动作通过回调上抛，页面本身不持有 ViewModel，
 * 方便截图预览与后续接线。
 */
@Composable
fun LocalPluginManageScreen(
    state: LocalPluginUiState,
    devMode: Boolean,
    onToggleDevMode: (Boolean) -> Unit,
    devUrl: String = "",
    onDevUrlChange: (String) -> Unit = {},
    onBack: () -> Unit,
    onOpenMarket: () -> Unit,
    onOpenPluginPage: (pluginId: String, pageId: String) -> Unit,
    pagesFor: (pluginId: String) -> List<PluginPageRef>,
    onSetEnabled: (String, Boolean) -> Unit,
    onUninstall: (String) -> Unit,
    onInstallIndex: (sourceId: String, entry: PluginIndexEntry) -> Unit,
    onInstallZip: (Uri) -> Unit,
    onInstallUrl: (String) -> Unit,
    onConfirmInstall: () -> Unit,
    onDismissPrompt: () -> Unit,
    onDismissInstall: () -> Unit,
    onDismissNotice: () -> Unit,
    onDismissError: () -> Unit,
    onSetDefaultPage: (String, String) -> Unit,
) {
    val zipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onInstallZip(uri)
    }

    var urlDialog by remember { mutableStateOf(false) }
    var detailsTargetId by remember { mutableStateOf<String?>(null) }
    var pagePickerPluginId by remember { mutableStateOf<String?>(null) }
    var uninstallTarget by remember { mutableStateOf<InstalledPlugin?>(null) }
    var disableTarget by remember { mutableStateOf<InstalledPlugin?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = pageContentInsets(),
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.local_plugin_manage_title),
                subtitle = stringResource(R.string.local_plugin_manage_subtitle),
                onBack = onBack,
            )
        },
    ) { padding ->
        QwenPage(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 顶部入口：市场 / 本地安装 / URL 安装。
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QwenTextAction(label = stringResource(R.string.local_plugin_market_title), onClick = onOpenMarket)
                QwenTextAction(label = stringResource(R.string.local_plugin_action_install_zip), onClick = { zipLauncher.launch("application/zip") })
                QwenTextAction(label = stringResource(R.string.local_plugin_action_install_url), onClick = { urlDialog = true })
            }

            state.error?.let { message ->
                QwenCard {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                        QwenTextAction(label = stringResource(R.string.action_close), onClick = onDismissError)
                    }
                }
            }
            state.notice?.let { message ->
                QwenCard {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        QwenTextAction(label = stringResource(R.string.action_close), onClick = onDismissNotice)
                    }
                }
            }

            QwenSectionHeader(stringResource(R.string.local_plugin_section_installed))
            if (state.installed.isEmpty()) {
                QwenEmptyState(stringResource(R.string.local_plugin_empty_installed))
            } else {
                QwenGroupCard {
                    state.installed.forEachIndexed { index, plugin ->
                        val update = bestUpdateFor(state, plugin.id)
                        val pages = distinctPluginPages(pagesFor(plugin.id))
                        InstalledPluginItem(
                            plugin = plugin,
                            sourceLabel = sourceLabelOf(state, plugin.sourceId),
                            updateVersion = update?.second?.version,
                            canOpen = pages.isNotEmpty(),
                            onOpen = {
                                val target = resolveDefaultPluginPage(pages, plugin.defaultPageId)
                                if (target != null) {
                                    onOpenPluginPage(plugin.id, target.pageId)
                                } else {
                                    pagePickerPluginId = plugin.id
                                }
                            },
                            onOpenLongPress = if (pages.size > 1) {
                                { pagePickerPluginId = plugin.id }
                            } else {
                                null
                            },
                            onToggleEnabled = { checked ->
                                if (checked) onSetEnabled(plugin.id, true) else disableTarget = plugin
                            },
                            onUpdate = { update?.let { onInstallIndex(it.first, it.second) } },
                            onDetails = { detailsTargetId = plugin.id },
                            onUninstall = { uninstallTarget = plugin },
                        )
                        if (index != state.installed.lastIndex) QwenDividerFill()
                    }
                }
            }

            QwenSectionHeader(stringResource(R.string.local_plugin_section_developer))
            QwenCard {
                QwenSwitchRow(
                    title = stringResource(R.string.local_plugin_dev_mode),
                    subtitle = stringResource(R.string.local_plugin_dev_mode_subtitle),
                    checked = devMode,
                    onCheckedChange = onToggleDevMode,
                )
                if (devMode) {
                    OutlinedTextField(
                        value = devUrl,
                        onValueChange = onDevUrlChange,
                        label = { Text(stringResource(R.string.local_plugin_dev_url_hint)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }

    if (urlDialog) {
        InstallUrlDialog(
            onConfirm = onInstallUrl,
            onDismiss = { urlDialog = false },
        )
    }

    val detailsTarget = detailsTargetId?.let { id -> state.installed.firstOrNull { it.id == id } }
    detailsTarget?.let { plugin ->
        val pages = distinctPluginPages(pagesFor(plugin.id))
        PluginDetailsDialog(
            plugin = plugin,
            sourceLabel = sourceLabelOf(state, plugin.sourceId),
            dataSize = state.dataSizes[plugin.id] ?: 0L,
            pages = pages,
            defaultPageId = plugin.defaultPageId,
            onSetDefaultPage = { pageId -> onSetDefaultPage(plugin.id, pageId) },
            onOpenPage = { ref ->
                detailsTargetId = null
                onOpenPluginPage(ref.pluginId, ref.pageId)
            },
            onUninstall = {
                detailsTargetId = null
                uninstallTarget = plugin
            },
            onDismiss = { detailsTargetId = null },
        )
    }

    val pagePickerPages = pagePickerPluginId
        ?.let { id -> distinctPluginPages(pagesFor(id)) }
        .orEmpty()
    if (pagePickerPages.isNotEmpty()) {
        PluginPagePickerDialog(
            pages = pagePickerPages,
            defaultPageId = state.installed
                .firstOrNull { it.id == pagePickerPluginId }
                ?.defaultPageId
                .orEmpty(),
            onPick = { ref ->
                pagePickerPluginId = null
                onOpenPluginPage(ref.pluginId, ref.pageId)
            },
            onDismiss = { pagePickerPluginId = null },
        )
    }

    uninstallTarget?.let { plugin ->
        DestructiveActionDialog(
            title = stringResource(R.string.local_plugin_action_uninstall),
            message = stringResource(R.string.local_plugin_uninstall_confirm, plugin.name.ifBlank { plugin.id }),
            confirmLabel = stringResource(R.string.local_plugin_action_uninstall),
            undoable = false,
            onConfirm = {
                onUninstall(plugin.id)
                uninstallTarget = null
            },
            onDismiss = { uninstallTarget = null },
        )
    }

    disableTarget?.let { plugin ->
        DestructiveActionDialog(
            title = stringResource(R.string.local_plugin_action_disable),
            message = stringResource(R.string.local_plugin_disable_confirm, plugin.name.ifBlank { plugin.id }),
            confirmLabel = stringResource(R.string.local_plugin_action_disable),
            undoable = false,
            confirmDanger = false,
            onConfirm = {
                onSetEnabled(plugin.id, false)
                disableTarget = null
            },
            onDismiss = { disableTarget = null },
        )
    }

    state.permissionPrompt?.let { prompt ->
        PluginPermissionDialog(prompt = prompt, onConfirm = onConfirmInstall, onDismiss = onDismissPrompt)
    }
    state.installing?.let { progress ->
        PluginInstallProgressDialog(progress = progress, onConfirmOverwrite = onConfirmInstall, onDismiss = onDismissInstall)
    }
}

@Composable
private fun InstalledPluginItem(
    plugin: InstalledPlugin,
    sourceLabel: String,
    updateVersion: String?,
    canOpen: Boolean,
    onOpen: () -> Unit,
    onOpenLongPress: (() -> Unit)?,
    onToggleEnabled: (Boolean) -> Unit,
    onUpdate: () -> Unit,
    onDetails: () -> Unit,
    onUninstall: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PluginIcon(path = plugin.iconPath, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = plugin.name.ifBlank { plugin.id },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        if (plugin.version.isNotBlank()) append("v").append(plugin.version)
                        if (sourceLabel.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append(sourceLabel)
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(checked = plugin.enabled, onCheckedChange = onToggleEnabled)
        }
        Spacer(Modifier.height(6.dp))
        if (updateVersion != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QwenActionChip(
                    text = stringResource(R.string.local_plugin_action_update),
                    onClick = onUpdate,
                )
                Text(
                    text = stringResource(R.string.local_plugin_status_update_available, updateVersion),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Spacer(Modifier.height(6.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (canOpen) {
                QwenActionChip(
                    text = stringResource(R.string.local_plugin_action_open),
                    onClick = onOpen,
                    onLongClick = onOpenLongPress,
                )
            }
            QwenActionChip(
                text = stringResource(R.string.local_plugin_action_details),
                onClick = onDetails,
            )
            QwenActionChip(
                text = stringResource(R.string.local_plugin_action_uninstall),
                onClick = onUninstall,
                danger = true,
            )
        }
    }
}

/** 详情弹窗：来源、权限、数据体积与可打开的页面入口。 */
@Composable
internal fun PluginDetailsDialog(
    plugin: InstalledPlugin,
    sourceLabel: String,
    dataSize: Long,
    pages: List<PluginPageRef>,
    defaultPageId: String,
    onSetDefaultPage: (String) -> Unit,
    onOpenPage: (PluginPageRef) -> Unit,
    onUninstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(plugin.name.ifBlank { plugin.id }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailLine("ID", plugin.id)
                if (plugin.version.isNotBlank()) {
                    DetailLine(stringResource(R.string.local_plugin_detail_version), plugin.version)
                }
                if (sourceLabel.isNotBlank()) {
                    DetailLine(stringResource(R.string.local_plugin_detail_source), sourceLabel)
                }
                DetailLine(stringResource(R.string.local_plugin_detail_data), formatBytes(dataSize))
                if (plugin.grantedPermissions.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.local_plugin_permission_title, plugin.name.ifBlank { plugin.id }),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    plugin.grantedPermissions.forEach { wire ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "·",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = permissionLabel(wire),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (pages.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.local_plugin_detail_pages),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    pages.forEach { ref ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = ref.title.ifBlank { ref.pageId },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            if (pages.size > 1) {
                                if (ref.pageId == defaultPageId) {
                                    Text(
                                        text = stringResource(R.string.local_plugin_status_default),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                    )
                                } else {
                                    QwenTextAction(
                                        label = stringResource(R.string.local_plugin_action_set_default),
                                        onClick = { onSetDefaultPage(ref.pageId) },
                                    )
                                }
                            }
                            QwenTextAction(label = stringResource(R.string.local_plugin_action_open), onClick = { onOpenPage(ref) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
        dismissButton = {
            TextButton(onClick = onUninstall) {
                Text(stringResource(R.string.local_plugin_action_uninstall), color = MaterialTheme.colorScheme.error)
            }
        },
    )
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(72.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun QwenDividerFill() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** 在已加载的来源里找该插件的最高可用升级版本。 */
private fun bestUpdateFor(state: LocalPluginUiState, pluginId: String): Pair<String, PluginIndexEntry>? {
    var best: Pair<String, PluginIndexEntry>? = null
    state.market.values.forEach { market ->
        market.entries.forEach { entry ->
            if (entry.id != pluginId) return@forEach
            val installed = state.installed.firstOrNull { it.id == pluginId } ?: return@forEach
            if (compareVersions(entry.version, installed.version) <= 0) return@forEach
            val current = best
            if (current == null || compareVersions(entry.version, current.second.version) > 0) {
                best = market.sourceId to entry
            }
        }
    }
    return best
}

/** 来源 id 到可读名称：官方用标题，本地/URL 用固定说法，其余回落到来源标题或原 id。 */
@Composable
private fun sourceLabelOf(state: LocalPluginUiState, sourceId: String): String = when (sourceId) {
    "url" -> "URL"
    "local" -> stringResource(R.string.local_plugin_source_local)
    else -> state.sources.firstOrNull { it.id == sourceId }?.title ?: sourceId
}
