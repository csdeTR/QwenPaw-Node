package io.qwenpaw.node.ui.git

data class GitPathParts(
    val name: String,
    val directory: String,
)

/** 服务端可能返回 `?` 或 `??`，也可能带前后空格；只按首个非空字符判断未跟踪。 */
fun isUntrackedStatus(status: String): Boolean = status.trim().startsWith("?")

/** 徽标只显示一个字符，未知或空状态回落为 `?`。 */
fun statusGlyph(status: String): String {
    val trimmed = status.trim()
    return when {
        trimmed.isEmpty() -> "?"
        trimmed.startsWith("?") -> "?"
        else -> trimmed.first().toString()
    }
}

/** 拆出文件名与上级目录；根目录文件没有上级目录。 */
fun splitGitPath(path: String): GitPathParts {
    val normalized = path.trimEnd('/')
    if (normalized.isEmpty()) return GitPathParts(name = path, directory = "")
    val slash = normalized.lastIndexOf('/')
    return if (slash < 0) {
        GitPathParts(name = normalized, directory = "")
    } else {
        GitPathParts(
            name = normalized.substring(slash + 1),
            directory = normalized.substring(0, slash),
        )
    }
}
