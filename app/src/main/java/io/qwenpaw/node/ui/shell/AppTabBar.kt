package io.qwenpaw.node.ui.shell

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.theme.QwenIcons

@Composable
internal fun appTabLabel(tab: AppTab): String = stringResource(appTabLabelRes(tab))

@StringRes
private fun appTabLabelRes(tab: AppTab): Int = when (tab) {
    AppTab.HOME -> R.string.tab_home
    AppTab.AGENTS -> R.string.tab_agents
    AppTab.CHATS -> R.string.tab_chats
    AppTab.CONSOLE -> R.string.tab_console
    AppTab.TERMINAL -> R.string.tab_terminal
    AppTab.INBOX -> R.string.tab_inbox
}

internal fun appTabIcon(tab: AppTab): ImageVector = when (tab) {
    AppTab.HOME -> QwenIcons.home
    AppTab.AGENTS -> QwenIcons.sparkles
    AppTab.CHATS -> QwenIcons.messageSquare
    AppTab.CONSOLE -> QwenIcons.blocks
    AppTab.TERMINAL -> QwenIcons.terminal
    AppTab.INBOX -> QwenIcons.mailCheck
}

/**
 * 1.1 底栏。按配置顺序显示内建入口与插件页面。
 */
@Composable
fun AppTabBar(
    tabs: List<TabSlot>,
    selected: TabSlot?,
    onSelect: (TabSlot) -> Unit,
    modifier: Modifier = Modifier,
    pluginTitleOf: (TabSlot.Plugin) -> String = { it.pageId },
    pluginIconOf: (TabSlot.Plugin) -> ImageVector? = { null },
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
    ) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(top = 6.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                tabs.forEach { slot ->
                    val active = slot == selected
                    val label = when (slot) {
                        is TabSlot.Builtin -> appTabLabel(slot.tab)
                        is TabSlot.Plugin -> pluginTitleOf(slot)
                    }
                    val icon = when (slot) {
                        is TabSlot.Builtin -> appTabIcon(slot.tab)
                        is TabSlot.Plugin -> pluginIconOf(slot) ?: QwenIcons.blocks
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .selectable(selected = active, onClick = { onSelect(slot) })
                            .padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 44.dp, height = 26.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (active) MaterialTheme.colorScheme.secondaryContainer
                                    else MaterialTheme.colorScheme.surface,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = label,
                                tint = if (active) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }
}
