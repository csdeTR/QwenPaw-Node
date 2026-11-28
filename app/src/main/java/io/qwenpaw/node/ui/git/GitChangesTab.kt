package io.qwenpaw.node.ui.git

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.GitChangeDto
import io.qwenpaw.node.ui.design.QwenActionSheet
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenDivider
import io.qwenpaw.node.ui.design.QwenSheetAction
import io.qwenpaw.node.ui.design.QwenTextAction
import io.qwenpaw.node.ui.theme.QwenIcons

@Composable
internal fun GitChangesTab(
    state: GitUiState,
    actions: GitActions,
    listState: LazyListState,
) {
    var actionChange by remember { mutableStateOf<GitChangeDto?>(null) }
    val stagedTitle = stringResource(R.string.git_section_staged)
    val unstagedTitle = stringResource(R.string.git_section_unstaged)
    val untrackedTitle = stringResource(R.string.git_section_untracked)
    val totalChanges = state.status?.changes?.size ?: 0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(key = "tabs") {
            GitTabs(
                tab = GitTab.CHANGES,
                changesCount = totalChanges,
                onSelect = actions.selectTab,
            )
        }
        val ahead = state.status?.ahead ?: 0
        val behind = state.status?.behind ?: 0
        if (ahead > 0 || behind > 0) {
            item(key = "ahead-behind") {
                Text(
                    text = stringResource(R.string.git_ahead_behind, ahead, behind),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }

        if (totalChanges == 0) {
            item(key = "empty") { GitChangesEmpty() }
        } else {
            gitSection(
                title = stagedTitle,
                changes = state.staged,
                staged = true,
                busy = state.busy,
                onToggleAll = actions.unstage,
                onShowDiff = actions.showDiff,
                onMore = { actionChange = it },
            )
            gitSection(
                title = unstagedTitle,
                changes = state.unstaged,
                staged = false,
                busy = state.busy,
                onToggleAll = actions.stage,
                onShowDiff = actions.showDiff,
                onMore = { actionChange = it },
            )
            gitSection(
                title = untrackedTitle,
                changes = state.untracked,
                staged = false,
                busy = state.busy,
                onToggleAll = actions.stage,
                onShowDiff = actions.showDiff,
                onMore = { actionChange = it },
            )
            if (state.unstaged.isNotEmpty() || state.untracked.isNotEmpty()) {
                item(key = "discard-all") {
                    Text(
                        text = stringResource(R.string.git_discard_all_action),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !state.busy) {
                                actions.requestDiscard(
                                    (state.unstaged + state.untracked)
                                        .map { it.path }
                                        .distinct(),
                                )
                            }
                            .padding(vertical = 12.dp),
                    )
                }
            }
        }
        item(key = "bottom-space") { Spacer(Modifier.height(4.dp)) }
    }

    val change = actionChange
    if (change != null) {
        GitFileActionSheet(
            change = change,
            busy = state.busy,
            onDismiss = { actionChange = null },
            onShowDiff = actions.showDiff,
            onToggleStage = { target ->
                if (target.staged) actions.unstage(listOf(target.path))
                else actions.stage(listOf(target.path))
            },
            onDiscard = { target -> actions.requestDiscard(listOf(target.path)) },
        )
    }
}

private fun LazyListScope.gitSection(
    title: String,
    changes: List<GitChangeDto>,
    staged: Boolean,
    busy: Boolean,
    onToggleAll: (List<String>) -> Unit,
    onShowDiff: (GitChangeDto) -> Unit,
    onMore: (GitChangeDto) -> Unit,
) {
    if (changes.isEmpty()) return
    item(key = "section-$title") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = pluralStringResource(
                    R.plurals.git_section_count,
                    changes.size,
                    title,
                    changes.size,
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (!busy) {
                QwenTextAction(
                    label = stringResource(
                        if (staged) R.string.git_unstage_all else R.string.git_stage_all,
                    ),
                    onClick = { onToggleAll(changes.map { it.path }) },
                )
            }
        }
    }
    items(changes, key = { "$title|${it.path}|${it.staged}" }) { change ->
        GitFileRow(
            change = change,
            enabled = !busy,
            onClick = { onShowDiff(change) },
            onMore = { onMore(change) },
        )
    }
}

@Composable
private fun GitFileRow(
    change: GitChangeDto,
    enabled: Boolean,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    val parts = splitGitPath(change.path)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GitStatusBadge(statusGlyph(change.status))
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = parts.name.ifBlank { change.path },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (parts.directory.isNotEmpty()) {
                Text(
                    text = parts.directory,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .clickable(enabled = enabled, onClick = onMore),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = QwenIcons.moreVertical,
                contentDescription = stringResource(R.string.git_file_more),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun GitStatusBadge(glyph: String) {
    val background = when (glyph) {
        "D" -> MaterialTheme.colorScheme.errorContainer
        "?" -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val foreground = when (glyph) {
        "D" -> MaterialTheme.colorScheme.error
        "?" -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = glyph,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = foreground,
        )
    }
}

@Composable
private fun GitFileActionSheet(
    change: GitChangeDto,
    busy: Boolean,
    onDismiss: () -> Unit,
    onShowDiff: (GitChangeDto) -> Unit,
    onToggleStage: (GitChangeDto) -> Unit,
    onDiscard: (GitChangeDto) -> Unit,
) {
    val viewDiff = stringResource(R.string.git_action_view_diff)
    val toggleLabel = stringResource(
        if (change.staged) R.string.git_unstage else R.string.git_stage,
    )
    val discardLabel = stringResource(R.string.git_action_discard_file)
    val parts = splitGitPath(change.path)
    QwenActionSheet(
        title = parts.name.ifBlank { change.path },
        message = change.path,
        actions = buildList {
            add(
                QwenSheetAction(
                    label = viewDiff,
                    icon = QwenIcons.fileText,
                    enabled = !busy,
                    onClick = { onShowDiff(change) },
                ),
            )
            add(
                QwenSheetAction(
                    label = toggleLabel,
                    icon = if (change.staged) QwenIcons.close else QwenIcons.check,
                    enabled = !busy,
                    onClick = { onToggleStage(change) },
                ),
            )
            if (!change.staged) {
                add(
                    QwenSheetAction(
                        label = discardLabel,
                        icon = QwenIcons.delete,
                        danger = true,
                        enabled = !busy,
                        onClick = { onDiscard(change) },
                    ),
                )
            }
        },
        onDismiss = onDismiss,
    )
}

@Composable
private fun GitChangesEmpty() {
    QwenCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = QwenIcons.checkCheck,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.git_clean_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.git_clean_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun GitCommitBar(
    state: GitUiState,
    onOpenCommit: () -> Unit,
) {
    val staged = state.staged.size
    val pending = state.unstaged.size + state.untracked.size
    val hasChanges = staged > 0 || pending > 0
    val title = when {
        staged > 0 -> stringResource(R.string.git_commit_bar_staged, staged)
        pending > 0 -> stringResource(R.string.git_commit_bar_no_staged)
        else -> stringResource(R.string.git_commit_bar_empty)
    }
    val subtitle = when {
        staged > 0 && pending > 0 -> stringResource(R.string.git_commit_bar_pending, pending)
        staged > 0 -> stringResource(R.string.git_commit_bar_ready)
        pending > 0 -> stringResource(R.string.git_commit_bar_hint)
        else -> null
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background),
    ) {
        QwenDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = hasChanges && !state.busy, onClick = onOpenCommit)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Button(
                onClick = onOpenCommit,
                enabled = hasChanges && !state.busy,
                shape = RoundedCornerShape(11.dp),
            ) {
                Text(stringResource(R.string.git_commit))
            }
        }
    }
}
