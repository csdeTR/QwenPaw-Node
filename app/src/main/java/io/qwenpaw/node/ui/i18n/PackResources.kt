package io.qwenpaw.node.ui.i18n

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.icu.text.PluralRules
import android.util.DisplayMetrics
import io.qwenpaw.node.data.languagepack.LanguagePackDto
import java.util.Locale

/**
 * 叠加语言包的 Resources。
 *
 * 只拦截取文案的方法；包内未命中的键交给 super（`values/` 简体中文）。
 * id → 资源名走 [Resources.getResourceName] 惰性缓存：release 资源压缩删掉的
 * 键会抛 NotFoundException，按「无包词条」处理。资源 id 从不重编号，因此这里
 * 不需要反射 R 类，也不需要额外的 keep 规则。
 */
internal class PackResources(
    assets: AssetManager,
    metrics: DisplayMetrics,
    config: Configuration,
    private val pack: LanguagePackDto,
) : Resources(assets, metrics, config) {

    private val nameCache = HashMap<Int, Pair<String, String>?>()

    private val appLocale: Locale
        get() = configuration.locales[0] ?: Locale.ROOT

    private val pluralRules: PluralRules by lazy { PluralRules.forLocale(appLocale) }

    /** 返回资源类型（`string` / `plurals`）与条目名。 */
    private fun entryOf(id: Int): Pair<String, String>? = synchronized(nameCache) {
        nameCache.getOrPut(id) {
            runCatching { super.getResourceName(id) }.getOrNull()?.let { full ->
                val colon = full.indexOf(':')
                val slash = full.indexOf('/', startIndex = colon + 1)
                if (colon < 0 || slash < 0) {
                    null
                } else {
                    full.substring(colon + 1, slash) to full.substring(slash + 1)
                }
            }
        }
    }

    private fun stringValue(id: Int): String? =
        entryOf(id)?.takeIf { it.first == "string" }?.let { pack.strings[it.second] }

    private fun pluralValue(id: Int, quantity: Int): String? {
        val entry = entryOf(id)?.takeIf { it.first == "plurals" } ?: return null
        val forms = pack.plurals[entry.second] ?: return null
        if (forms.isEmpty()) return null
        val category = runCatching { pluralRules.select(quantity.toDouble()) }.getOrDefault("other")
        return forms[category] ?: forms["other"]
    }

    private fun format(text: String, args: Array<out Any>): String? =
        if (args.isEmpty()) {
            text
        } else {
            runCatching { String.format(appLocale, text, *args) }.getOrNull()
        }

    override fun getString(id: Int): String = stringValue(id) ?: super.getString(id)

    override fun getString(id: Int, vararg formatArgs: Any): String {
        val value = stringValue(id) ?: return super.getString(id, *formatArgs)
        return format(value, formatArgs) ?: super.getString(id, *formatArgs)
    }

    override fun getText(id: Int): CharSequence = stringValue(id) ?: super.getText(id)

    override fun getText(id: Int, def: CharSequence?): CharSequence =
        stringValue(id) ?: super.getText(id, def)

    override fun getQuantityText(id: Int, quantity: Int): CharSequence =
        pluralValue(id, quantity) ?: super.getQuantityText(id, quantity)

    override fun getQuantityString(id: Int, quantity: Int): String =
        pluralValue(id, quantity) ?: super.getQuantityString(id, quantity)

    override fun getQuantityString(id: Int, quantity: Int, vararg formatArgs: Any): String {
        val value = pluralValue(id, quantity) ?: return super.getQuantityString(id, quantity, *formatArgs)
        return format(value, formatArgs) ?: super.getQuantityString(id, quantity, *formatArgs)
    }
}

/** 已激活语言包时的 Context 包装；除 Resources 外全部委托给内层 Context。 */
internal class PackContextWrapper(
    base: Context,
    private val wrapped: Resources,
) : ContextWrapper(base) {
    override fun getResources(): Resources = wrapped
}
