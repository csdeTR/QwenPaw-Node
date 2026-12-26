package io.qwenpaw.node.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.data.stream.ChatAttachment
import io.qwenpaw.node.data.stream.ChatMessage
import io.qwenpaw.node.data.stream.Role
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@Composable
private fun AttachmentPreviewShell(content: @Composable () -> Unit) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT) { content() }
}

private val previewAttachments = listOf(
    ChatAttachment("a1", "/tmp/photo.png", "photo.png", 284_000, "image/png", isImage = true),
    ChatAttachment("a2", "/tmp/cover.jpg", "cover.jpg", 96_000, "image/jpeg", isImage = true),
    ChatAttachment("a3", "/tmp/report.pdf", "report.pdf", 1_240_000, "application/pdf", isImage = false),
)

@PreviewTest
@Preview(name = "Chat input attachments 360", widthDp = 360, heightDp = 520, showBackground = true)
@Composable
fun ChatInputAttachmentsPreview() {
    AttachmentPreviewShell {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(12.dp),
        ) {
            ChatInputBar(
                draftValue = TextFieldValue("请看附件", TextRange(4)),
                attachments = previewAttachments,
                running = false,
                modelName = "qwen",
                voiceVisible = false,
                voiceAvailable = false,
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
@Preview(name = "User attachments bubble 360", widthDp = 360, heightDp = 700, showBackground = true)
@Composable
fun UserAttachmentsBubblePreview() {
    AttachmentPreviewShell {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
        ) {
            MessageBubble(
                message = ChatMessage(
                    id = "u1",
                    role = Role.USER,
                    kind = ChatMessage.Kind.TEXT,
                    text = "请查看这两个图片和报告。",
                    attachments = previewAttachments,
                ),
            )
        }
    }
}

@PreviewTest
@Preview(name = "Attachment preview unsupported 360", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
fun AttachmentPreviewUnsupportedPreview() {
    AttachmentPreviewShell {
        AttachmentPreviewPage(
            attachment = ChatAttachment(
                id = "a9",
                url = "/media/2d929fe22fd6484ea8164d979d3df321_archive.zip",
                fileName = "archive.zip",
                sizeBytes = 3_400_000,
                mimeType = "application/zip",
                isImage = false,
            ),
            imageLoader = null,
            connection = null,
            onDismiss = {},
        )
    }
}

@PreviewTest
@Preview(name = "Attachment preview supported 360", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
fun AttachmentPreviewSupportedPreview() {
    AttachmentPreviewShell {
        val attachment = ChatAttachment(
            id = "a10",
            url = "/media/2d929fe22fd6484ea8164d979d3df321_2026-plan.md",
            fileName = "2026-plan.md",
            sizeBytes = 18_600,
            mimeType = "text/markdown",
            isImage = false,
        )
        AttachmentPreviewFrame(
            attachment = attachment,
            onDismiss = {},
            onDownload = {},
        ) {
            AttachmentMetadataCard(attachment)
            MarkdownText(
                markdown = "# 2026 计划\n\n- 附件信息卡与正文一起滚动。\n- 顶栏显示原始文件名。",
            )
        }
    }
}

@PreviewTest
@Preview(name = "Tool image strip 360", widthDp = 360, heightDp = 420, showBackground = true)
@Composable
fun ToolImageStripPreview() {
    AttachmentPreviewShell {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
        ) {
            StepsGroup(
                steps = listOf(
                    ChatMessage(
                        id = "t1",
                        role = Role.ASSISTANT,
                        kind = ChatMessage.Kind.TOOL,
                        tool = io.qwenpaw.node.data.stream.ToolCard(
                            callId = "call_v",
                            name = "view_image",
                            arguments = """{"image_path":"/tmp/a.png"}""",
                            output = """[{"type":"text","text":"Image loaded: a.png"}]""",
                            done = true,
                            images = listOf(
                                io.qwenpaw.node.data.stream.ToolImage(
                                    source = PREVIEW_PNG_DATA_URI,
                                    name = "a.png",
                                ),
                            ),
                        ),
                    ),
                ),
                defaultExpanded = true,
                // data URI 由真实 loader 本地解码，不需要联网。
                imageLoader = remember { ChatImageLoader() },
                connection = io.qwenpaw.node.data.remote.Connection(
                    baseUrl = "http://127.0.0.1:8088",
                    token = null,
                ),
                onImageClick = {},
            )
        }
    }
}

/** 64×64 纯蓝 PNG，预览不联网。 */
private const val PREVIEW_PNG_DATA_URI =
    "data:image/png;base64," +
        "iVBORw0KGgoAAAANSUhEUgAAAEAAAABACAIAAAAlC+aJAAAAeklEQVR4nO3PUQkAIBTAwBfROEY0liH8" +
        "OITBAtxm7fN1wwUNaEEDWtCAFjSgBQ1oQQNa0IAWNKAFDWhBA1rQgBY0oAUNaEEDWtCAFjSgBQ1oQQNa" +
        "0IAWNKAFDWhBA1rQgBY0oAUNaEEDWtCAFjSgBQ1oQQNa0IAWPHYBCMQBeLT8JuIAAAAASUVORK5CYII="
