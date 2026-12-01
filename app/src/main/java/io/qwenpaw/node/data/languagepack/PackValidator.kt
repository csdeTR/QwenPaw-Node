package io.qwenpaw.node.data.languagepack

/**
 * 语言包的静态校验规则。
 *
 * 全部是纯函数，便于单测；与 Android 相邻的判断（LTR、资源基线）由调用方
 * 以参数传入，数据层不直接依赖 Resources。
 */
object PackValidator {

    const val MAX_BYTES = 4L * 1024 * 1024
    const val MAX_ENTRIES = 8_000
    const val MAX_NATIVE_NAME = 40

    /** 应用内置语言标签；语言包不能占用。 */
    val BUILT_IN_TAGS = setOf("zh-CN", "zh", "en")

    private val TAG_PATTERN = Regex("^[a-z]{2,3}(-[A-Za-z0-9]{2,8})*$")

    /** `%1$s`、`%s`、`%%`；`%%` 是字面百分号，不参与占位符对齐。 */
    private val PLACEHOLDER = Regex("%(?:%|(\\d+)\\$([a-zA-Z])|([a-zA-Z]))")

    fun isValidTag(tag: String): Boolean = TAG_PATTERN.matches(tag)

    fun isBuiltInTag(tag: String): Boolean =
        BUILT_IN_TAGS.any { it.equals(tag, ignoreCase = true) }

    /** 占位符签名（位置 + 转换字母），用于译文与简体中文基线的对齐检查。 */
    fun placeholderSignature(text: String): List<String> =
        PLACEHOLDER.findAll(text).mapNotNull { match ->
            when {
                match.value == "%%" -> null
                match.groupValues[2].isNotEmpty() -> "${match.groupValues[1]}:${match.groupValues[2]}"
                match.groupValues[3].isNotEmpty() -> "0:${match.groupValues[3]}"
                else -> null
            }
        }.sorted().toList()

    fun placeholderMismatch(base: String, translated: String): Boolean =
        placeholderSignature(base) != placeholderSignature(translated)
}
