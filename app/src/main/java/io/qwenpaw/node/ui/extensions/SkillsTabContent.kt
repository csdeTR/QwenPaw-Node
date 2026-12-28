package io.qwenpaw.node.ui.extensions

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.MarketProviderDto
import io.qwenpaw.node.data.model.MarketResultDto
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenDialog
import io.qwenpaw.node.ui.design.QwenDivider
import io.qwenpaw.node.ui.design.QwenDropdownField
import io.qwenpaw.node.ui.design.QwenDropdownOption
import io.qwenpaw.node.ui.design.QwenEmptyState
import io.qwenpaw.node.ui.design.QwenLoadError
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSearchField
import io.qwenpaw.node.ui.market.MarketUiState

/** 技能市场的完整页签：来源筛选、搜索、详情与安装队列。 */
@Composable
internal fun SkillsTabContent(
    state: MarketUiState,
    topTabBar: @Composable () -> Unit,
    onQuery: (String) -> Unit,
    onCategory: (String?) -> Unit,
    onSetSources: (Set<String>) -> Unit,
    onSearch: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenResult: (MarketResultDto, onOpen: (String) -> Unit, onNote: (String) -> Unit) -> Unit,
    onInstall: (MarketResultDto, SkillInstallTarget) -> Unit,
    onCancelTask: (String) -> Unit,
    onRetryTask: (String) -> Unit,
    onClearFinished: () -> Unit,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
) {
    var detail by remember { mutableStateOf<MarketResultDto?>(null) }
    var sourcesDialog by remember { mutableStateOf(false) }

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
        if (state.skillQueue.isNotEmpty()) {
            SkillQueueCard(
                state = state,
                onCancel = onCancelTask,
                onRetry = onRetryTask,
                onClearFinished = onClearFinished,
            )
        }
        if (state.providers.isNotEmpty()) {
            QwenCard(onClick = { sourcesDialog = true }) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.market_label_sources),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = sourceSummary(state),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(onClick = { sourcesDialog = true }) {
                        Text(stringResource(R.string.extensions_skills_sources_change))
                    }
                }
            }
        }
        QwenSearchField(
            value = state.query,
            onValueChange = onQuery,
            placeholder = stringResource(R.string.extensions_skills_search),
            trailing = {
                TextButton(
                    enabled = !state.searching && state.searchableProviders.isNotEmpty(),
                    onClick = onSearch,
                ) {
                    Text(
                        stringResource(
                            if (state.searching) R.string.market_action_searching else R.string.action_search,
                        ),
                    )
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        )
        if (state.categories.isNotEmpty()) {
            QwenDropdownField(
                label = stringResource(R.string.market_label_categories),
                selectedKey = state.selectedCategory,
                options = listOf(QwenDropdownOption(null, stringResource(R.string.market_category_all))) +
                    state.categories.map { QwenDropdownOption(it.id, it.label) },
                onSelect = onCategory,
            )
        }
        state.searchError?.let {
            QwenLoadError(it, onRetry = onSearch)
        }
        state.resultErrors.forEach {
            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when {
            state.searching && state.results.isEmpty() -> Text(
                text = stringResource(R.string.market_hint_searching),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.searched && state.results.isEmpty() -> QwenEmptyState(
                stringResource(R.string.market_empty_search),
            )
            else -> {
                if (state.results.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.extensions_skills_results_count, state.results.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    state.results.forEach { result ->
                        SkillResultCard(result = result, onClick = { detail = result })
                    }
                    if (state.skillHasMore) {
                        TextButton(enabled = !state.searching, onClick = onLoadMore) {
                            Text(stringResource(R.string.extensions_skills_load_more))
                        }
                    }
                }
            }
        }
    }
    }

    detail?.let { result ->
        SkillDetailDialog(
            result = result,
            onDismiss = { detail = null },
            onInstallAgent = {
                detail = null
                onInstall(result, SkillInstallTarget.AGENT)
            },
            onInstallPool = {
                detail = null
                onInstall(result, SkillInstallTarget.POOL)
            },
        )
    }

    if (sourcesDialog) {
        SkillSourcesDialog(
            providers = state.providers,
            selectedSources = state.selectedSources,
            onDismiss = { sourcesDialog = false },
            onConfirm = { selected ->
                val allSelected = selected.size == state.providers.count { it.available }
                onSetSources(if (allSelected) emptySet() else selected)
                sourcesDialog = false
            },
        )
    }
}

@Composable
private fun sourceSummary(state: MarketUiState): String {
    val available = state.providers.filter { it.available }
    val chosen = if (state.selectedSources.isEmpty()) available else available.filter { it.key in state.selectedSources }
    if (chosen.isEmpty()) return stringResource(R.string.extensions_skills_sources_none)
    if (state.selectedSources.isEmpty()) {
        return stringResource(R.string.extensions_skills_sources_all)
    }
    return chosen.joinToString("，") { it.label }
}

@Composable
private fun SkillSourcesDialog(
    providers: List<MarketProviderDto>,
    selectedSources: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
) {
    val available = providers.filter { it.available }
    val initial = if (selectedSources.isEmpty()) {
        available.map { it.key }.toSet()
    } else {
        selectedSources.filter { key -> available.any { it.key == key } }.toSet()
    }
    var selected by remember(providers, selectedSources) { mutableStateOf(initial) }
    QwenDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.extensions_skills_sources_title),
        subtitle = stringResource(R.string.extensions_skills_sources_required),
        maxHeight = 520.dp,
        scrollable = true,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
                TextButton(
                    enabled = selected.isNotEmpty(),
                    onClick = { onConfirm(selected) },
                ) { Text(stringResource(R.string.action_done)) }
            }
        },
    ) {
        providers.forEach { provider ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = provider.available) {
                        selected = if (provider.key in selected) {
                            selected - provider.key
                        } else {
                            selected + provider.key
                        }
                    }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = provider.key in selected,
                    enabled = provider.available,
                    onCheckedChange = { checked ->
                        selected = if (checked) selected + provider.key else selected - provider.key
                    },
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = provider.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (provider.available) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!provider.available) {
                        Text(
                            text = stringResource(R.string.extensions_skills_sources_unavailable),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SkillQueueCard(
    state: MarketUiState,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onClearFinished: () -> Unit,
) {
    QwenCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.extensions_skills_queue_title),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onClearFinished) {
                    Text(stringResource(R.string.extensions_skills_queue_clear))
                }
            }
            state.skillQueue.forEachIndexed { index, task ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            task.label,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = buildString {
                                append(
                                    stringResource(
                                        if (task.target == SkillInstallTarget.POOL) {
                                            R.string.extensions_skills_queue_target_pool
                                        } else {
                                            R.string.extensions_skills_queue_target_agent
                                        },
                                    ),
                                )
                                append("，")
                                append(task.stage)
                                task.error?.let { append("，").append(it) }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (task.stage == "failed") MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (task.busy) {
                        TextButton(onClick = { onCancel(task.id) }) {
                            Text(stringResource(R.string.extensions_skills_queue_cancel))
                        }
                    } else if (task.stage == "failed") {
                        TextButton(onClick = { onRetry(task.id) }) {
                            Text(stringResource(R.string.extensions_skills_queue_retry))
                        }
                    }
                }
                if (index != state.skillQueue.lastIndex) QwenDivider()
            }
        }
    }
}

@Composable
private fun SkillResultCard(result: MarketResultDto, onClick: () -> Unit) {
    QwenCard(onClick = onClick) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = result.name.ifBlank { result.slug },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(
                    result.version?.takeIf { it.isNotBlank() },
                    result.author?.takeIf { it.isNotBlank() },
                    result.sourceLabel ?: result.source,
                ).joinToString("，"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            result.description?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SkillDetailDialog(
    result: MarketResultDto,
    onDismiss: () -> Unit,
    onInstallAgent: () -> Unit,
    onInstallPool: () -> Unit,
) {
    QwenDialog(
        onDismissRequest = onDismiss,
        title = result.name.ifBlank { result.slug },
        subtitle = listOfNotNull(result.version?.takeIf { it.isNotBlank() }, result.author?.takeIf { it.isNotBlank() })
            .joinToString("，").takeIf { it.isNotBlank() },
        maxHeight = 520.dp,
        scrollable = true,
        footer = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onInstallAgent,
                ) { Text(stringResource(R.string.extensions_skills_install_agent)) }
                TextButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onInstallPool,
                ) { Text(stringResource(R.string.extensions_skills_install_pool)) }
            }
        },
    ) {
        result.description?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium)
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SkillFact(
                stringResource(R.string.extensions_detail_source),
                result.sourceLabel?.takeIf { it.isNotBlank() } ?: result.source,
            )
            result.version?.takeIf { it.isNotBlank() }?.let {
                SkillFact(stringResource(R.string.extensions_detail_version), it)
            }
            result.author?.takeIf { it.isNotBlank() }?.let {
                SkillFact(stringResource(R.string.extensions_detail_author), it)
            }
        }
    }
}

@Composable
private fun SkillFact(label: String, value: String) {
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
