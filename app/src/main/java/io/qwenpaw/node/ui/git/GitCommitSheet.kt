package io.qwenpaw.node.ui.git

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.design.qwenSheetMaxHeight

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GitCommitSheet(
    state: GitUiState,
    onMessageChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onCommit: (Boolean) -> Unit,
) {
    val staged = state.staged.size
    val pending = state.unstaged.size + state.untracked.size
    var stageAll by remember { mutableStateOf(staged == 0 && pending > 0) }
    val canSubmit = state.message.isNotBlank() &&
        !state.busy &&
        canCommit(staged, pending, stageAll)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = { if (!state.busy) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        sheetGesturesEnabled = !state.busy,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .qwenSheetMaxHeight()
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.git_commit_sheet_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    staged == 0 && pending > 0 ->
                        stringResource(R.string.git_commit_sheet_summary_no_staged, pending)
                    pending > 0 ->
                        stringResource(R.string.git_commit_sheet_summary, staged, pending)
                    staged > 0 ->
                        stringResource(R.string.git_commit_bar_staged, staged)
                    else -> stringResource(R.string.git_commit_bar_empty)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.error?.let { message ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = state.message,
                onValueChange = onMessageChange,
                label = { Text(stringResource(R.string.git_commit_message_hint)) },
                placeholder = { Text(stringResource(R.string.git_commit_message_placeholder)) },
                minLines = 3,
                maxLines = 6,
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
            )
            if (pending > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !state.busy) { stageAll = !stageAll }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = stageAll,
                        onCheckedChange = { if (!state.busy) stageAll = it },
                        enabled = !state.busy,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.git_commit_stage_all),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !state.busy,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(11.dp),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = { onCommit(stageAll) },
                    enabled = canSubmit,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(11.dp),
                ) {
                    Text(
                        stringResource(
                            if (state.busy) R.string.git_committing else R.string.git_commit,
                        ),
                    )
                }
            }
        }
    }
}
