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
        get() = normalizeAttachmentName(fileName, url).ifBlank { url }

    /** 文件信息卡展示的完整存储名：保留服务端 `uuid_` 前缀，不可用于保存名。 */
    val storedName: String
        get() = storedAttachmentName(url).ifBlank { displayName }
}

/**
 * 取附件 URL 末段的文件名。
 *
 * 服务端把上传文件存成 `32 位 uuid hex + "_" + 原始名`，但历史消息正文的
 * `file_name` 字段保存的是原始名；只有旧协议或 URL 回退时才需要从这里还原。
 */
fun storedAttachmentName(url: String): String {
    if (url.startsWith("data:", ignoreCase = true)) return ""
    return url.substringBefore('?').substringBefore('#').substringAfterLast('/')
}

/** 去掉服务端存储文件名的 32 位十六进制前缀（`uuid4().hex + "_"`）。 */
fun stripStoredFilePrefix(name: String): String =
    name.replaceFirst(Regex("^[0-9a-fA-F]{32}_"), "")

/**
 * 归一化历史或缓存里的附件展示名。
 *
 * - 显式原始名（`file_name`）原样保留，即使它本身碰巧像存储名；
 * - 旧缓存把 URL 末段当成了 `fileName`，与 URL 末段相等时去掉存储前缀；
 * - `fileName` 为空时回退到 URL 末段并去前缀。
 */
fun normalizeAttachmentName(fileName: String, url: String): String {
    val stored = storedAttachmentName(url)
    return when {
        fileName.isBlank() -> stripStoredFilePrefix(stored)
        stored.isNotBlank() && fileName == stored -> stripStoredFilePrefix(fileName)
        else -> fileName
    }
}

fun inferImageAttachment(name: String, mimeType: String? = null): Boolean {
    if (!mimeType.isNullOrBlank()) return mimeType.startsWith("image/", ignoreCase = true)
    val lower = name.lowercase()
    return IMAGE_EXTENSIONS.any { lower.endsWith(it) }
}

private val IMAGE_EXTENSIONS = listOf(".png", ".jpg", ".jpeg", ".webp", ".gif", ".bmp")
