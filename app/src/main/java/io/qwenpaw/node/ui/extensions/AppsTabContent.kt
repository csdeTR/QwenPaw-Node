package io.qwenpaw.node.ui.extensions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import io.qwenpaw.node.data.market.buildMarketDetailUrl
import io.qwenpaw.node.data.market.buildPlatformPluginDetailUrl
import io.qwenpaw.node.data.model.PawAppDto
import io.qwenpaw.node.data.model.PluginMarketEntryDto
import io.qwenpaw.node.data.model.localizedCategory
import io.qwenpaw.node.data.model.localizedDescription
import io.qwenpaw.node.localplugin.index.compareVersions
import io.qwenpaw.node.ui.apps.AppCenterUiState
import io.qwenpaw.node.ui.design.QwenActionChip
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenChip
import io.qwenpaw.node.ui.design.QwenDropdownField
import io.qwenpaw.node.ui.design.QwenDropdownOption
import io.qwenpaw.node.ui.design.QwenEmptyState
import io.qwenpaw.node.ui.design.QwenLoadError
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSearchField
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenSegmented

@Composable
internal fun AppsTabContent(
    state: AppCenterUiState,
    topTabBar: @Composable () -> Unit,
    languageTag: String,
    onShowDetail: (ExtensionDetailUi) -> Unit,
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
    installBusy: Boolean = false,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
) {
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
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
                QwenSegment(AppsTab.INSTALLED.name, stringResource(R.string.extensions_apps_tab_installed)),
                QwenSegment(AppsTab.OFFICIAL.name, stringResource(R.string.extensions_apps_tab_official)),
                QwenSegment(AppsTab.MARKET.name, stringResource(R.string.extensions_apps_tab_market)),
            ),
            selected = state.tab.name,
            onSelect = { key -> AppsTab.entries.firstOrNull { it.name == key }?.let(onSetTab) },
        )

        when (state.tab) {
            AppsTab.INSTALLED -> InstalledApps(
                state = state,
                languageTag = languageTag,
                onQuery = onQuery,
                onCategory = onCategory,
                onOpen = onOpen,
                onRequestUninstall = onRequestUninstall,
                onShowDetail = onShowDetail,
            )
            AppsTab.OFFICIAL -> OfficialApps(
                state = state,
                languageTag = languageTag,
                onQuery = onQuery,
                onSearch = onSearchOfficial,
                onRequestInstall = onRequestInstall,
                onShowDetail = onShowDetail,
                installBusy = installBusy,
            )
            AppsTab.MARKET -> MarketApps(
                state = state,
                languageTag = languageTag,
                onQuery = onQuery,
                onSearch = onSearchMarket,
                onFilter = onMarketFilter,
                onSort = onMarketSort,
                onLoadMore = onLoadMore,
                onRequestInstall = onRequestInstall,
                onShowDetail = onShowDetail,
                installBusy = installBusy,
            )
        }
    }
    }
}

@Composable
private fun InstalledApps(
    state: AppCenterUiState,
    languageTag: String,
    onQuery: (String) -> Unit,
    onCategory: (String?) -> Unit,
    onOpen: (String) -> Unit,
    onRequestUninstall: (String) -> Unit,
    onShowDetail: (ExtensionDetailUi) -> Unit,
) {
    QwenSearchField(
        value = state.query,
        onValueChange = onQuery,
        placeholder = stringResource(R.string.extensions_apps_search_installed),
    )
    val categories = state.apps.map { it.category }.filter { it.isNotBlank() }.distinct()
    if (categories.isNotEmpty()) {
        QwenDropdownField(
            label = stringResource(R.string.extensions_apps_category_label),
            selectedKey = state.category,
            options = listOf(QwenDropdownOption(null, stringResource(R.string.extensions_app_category_all))) +
                categories.map { QwenDropdownOption(it, it) },
            onSelect = onCategory,
        )
    }
    when {
        state.loading && !state.loaded -> Loading()
        state.error != null -> QwenLoadError(state.error, onRetry = {})
        state.loaded && filteredApps(state, languageTag).isEmpty() -> QwenEmptyState(
            stringResource(R.string.extensions_apps_empty_installed),
        )
        else -> filteredApps(state, languageTag).forEach { app ->
            val detail = appDetailUi(app, languageTag)
            AppCard(
                app = app,
                languageTag = languageTag,
                onOpen = { onOpen(app.id) },
                onUninstall = { onRequestUninstall(app.id) },
                onClick = { onShowDetail(detail) },
            )
        }
    }
}

private fun filteredApps(state: AppCenterUiState, languageTag: String): List<PawAppDto> {
    val query = state.query.trim()
    return state.apps.filter { app ->
        (state.category == null || app.category == state.category) &&
            (query.isEmpty() || app.name.contains(query, true) || app.id.contains(query, true) ||
                app.localizedDescription(languageTag).contains(query, true))
    }
}

@Composable
private fun AppCard(
    app: PawAppDto,
    languageTag: String,
    onOpen: () -> Unit,
    onUninstall: () -> Unit,
    onClick: () -> Unit,
) {
    QwenCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    app.name.ifBlank { app.id },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    listOf(app.version, app.author, app.category).filter { it.isNotBlank() }.joinToString("，"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                app.localizedDescription(languageTag).takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.End,
            ) {
                QwenActionChip(
                    text = stringResource(R.string.extensions_app_open),
                    onClick = onOpen,
                )
                QwenActionChip(
                    text = stringResource(R.string.extensions_app_uninstall),
                    danger = true,
                    onClick = onUninstall,
                )
            }
        }
    }
}

@Composable
private fun OfficialApps(
    state: AppCenterUiState,
    languageTag: String,
    onQuery: (String) -> Unit,
    onSearch: () -> Unit,
    onRequestInstall: (PluginMarketEntryDto) -> Unit,
    onShowDetail: (ExtensionDetailUi) -> Unit,
    installBusy: Boolean,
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
        state.officialError != null -> QwenLoadError(state.officialError, onRetry = onSearch)
        state.officialLoaded && state.officialApps.isEmpty() -> QwenEmptyState(
            stringResource(R.string.extensions_apps_empty_official),
        )
        else -> state.officialApps.forEach { entry ->
            val installed = installedApp(state.apps, entry)
            val detail = marketEntryDetail(entry, languageTag, installed)
            MarketEntryCard(
                entry = entry,
                languageTag = languageTag,
                installedVersion = installed?.version,
                installing = state.installingId == entry.id,
                onClick = { onShowDetail(detail) },
                onInstall = { onRequestInstall(entry) },
                installEnabled = !installBusy,
            )
        }
    }
}

@Composable
private fun MarketApps(
    state: AppCenterUiState,
    languageTag: String,
    onQuery: (String) -> Unit,
    onSearch: () -> Unit,
    onFilter: (AppMarketFilter) -> Unit,
    onSort: (MarketSort) -> Unit,
    onLoadMore: () -> Unit,
    onRequestInstall: (PluginMarketEntryDto) -> Unit,
    onShowDetail: (ExtensionDetailUi) -> Unit,
    installBusy: Boolean,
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
        state.marketError != null -> QwenLoadError(state.marketError, onRetry = onSearch)
        state.marketLoaded && state.marketApps.isEmpty() -> QwenEmptyState(
            stringResource(R.string.extensions_apps_empty_market),
        )
        else -> {
            state.marketApps.forEach { entry ->
                val installed = installedApp(state.apps, entry)
                val detail = marketEntryDetail(entry, languageTag, installed)
                MarketEntryCard(
                    entry = entry,
                    languageTag = languageTag,
                    installedVersion = installed?.version,
                    installing = state.installingId == entry.id,
                    onClick = { onShowDetail(detail) },
                    onInstall = { onRequestInstall(entry) },
                    installEnabled = !installBusy,
                )
            }
            if (state.marketHasMore) {
                TextButton(onClick = onLoadMore) { Text(stringResource(R.string.extensions_load_more)) }
            }
        }
    }
}

private fun installedApp(installed: List<PawAppDto>, entry: PluginMarketEntryDto): PawAppDto? {
    val normalized = entry.id.trim().removePrefix("@").substringAfterLast('/')
    return installed.firstOrNull { it.installationOrigin?.resourceId == entry.id }
        ?: installed.firstOrNull { it.id == normalized }
        ?: installed.firstOrNull {
            compareVersions(entry.version, it.version) >= 0 && it.name == entry.displayName
        }
}

@Composable
private fun appDetailUi(app: PawAppDto, languageTag: String): ExtensionDetailUi = ExtensionDetailUi(
    title = app.name.ifBlank { app.id },
    subtitle = listOf(app.version, app.author, app.category).filter { it.isNotBlank() }.joinToString("，"),
    description = app.localizedDescription(languageTag).takeIf { it.isNotBlank() },
    facts = listOf(
        stringResource(R.string.extensions_detail_id) to app.id,
        stringResource(R.string.extensions_detail_version) to app.version,
        stringResource(R.string.extensions_detail_author) to app.author,
        stringResource(R.string.extensions_detail_category) to app.category,
        stringResource(R.string.extensions_detail_source) to (app.installationOrigin?.resourceId.orEmpty()),
    ),
    platformUrl = buildPlatformPluginDetailUrl(app.installationOrigin),
    kind = ExtensionKind.APP,
    id = app.id,
)

@Composable
private fun marketEntryDetail(
    entry: PluginMarketEntryDto,
    languageTag: String,
    installed: PawAppDto?,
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
        kind = installed?.let { ExtensionKind.APP },
        id = installed?.id,
    )

@Composable
private fun Loading() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalArrangement = Arrangement.Center,
    ) { CircularProgressIndicator() }
}
