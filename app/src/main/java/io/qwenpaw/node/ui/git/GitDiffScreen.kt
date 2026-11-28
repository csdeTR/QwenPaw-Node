package io.qwenpaw.node.ui.git

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.GitChangeDto
import io.qwenpaw.node.data.model.GitLogEntryDto
import io.qwenpaw.node.ui.design.QwenDivider

@Composable
internal fun GitDiffScreen(
    diff: GitDiffView,
    busy: Boolean,
    error: String?,
    onDismissError: () -> Unit,
    onStage: (GitChangeDto) -> Unit,
    onUnstage: (GitChangeDto) -> Unit,
    onDiscard: (GitChangeDto) -> Unit,
    onRevert: (GitLogEntryDto) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        error?.let { message ->
            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                GitBanner(text = message, isError = true, onDismiss = onDismissError)
            }
        }
        if (diff.truncated) {
            Text(
                text = stringResource(R.string.git_diff_truncated),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        Box(modifier = Modifier.weight(1f)) {
            if (diff.text.isBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.git_diff_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                SelectionContainer {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        items(diff.text.split('\n')) { line ->
                            Text(
                                text = line.ifEmpty { " " },
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = when {
                                    line.startsWith("+++") || line.startsWith("---") ->
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    line.startsWith("+") -> MaterialTheme.colorScheme.primary
                                    line.startsWith("-") -> MaterialTheme.colorScheme.error
                                    line.startsWith("@@") -> MaterialTheme.colorScheme.secondary
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }
                    }
                }
            }
        }
        val change = diff.change
        val commit = diff.commit
        if (change != null || commit != null) {
            QwenDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                if (change != null) {
                    if (!change.staged) {
                        OutlinedButton(
                            onClick = { onDiscard(change) },
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(11.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                        ) {
                            Text(stringResource(R.string.git_action_discard_file))
                        }
                    }
                    Button(
                        onClick = { if (change.staged) onUnstage(change) else onStage(change) },
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(11.dp),
                    ) {
                        Text(
                            stringResource(
                                if (change.staged) R.string.git_unstage else R.string.git_stage,
                            ),
                        )
                    }
                } else if (commit != null) {
                    Button(
                        onClick = { onRevert(commit) },
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(11.dp),
                    ) {
                        Text(stringResource(R.string.git_revert))
                    }
                }
            }
        }
    }
}
