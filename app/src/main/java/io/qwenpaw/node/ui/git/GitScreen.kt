package io.qwenpaw.node.ui.git

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.GitBranchDto
import io.qwenpaw.node.data.model.GitChangeDto
import io.qwenpaw.node.data.model.GitLogEntryDto
import io.qwenpaw.node.ui.common.ConsoleHint
import io.qwenpaw.node.ui.common.DestructiveActionDialog
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenSegmented
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.navigation.AppTransitions
import io.qwenpaw.node.ui.navigation.PageOverlay
import io.qwenpaw.node.ui.theme.QwenIcons
import kotlinx.coroutines.delay

data class GitActions(
    val open: () -> Unit,
    val acknowledge: () -> Unit,
    val refresh: () -> Unit,
    val showDiff: (GitChangeDto) -> Unit,
    val showCommitDiff: (GitLogEntryDto) -> Unit,
    val stage: (List<String>) -> Unit,
    val unstage: (List<String>) -> Unit,
    val commit: (Boolean) -> Unit,
    val updateMessage: (String) -> Unit,
    val selectTab: (GitTab) -> Unit,
    val dismissDiff: () -> Unit,
    val dismissError: () -> Unit,
    val dismissNotice: () -> Unit,
    val openCommitSheet: () -> Unit,
    val dismissCommitSheet: () -> Unit,
    val requestCheckout: (String, Boolean) -> Unit,
    val confirmCheckout: () -> Unit,
    val dismissCheckout: () -> Unit,
    val requestDiscard: (List<String>) -> Unit,
    val confirmDiscard: () -> Unit,
    val dismissDiscard: () -> Unit,
    val requestRevert: (GitLogEntryDto) -> Unit,
    val confirmRevert: () -> Unit,
    val dismissRevert: () -> Unit,
)

@Composable
fun GitScreen(
    state: GitUiState,
    actions: GitActions,
    onBack: () -> Unit,
    serverName: String? = null,
    onOpenConsole: (() -> Unit)? = null,
) {
    var noticeDismissed by remember { mutableStateOf(false) }
    var showBranches by remember { mutableStateOf(false) }
    val changesListState = rememberLazyListState()
    val historyListState = rememberLazyListState()

    LaunchedEffect(Unit) { actions.open() }
    var diffOverlayActive by remember { mutableStateOf(false) }
    LaunchedEffect(state.diff) {
        if (state.diff != null) {
            diffOverlayActive = true
        } else if (diffOverlayActive) {
            delay(AppTransitions.PAGE_DURATION_MS.toLong())
            diffOverlayActive = false
        }
    }
    BackHandler(enabled = state.diff != null || diffOverlayActive) {
        if (state.diff != null) actions.dismissDiff()
    }

    val context = LocalContext.current
    LaunchedEffect(state.notice) {
        val notice = state.notice ?: return@LaunchedEffect
        android.widget.Toast.makeText(context, notice, android.widget.Toast.LENGTH_SHORT).show()
        actions.dismissNotice()
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            QwenTopBar(
                title = "Git",
                subtitle = serverName?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.git_workspace),
                onBack = { if (!diffOverlayActive) onBack() },
                action = stringResource(R.string.action_refresh),
                busy = state.busy || state.loading,
                onAction = actions.refresh,
                actions = {
                    if (state.status != null) {
                        GitBranchChip(
                            branch = state.status.branch.ifBlank { "HEAD" },
                            onClick = { showBranches = true },
                        )
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                !state.acknowledged -> GitIntro(
                    dismissed = noticeDismissed,
                    onAcknowledge = actions.acknowledge,
                )

                state.status == null && state.loading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }

                state.status == null -> GitStatusError(
                    message = state.error ?: stringResource(R.string.git_not_repo),
                    onRetry = actions.refresh,
                )

                else -> QwenPage(modifier = Modifier.fillMaxSize()) {
                    ConsoleHint(onOpenConsole = onOpenConsole, modifier = Modifier)
                    if (state.loading) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                    }
                    state.error?.let { message ->
                        Box(modifier = Modifier.padding(vertical = 4.dp)) {
                            GitBanner(
                                text = message,
                                isError = true,
                                onDismiss = actions.dismissError,
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        when (state.tab) {
                            GitTab.CHANGES -> GitChangesTab(
                                state = state,
                                actions = actions,
                                listState = changesListState,
                            )
                            GitTab.HISTORY -> GitHistoryTab(
                                state = state,
                                listState = historyListState,
                                onOpenCommit = actions.showCommitDiff,
                                onSelectTab = actions.selectTab,
                            )
                        }
                    }
                    if (state.tab == GitTab.CHANGES) {
                        GitCommitBar(
                            state = state,
                            onOpenCommit = actions.openCommitSheet,
                        )
                    }
                }
            }
        }
    }

    PageOverlay(
        targetState = state.diff,
        contentKey = { diff -> diff.change?.path ?: diff.commit?.hash ?: diff.title },
        label = "git-diff",
    ) { diff ->
        val change = diff.change
        val commit = diff.commit
        val title = when {
            change != null -> splitGitPath(change.path).name.ifBlank { change.path }
            commit != null -> stringResource(
                R.string.git_diff_commit_title,
                commit.hash.take(8),
            )
            else -> diff.title
        }
        val subtitle = when {
            change != null -> change.path
            commit != null -> commit.message.ifBlank {
                stringResource(R.string.git_no_commit_message)
            }
            else -> null
        }
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                QwenTopBar(
                    title = title,
                    subtitle = subtitle,
                    onBack = { if (state.diff == diff) actions.dismissDiff() },
                    busy = state.busy,
                )
            },
        ) { padding ->
            QwenPage(
                modifier = Modifier.padding(padding),
                horizontalPadding = 0.dp,
            ) {
                GitDiffScreen(
                    diff = diff,
                    busy = state.busy,
                    error = state.error,
                    onDismissError = actions.dismissError,
                    onStage = { change -> actions.stage(listOf(change.path)) },
                    onUnstage = { change -> actions.unstage(listOf(change.path)) },
                    onDiscard = { change -> actions.requestDiscard(listOf(change.path)) },
                    onRevert = actions.requestRevert,
                )
            }
        }
    }
    }

    if (state.commitOpen) {
        GitCommitSheet(
            state = state,
            onMessageChange = actions.updateMessage,
            onDismiss = actions.dismissCommitSheet,
            onCommit = actions.commit,
        )
    }

    if (!state.acknowledged && !noticeDismissed) {
        AlertDialog(
            onDismissRequest = { noticeDismissed = true },
            title = { Text(stringResource(R.string.git_intro_title)) },
            text = { Text(stringResource(R.string.git_intro_message)) },
            confirmButton = {
                TextButton(onClick = {
                    noticeDismissed = true
                    actions.acknowledge()
                }) { Text(stringResource(R.string.git_intro_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { noticeDismissed = true }) {
                    Text(stringResource(R.string.git_intro_dismiss))
                }
            },
        )
    }

    if (showBranches) {
        GitBranchDialog(
            branches = state.branches,
            busy = state.busy,
            onCheckout = { branch, create ->
                showBranches = false
                actions.requestCheckout(branch, create)
            },
            onDismiss = { showBranches = false },
        )
    }

    state.pendingBranch?.let { action ->
        val current = state.status?.branch?.ifBlank { "HEAD" } ?: "HEAD"
        val changed = state.status?.changes?.size ?: 0
        DestructiveActionDialog(
            title = stringResource(R.string.git_checkout_title),
            message = stringResource(R.string.git_checkout_message),
            impacts = listOf(
                stringResource(R.string.git_checkout_impact_current, current),
                if (action.create) {
                    stringResource(R.string.git_checkout_impact_create, action.branch)
                } else {
                    stringResource(R.string.git_checkout_impact_target, action.branch)
                },
                stringResource(R.string.git_checkout_impact_changes, changed),
            ),
            confirmLabel = stringResource(R.string.git_checkout_confirm),
            onConfirm = actions.confirmCheckout,
            onDismiss = actions.dismissCheckout,
        )
    }

    state.pendingDiscard?.let { action ->
        val shown = action.paths.take(50)
        DestructiveActionDialog(
            title = stringResource(R.string.git_discard_title),
            message = stringResource(R.string.git_discard_message),
            impacts = buildList {
                addAll(shown)
                if (action.paths.size > shown.size) {
                    add(stringResource(R.string.git_more_items, action.paths.size - shown.size))
                }
            },
            confirmLabel = stringResource(R.string.git_discard_confirm),
            onConfirm = actions.confirmDiscard,
            onDismiss = actions.dismissDiscard,
        )
    }

    state.pendingRevert?.let { action ->
        DestructiveActionDialog(
            title = stringResource(R.string.git_revert_title),
            message = stringResource(R.string.git_revert_message),
            impacts = listOf(
                stringResource(R.string.git_revert_impact_hash, action.entry.hash),
                action.entry.message.ifBlank {
                    stringResource(R.string.git_no_commit_message)
                },
            ),
            confirmLabel = stringResource(R.string.git_revert_confirm),
            details = {
                when {
                    action.previewLoading -> Text(
                        text = stringResource(R.string.git_revert_preview_loading),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    action.previewFailed -> Text(
                        text = stringResource(R.string.git_revert_preview_failed),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )

                    action.preview != null -> Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        action.preview.text.lineSequence().take(80).forEach { line ->
                            Text(
                                text = line.ifEmpty { " " },
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = when {
                                    line.startsWith("+") && !line.startsWith("+++") ->
                                        MaterialTheme.colorScheme.primary
                                    line.startsWith("-") && !line.startsWith("---") ->
                                        MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            },
            onConfirm = actions.confirmRevert,
            onDismiss = actions.dismissRevert,
        )
    }
}

@Composable
private fun GitBranchChip(branch: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .padding(start = 4.dp)
            .height(30.dp)
            .clip(RoundedCornerShape(9.dp))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(9.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = branch,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 112.dp),
        )
        Spacer(Modifier.width(4.dp))
        androidx.compose.material3.Icon(
            imageVector = QwenIcons.chevronDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
    }
}

@Composable
internal fun GitTabs(
    tab: GitTab,
    changesCount: Int,
    onSelect: (GitTab) -> Unit,
) {
    val changesLabel = if (changesCount > 0) {
        stringResource(R.string.git_tab_changes_count, changesCount)
    } else {
        stringResource(R.string.git_tab_changes)
    }
    QwenSegmented(
        segments = listOf(
            QwenSegment(GitTab.CHANGES.name, changesLabel),
            QwenSegment(
                GitTab.HISTORY.name,
                stringResource(R.string.git_tab_history),
            ),
        ),
        selected = tab.name,
        onSelect = { next ->
            GitTab.entries.firstOrNull { it.name == next }?.let(onSelect)
        },
    )
}

@Composable
internal fun GitBanner(
    text: String,
    isError: Boolean,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (isError) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
            )
            .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (isError) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.action_close),
            style = MaterialTheme.typography.labelLarge,
            color = if (isError) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.secondary
            },
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 8.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun GitIntro(dismissed: Boolean, onAcknowledge: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        QwenCard {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.git_pending_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (dismissed) {
                        stringResource(R.string.git_pending_dismissed)
                    } else {
                        stringResource(R.string.git_pending_hint)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onAcknowledge) {
                    Text(stringResource(R.string.git_pending_continue))
                }
            }
        }
    }
}

@Composable
private fun GitStatusError(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        QwenCard {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = stringResource(R.string.git_error_status),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = onRetry) {
                    Text(stringResource(R.string.action_retry))
                }
            }
        }
    }
}

@Composable
private fun GitBranchDialog(
    branches: List<GitBranchDto>,
    busy: Boolean,
    onCheckout: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var newBranch by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.git_branches_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (branches.isEmpty()) {
                    Text(stringResource(R.string.git_branches_empty))
                } else {
                    val currentSuffix = stringResource(R.string.git_branch_current)
                    val remoteSuffix = stringResource(R.string.git_branch_remote)
                    branches.forEach { branch ->
                        val enabled = !branch.current && !branch.remote && !busy
                        Text(
                            text = buildString {
                                append(branch.name)
                                if (branch.current) append(currentSuffix)
                                if (branch.remote) append(remoteSuffix)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (enabled) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = enabled) {
                                    onCheckout(branch.name, false)
                                }
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                androidx.compose.material3.HorizontalDivider()
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.git_branch_create_section),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = newBranch,
                    onValueChange = { newBranch = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.git_branch_name_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = {
                            val name = newBranch.trim()
                            if (name.isEmpty()) return@TextButton
                            newBranch = ""
                            onCheckout(name, true)
                        },
                        enabled = newBranch.isNotBlank() && !busy,
                    ) {
                        Text(stringResource(R.string.git_branch_create))
                    }
                }
                Text(
                    text = stringResource(R.string.git_branches_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}
