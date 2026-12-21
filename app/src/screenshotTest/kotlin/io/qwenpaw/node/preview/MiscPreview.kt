package io.qwenpaw.node.preview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.data.model.ChatSpecDto
import io.qwenpaw.node.log.LogEntry
import io.qwenpaw.node.log.LogKind
import io.qwenpaw.node.preview.fixtures.PreviewFixtures
import io.qwenpaw.node.ui.agents.AgentPresentationStore
import io.qwenpaw.node.ui.agents.AgentsScreen
import io.qwenpaw.node.ui.chat.ArchivedScreen
import io.qwenpaw.node.ui.chat.MessageSourceScreen
import io.qwenpaw.node.ui.chat.SearchScreen
import io.qwenpaw.node.ui.chat.SearchUiState
import io.qwenpaw.node.ui.console.DebugScreen
import io.qwenpaw.node.ui.console.DebugUiState
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.log.RunLogScreen
import io.qwenpaw.node.ui.stats.UsageScreen
import io.qwenpaw.node.ui.stats.UsageUiState
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow

@Composable
private fun PreviewShell(content: @Composable () -> Unit) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT) { content() }
}

@PreviewTest
@Preview(name = "Usage 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun UsagePreview() {
    PreviewShell {
        UsageScreen(state = UsageUiState(), onBack = {}, onRange = {}, onRetry = {})
    }
}

@PreviewTest
@Preview(name = "Debug 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun DebugPreview() {
    PreviewShell {
        DebugScreen(
            state = DebugUiState(
                lines = listOf(
                    "2026-12-06 10:00:00 INFO  server started",
                    "2026-12-06 10:00:01 WARN  slow request",
                ),
                loaded = true,
            ),
            onBack = {},
            onRefresh = {},
        )
    }
}

@PreviewTest
@Preview(name = "Run log 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunLogPreview() {
    PreviewShell {
        RunLogScreen(
            entries = MutableStateFlow(
                listOf(
                    LogEntry("10:00:00.000", LogKind.NETWORK, "http", "GET /api/version 200"),
                    LogEntry("10:00:01.000", LogKind.UI, "nav", "打开控制台"),
                ),
            ),
            enabled = true,
            kinds = LogKind.entries.toSet(),
            onToggleEnabled = {},
            onToggleKind = {},
            onClear = {},
            onExport = {},
            onImport = {},
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "Archived 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ArchivedPreview() {
    PreviewShell {
        ArchivedScreen(
            chats = listOf(
                ChatSpecDto(id = "c1", name = "旧会话一"),
                ChatSpecDto(id = "c2", name = "旧会话二"),
            ),
            onBack = {},
            onUnarchive = {},
            onDelete = {},
        )
    }
}

@PreviewTest
@Preview(name = "Search 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SearchPreview() {
    PreviewShell {
        SearchScreen(
            state = SearchUiState(),
            chatNames = emptyMap(),
            onBack = {},
            onSearch = {},
            onLoadMore = {},
            onOpenHit = {},
        )
    }
}

@PreviewTest
@Preview(name = "Message source 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun MessageSourcePreview() {
    PreviewShell {
        MessageSourceScreen(
            text = "{\n  \"model\": \"qwen\",\n  \"messages\": []\n}",
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "Agents 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun AgentsPreview() {
    PreviewShell {
        AgentsScreen(
            state = PreviewFixtures.agents(),
            exportState = null,
            portabilityReady = false,
            onBack = null,
            onOpenManage = {},
            onEnsureLoaded = {},
            onRefresh = {},
            onOpenCreate = {},
            onCopy = { _, _, _, _, done -> done(false) },
            onSetEnabled = { _, _ -> },
            onSetPinned = { _, _ -> },
            onMove = { _, _ -> },
            onDelete = {},
            onUseAsCurrent = {},
            onExport = { _, _ -> },
            onDismissExport = {},
            onOpenPortability = {},
            onDismissNotice = {},
        )
    }
}
