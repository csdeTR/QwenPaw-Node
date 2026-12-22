package io.qwenpaw.node.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.data.model.ChatSpecDto
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@Composable
private fun PreviewShell(uiScale: Float = 1f, content: @Composable () -> Unit) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT, uiScale = uiScale) { content() }
}

private val previewChats = listOf(
    ChatSpecDto(id = "c1", name = "排查服务端启动失败"),
    ChatSpecDto(id = "c2", name = "整理本周工作记录"),
    ChatSpecDto(id = "c3", name = "设计稿与原型差异"),
)

@PreviewTest
@Preview(name = "Chat list 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChatListPreview() {
    PreviewShell {
        ChatListScreen(
            instanceId = "preview",
            chats = previewChats,
            loading = false,
            onOpen = {},
            onCreate = {},
            onRename = { _, _ -> },
            onDelete = {},
            onOpenSettings = {},
        )
    }
}

@PreviewTest
@Preview(name = "Chat list 360 ui 1.6", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChatListLargeFontPreview() {
    PreviewShell(uiScale = 1.6f) {
        ChatListScreen(
            instanceId = "preview",
            chats = previewChats,
            loading = false,
            onOpen = {},
            onCreate = {},
            onRename = { _, _ -> },
            onDelete = {},
            onOpenSettings = {},
        )
    }
}

@PreviewTest
@Preview(name = "Chat list empty 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChatListEmptyPreview() {
    PreviewShell {
        ChatListScreen(
            instanceId = "preview",
            chats = emptyList(),
            loading = false,
            onOpen = {},
            onCreate = {},
            onRename = { _, _ -> },
            onDelete = {},
            onOpenSettings = {},
        )
    }
}
