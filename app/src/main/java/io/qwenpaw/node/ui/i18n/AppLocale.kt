package io.qwenpaw.node.ui.i18n

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.LocaleList
import io.qwenpaw.node.data.languagepack.LanguagePackStore
import java.util.Locale

/**
 * 语言偏好的读写与 Context 包装。
 *
 * 偏好里存 BCP-47 标签：`zh-CN` 是编译进 APK 的默认语言，其余标签对应
 * 语言包（内置 assets 或已安装文件）。偏好指向不存在的包时强制回退
 * 简体中文——不能落回系统语言，否则英文系统会静默得到英文界面。
 */
object AppLocale {

    const val PREFS_NAME = "qwenpaw_ui"
    const val KEY_LANGUAGE = "app_language"
    const val DEFAULT_TAG = "zh-CN"

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun readTag(prefs: SharedPreferences): String? =
        prefs.getString(KEY_LANGUAGE, null)?.trim()?.takeIf { it.isNotEmpty() }

    fun readTag(context: Context): String? = readTag(prefs(context))

    /** 下一次启动实际生效的语言标签。 */
    fun currentTag(context: Context): String = readTag(context) ?: DEFAULT_TAG

    fun write(prefs: SharedPreferences, tag: String) {
        prefs.edit().putString(KEY_LANGUAGE, tag).apply()
    }

    /** 用已选语言包装 Context；偏好缺失时使用简体中文。 */
    fun wrap(base: Context): Context = wrapFor(base, readTag(base) ?: DEFAULT_TAG)

    /**
     * 按指定标签包装 Context。
     *
     * - `zh-CN`：只覆盖语言的 Context；
     * - 语言包可用：[PackContextWrapper]，`getResources()` 叠加包内文案；
     * - 包缺失/损坏：同样只覆盖语言并落到简体中文。
     */
    fun wrapFor(base: Context, tag: String): Context {
        val pack = if (LanguageCatalog.isBuiltInTag(tag)) {
            null
        } else {
            LanguagePackStore.of(base).load(tag)
        }
        val targetTag = if (pack != null) tag else DEFAULT_TAG
        val locale = Locale.forLanguageTag(targetTag)
        val inner = base.createConfigurationContext(
            localeConfig(Configuration(base.resources.configuration), locale),
        )
        if (pack == null) return inner
        val wrapped = runCatching {
            PackResources(
                inner.resources.assets,
                inner.resources.displayMetrics,
                inner.resources.configuration,
                pack,
            )
        }.getOrNull() ?: return inner
        return PackContextWrapper(inner, wrapped)
    }

    /**
     * 只覆盖语言，其余字段沿用传入的基础配置。
     *
     * 不能复制整份旧 Configuration 再改语言：Activity 重建正是为了拿到新的 uiMode，
     * 整份复制会把旧深浅色一起带回来。函数独立出来也给纯 JVM 单测留出入口。
     */
    fun localeConfig(base: Configuration, locale: Locale): Configuration =
        Configuration(base).apply {
            setLocale(locale)
            setLocales(LocaleList(locale))
        }

    /**
     * 老用户迁移判据：从未选择过语言、但设备上已有实例，说明是升级上来的老用户。
     * 这类用户不显示语言选择页，直接使用简体中文。
     */
    fun shouldMigrateToChinese(languageTag: String?, hasSavedInstances: Boolean): Boolean =
        languageTag.isNullOrBlank() && hasSavedInstances
}
