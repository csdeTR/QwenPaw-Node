package io.qwenpaw.node.ui.backup

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.BackupJobSnapshotDto
import io.qwenpaw.node.data.model.BackupScopeDto
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenSegmented
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.settings.Card
import io.qwenpaw.node.ui.settings.SectionHeader

/** 创建备份独立页：表单、执行中与成功三态。 */
@Composable
fun BackupCreateScreen(
    state: BackupUiState,
    actions: BackupActions,
    onBack: () -> Unit,
) {
    var submitted by rememberSaveable { mutableStateOf(false) }
    val job = state.job
    val running = submitted && (state.creating || (job != null && !job.isTerminal))
    val done = submitted && job != null && job.isTerminal && job.status == "completed"

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = pageContentInsets(),
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.backup_create_section),
                onBack = onBack,
            )
        },
    ) { padding ->
        QwenPage(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
        ) {
            when {
                running -> RunningState(job)
                done -> DoneState(job, onBack)
                else -> CreateForm(
                    state = state,
                    actions = actions,
                    error = state.createError,
                    onSubmit = {
                        submitted = true
                        actions.startCreate()
                    },
                )
            }
        }
    }
}

@Composable
private fun RunningState(job: BackupJobSnapshotDto?) {
    Card {
        Column(modifier = Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.backup_create_running_title),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = stringResource(R.string.backup_create_running_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (job != null) {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { job.percent.coerceIn(0, 100) / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = job.phase.ifBlank { job.status },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DoneState(job: BackupJobSnapshotDto?, onBack: () -> Unit) {
    Card {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.backup_create_done_title),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = stringResource(
                    R.string.backup_create_done_hint,
                    job?.result?.name.orEmpty(),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_done))
            }
        }
    }
}

@Composable
private fun CreateForm(
    state: BackupUiState,
    actions: BackupActions,
    error: String?,
    onSubmit: () -> Unit,
) {
    val agentIds = remember(state.agents) { state.agents.map { it.id }.toSet() }
    val selectedAgents = state.createAgentIds.count { it in agentIds }
    val full = state.createScope.isFullBackup()
    QwenSectionHeader(stringResource(R.string.backup_create_section))
    Card {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = state.createName,
                onValueChange = actions.setCreateName,
                label = { Text(stringResource(R.string.backup_create_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.createDescription,
                onValueChange = actions.setCreateDescription,
                label = { Text(stringResource(R.string.backup_create_description_label)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }

    QwenSectionHeader(stringResource(R.string.backup_create_scope_title))
    QwenSegmented(
        segments = listOf(
            QwenSegment("full", stringResource(R.string.backup_scope_full)),
            QwenSegment("partial", stringResource(R.string.backup_scope_partial)),
        ),
        selected = if (full) "full" else "partial",
        onSelect = { key ->
            if (key == "full") {
                actions.setCreateScope(
                    BackupScopeDto(
                        includeAgents = state.agents.isNotEmpty(),
                        includeGlobalConfig = true,
                        includeSecrets = true,
                        includeSkillPool = true,
                    ),
                )
                state.agents.map { it.id }
                    .filter { it !in state.createAgentIds }
                    .forEach(actions.toggleCreateAgent)
            } else {
                actions.setCreateScope(
                    BackupScopeDto(includeAgents = state.createAgentIds.isNotEmpty()),
                )
            }
        },
        modifier = Modifier.padding(horizontal = 16.dp),
    )
    Text(
        text = stringResource(
            if (full) R.string.backup_create_full_subtitle
            else R.string.backup_create_partial_subtitle,
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
    )

    if (full) {
        Card {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.backup_create_agents_title),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(
                            R.string.backup_create_agents_selected,
                            selectedAgents,
                            state.agents.size,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    } else {
        Card {
            Column {
                ScopeRow(
                    title = if (state.createScope.includeAgents) {
                        stringResource(
                            R.string.backup_create_agents_selected,
                            selectedAgents,
                            state.agents.size,
                        )
                    } else {
                        stringResource(R.string.backup_create_agents_title)
                    },
                    subtitle = stringResource(R.string.backup_create_agents_subtitle),
                    checked = state.createScope.includeAgents,
                    enabled = state.agents.isNotEmpty(),
                    onCheckedChange = { checked ->
                        if (checked && state.createAgentIds.isEmpty()) {
                            state.agents.forEach { actions.toggleCreateAgent(it.id) }
                        }
                        actions.setCreateScope(state.createScope.copy(includeAgents = checked))
                    },
                )
                if (state.createScope.includeAgents) {
                    state.agents.forEach { agent ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val checked = agent.id in state.createAgentIds
                                    val next = if (checked) {
                                        state.createAgentIds - agent.id
                                    } else {
                                        state.createAgentIds + agent.id
                                    }
                                    actions.setCreateScope(
                                        state.createScope.copy(includeAgents = next.isNotEmpty()),
                                    )
                                    actions.toggleCreateAgent(agent.id)
                                }
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = agent.id in state.createAgentIds,
                                onCheckedChange = null,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = agent.name.ifBlank { agent.id },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
                ScopeRow(
                    title = stringResource(R.string.backup_create_global_title),
                    subtitle = stringResource(R.string.backup_create_global_subtitle),
                    checked = state.createScope.includeGlobalConfig,
                    onCheckedChange = {
                        actions.setCreateScope(state.createScope.copy(includeGlobalConfig = it))
                    },
                )
                ScopeRow(
                    title = stringResource(R.string.backup_create_skill_title),
                    subtitle = stringResource(R.string.backup_create_skill_pool_subtitle),
                    checked = state.createScope.includeSkillPool,
                    onCheckedChange = {
                        actions.setCreateScope(state.createScope.copy(includeSkillPool = it))
                    },
                )
                ScopeRow(
                    title = stringResource(R.string.backup_create_secrets_title),
                    subtitle = stringResource(R.string.backup_create_secrets_subtitle),
                    checked = state.createScope.includeSecrets,
                    onCheckedChange = {
                        actions.setCreateScope(state.createScope.copy(includeSecrets = it))
                    },
                )
            }
        }
    }

    Card {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            HorizontalDivider()
            Text(
                text = stringResource(R.string.backup_create_warning_local_models),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.backup_create_warning_secrets),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Button(
        onClick = onSubmit,
        enabled = !state.creating,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    ) {
        if (state.creating) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(stringResource(R.string.backup_create_start))
    }
}

@Composable
private fun ScopeRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}
