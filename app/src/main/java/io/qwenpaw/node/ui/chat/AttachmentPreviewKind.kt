package io.qwenpaw.node.ui.chat

import io.qwenpaw.node.data.stream.ChatAttachment
import io.qwenpaw.node.ui.workspace.DownloadPolicy

/** 聊天附件的预览方式。图片走缩放查看，文本与 PDF 在应用内渲染，其余只给元数据与下载。 */
enum class AttachmentPreviewKind {
    IMAGE,
    TEXT,
    MARKDOWN,
    CSV,
    PDF,
    UNSUPPORTED,
}

private val TEXT_EXTENSIONS = setOf(
    "txt", "text", "log", "json", "xml", "yaml", "yml", "toml", "ini", "conf", "cfg",
    "sh", "bash", "zsh", "kt", "kts", "java", "py", "js", "ts", "tsx", "jsx",
    "html", "htm", "css", "scss", "sql", "c", "h", "cpp", "hpp", "go", "rs", "rb",
    "php", "properties", "env", "diff", "patch",
)

/** 按 MIME 优先、扩展名兜底判断预览方式。 */
fun attachmentPreviewKind(attachment: ChatAttachment): AttachmentPreviewKind {
    if (attachment.isImage) return AttachmentPreviewKind.IMAGE
    val extension = attachment.displayName.substringAfterLast('.', "").lowercase()
    return when (extension) {
        "md", "markdown" -> AttachmentPreviewKind.MARKDOWN
        "csv", "tsv" -> AttachmentPreviewKind.CSV
        "pdf" -> AttachmentPreviewKind.PDF
        in TEXT_EXTENSIONS -> AttachmentPreviewKind.TEXT
        else -> AttachmentPreviewKind.UNSUPPORTED
    }
}

/** 文本预览截断上限；CSV 额外限制总行数，避免把整张表一次铺开。 */
const val ATTACHMENT_TEXT_MAX_CHARS = 200_000
const val ATTACHMENT_CSV_MAX_ROWS = 200

fun limitAttachmentPreviewText(
    text: String,
    kind: AttachmentPreviewKind,
    maxChars: Int = ATTACHMENT_TEXT_MAX_CHARS,
    maxCsvRows: Int = ATTACHMENT_CSV_MAX_ROWS,
): String {
    val byRows = if (kind == AttachmentPreviewKind.CSV) {
        text.lineSequence().take(maxCsvRows).joinToString("\n")
    } else {
        text
    }
    return if (byRows.length > maxChars) byRows.take(maxChars) else byRows
}

fun formatAttachmentSize(sizeBytes: Long?): String? =
    sizeBytes?.takeIf { it >= 0 }?.let { DownloadPolicy.formatBytes(it) }
