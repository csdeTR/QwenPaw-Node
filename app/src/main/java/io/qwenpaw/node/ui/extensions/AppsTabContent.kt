package io.qwenpaw.node.ui.extensions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.PawAppDto
import io.qwenpaw.node.data.model.PluginMarketEntryDto
import io.qwenpaw.node.localplugin.index.compareVersions
import io.qwenpaw.node.ui.apps.AppCenterUiState
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenChip
import io.qwenpaw.node.ui.design.QwenEmptyState
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSearchField
import io.qwenpaw.node.ui.design.QwenSegmented
import io.qwenpaw.node.ui.design.QwenSegment

@Composable
internal fun AppsTabContent(
    state: AppCenterUiState,
    topTabBar: @Composable () -> Unit,
    onSetTab: (AppsTab) -> Unit,
    onQuery: (String) -> Unit,
    onSearchOfficial: () -> Unit,
    onSearchMarket: () -> Unit,
    onCategory: (String?) -> Unit,
    onMarketFilter: (AppMarketFilter) -> Unit,
    onMarketSort: (MarketSort) -> Unit,
    onLoadMore: () -> Unit,
    onOpen: (String) -> Unit,
    onRequestInstall: (PluginMarketEntryDto) -> Unit,
    onRequestUninstall: (String) -> Unit,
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
                QwenSegment(AppsTab.INSTALLED.name, stringResource(R.string.extensions_apps_tab_installed)),
                QwenSegment(AppsTab.OFFICIAL.name, stringResource(R.string.extensions_apps_tab_official)),
                QwenSegment(AppsTab.MARKET.name, stringResource(R.string.extensions_apps_tab_market)),
            ),
            selected = state.tab.name,
            onSelect = { key -> AppsTab.entries.firstOrNull { it.name == key }?.let(onSetTab) },
        )

        when (state.tab) {
            AppsTab.INSTALLED -> InstalledApps(state, onQuery, onCategory, onOpen, onRequestUninstall)
            AppsTab.OFFICIAL -> OfficialApps(state, onQuery, onSearchOfficial, onRequestInstall)
            AppsTab.MARKET -> MarketApps(
                state = state,
                onQuery = onQuery,
                onSearch = onSearchMarket,
                onFilter = onMarketFilter,
                onSort = onMarketSort,
                onLoadMore = onLoadMore,
                onRequestInstall = onRequestInstall,
            )
        }
    }
}

@Composable
private fun InstalledApps(
    state: AppCenterUiState,
    onQuery: (String) -> Unit,
    onCategory: (String?) -> Unit,
    onOpen: (String) -> Unit,
    onRequestUninstall: (String) -> Unit,
) {
    QwenSearchField(
        value = state.query,
        onValueChange = onQuery,
        placeholder = stringResource(R.string.extensions_apps_search_installed),
    )
    val categories = state.apps.map { it.category }.filter { it.isNotBlank() }.distinct()
    if (categories.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QwenChip(
                label = stringResource(R.string.extensions_app_category_all),
                selected = state.category == null,
                onClick = { onCategory(null) },
            )
            categories.forEach { category ->
                QwenChip(
                    label = category,
                    selected = state.category == category,
                    onClick = { onCategory(category) },
                )
            }
        }
    }
    when {
        state.loading && !state.loaded -> Loading()
        state.error != null -> Text(
            text = state.error,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
        state.loaded && filteredApps(state).isEmpty() -> QwenEmptyState(
            stringResource(R.string.extensions_apps_empty_installed),
        )
        else -> filteredApps(state).forEach { app ->
            AppCard(app, onOpen = { onOpen(app.id) }, onUninstall = { onRequestUninstall(app.id) })
        }
    }
}

private fun filteredApps(state: AppCenterUiState): List<PawAppDto> {
    val query = state.query.trim()
    return state.apps.filter { app ->
        (state.category == null || app.category == state.category) &&
            (query.isEmpty() || app.name.contains(query, true) || app.id.contains(query, true) ||
                app.description.contains(query, true))
    }
}

@Composable
private fun AppCard(app: PawAppDto, onOpen: () -> Unit, onUninstall: () -> Unit) {
    QwenCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(app.name.ifBlank { app.id }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    listOf(app.version, app.author, app.category).filter { it.isNotBlank() }.joinToString("，"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                app.description.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
            TextButton(onClick = onOpen) { Text(stringResource(R.string.extensions_app_open)) }
            TextButton(onClick = onUninstall) { Text(stringResource(R.string.extensions_app_uninstall)) }
        }
    }
}

@Composable
private fun OfficialApps(
    state: AppCenterUiState,
    onQuery: (String) -> Unit,
    onSearch: () -> Unit,
    onRequestInstall: (PluginMarketEntryDto) -> Unit,
) {
    QwenSearchField(
        value = state.query,
        onValueChange = onQuery,
        placeholder = stringResource(R.string.extensions_apps_search_official),
        trailing = {
            TextButton(onClick = onSearch) { Text(stringResource(R.string.action_search)) }
        },
    )
    when {
        state.officialLoading -> Loading()
        state.officialError != null -> Text(
            text = state.officialError,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
        state.officialLoaded && state.officialApps.isEmpty() -> QwenEmptyState(
            stringResource(R.string.extensions_apps_empty_official),
        )
        else -> state.officialApps.forEach { entry ->
            MarketAppCard(entry, state.apps, state.installingId, onRequestInstall)
        }
    }
}

@Composable
private fun MarketApps(
    state: AppCenterUiState,
    onQuery: (String) -> Unit,
    onSearch: () -> Unit,
    onFilter: (AppMarketFilter) -> Unit,
    onSort: (MarketSort) -> Unit,
    onLoadMore: () -> Unit,
    onRequestInstall: (PluginMarketEntryDto) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppMarketFilter.entries.forEach { filter ->
            QwenChip(
                label = stringResource(
                    when (filter) {
                        AppMarketFilter.ALL -> R.string.extensions_apps_filter_all
                        AppMarketFilter.FEATURED -> R.string.extensions_apps_filter_featured
                        AppMarketFilter.TRENDING -> R.string.extensions_apps_filter_trending
                    },
                ),
                selected = state.marketFilter == filter,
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
                selected = state.marketSort == sort,
                onClick = { onSort(sort) },
            )
        }
    }
    QwenSearchField(
        value = state.query,
        onValueChange = onQuery,
        placeholder = stringResource(R.string.extensions_apps_search_market),
        trailing = {
            TextButton(onClick = onSearch) { Text(stringResource(R.string.action_search)) }
        },
    )
    when {
        state.marketLoading && state.marketApps.isEmpty() -> Loading()
        state.marketError != null -> Text(
            text = state.marketError,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
        state.marketLoaded && state.marketApps.isEmpty() -> QwenEmptyState(
            stringResource(R.string.extensions_apps_empty_market),
        )
        else -> {
            state.marketApps.forEach { entry ->
                MarketAppCard(entry, state.apps, state.installingId, onRequestInstall)
            }
            if (state.marketHasMore) {
                TextButton(onClick = onLoadMore) { Text(stringResource(R.string.extensions_load_more)) }
            }
        }
    }
}

@Composable
private fun MarketAppCard(
    entry: PluginMarketEntryDto,
    installed: List<PawAppDto>,
    installingId: String?,
    onRequestInstall: (PluginMarketEntryDto) -> Unit,
) {
    val installedVersion = installed.firstOrNull { it.id == entry.id }?.version
    val action = when {
        installedVersion == null -> R.string.extensions_app_install
        compareVersions(entry.version, installedVersion) > 0 -> R.string.extensions_app_update
        else -> R.string.extensions_app_installed
    }
    val enabled = action != R.string.extensions_app_installed && installingId != entry.id
    QwenCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    entry.displayName.ifBlank { entry.id },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    listOf(entry.developer, entry.version, entry.locales?.get("zh")?.category)
                        .filter { !it.isNullOrBlank() }.joinToString("，"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                entry.locales?.get("zh")?.description?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
            if (installingId == entry.id) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            TextButton(enabled = enabled, onClick = { onRequestInstall(entry) }) {
                Text(stringResource(action))
            }
        }
    }
}

@Composable
private fun Loading() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalArrangement = Arrangement.Center,
    ) { CircularProgressIndicator() }
}
