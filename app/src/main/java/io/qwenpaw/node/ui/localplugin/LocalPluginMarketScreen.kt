package io.qwenpaw.node.ui.localplugin

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import io.qwenpaw.node.R
import io.qwenpaw.node.localplugin.index.PluginIndexEntry
import io.qwenpaw.node.localplugin.index.PluginSource
import io.qwenpaw.node.localplugin.index.compareVersions
import io.qwenpaw.node.localplugin.store.InstalledPlugin
import io.qwenpaw.node.ui.common.DestructiveActionDialog
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.design.QwenEmptyState
import io.qwenpaw.node.ui.design.QwenActionChip
import io.qwenpaw.node.ui.design.QwenGroupCard
import io.qwenpaw.node.ui.design.QwenOutlineButton
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenTag
import io.qwenpaw.node.ui.design.QwenTextAction
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.theme.QwenIcons

/**
 * 插件市场页：按索引来源分区展示，每个来源各自刷新、各自报错，列表绝不合并。
 *
 * 安装按钮依据已安装版本显示「安装 / 更新 / 已安装」；添加与删除来源在这里完成，
 * 官方来源不提供删除入口。
 */
@Composable
fun LocalPluginMarketScreen(
    state: LocalPluginUiState,
    onBack: () -> Unit,
    onRefreshSource: (String?) -> Unit,
    onAddSource: (title: String, url: String) -> Unit,
    onRemoveSource: (String) -> Unit,
    onInstall: (sourceId: String, entry: PluginIndexEntry) -> Unit,
    onConfirmInstall: () -> Unit,
    onDismissPrompt: () -> Unit,
    onDismissInstall: () -> Unit,
    onDismissNotice: () -> Unit,
    onDismissError: () -> Unit,
) {
    var addSourceDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<PluginSource?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = pageContentInsets(),
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.local_plugin_market_title),
                subtitle = stringResource(R.string.local_plugin_market_subtitle),
                onBack = onBack,
                action = stringResource(R.string.local_plugin_action_refresh),
                onAction = { onRefreshSource(null) },
            )
        },
    ) { padding ->
        QwenPage(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 来源 chips + 添加来源。
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.sources.forEach { source ->
                        SourceChip(
                            title = source.title.ifBlank { source.url },
                            official = source.official,
                            onLongClick = if (source.official) null else ({ deleteTarget = source }),
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                QwenOutlineButton(
                    text = stringResource(R.string.local_plugin_action_add_source),
                    onClick = { addSourceDialog = true },
                )
            }

            state.error?.let { message ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    QwenTextAction(label = stringResource(R.string.action_close), onClick = onDismissError)
                }
            }
            state.notice?.let { message ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    QwenTextAction(label = stringResource(R.string.action_close), onClick = onDismissNotice)
                }
            }

            if (state.sources.isEmpty()) {
                QwenEmptyState(stringResource(R.string.local_plugin_empty_sources))
            }

            state.sources.forEach { source ->
                SourceSection(
                    source = source,
                    market = state.market[source.id],
                    installed = state.installed,
                    onRefresh = { onRefreshSource(source.id) },
                    onInstall = { entry -> onInstall(source.id, entry) },
                )
            }
        }
    }

    if (addSourceDialog) {
        AddSourceDialog(
            onConfirm = onAddSource,
            onDismiss = { addSourceDialog = false },
        )
    }

    deleteTarget?.let { source ->
        DestructiveActionDialog(
            title = stringResource(R.string.local_plugin_section_sources),
            message = stringResource(R.string.local_plugin_source_delete_confirm),
            confirmLabel = stringResource(R.string.action_delete),
            undoable = false,
            onConfirm = {
                onRemoveSource(source.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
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
private fun SourceSection(
    source: PluginSource,
    market: SourceMarketState?,
    installed: List<InstalledPlugin>,
    onRefresh: () -> Unit,
    onInstall: (PluginIndexEntry) -> Unit,
) {
    QwenGroupCard(
        header = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = source.title.ifBlank { source.url },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (source.official) {
                    Spacer(Modifier.width(6.dp))
                    QwenTag(stringResource(R.string.local_plugin_source_official))
                }
                Spacer(Modifier.width(6.dp))
                QwenTextAction(label = stringResource(R.string.local_plugin_action_refresh), onClick = onRefresh)
            }
        },
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        when {
            market?.loading == true && market.entries.isEmpty() -> LoadingHint()
            market?.error != null -> Text(
                text = market.error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
            )
            market == null || market.entries.isEmpty() -> Text(
                text = stringResource(R.string.local_plugin_empty_market),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
            )
            else -> market.entries.forEachIndexed { index, entry ->
                val installedPlugin = installed.firstOrNull { it.id == entry.id }
                MarketEntryRow(
                    entry = entry,
                    installed = installedPlugin,
                    onInstall = { onInstall(entry) },
                )
                if (index != market.entries.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
private fun MarketEntryRow(
    entry: PluginIndexEntry,
    installed: InstalledPlugin?,
    onInstall: () -> Unit,
) {
    val hasUpdate = installed != null && compareVersions(entry.version, installed.version) > 0
    val alreadyInstalled = installed != null && !hasUpdate
    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            MarketEntryIcon(entry.icon, entry.name.ifBlank { entry.id })
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name.ifBlank { entry.id },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (entry.description.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = entry.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = buildString {
                        if (entry.author.isNotBlank()) append(entry.author)
                        if (entry.version.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append("v").append(entry.version)
                        }
                        if (entry.size > 0) {
                            if (isNotEmpty()) append(" · ")
                            append(formatBytes(entry.size))
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            when {
                alreadyInstalled -> Text(
                    text = stringResource(R.string.local_plugin_status_installed),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                hasUpdate -> QwenActionChip(
                    text = stringResource(R.string.local_plugin_action_update),
                    onClick = onInstall,
                )
                else -> QwenActionChip(
                    text = stringResource(R.string.market_action_install),
                    onClick = onInstall,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SourceChip(
    title: String,
    official: Boolean,
    onLongClick: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surface)
            .combinedClickable(onClick = {}, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        if (official) {
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = QwenIcons.shieldCheck,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}

@Composable
private fun MarketEntryIcon(url: String, name: String) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = QwenIcons.blocks,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        if (url.isNotBlank()) {
            Image(
                painter = rememberAsyncImagePainter(model = url),
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)),
            )
        }
    }
}

@Composable
private fun LoadingHint() {
    Row(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.action_loading),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
