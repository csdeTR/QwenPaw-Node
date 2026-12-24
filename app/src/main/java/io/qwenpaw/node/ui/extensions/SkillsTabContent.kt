package io.qwenpaw.node.ui.extensions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import io.qwenpaw.node.data.model.MarketResultDto
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.market.MarketUiState

/** 技能市场的完整页签：来源筛选、搜索、详情与安装队列。 */
@Composable
internal fun SkillsTabContent(
    state: MarketUiState,
    topTabBar: @Composable () -> Unit,
    onQuery: (String) -> Unit,
    onCategory: (String?) -> Unit,
    onToggleSource: (String) -> Unit,
    onSearch: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenResult: (MarketResultDto, onOpen: (String) -> Unit, onNote: (String) -> Unit) -> Unit,
    onInstall: (MarketResultDto, SkillInstallTarget) -> Unit,
    onCancelTask: (String) -> Unit,
    onRetryTask: (String) -> Unit,
    onClearFinished: () -> Unit,
) {
    var detail by remember { mutableStateOf<MarketResultDto?>(null) }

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
        OutlinedTextField(
            value = state.query,
            onValueChange = onQuery,
            placeholder = { Text(stringResource(R.string.market_search_placeholder)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.providers.isNotEmpty()) {
            Text(
                text = stringResource(R.string.market_label_sources),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.providers.forEach { provider ->
                    FilterChip(
                        selected = !provider.available ||
                            state.selectedSources.isEmpty() ||
                            provider.key in state.selectedSources,
                        enabled = provider.available,
                        onClick = { onToggleSource(provider.key) },
                        label = { Text(provider.label) },
                    )
                }
            }
        }
        if (state.categories.isNotEmpty()) {
            Text(
                text = stringResource(R.string.market_label_categories),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = state.selectedCategory == null,
                    onClick = { onCategory(null) },
                    label = { Text(stringResource(R.string.market_category_all)) },
                )
                state.categories.forEach { category ->
                    FilterChip(
                        selected = state.selectedCategory == category.id,
                        onClick = { onCategory(category.id) },
                        label = { Text(category.label) },
                    )
                }
            }
        }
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
        state.searchError?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        state.resultErrors.forEach {
            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (state.searching && state.results.isEmpty()) {
            Text(
                text = stringResource(R.string.market_hint_searching),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.searched && state.results.isEmpty() && !state.searching) {
            Text(
                text = stringResource(R.string.market_empty_search),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.results.isNotEmpty()) {
            Text(
                text = stringResource(R.string.extensions_skills_results_count, state.results.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.results.forEachIndexed { index, result ->
                SkillResultRow(result, onClick = { detail = result })
                if (index != state.results.lastIndex) HorizontalDivider()
            }
            if (state.skillHasMore) {
                TextButton(enabled = !state.searching, onClick = onLoadMore) {
                    Text(stringResource(R.string.extensions_skills_load_more))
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
}

@Composable
private fun SkillQueueCard(
    state: MarketUiState,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onClearFinished: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
        state.skillQueue.forEach { task ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(task.label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                            append(" · ")
                            append(task.stage)
                            task.error?.let { append(" · ").append(it) }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (task.stage == "failed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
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
        }
    }
}

@Composable
private fun SkillResultRow(result: MarketResultDto, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = result.name.ifBlank { result.slug },
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            result.version?.takeIf { it.isNotBlank() }?.let {
                AssistChip(onClick = {}, label = { Text(it) })
            }
        }
        result.description?.takeIf { it.isNotBlank() }?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = result.sourceLabel ?: result.source,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SkillDetailDialog(
    result: MarketResultDto,
    onDismiss: () -> Unit,
    onInstallAgent: () -> Unit,
    onInstallPool: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(result.name.ifBlank { result.slug }) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                result.description?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    text = stringResource(
                        R.string.extensions_skills_detail_source,
                        result.sourceLabel ?: result.source,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                result.version?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = stringResource(R.string.extensions_skills_detail_version, it),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                result.author?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = stringResource(R.string.extensions_skills_detail_author, it),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onInstallAgent) {
                Text(stringResource(R.string.extensions_skills_install_agent))
            }
        },
        dismissButton = {
            TextButton(onClick = onInstallPool) {
                Text(stringResource(R.string.extensions_skills_install_pool))
            }
        },
    )
}
