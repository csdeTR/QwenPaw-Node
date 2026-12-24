package io.qwenpaw.node.localplugin.handlers

import io.qwenpaw.node.localplugin.model.PluginHandlers

/**
 * 代码语言与 MIME 的匹配规则。
 *
 * 独立成纯函数，聊天页与插件注册表共用，也方便 JVM 单测覆盖别名和通配符。
 * 语言名大小写不敏感，常见扩展名先归一到规范名再比较；MIME 支持类型级与全局
 * 通配，`text` 类型级通配因此自然覆盖所有文本类型。
 */
object HandlerMatcher {

    private val languageAliases = mapOf(
        "js" to "javascript",
        "javascript" to "javascript",
        "mjs" to "javascript",
        "cjs" to "javascript",
        "jsx" to "javascript",
        "ts" to "typescript",
        "typescript" to "typescript",
        "tsx" to "typescript",
        "py" to "python",
        "python" to "python",
        "python3" to "python",
        "yml" to "yaml",
        "yaml" to "yaml",
        "sh" to "shell",
        "bash" to "shell",
        "zsh" to "shell",
        "shell" to "shell",
        "md" to "markdown",
        "markdown" to "markdown",
        "puml" to "plantuml",
        "plantuml" to "plantuml",
        "kt" to "kotlin",
        "kts" to "kotlin",
        "kotlin" to "kotlin",
        "rs" to "rust",
        "rust" to "rust",
        "rb" to "ruby",
        "ruby" to "ruby",
        "c" to "c",
        "h" to "c",
        "cpp" to "cpp",
        "cxx" to "cpp",
        "cc" to "cpp",
        "hpp" to "cpp",
        "c++" to "cpp",
        "cs" to "csharp",
        "csharp" to "csharp",
        "go" to "go",
        "golang" to "go",
        "java" to "java",
        "json" to "json",
        "xml" to "xml",
        "html" to "html",
        "css" to "css",
        "sql" to "sql",
        "php" to "php",
        "swift" to "swift",
        "scala" to "scala",
    )

    fun canonicalLanguage(language: String): String {
        val value = language.trim().lowercase().removePrefix(".")
        return languageAliases[value] ?: value
    }

    fun matchesCode(handlers: PluginHandlers, language: String): Boolean {
        val target = canonicalLanguage(language)
        if (target.isEmpty()) return false
        return handlers.codeLanguages.any { canonicalLanguage(it) == target }
    }

    fun normalizeMime(mime: String): String = mime.substringBefore(';').trim().lowercase()

    fun matchesMime(handlers: PluginHandlers, mime: String): Boolean {
        val target = normalizeMime(mime)
        if (target.isEmpty() || !target.contains('/')) return false
        val targetType = target.substringBefore('/')
        return handlers.mimeTypes.any { raw ->
            val pattern = normalizeMime(raw)
            when {
                pattern == "*/*" -> true
                pattern.endsWith("/*") -> pattern.substringBefore('/') == targetType
                else -> pattern == target
            }
        }
    }
}
