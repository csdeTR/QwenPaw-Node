package io.qwenpaw.node.ui.console

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.theme.QwenIcons

/**
 * 控制台首页：服务器与当前智能体、智能体配置/全局设置两张分区卡，
 * 以及「QwenPaw Node 插件」与「本机设置」两张直达卡。
 */
@Composable
fun ConsoleHomeScreen(
    serverName: String,
    serverAddress: String,
    agentName: String,
    agents: List<ConsoleAgentOption>,
    currentAgentId: String?,
    onSwitchAgent: (String) -> Unit,
    onOpenScope: (ConsoleScopeId) -> Unit,
    onOpenLocalPlugins: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenSearch: () -> Unit = {},
) {
    var switching by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            io.qwenpaw.node.ui.design.CollapsibleHeader(
                collapsed = scrollState.value > 72,
                title = stringResource(R.string.console_title),
                subtitle = stringResource(R.string.console_subtitle),
                actions = {
                    io.qwenpaw.node.ui.design.QwenSearchButton(onClick = onOpenSearch)
                },
            )
        },
    ) { padding ->
        QwenPage(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = QwenIcons.server,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = serverName.ifBlank { stringResource(R.string.settings_nav_server) },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (serverAddress.isNotBlank() && serverAddress != serverName) {
                            Text(
                                text = serverAddress,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { switching = true }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = QwenIcons.bot,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = agentName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.console_current_agent),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = QwenIcons.chevronRight,
                        contentDescription = stringResource(R.string.console_switch_agent),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(Modifier.size(4.dp))

            ConsoleCatalog.scopes.forEach { scope ->
                ScopeCard(scope = scope, onClick = { onOpenScope(scope.id) })
            }
            ConsoleDirectCard(
                icon = QwenIcons.blocks,
                titleRes = R.string.console_entry_node_plugins,
                subtitleRes = R.string.console_entry_node_plugins_sub,
                onClick = onOpenLocalPlugins,
            )
            ConsoleDirectCard(
                icon = QwenIcons.settings,
                titleRes = R.string.console_scope_local,
                subtitleRes = R.string.console_scope_local_desc,
                onClick = onOpenAppSettings,
            )
        }
    }

    if (switching) {
        AgentSwitchDialog(
            agents = agents,
            currentAgentId = currentAgentId,
            onPick = { id ->
                switching = false
                onSwitchAgent(id)
            },
            onDismiss = { switching = false },
        )
    }
}
