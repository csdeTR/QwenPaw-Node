package io.qwenpaw.node.ui.shell

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenDivider
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.design.QwenTokens
import io.qwenpaw.node.ui.theme.LocalPagePadding
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.theme.QwenIcons

@Composable
fun TabBarSettingsScreen(
    tabs: List<AppTab>,
    onTabsChange: (List<AppTab>) -> Unit,
    onBack: () -> Unit,
) {
    val active = AppTabConfig.normalize(tabs)
    val inactive = AppTab.entries.filterNot { it in active }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        QwenTopBar(
            title = stringResource(R.string.tabbar_settings_title),
            subtitle = stringResource(R.string.tabbar_settings_subtitle),
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LocalPagePadding.current)
                .padding(top = 12.dp, bottom = 28.dp),
        ) {
            QwenSectionHeader(stringResource(R.string.tabbar_settings_active))
            QwenCard {
                Column {
                    active.forEachIndexed { index, tab ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = QwenTokens.cardPadding, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = appTabIcon(tab),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = appTabLabel(tab),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                if (tab == AppTab.HOME) {
                                    Text(
                                        text = stringResource(R.string.tabbar_settings_home_fixed),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    onTabsChange(AppTabConfig.move(active, index, index - 1))
                                },
                                enabled = index > 0,
                            ) {
                                Icon(
                                    imageVector = QwenIcons.chevronUp,
                                    contentDescription = stringResource(R.string.agents_action_move_up),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    onTabsChange(AppTabConfig.move(active, index, index + 1))
                                },
                                enabled = index < active.lastIndex,
                            ) {
                                Icon(
                                    imageVector = QwenIcons.chevronDown,
                                    contentDescription = stringResource(R.string.agents_action_move_down),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Switch(
                                checked = true,
                                onCheckedChange = {
                                    onTabsChange(AppTabConfig.toggle(active, tab))
                                },
                            )
                        }
                        if (index < active.lastIndex) QwenDivider()
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.tabbar_settings_min),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
            if (inactive.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                QwenSectionHeader(stringResource(R.string.tabbar_settings_inactive))
                QwenCard {
                    Column {
                        inactive.forEachIndexed { index, tab ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = QwenTokens.cardPadding, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = appTabIcon(tab),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = appTabLabel(tab),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                Switch(
                                    checked = false,
                                    onCheckedChange = {
                                        onTabsChange(AppTabConfig.toggle(active, tab))
                                    },
                                )
                            }
                            if (index < inactive.lastIndex) QwenDivider()
                        }
                    }
                }
            }
        }
    }
}
