package io.qwenpaw.node.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.console.ConsoleEntryId
import io.qwenpaw.node.ui.console.consoleEntryIcon
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSearchField
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.theme.QwenIcons

/**
 * 首页全局搜索：功能入口、本机设置、快捷动作与最近对话。
 *
 * 与对话全文搜索（`AppPage.SEARCH`）是两件事：这里只匹配标题，不发服务端请求。
 * 空查询只列快捷动作与最近五条会话，避免一进页面就是几十行。
 */
@Composable
fun GlobalSearchScreen(
    chats: List<GlobalChatHit>,
    onBack: () -> Unit,
    onOpenItem: (GlobalSearchItem) -> Unit,
    onOpenAllChats: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val resources = LocalContext.current.resources
    val result = remember(query, chats, resources) {
        GlobalSearchMatcher.match(
            query = query,
            chats = chats,
            titleOf = { item ->
                item.titleOverride
                    ?: item.titleRes.takeIf { it != 0 }?.let(resources::getString).orEmpty()
            },
            subtitleOf = { item ->
                item.subtitleOverride
                    ?: item.subtitleRes.takeIf { it != 0 }?.let(resources::getString).orEmpty()
            },
        )
    }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Scaffold(
        contentWindowInsets = pageContentInsets(),
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.search_global_title),
                onBack = onBack,
            )
        },
    ) { padding ->
        QwenPage(modifier = Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item(key = "field") {
                    QwenSearchField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = stringResource(R.string.search_global_hint),
                        modifier = Modifier.padding(vertical = 10.dp),
                        focusRequester = focusRequester,
                    )
                }
                if (result.groups.isEmpty()) {
                    item(key = "empty") {
                        Box(
                            modifier = Modifier.fillParentMaxHeight().fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(
                                    if (query.isBlank()) {
                                        R.string.search_global_empty_query
                                    } else {
                                        R.string.search_global_empty_result
                                    },
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    result.groups.forEach { group ->
                        item(key = "header:${group.kind.name}") {
                            QwenSectionHeader(title = stringResource(groupTitle(group.kind)))
                        }
                        items(group.items, key = { it.id }) { item ->
                            SearchRow(item = item, onClick = { onOpenItem(item) })
                        }
                        if (group.kind == GlobalSearchKind.CHAT && result.moreChats) {
                            item(key = "more_chats") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(onClick = onOpenAllChats)
                                        .padding(horizontal = 12.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.search_global_more_chats),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchRow(item: GlobalSearchItem, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = itemIcon(item),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = item.titleOverride ?: stringResource(item.titleRes),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = item.subtitleOverride
                ?: item.subtitleRes.takeIf { it != 0 }?.let { stringResource(it) }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun itemIcon(item: GlobalSearchItem) = when (item.kind) {
    GlobalSearchKind.ENTRY -> {
        val entry = item.id.removePrefix("entry:").let { name ->
            runCatching { ConsoleEntryId.valueOf(name) }.getOrNull()
        }
        if (entry != null) consoleEntryIcon(entry) else QwenIcons.search
    }
    GlobalSearchKind.SETTING -> QwenIcons.settings
    GlobalSearchKind.ACTION -> QwenIcons.zap
    GlobalSearchKind.CHAT -> QwenIcons.messageCircle
}

private fun groupTitle(kind: GlobalSearchKind): Int = when (kind) {
    GlobalSearchKind.ENTRY -> R.string.search_global_group_entries
    GlobalSearchKind.SETTING -> R.string.search_global_group_settings
    GlobalSearchKind.ACTION -> R.string.search_global_group_actions
    GlobalSearchKind.CHAT -> R.string.search_global_group_chats
}
