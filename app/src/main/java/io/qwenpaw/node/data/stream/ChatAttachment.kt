package io.qwenpaw.node.data.stream

/**
 * 聊天消息里的一个附件。
 *
 * 输入框、用户气泡、历史映射与缓存共用同一模型；[isImage] 由 MIME 优先、
 * 扩展名兜底判定，发送时据此选择 `image` 或 `file` 内容块。
 */
data class ChatAttachment(
    val id: String,
    val url: String,
    val fileName: String = "",
    val sizeBytes: Long? = null,
    val mimeType: String? = null,
    val isImage: Boolean = false,
) {
    val displayName: String
        get() = fileName.ifBlank { url.substringAfterLast('/') }.ifBlank { url }
}

fun inferImageAttachment(name: String, mimeType: String? = null): Boolean {
    if (!mimeType.isNullOrBlank()) return mimeType.startsWith("image/", ignoreCase = true)
    val lower = name.lowercase()
    return IMAGE_EXTENSIONS.any { lower.endsWith(it) }
}

private val IMAGE_EXTENSIONS = listOf(".png", ".jpg", ".jpeg", ".webp", ".gif", ".bmp")
