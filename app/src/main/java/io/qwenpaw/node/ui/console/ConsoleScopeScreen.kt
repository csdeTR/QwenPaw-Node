package io.qwenpaw.node.ui.console

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R

/**
 * 一个控制台作用域的入口列表。
 *
 * 智能体配置会在顶部显示当前智能体并允许切换；全局设置与扩展不依赖智能体。
 */
@Composable
fun ConsoleScopeScreen(
    scopeId: ConsoleScopeId,
    agentName: String,
    agents: List<ConsoleAgentOption>,
    currentAgentId: String?,
    onSwitchAgent: (String) -> Unit,
    onOpenEntry: (ConsoleEntryId) -> Unit,
    onBack: () -> Unit,
) {
    val scope = remember(scopeId) { ConsoleCatalog.scope(scopeId) }
    // 资料入口只在当前智能体确实存在于列表时显示，避免进去后立即被弹回。
    val entries = scope.entries.filterNot { entry ->
        entry.id == ConsoleEntryId.AGENT_PROFILE && agents.none { it.id == currentAgentId }
    }
    var switching by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            io.qwenpaw.node.ui.design.QwenTopBar(
                title = stringResource(scope.titleRes),
                subtitle = stringResource(scope.descriptionRes),
                onBack = onBack,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (scopeId == ConsoleScopeId.AGENT) {
                AgentHeaderCard(
                    agentName = agentName,
                    onSwitch = { switching = true },
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                entries.forEachIndexed { index, entry ->
                    ConsoleEntryRow(entry = entry, onClick = { onOpenEntry(entry.id) })
                    if (index != entries.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 59.dp, end = 14.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.size(4.dp))
        }
    }

    if (switching) {
        AgentSwitchDialog(
            agents = agents,
            currentAgentId = currentAgentId,
            onPick = {
                switching = false
                onSwitchAgent(it)
            },
            onDismiss = { switching = false },
        )
    }
}
