package io.qwenpaw.node.data.model

import java.util.Locale

/** 服务端可能混用 `zh_CN` 与 `zh-CN`，统一成小写 BCP-47 形式。 */
private fun normalizeTag(tag: String): String =
    tag.trim().replace('_', '-').lowercase(Locale.ROOT)

private fun normalizedValues(values: Map<String, String>?): Map<String, String> =
    values.orEmpty().mapNotNull { (tag, text) ->
        val normalized = normalizeTag(tag)
        if (normalized.isBlank() || text.isBlank()) null else normalized to text
    }.toMap()

/**
 * 按当前界面语言选择一条描述。
 *
 * 精确标签优先，其次同语言前缀，最后回退英语；都没有时返回 null。
 */
fun pickLocalized(values: Map<String, String>?, languageTag: String): String? {
    val normalized = normalizedValues(values)
    if (normalized.isEmpty()) return null
    val tag = normalizeTag(languageTag.ifBlank { "zh-CN" })
    normalized[tag]?.let { return it }
    val language = tag.substringBefore('-')
    normalized.entries.firstOrNull {
        it.key == language || it.key.startsWith("$language-")
    }?.let { return it.value }
    normalized["en"]?.let { return it }
    return normalized.entries.firstOrNull { it.key.startsWith("en-") }?.value
}

fun PawAppDto.localizedDescription(languageTag: String): String =
    pickLocalized(descriptionI18n, languageTag) ?: description

fun PluginCatalogEntryDto.localizedDescription(languageTag: String): String =
    pickLocalized(descriptionI18n, languageTag) ?: description

fun PluginMarketEntryDto.localizedDescription(languageTag: String): String =
    pickLocalized(locales?.mapValues { it.value.description }, languageTag).orEmpty()

fun PluginMarketEntryDto.localizedCategory(languageTag: String): String =
    pickLocalized(locales?.mapValues { it.value.category }, languageTag).orEmpty()
