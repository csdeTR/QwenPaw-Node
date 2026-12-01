package io.qwenpaw.node.ui.i18n

import android.content.Context
import io.qwenpaw.node.R
import io.qwenpaw.node.data.languagepack.LanguagePackStore

enum class UiLanguageKind {
    /** 编译进 APK 的默认语言（简体中文）。 */
    BUILT_IN,

    /** 随 APK 内置的语言包（当前为 English），可切换、不可删除。 */
    BUNDLED,

    /** 导入或下载的语言包。 */
    INSTALLED,
}

data class UiLanguage(
    val tag: String,
    val displayName: String,
    val kind: UiLanguageKind,
    /** 对内置英语包键集的覆盖率；无法计算时为 null。 */
    val coveragePercent: Int? = null,
    val version: String = "",
)

/**
 * 可选界面语言的合并列表：内置简体中文 + 内置包 + 已装包。
 *
 * 内置英语包同时是「键清单」：覆盖率以它的键集为分母，
 * 因此不需要在运行时枚举 R 类。
 */
object LanguageCatalog {

    const val ZH_TAG = "zh-CN"

    fun isBuiltInTag(tag: String?): Boolean =
        tag == null || tag.equals(ZH_TAG, ignoreCase = true)

    fun displayName(context: Context, tag: String): String {
        if (isBuiltInTag(tag)) return context.getString(R.string.app_language_zh_cn)
        return LanguagePackStore.of(context).load(tag)?.nativeName?.takeIf { it.isNotBlank() } ?: tag
    }

    fun list(context: Context): List<UiLanguage> {
        val store = LanguagePackStore.of(context)
        val result = mutableListOf(
            UiLanguage(ZH_TAG, context.getString(R.string.app_language_zh_cn), UiLanguageKind.BUILT_IN),
        )
        val referenceKeys = store.load(BUNDLED_EN_TAG)?.strings?.keys
        val tags = LinkedHashSet<String>()
        store.bundledTags().forEach { tags.add(it) }
        store.installedTags().forEach { tags.add(it) }
        for (tag in tags) {
            if (isBuiltInTag(tag)) continue
            val pack = store.load(tag) ?: continue
            val kind = if (store.isBundled(tag)) UiLanguageKind.BUNDLED else UiLanguageKind.INSTALLED
            val coverage = coverageOf(pack.strings.keys, referenceKeys)
            result.add(
                UiLanguage(
                    tag = tag,
                    displayName = pack.nativeName.ifBlank { tag },
                    kind = kind,
                    coveragePercent = coverage,
                    version = pack.version,
                ),
            )
        }
        return result
    }

    /** 语言包键集中有多少属于当前应用的键清单。 */
    fun coverageOf(packKeys: Set<String>, referenceKeys: Set<String>?): Int? {
        if (referenceKeys.isNullOrEmpty()) return null
        return (packKeys.count { it in referenceKeys } * 100 / referenceKeys.size)
    }

    /** 首屏预选：跟随系统（`en` → English），否则简体中文。 */
    fun preselectTag(systemLanguage: String?, availableTags: Set<String>): String =
        when {
            systemLanguage.equals("en", ignoreCase = true) && BUNDLED_EN_TAG in availableTags -> BUNDLED_EN_TAG
            systemLanguage.equals("en", ignoreCase = true) && "en" in availableTags -> "en"
            else -> ZH_TAG
        }

    const val BUNDLED_EN_TAG = "en"
}
