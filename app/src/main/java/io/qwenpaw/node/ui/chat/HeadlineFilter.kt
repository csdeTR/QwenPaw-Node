package io.qwenpaw.node.ui.chat

/**
 * 服务端会在后台任务收尾时，往助手消息末尾追加一行 `⟦ 后台任务收尾｜…⟧` 标记。
 * 网页控制台始终隐藏这类标记；客户端把它做成可选项，默认按同样的规则剥离。
 *
 * 规则与 console 的 headlineFilter 一致：
 * - 整行标记（可带 `<!-- -->` 旧式包裹，括号也可为 〚〛）连同整行删除；
 * - 行首出现未闭合的开标记时，删除从标记到行尾的内容（流式半行）；
 * - 删除后折叠多余空行并去掉首尾空白。
 */
object HeadlineFilter {

    private val FULL_LINE = Regex(
        pattern = "^[ \\t]*(?:<!--)?[ \\t]*[⟦〚][ \\t]*(.+?)[ \\t]*[⟧〛][ \\t]*(?:-->)?[ \\t]*(?:\\r?\\n|$)",
        options = setOf(RegexOption.MULTILINE),
    )

    private val TRAILING_PARTIAL = Regex(
        pattern = "(?:<!--[ \\t]*[⟦〚]|(?:^|\\n)[ \\t]*[⟦〚])[^\\r\\n]*$",
    )

    fun stripHeadlines(text: String): String {
        if (text.isEmpty()) return text
        if (!text.contains('⟦') && !text.contains('〚')) return text
        val stripped = FULL_LINE.replace(text, "")
            .replace(TRAILING_PARTIAL, "")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
        return stripped
    }
}
