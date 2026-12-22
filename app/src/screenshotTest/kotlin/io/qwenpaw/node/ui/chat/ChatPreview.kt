package io.qwenpaw.node.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.data.stream.ChatMessage
import io.qwenpaw.node.data.stream.Role
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@Composable
private fun ChatPreviewShell(uiScale: Float, content: @Composable () -> Unit) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT, uiScale = uiScale) { content() }
}

private val previewTimeline = listOf(
    ChatItem.Single(
        ChatMessage(
            id = "u1",
            role = Role.USER,
            kind = ChatMessage.Kind.TEXT,
            text = "帮我确认一下界面字号放大后的排版。",
        ),
    ),
    ChatItem.Single(
        ChatMessage(
            id = "a1",
            role = Role.ASSISTANT,
            kind = ChatMessage.Kind.TEXT,
            text = "好的。正文、代码与工具输出都要跟着缩放：\n\n" +
                "```kotlin\nval scale = 1.6f\nval label = \"界面字号\"\n```",
        ),
    ),
)

@Composable
private fun ChatSurface(uiScale: Float) {
    ChatPreviewShell(uiScale) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                previewTimeline.forEach { item ->
                    ChatTimelineItem(item = item, appearance = MessageAppearance())
                }
            }
            ChatInputBar(
                draftValue = TextFieldValue("", TextRange.Zero),
                attachments = emptyList(),
                running = false,
                modelName = "qwen3-coder",
                voiceVisible = true,
                voiceAvailable = true,
                onDraftValueChange = {},
                onSend = {},
                onStop = {},
                onAttach = {},
                onVoice = {},
                onRemoveAttachment = {},
            )
        }
    }
}

@PreviewTest
@Preview(name = "Chat 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChatPreview() {
    ChatSurface(uiScale = 1f)
}

@PreviewTest
@Preview(name = "Chat 360 ui 1.6", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChatLargeFontPreview() {
    ChatSurface(uiScale = 1.6f)
}
