package io.qwenpaw.node.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.data.model.InboxEventDto
import io.qwenpaw.node.data.terminal.TerminalSource
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.inbox.InboxScreen
import io.qwenpaw.node.ui.inbox.InboxUiState
import io.qwenpaw.node.ui.terminal.TerminalActions
import io.qwenpaw.node.ui.terminal.TerminalScreen
import io.qwenpaw.node.ui.terminal.TerminalTab
import io.qwenpaw.node.ui.terminal.TerminalUiState
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@Composable
private fun Shell(uiScale: Float = 1f, content: @Composable () -> Unit) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT, uiScale = uiScale) { content() }
}

private fun emptyTerminalActions(): TerminalActions = TerminalActions(
    open = {},
    chooseLocal = {},
    chooseSsh = {},
    chooseDirect = {},
    switchSource = {},
    dismissSource = {},
    newTab = {},
    selectTab = {},
    closeActive = {},
    onLeave = {},
    respondHostKey = {},
    clearHostKey = {},
    dismissNotice = {},
    dismissError = {},
    reconnect = {},
    selectShell = {},
    setAsDefault = {},
    setFontSize = {},
    renameTab = { _, _ -> },
)

@PreviewTest
@Preview(name = "Terminal compact header 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun TerminalCompactHeaderPreview() {
    Shell {
        TerminalScreen(
            state = TerminalUiState(
                loading = false,
                tabs = listOf(
                    TerminalTab(
                        id = "t1",
                        source = TerminalSource.LOCAL,
                        title = "本地终端",
                    ),
                ),
                activeTabId = "t1",
            ),
            actions = emptyTerminalActions(),
            onBack = {},
            showBack = true,
        )
    }
}

@PreviewTest
@Preview(name = "Inbox pushed compact 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun InboxPushedCompactPreview() {
    Shell {
        InboxScreen(
            state = InboxUiState(
                events = listOf(
                    InboxEventDto(
                        id = "e1",
                        title = "审批请求",
                        body = "邮件审批等待处理",
                        read = false,
                        createdAt = 1_766_000_000.0,
                    ),
                ),
                unreadCount = 1,
                total = 1,
                loaded = true,
                hasMore = false,
            ),
            onBack = {},
            onRefresh = {},
            onLoadMore = {},
            onMarkAllRead = {},
            onMarkRead = {},
            onDelete = {},
            onDismissError = {},
            onSourceFilter = {},
            onAgentFilter = {},
            onLoadAgents = {},
        )
    }
}

@PreviewTest
@Preview(name = "Inbox tab expanded 360 ui 1.6", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun InboxLargeFontPreview() {
    Shell(uiScale = 1.6f) {
        InboxScreen(
            state = InboxUiState(
                events = listOf(
                    InboxEventDto(
                        id = "e1",
                        title = "审批请求",
                        body = "邮件审批等待处理",
                        read = false,
                        createdAt = 1_766_000_000.0,
                    ),
                ),
                unreadCount = 1,
                total = 1,
                loaded = true,
                hasMore = false,
            ),
            onBack = null,
            onRefresh = {},
            onLoadMore = {},
            onMarkAllRead = {},
            onMarkRead = {},
            onDelete = {},
            onDismissError = {},
            onSourceFilter = {},
            onAgentFilter = {},
            onLoadAgents = {},
        )
    }
}

@PreviewTest
@Preview(name = "Inbox tab expanded 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun InboxTabExpandedPreview() {
    Shell {
        InboxScreen(
            state = InboxUiState(
                events = listOf(
                    InboxEventDto(
                        id = "e1",
                        title = "审批请求",
                        body = "邮件审批等待处理",
                        read = false,
                        createdAt = 1_766_000_000.0,
                    ),
                ),
                unreadCount = 1,
                total = 1,
                loaded = true,
                hasMore = false,
            ),
            onBack = null,
            onRefresh = {},
            onLoadMore = {},
            onMarkAllRead = {},
            onMarkRead = {},
            onDelete = {},
            onDismissError = {},
            onSourceFilter = {},
            onAgentFilter = {},
            onLoadAgents = {},
        )
    }
}
