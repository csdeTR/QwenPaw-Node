package io.qwenpaw.node.ui.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.qwenpaw.node.data.model.ChatSpecDto
import io.qwenpaw.node.ui.console.ConsoleEntryId

/**
 * 全局搜索页的接线层。
 *
 * 独立成一个 composable 是为了让 MainActivity 的 `when` 只留一行：
 * 会话模型转换与三类结果的分发都在这里。
 */
@Composable
fun GlobalSearchRoute(
    chats: List<ChatSpecDto>,
    onBack: () -> Unit,
    onOpenEntry: (ConsoleEntryId) -> Unit,
    onOpenRoute: (String) -> Unit,
    onRunAction: (String) -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenAllChats: () -> Unit,
) {
    val hits = remember(chats) {
        chats.map { chat ->
            GlobalChatHit(
                id = chat.id,
                name = chat.name.ifBlank { chat.id },
                preview = chat.status.orEmpty(),
                timeKey = chat.updatedAt ?: chat.lastFinishedAt ?: chat.createdAt ?: "",
                archived = chat.archived,
            )
        }
    }
    GlobalSearchScreen(
        chats = hits,
        onBack = onBack,
        onOpenItem = { item ->
            when (item.kind) {
                GlobalSearchKind.ENTRY ->
                    onOpenEntry(ConsoleEntryId.valueOf(item.id.removePrefix("entry:")))
                GlobalSearchKind.ACTION ->
                    onRunAction(item.id.removePrefix("action:"))
                GlobalSearchKind.CHAT ->
                    onOpenChat(item.id.removePrefix("chat:"))
                GlobalSearchKind.SETTING ->
                    item.route?.let(onOpenRoute)
            }
        },
        onOpenAllChats = onOpenAllChats,
    )
}
