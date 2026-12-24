package io.qwenpaw.node.ui.extensions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.PluginCatalogEntryDto
import io.qwenpaw.node.data.model.PluginListItemDto
import io.qwenpaw.node.data.model.PluginMarketEntryDto
import io.qwenpaw.node.localplugin.index.compareVersions
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenSegmented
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
    onSetTab: (PluginsTab) -> Unit,
    onSetViewMode: (PluginViewMode) -> Unit,
    onInstalledQuery: (String) -> Unit,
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
    onUninstall: (String) -> Unit,
    onRepair: (String) -> Unit,
    onUpdateAll: () -> Unit,
    onRefresh: () -> Unit,
    onInstallFile: () -> Unit,
    onInstallUrl: () -> Unit,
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
                onSetViewMode = onSetViewMode,
                onQuery = onInstalledQuery,
                onManage = onManage,
                onSetEnabled = onSetEnabled,
                onUninstall = onUninstall,
                onRepair = onRepair,
                onUpdateAll = onUpdateAll,
                onRefresh = onRefresh,
                onInstallFile = onInstallFile,
                onInstallUrl = onInstallUrl,
            )

            PluginsTab.OFFICIAL -> OfficialPlugins(
                state = state,
                onKindFilter = onKindFilter,
                onInstall = onInstallCatalog,
                onManage = onManage,
            )

            PluginsTab.MARKET -> MarketPlugins(
                state = state,
                onQuery = onPluginQuery,
                onCategory = onMarketCategory,
                onFilter = onMarketFilter,
                onSort = onMarketSort,
                onSearch = onSearchMarket,
                onLoadMore = onLoadMoreMarket,
                onInstall = onInstallMarket,
                onManage = onManage,
            )
        }
    }
}

@Composable
private fun InstalledPlugins(
    state: MarketUiState,
    onSetViewMode: (PluginViewMode) -> Unit,
    onQuery: (String) -> Unit,
    onManage: (String) -> Unit,
    onSetEnabled: (String, Boolean) -> Unit,
    onUninstall: (String) -> Unit,
    onRepair: (String) -> Unit,
    onUpdateAll: () -> Unit,
    onRefresh: () -> Unit,
    onInstallFile: () -> Unit,
    onInstallUrl: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = onInstallFile) { Text(stringResource(R.string.extensions_plugins_install_file)) }
        TextButton(onClick = onInstallUrl) { Text(stringResource(R.string.extensions_plugins_install_url)) }
        TextButton(onClick = onRefresh) { Text(stringResource(R.string.action_refresh)) }
    }
    OutlinedTextField(
        value = state.installedQuery,
        onValueChange = onQuery,
        placeholder = { Text(stringResource(R.string.extensions_plugins_search_installed)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = state.pluginViewMode == PluginViewMode.CARD,
            onClick = { onSetViewMode(PluginViewMode.CARD) },
            label = { Text(stringResource(R.string.extensions_plugins_view_card)) },
        )
        FilterChip(
            selected = state.pluginViewMode == PluginViewMode.LIST,
            onClick = { onSetViewMode(PluginViewMode.LIST) },
            label = { Text(stringResource(R.string.extensions_plugins_view_list)) },
        )
        if (state.catalog?.plugins.orEmpty().any { it.upgradeAvailable }) {
            TextButton(enabled = !state.updatingAll, onClick = onUpdateAll) {
                Text(stringResource(R.string.extensions_plugins_update_all))
            }
        }
    }
    val query = state.installedQuery.trim()
    val plugins = state.installedPlugins.filter {
        query.isBlank() || it.name.contains(query, ignoreCase = true) || it.id.contains(query, ignoreCase = true)
    }
    when {
        state.installedLoading && state.installedPlugins.isEmpty() -> Hint(stringResource(R.string.plugin_admin_market_loading_installed))
        state.installedError != null -> Hint(state.installedError, error = true)
        plugins.isEmpty() -> Hint(stringResource(R.string.extensions_plugins_installed_empty))
        else -> plugins.forEachIndexed { index, plugin ->
            if (state.pluginViewMode == PluginViewMode.CARD) {
                InstalledPluginCard(
                    plugin = plugin,
                    busy = state.pluginBusyId == plugin.id,
                    onManage = { onManage(plugin.id) },
                    onSetEnabled = { onSetEnabled(plugin.id, it) },
                    onUninstall = { onUninstall(plugin.id) },
                    onRepair = { onRepair(plugin.id) },
                )
            } else {
                InstalledPluginLine(
                    plugin = plugin,
                    busy = state.pluginBusyId == plugin.id,
                    onManage = { onManage(plugin.id) },
                    onSetEnabled = { onSetEnabled(plugin.id, it) },
                    onUninstall = { onUninstall(plugin.id) },
                    onRepair = { onRepair(plugin.id) },
                )
            }
            if (index != plugins.lastIndex) HorizontalDivider()
        }
    }
}

@Composable
private fun InstalledPluginCard(
    plugin: PluginListItemDto,
    busy: Boolean,
    onManage: () -> Unit,
    onSetEnabled: (Boolean) -> Unit,
    onUninstall: () -> Unit,
    onRepair: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = plugin.name.ifBlank { plugin.id },
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            AssistChip(
                onClick = {},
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
        if (plugin.description.isNotBlank()) {
            Text(
                plugin.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = stringResource(R.string.market_label_version, plugin.version),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(enabled = !busy, onClick = { onSetEnabled(!plugin.enabled) }) {
                Text(
                    stringResource(
                        if (plugin.enabled) R.string.extensions_plugins_action_disable
                        else R.string.extensions_plugins_action_enable,
                    ),
                )
            }
            TextButton(onClick = onManage) { Text(stringResource(R.string.extensions_plugins_action_manage)) }
            TextButton(enabled = !busy, onClick = onRepair) { Text(stringResource(R.string.extensions_plugins_action_repair)) }
            TextButton(enabled = !busy, onClick = onUninstall) { Text(stringResource(R.string.extensions_plugins_action_uninstall)) }
        }
    }
}

@Composable
private fun InstalledPluginLine(
    plugin: PluginListItemDto,
    busy: Boolean,
    onManage: () -> Unit,
    onSetEnabled: (Boolean) -> Unit,
    onUninstall: () -> Unit,
    onRepair: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(plugin.name.ifBlank { plugin.id }, style = MaterialTheme.typography.bodyMedium)
            Text(
                plugin.version,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(enabled = !busy, onClick = { onSetEnabled(!plugin.enabled) }) {
            Text(
                stringResource(
                    if (plugin.enabled) R.string.extensions_plugins_action_disable
                    else R.string.extensions_plugins_action_enable,
                ),
            )
        }
        TextButton(onClick = onManage) { Text(stringResource(R.string.extensions_plugins_action_manage)) }
        TextButton(onClick = onUninstall) { Text(stringResource(R.string.extensions_plugins_action_uninstall)) }
        TextButton(onClick = onRepair) { Text(stringResource(R.string.extensions_plugins_action_repair)) }
    }
}

@Composable
private fun OfficialPlugins(
    state: MarketUiState,
    onKindFilter: (String?) -> Unit,
    onInstall: (PluginCatalogEntryDto) -> Unit,
    onManage: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val entries = state.catalog?.plugins.orEmpty().filter { entry ->
        (state.pluginKindFilter == null || entry.kind == state.pluginKindFilter) &&
            (query.isBlank() || entry.name.contains(query, ignoreCase = true) || entry.pluginId.contains(query, ignoreCase = true))
    }
    val kinds = state.catalog?.plugins.orEmpty().map { it.kind }.filter { it.isNotBlank() }.distinct()
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text(stringResource(R.string.extensions_plugins_search_official)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    if (kinds.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = state.pluginKindFilter == null,
                onClick = { onKindFilter(null) },
                label = { Text(stringResource(R.string.extensions_plugins_kind_all)) },
            )
            kinds.forEach { kind ->
                FilterChip(
                    selected = state.pluginKindFilter == kind,
                    onClick = { onKindFilter(kind) },
                    label = { Text(kind) },
                )
            }
        }
    }
    when {
        state.catalogLoading && state.catalog == null -> Hint(stringResource(R.string.market_loading_catalog))
        state.catalogError != null -> Hint(state.catalogError, error = true)
        entries.isEmpty() -> Hint(stringResource(R.string.extensions_plugins_official_empty))
        else -> entries.groupBy { it.pluginId }.forEach { (pluginId, versions) ->
            OfficialPluginGroup(
                versions = versions.sortedWith { a, b -> compareVersions(b.version, a.version) },
                onInstall = onInstall,
                onManage = { onManage(pluginId) },
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun OfficialPluginGroup(
    versions: List<PluginCatalogEntryDto>,
    onInstall: (PluginCatalogEntryDto) -> Unit,
    onManage: () -> Unit,
) {
    val primary = versions.firstOrNull() ?: return
    val installed = versions.firstOrNull { it.installed }
    var selectedVersion by remember(versions) {
        mutableStateOf(versions.firstOrNull { it.upgradeAvailable } ?: versions.first())
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(primary.name.ifBlank { primary.pluginId }, style = MaterialTheme.typography.bodyLarge)
        if (primary.description.isNotBlank()) {
            Text(
                primary.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = buildString {
                append(primary.author)
                if (primary.kind.isNotBlank()) append(" · ").append(primary.kind)
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            versions.forEach { version ->
                FilterChip(
                    selected = selectedVersion.id == version.id,
                    onClick = { selectedVersion = version },
                    label = { Text(version.version) },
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
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val canInstall = installed == null || compareVersions(selectedVersion.version, installed.version) > 0
            if (canInstall) {
                TextButton(onClick = { onInstall(selectedVersion) }) {
                    Text(
                        stringResource(
                            if (installed == null) R.string.extensions_plugins_install else R.string.extensions_plugins_update,
                        ),
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.extensions_plugins_installed_badge),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (installed != null) {
                TextButton(onClick = onManage) { Text(stringResource(R.string.extensions_plugins_action_manage)) }
            }
        }
    }
}

@Composable
private fun MarketPlugins(
    state: MarketUiState,
    onQuery: (String) -> Unit,
    onCategory: (String?) -> Unit,
    onFilter: (AppMarketFilter) -> Unit,
    onSort: (MarketSort) -> Unit,
    onSearch: () -> Unit,
    onLoadMore: () -> Unit,
    onInstall: (PluginMarketEntryDto) -> Unit,
    onManage: (String) -> Unit,
) {
    OutlinedTextField(
        value = state.pluginQuery,
        onValueChange = onQuery,
        placeholder = { Text(stringResource(R.string.extensions_plugins_search_market)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        modifier = Modifier.fillMaxWidth(),
    )
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = state.pluginMarketCategory == null,
            onClick = { onCategory(null) },
            label = { Text(stringResource(R.string.extensions_plugins_market_category_all)) },
        )
        pluginCategories.filter { it.wire != null }.forEach { option ->
            FilterChip(
                selected = state.pluginMarketCategory == option.wire,
                onClick = { onCategory(option.wire) },
                label = { Text(stringResource(option.labelRes)) },
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AppMarketFilter.entries.forEach { filter ->
            FilterChip(
                selected = state.pluginMarketFilter == filter,
                onClick = { onFilter(filter) },
                label = {
                    Text(
                        stringResource(
                            when (filter) {
                                AppMarketFilter.ALL -> R.string.extensions_plugins_filter_all
                                AppMarketFilter.FEATURED -> R.string.extensions_plugins_filter_featured
                                AppMarketFilter.TRENDING -> R.string.extensions_plugins_filter_trending
                            },
                        ),
                    )
                },
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MarketSort.entries.forEach { sort ->
            FilterChip(
                selected = state.pluginMarketSort == sort,
                onClick = { onSort(sort) },
                label = {
                    Text(
                        stringResource(
                            when (sort) {
                                MarketSort.DOWNLOADS -> R.string.extensions_sort_downloads
                                MarketSort.UPDATED -> R.string.extensions_sort_updated
                                MarketSort.FAVORITES -> R.string.extensions_sort_favorites
                            },
                        ),
                    )
                },
            )
        }
    }
    TextButton(enabled = !state.pluginSearching, onClick = onSearch) {
        Text(
            stringResource(
                if (state.pluginSearching) R.string.market_action_searching else R.string.action_search,
            ),
        )
    }
    state.pluginError?.let { Hint(it, error = true) }
    when {
        state.pluginSearching && state.pluginResults.isEmpty() -> Hint(stringResource(R.string.market_loading_online_plugins))
        state.pluginSearched && state.pluginResults.isEmpty() -> Hint(stringResource(R.string.extensions_plugins_market_empty))
        else -> state.pluginResults.forEachIndexed { index, entry ->
            val installed = state.installedPlugins.firstOrNull { it.name == entry.displayName }
            MarketPluginRow(entry = entry, installedVersion = installed?.version, onInstall = { onInstall(entry) }, onManage = { installed?.let { onManage(it.id) } })
            if (index != state.pluginResults.lastIndex) HorizontalDivider()
        }
    }
    if (state.pluginMarketHasMore) {
        TextButton(enabled = !state.pluginSearching, onClick = onLoadMore) {
            Text(stringResource(R.string.extensions_plugins_load_more))
        }
    }
}

@Composable
private fun MarketPluginRow(
    entry: PluginMarketEntryDto,
    installedVersion: String?,
    onInstall: () -> Unit,
    onManage: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(entry.displayName.ifBlank { entry.id }, style = MaterialTheme.typography.bodyLarge)
        entry.description()?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = "${entry.developer.ifBlank { entry.owner }} · ${entry.version}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (installedVersion == null || compareVersions(entry.version, installedVersion) > 0) {
                TextButton(onClick = onInstall) {
                    Text(
                        stringResource(
                            if (installedVersion == null) R.string.extensions_plugins_install else R.string.extensions_plugins_update,
                        ),
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.extensions_plugins_installed_badge),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (installedVersion != null) {
                TextButton(onClick = onManage) { Text(stringResource(R.string.extensions_plugins_action_manage)) }
            }
        }
    }
}

private fun PluginMarketEntryDto.description(): String? =
    locales?.get("zh")?.description?.takeIf { it.isNotBlank() }
        ?: locales?.get("en")?.description?.takeIf { it.isNotBlank() }

@Composable
private fun Hint(text: String, error: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
