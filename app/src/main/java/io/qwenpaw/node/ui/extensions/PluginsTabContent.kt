package io.qwenpaw.node.ui.extensions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.market.buildCatalogDetailUrl
import io.qwenpaw.node.data.market.buildMarketDetailUrl
import io.qwenpaw.node.data.market.buildPlatformPluginDetailUrl
import io.qwenpaw.node.data.market.buildPlatformPluginDetailUrlFromId
import io.qwenpaw.node.data.model.PluginCatalogEntryDto
import io.qwenpaw.node.data.model.PluginListItemDto
import io.qwenpaw.node.data.model.PluginMarketEntryDto
import io.qwenpaw.node.data.model.localizedCategory
import io.qwenpaw.node.data.model.localizedDescription
import io.qwenpaw.node.data.model.pickLocalized
import io.qwenpaw.node.localplugin.index.compareVersions
import io.qwenpaw.node.ui.common.DestructiveActionDialog
import io.qwenpaw.node.ui.design.QwenActionChip
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenChip
import io.qwenpaw.node.ui.design.QwenDropdownField
import io.qwenpaw.node.ui.design.QwenDropdownOption
import io.qwenpaw.node.ui.design.QwenEmptyState
import io.qwenpaw.node.ui.design.QwenGroupCard
import io.qwenpaw.node.ui.design.QwenLoadError
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSearchField
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenSegmented
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.market.MarketUiState

private data class PluginCategoryOption(val wire: String?, val labelRes: Int)

private val pluginCategories = listOf(
    PluginCategoryOption(null, R.string.extensions_plugins_market_category_all),
    PluginCategoryOption("app", R.string.extensions_plugins_market_category_app),
    PluginCategoryOption("tool", R.string.extensions_plugins_market_category_tool),
    PluginCategoryOption("provider", R.string.extensions_plugins_market_category_provider),
    PluginCategoryOption("command", R.string.extensions_plugins_market_category_command),
    PluginCategoryOption("hook", R.string.extensions_plugins_market_category_hook),
    PluginCategoryOption("general", R.string.extensions_plugins_market_category_general),
)

/** 插件页签：已安装 / 官方 / 市场。 */
@Composable
internal fun PluginsTabContent(
    state: MarketUiState,
    topTabBar: @Composable () -> Unit,
    languageTag: String,
    onShowDetail: (ExtensionDetailUi) -> Unit,
    onSetTab: (PluginsTab) -> Unit,
    onSetViewMode: (PluginViewMode) -> Unit,
    onInstalledQuery: (String) -> Unit,
    onOfficialQuery: (String) -> Unit,
    onPluginQuery: (String) -> Unit,
    onKindFilter: (String?) -> Unit,
    onMarketCategory: (String?) -> Unit,
    onMarketFilter: (AppMarketFilter) -> Unit,
    onMarketSort: (MarketSort) -> Unit,
    onSearchMarket: () -> Unit,
    onLoadMoreMarket: () -> Unit,
    onInstallCatalog: (PluginCatalogEntryDto) -> Unit,
    onInstallMarket: (PluginMarketEntryDto) -> Unit,
    onManage: (String) -> Unit,
    onSetEnabled: (String, Boolean) -> Unit,
    onUpdateAll: () -> Unit,
    onRefresh: () -> Unit,
    onInstallFile: () -> Unit,
    onInstallUrl: () -> Unit,
    installBusy: Boolean = false,
    serverVersion: String? = null,
    isRefreshing: Boolean = false,
    onPullRefresh: () -> Unit = {},
) {
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onPullRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
    QwenPage(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        topTabBar()
        QwenSegmented(
            segments = listOf(
                QwenSegment(PluginsTab.INSTALLED.name, stringResource(R.string.extensions_plugins_tab_installed)),
                QwenSegment(PluginsTab.OFFICIAL.name, stringResource(R.string.extensions_plugins_tab_official)),
                QwenSegment(PluginsTab.MARKET.name, stringResource(R.string.extensions_plugins_tab_market)),
            ),
            selected = state.pluginsTab.name,
            onSelect = { next -> PluginsTab.entries.firstOrNull { it.name == next }?.let(onSetTab) },
        )
        when (state.pluginsTab) {
            PluginsTab.INSTALLED -> InstalledPlugins(
                state = state,
                languageTag = languageTag,
                onShowDetail = onShowDetail,
                onSetViewMode = onSetViewMode,
                onQuery = onInstalledQuery,
                onManage = onManage,
                onSetEnabled = onSetEnabled,
                onUpdateAll = onUpdateAll,
                onRefresh = onRefresh,
                onInstallFile = onInstallFile,
                onInstallUrl = onInstallUrl,
                installBusy = installBusy,
            )
            PluginsTab.OFFICIAL -> OfficialPlugins(
                state = state,
                languageTag = languageTag,
                onQuery = onOfficialQuery,
                onKindFilter = onKindFilter,
                onInstall = onInstallCatalog,
                onManage = onManage,
                onShowDetail = onShowDetail,
                onRefresh = onRefresh,
                installBusy = installBusy,
            )
            PluginsTab.MARKET -> MarketPlugins(
                state = state,
                languageTag = languageTag,
                onQuery = onPluginQuery,
                onCategory = onMarketCategory,
                onFilter = onMarketFilter,
                onSort = onMarketSort,
                onSearch = onSearchMarket,
                onLoadMore = onLoadMoreMarket,
                onInstall = onInstallMarket,
                onManage = onManage,
                onShowDetail = onShowDetail,
                installBusy = installBusy,
                serverVersion = serverVersion,
            )
        }
    }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstalledPlugins(
    state: MarketUiState,
    languageTag: String,
    onShowDetail: (ExtensionDetailUi) -> Unit,
    onSetViewMode: (PluginViewMode) -> Unit,
    onQuery: (String) -> Unit,
    onManage: (String) -> Unit,
    onSetEnabled: (String, Boolean) -> Unit,
    onUpdateAll: () -> Unit,
    onRefresh: () -> Unit,
    onInstallFile: () -> Unit,
    onInstallUrl: () -> Unit,
    installBusy: Boolean,
) {
    var pendingToggle by remember { mutableStateOf<Pair<PluginListItemDto, Boolean>?>(null) }
    pendingToggle?.let { (plugin, enable) ->
        DestructiveActionDialog(
            title = stringResource(
                if (enable) R.string.extensions_plugins_confirm_enable_title
                else R.string.extensions_plugins_confirm_disable_title,
            ),
            message = stringResource(
                if (enable) R.string.extensions_plugins_confirm_enable_message
                else R.string.extensions_plugins_confirm_disable_message,
                plugin.name.ifBlank { plugin.id },
            ),
            impacts = emptyList(),
            confirmLabel = stringResource(
                if (enable) R.string.extensions_plugins_action_enable
                else R.string.extensions_plugins_action_disable,
            ),
            undoable = false,
            confirmDanger = false,
            onConfirm = {
                pendingToggle = null
                onSetEnabled(plugin.id, enable)
            },
            onDismiss = { pendingToggle = null },
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(enabled = !installBusy, onClick = onInstallFile) {
            Text(stringResource(R.string.extensions_plugins_install_file))
        }
        TextButton(enabled = !installBusy, onClick = onInstallUrl) {
            Text(stringResource(R.string.extensions_plugins_install_url))
        }
        TextButton(onClick = onRefresh) { Text(stringResource(R.string.action_refresh)) }
    }
    // 文件与 URL 安装没有对应的列表条目，进度只能放在按钮下方。
    // 市场与官方条目各自在自己卡片里转圈，不会走到这里。
    val looseInstall = state.pluginInstall?.takeIf {
        it.targetId == null && it.stage == "installing" && it.conflictSource == null
    }
    looseInstall?.let { install ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
            Text(
                text = buildString {
                    append(install.label)
                    val total = install.total
                    if (total != null && total > 0) {
                        append("  ")
                        append(
                            Texts.get(
                                R.string.market_install_uploaded,
                                install.read,
                                total,
                            ),
                        )
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    QwenSearchField(
        value = state.installedQuery,
        onValueChange = onQuery,
        placeholder = stringResource(R.string.extensions_plugins_search_installed),
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        QwenChip(
            label = stringResource(R.string.extensions_plugins_view_card),
            selected = state.pluginViewMode == PluginViewMode.CARD,
            onClick = { onSetViewMode(PluginViewMode.CARD) },
        )
        QwenChip(
            label = stringResource(R.string.extensions_plugins_view_list),
            selected = state.pluginViewMode == PluginViewMode.LIST,
            onClick = { onSetViewMode(PluginViewMode.LIST) },
        )
        if (state.catalog?.plugins.orEmpty().any { it.upgradeAvailable }) {
            TextButton(enabled = !state.updatingAll && !installBusy, onClick = onUpdateAll) {
                Text(stringResource(R.string.extensions_plugins_update_all))
            }
        }
    }
    val query = state.installedQuery.trim()
    val plugins = state.installedPlugins.filter {
        query.isBlank() ||
            it.name.contains(query, ignoreCase = true) ||
            it.id.contains(query, ignoreCase = true) ||
            installedPluginDescription(it, state, languageTag).contains(query, ignoreCase = true)
    }
    when {
        state.installedLoading && state.installedPlugins.isEmpty() -> Loading()
        state.installedError != null -> QwenLoadError(state.installedError, onRetry = onRefresh)
        plugins.isEmpty() -> QwenEmptyState(stringResource(R.string.extensions_plugins_installed_empty))
        else -> if (state.pluginViewMode == PluginViewMode.CARD) {
            plugins.forEach { plugin ->
                val detail = installedPluginDetail(plugin, state, languageTag)
                InstalledPluginCard(
                    plugin = plugin,
                    description = installedPluginDescription(plugin, state, languageTag),
                    busy = state.pluginBusyId == plugin.id,
                    onClick = { onShowDetail(detail) },
                    onManage = { onManage(plugin.id) },
                    onRequestToggle = { pendingToggle = plugin to !plugin.enabled },
                )
            }
        } else {
            QwenGroupCard {
                plugins.forEachIndexed { index, plugin ->
                    val detail = installedPluginDetail(plugin, state, languageTag)
                    InstalledPluginLine(
                        plugin = plugin,
                        description = installedPluginDescription(plugin, state, languageTag),
                        busy = state.pluginBusyId == plugin.id,
                        onClick = { onShowDetail(detail) },
                        onManage = { onManage(plugin.id) },
                        onRequestToggle = { pendingToggle = plugin to !plugin.enabled },
                    )
                    if (index != plugins.lastIndex) {
                        io.qwenpaw.node.ui.design.QwenDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginStatusChip(plugin: PluginListItemDto, busy: Boolean, onClick: () -> Unit) {
    AssistChip(
        onClick = { if (!busy) onClick() },
        enabled = !busy,
        label = {
            Text(
                stringResource(
                    if (plugin.enabled) R.string.extensions_plugins_status_enabled
                    else R.string.extensions_plugins_status_disabled,
                ),
            )
        },
    )
}

@Composable
private fun InstalledPluginCard(
    plugin: PluginListItemDto,
    description: String,
    busy: Boolean,
    onClick: () -> Unit,
    onManage: () -> Unit,
    onRequestToggle: () -> Unit,
) {
    QwenCard(onClick = onClick) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = plugin.name.ifBlank { plugin.id },
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (plugin.pluginType.isNotBlank()) {
                        InstalledPluginTypeTag(plugin.pluginType)
                    }
                }
                Spacer(Modifier.width(6.dp))
                PluginStatusChip(plugin = plugin, busy = busy, onClick = onRequestToggle)
            }
            if (description.isNotBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = stringResource(R.string.market_label_version, plugin.version),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            QwenActionChip(
                text = stringResource(R.string.extensions_plugins_action_manage),
                onClick = onManage,
            )
        }
    }
}

@Composable
private fun InstalledPluginLine(
    plugin: PluginListItemDto,
    description: String,
    busy: Boolean,
    onClick: () -> Unit,
    onManage: () -> Unit,
    onRequestToggle: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f).clickable(onClick = onClick),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = plugin.name.ifBlank { plugin.id },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (plugin.pluginType.isNotBlank()) {
                    InstalledPluginTypeTag(plugin.pluginType)
                }
            }
            if (description.isNotBlank()) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                plugin.version,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        PluginStatusChip(plugin = plugin, busy = busy, onClick = onRequestToggle)
        QwenActionChip(
            text = stringResource(R.string.extensions_plugins_action_manage),
            onClick = onManage,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
private fun OfficialPlugins(
    state: MarketUiState,
    languageTag: String,
    onQuery: (String) -> Unit,
    onKindFilter: (String?) -> Unit,
    onInstall: (PluginCatalogEntryDto) -> Unit,
    onManage: (String) -> Unit,
    onShowDetail: (ExtensionDetailUi) -> Unit,
    onRefresh: () -> Unit,
    installBusy: Boolean,
) {
    val query = state.officialQuery.trim()
    val entries = state.catalog?.plugins.orEmpty().filter { entry ->
        (state.pluginKindFilter == null || entry.kind == state.pluginKindFilter) &&
            (query.isBlank() ||
                entry.name.contains(query, ignoreCase = true) ||
                entry.pluginId.contains(query, ignoreCase = true) ||
                entry.localizedDescription(languageTag).contains(query, ignoreCase = true))
    }
    val kinds = state.catalog?.plugins.orEmpty().map { it.kind }.filter { it.isNotBlank() }.distinct()
    QwenSearchField(
        value = state.officialQuery,
        onValueChange = onQuery,
        placeholder = stringResource(R.string.extensions_plugins_search_official),
    )
    if (kinds.isNotEmpty()) {
        QwenDropdownField(
            label = stringResource(R.string.extensions_plugins_kind_label),
            selectedKey = state.pluginKindFilter,
            options = listOf(QwenDropdownOption(null, stringResource(R.string.extensions_plugins_kind_all))) +
                kinds.map { QwenDropdownOption(it, it) },
            onSelect = onKindFilter,
        )
    }
    when {
        state.catalogLoading && state.catalog == null -> Loading()
        state.catalogError != null && entries.isEmpty() ->
            QwenLoadError(state.catalogError, onRetry = onRefresh)
        entries.isEmpty() -> QwenEmptyState(stringResource(R.string.extensions_plugins_official_empty))
        else -> {
            // 服务端在远端目录拉取失败时仍会返回本地插件，并附带 error 文案。
            state.catalogError?.let { QwenLoadError(it, onRetry = onRefresh) }
            entries.groupBy { it.pluginId }.forEach { (pluginId, versions) ->
                OfficialPluginGroup(
                    versions = versions.sortedWith { a, b -> compareVersions(b.version, a.version) },
                    languageTag = languageTag,
                    installedPlugin = state.installedPlugins.firstOrNull {
                        it.id == pluginId || it.marketId == pluginId
                    },
                    onInstall = onInstall,
                    onManage = { onManage(pluginId) },
                    onShowDetail = onShowDetail,
                    installBusy = installBusy,
                    installing = state.pluginInstall?.let {
                        it.targetId == "official:$pluginId" &&
                            it.stage == "installing" && it.conflictSource == null
                    } == true,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OfficialPluginGroup(
    versions: List<PluginCatalogEntryDto>,
    languageTag: String,
    installedPlugin: PluginListItemDto?,
    onInstall: (PluginCatalogEntryDto) -> Unit,
    onManage: () -> Unit,
    onShowDetail: (ExtensionDetailUi) -> Unit,
    installBusy: Boolean,
    /** 这一组正在安装：在按钮左侧转圈，按钮本身置灰。 */
    installing: Boolean = false,
) {
    val primary = versions.firstOrNull() ?: return
    val installed = versions.firstOrNull { it.installed }
    var selectedVersion by remember(versions) {
        mutableStateOf(versions.firstOrNull { it.upgradeAvailable } ?: versions.first())
    }
    val detail = catalogPluginDetail(selectedVersion, languageTag, installedPlugin)
    QwenCard(onClick = { onShowDetail(detail) }) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = primary.name.ifBlank { primary.pluginId },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (primary.kind.isNotBlank()) {
                    OfficialPluginKindTag(primary.kind)
                }
            }
            primary.localizedDescription(languageTag).takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (primary.author.isNotBlank()) {
                Text(
                    text = primary.author,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                versions.forEach { version ->
                    QwenChip(
                        label = version.version,
                        selected = selectedVersion.id == version.id,
                        onClick = { selectedVersion = version },
                    )
                }
            }
            installed?.let {
                Text(
                    text = stringResource(R.string.extensions_plugins_version_installed, it.version),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val canInstall = installed == null || compareVersions(selectedVersion.version, installed.version) > 0
                if (canInstall) {
                    if (installing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    QwenActionChip(
                        text = stringResource(
                            if (installed == null) R.string.extensions_plugins_install else R.string.extensions_plugins_update,
                        ),
                        onClick = { onInstall(selectedVersion) },
                        enabled = !installBusy && !installing,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.extensions_plugins_installed_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (installed != null) {
                    QwenActionChip(
                        text = stringResource(R.string.extensions_plugins_action_manage),
                        onClick = onManage,
                    )
                }
            }
        }
    }
}

@Composable
private fun MarketPlugins(
    state: MarketUiState,
    languageTag: String,
    onQuery: (String) -> Unit,
    onCategory: (String?) -> Unit,
    onFilter: (AppMarketFilter) -> Unit,
    onSort: (MarketSort) -> Unit,
    onSearch: () -> Unit,
    onLoadMore: () -> Unit,
    onInstall: (PluginMarketEntryDto) -> Unit,
    onManage: (String) -> Unit,
    onShowDetail: (ExtensionDetailUi) -> Unit,
    installBusy: Boolean,
    serverVersion: String?,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppMarketFilter.entries.forEach { filter ->
            QwenChip(
                label = stringResource(
                    when (filter) {
                        AppMarketFilter.ALL -> R.string.extensions_plugins_filter_all
                        AppMarketFilter.FEATURED -> R.string.extensions_plugins_filter_featured
                        AppMarketFilter.TRENDING -> R.string.extensions_plugins_filter_trending
                    },
                ),
                selected = state.pluginMarketFilter == filter,
                onClick = { onFilter(filter) },
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MarketSort.entries.forEach { sort ->
            QwenChip(
                label = stringResource(
                    when (sort) {
                        MarketSort.DOWNLOADS -> R.string.extensions_sort_downloads
                        MarketSort.UPDATED -> R.string.extensions_sort_updated
                        MarketSort.FAVORITES -> R.string.extensions_sort_favorites
                    },
                ),
                selected = state.pluginMarketSort == sort,
                onClick = { onSort(sort) },
            )
        }
    }
    QwenDropdownField(
        label = stringResource(R.string.extensions_plugins_market_category_label),
        selectedKey = state.pluginMarketCategory,
        options = pluginCategories.map { QwenDropdownOption(it.wire, stringResource(it.labelRes)) },
        onSelect = onCategory,
    )
    QwenSearchField(
        value = state.pluginQuery,
        onValueChange = onQuery,
        placeholder = stringResource(R.string.extensions_plugins_search_market),
        trailing = {
            TextButton(enabled = !state.pluginSearching, onClick = onSearch) {
                Text(
                    stringResource(
                        if (state.pluginSearching) R.string.market_action_searching else R.string.action_search,
                    ),
                )
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
    )
    when {
        state.pluginSearching && state.pluginResults.isEmpty() -> Loading()
        state.pluginError != null -> QwenLoadError(state.pluginError, onRetry = onSearch)
        state.pluginSearched && state.pluginResults.isEmpty() -> QwenEmptyState(
            stringResource(R.string.extensions_plugins_market_empty),
        )
        else -> {
            state.pluginResults.forEach { entry ->
                val installed = installedForMarketEntry(state.installedPlugins, entry)
                val detail = marketPluginDetail(entry, languageTag, installed)
                MarketEntryCard(
                    entry = entry,
                    languageTag = languageTag,
                    installedVersion = installed?.version,
                    installing = state.pluginInstall?.let {
                        it.targetId == "market:${entry.id}" &&
                            it.stage == "installing" && it.conflictSource == null
                    } == true,
                    onClick = { onShowDetail(detail) },
                    onInstall = { onInstall(entry) },
                    onManage = installed?.let { { onManage(it.id) } },
                    installEnabled = !installBusy,
                    showCategoryInMeta = false,
                    infoTags = {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MarketPluginCategoryTag(entry.localizedCategory(languageTag))
                            PluginCompatTag(entry.compatLabels, serverVersion)
                        }
                    },
                )
            }
            if (state.pluginMarketHasMore) {
                TextButton(enabled = !state.pluginSearching, onClick = onLoadMore) {
                    Text(stringResource(R.string.extensions_plugins_load_more))
                }
            }
        }
    }
}

private fun installedForMarketEntry(
    installed: List<PluginListItemDto>,
    entry: PluginMarketEntryDto,
): PluginListItemDto? {
    val slug = entry.id.trim().removePrefix("@").substringAfterLast('/')
    return installed.firstOrNull { it.installationOrigin?.resourceId == entry.id }
        ?: installed.firstOrNull { it.marketId == entry.id }
        ?: installed.firstOrNull { it.id == slug }
        ?: installed.firstOrNull { it.name.equals(entry.displayName, ignoreCase = true) }
}

private fun installedPluginDescription(
    plugin: PluginListItemDto,
    state: MarketUiState,
    languageTag: String,
): String {
    val catalog = state.catalog?.plugins.orEmpty()
        .filter { it.pluginId == plugin.id || it.id == plugin.id }
        .maxWithOrNull { a, b -> compareVersions(a.version, b.version) }
    val localized = pickLocalized(catalog?.descriptionI18n, languageTag)
    return localized?.takeIf { it.isNotBlank() } ?: plugin.description
}

@Composable
private fun installedPluginDetail(
    plugin: PluginListItemDto,
    state: MarketUiState,
    languageTag: String,
): ExtensionDetailUi = ExtensionDetailUi(
    title = plugin.name.ifBlank { plugin.id },
    subtitle = listOf(plugin.version, plugin.author, plugin.pluginType)
        .filter { it.isNotBlank() }.joinToString("，"),
    description = installedPluginDescription(plugin, state, languageTag).takeIf { it.isNotBlank() },
    facts = listOf(
        stringResource(R.string.extensions_detail_id) to plugin.id,
        stringResource(R.string.extensions_detail_version) to plugin.version,
        stringResource(R.string.extensions_detail_author) to plugin.author,
        stringResource(R.string.extensions_detail_type) to plugin.pluginType,
        stringResource(R.string.extensions_detail_status) to stringResource(
            if (plugin.enabled) R.string.extensions_plugins_status_enabled
            else R.string.extensions_plugins_status_disabled,
        ),
        stringResource(R.string.extensions_detail_source) to
            (plugin.installationOrigin?.resourceId ?: plugin.marketId).orEmpty(),
    ),
    platformUrl = buildPlatformPluginDetailUrl(plugin.installationOrigin)
        ?: buildPlatformPluginDetailUrlFromId(plugin.marketId),
    kind = ExtensionKind.PLUGIN,
    id = plugin.id,
    enabled = plugin.enabled,
)

@Composable
private fun catalogPluginDetail(
    entry: PluginCatalogEntryDto,
    languageTag: String,
    installed: PluginListItemDto?,
): ExtensionDetailUi =
    ExtensionDetailUi(
        title = entry.name.ifBlank { entry.pluginId },
        subtitle = listOf(entry.version, entry.author, entry.kind).filter { it.isNotBlank() }.joinToString("，"),
        description = entry.localizedDescription(languageTag).takeIf { it.isNotBlank() },
        facts = listOf(
            stringResource(R.string.extensions_detail_id) to entry.pluginId,
            stringResource(R.string.extensions_detail_version) to entry.version,
            stringResource(R.string.extensions_detail_author) to entry.author,
            stringResource(R.string.extensions_detail_type) to entry.kind,
        ),
        platformUrl = buildCatalogDetailUrl(entry),
        kind = installed?.let { ExtensionKind.PLUGIN },
        id = installed?.id,
        enabled = installed?.enabled,
    )

@Composable
private fun marketPluginDetail(
    entry: PluginMarketEntryDto,
    languageTag: String,
    installed: PluginListItemDto?,
): ExtensionDetailUi =
    ExtensionDetailUi(
        title = entry.displayName.ifBlank { entry.id },
        subtitle = listOf(entry.developer.ifBlank { entry.owner }, entry.version)
            .filter { it.isNotBlank() }.joinToString("，"),
        description = entry.localizedDescription(languageTag).takeIf { it.isNotBlank() },
        facts = listOf(
            stringResource(R.string.extensions_detail_version) to entry.version,
            stringResource(R.string.extensions_detail_author) to entry.developer.ifBlank { entry.owner },
            stringResource(R.string.extensions_detail_category) to entry.localizedCategory(languageTag),
            stringResource(R.string.extensions_detail_source) to entry.id,
        ),
        platformUrl = buildMarketDetailUrl(entry),
        kind = installed?.let { ExtensionKind.PLUGIN },
        id = installed?.id,
        enabled = installed?.enabled,
    )

@Composable
private fun Loading() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalArrangement = Arrangement.Center,
    ) { CircularProgressIndicator() }
}
