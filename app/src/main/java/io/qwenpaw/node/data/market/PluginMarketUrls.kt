package io.qwenpaw.node.data.market

import io.qwenpaw.node.data.model.PluginMarketEntryDto

/** 在线插件市场的 install id 形如 `@owner/name`，下载地址由平台固定规则拼接。 */
fun buildMarketDownloadUrl(entry: PluginMarketEntryDto): String {
    val raw = entry.id.trim().removePrefix("@")
    val parts = raw.split('/')
    if (parts.size != 2 || parts.any { it.isBlank() }) return ""
    return "https://platform.agentscope.io/plugins/${parts[0]}/${parts[1]}/archive/zip/master"
}

/** 市场条目只要任一 locale 的 category 为 `app`，就按应用处理。 */
fun isMarketApp(entry: PluginMarketEntryDto): Boolean =
    entry.locales?.values?.any { it.category.trim().equals("app", ignoreCase = true) } == true

/** 与官方控制台一致的兼容性判断：版本取主版本，标签需精确包含 `N.x`。 */
fun compatWarning(labels: List<String>, serverVersion: String?): Boolean {
    if (serverVersion.isNullOrBlank() || labels.isEmpty()) return false
    val trimmed = serverVersion.trim().replaceFirst(Regex("^[vV]"), "")
    val major = Regex("^(\\d+)").find(trimmed)?.groupValues?.get(1)
    val expected = major?.let { "$it.x" } ?: return false
    return expected !in labels
}
