package io.qwenpaw.node.data.market

import io.qwenpaw.node.data.model.InstallationOriginDto
import io.qwenpaw.node.data.model.PluginCatalogEntryDto
import io.qwenpaw.node.data.model.PluginMarketEntryDto
import java.net.URI

private const val PLATFORM_PLUGIN_BASE = "https://platform.agentscope.io/plugins"
private val PLATFORM_SLUG = Regex("^[A-Za-z0-9][A-Za-z0-9._-]*$")

/** 在线插件市场的 install id 形如 `@owner/name`，下载地址由平台固定规则拼接。 */
fun buildMarketDownloadUrl(entry: PluginMarketEntryDto): String {
    val raw = entry.id.trim().removePrefix("@")
    val parts = raw.split('/')
    if (parts.size != 2 || parts.any { it.isBlank() }) return ""
    return "https://platform.agentscope.io/plugins/${parts[0]}/${parts[1]}/archive/zip/master"
}

/** 从 `@owner/name`、`/plugins/@owner/name` 或完整平台地址中取详情 slug。 */
fun platformPluginSlug(idOrUrl: String?): String? {
    val raw = idOrUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val path = if (raw.startsWith("http://") || raw.startsWith("https://")) {
        runCatching { URI(raw).path }.getOrNull()
    } else {
        raw
    } ?: return null
    val slug = path.trimEnd('/').substringAfterLast('/')
    return slug.takeIf { PLATFORM_SLUG.matches(it) }
}

fun buildPlatformPluginDetailUrlFromId(idOrUrl: String?): String? {
    val slug = platformPluginSlug(idOrUrl) ?: return null
    return "$PLATFORM_PLUGIN_BASE/$slug"
}

/** 已安装项的安装来源优先；本地安装没有来源时返回 null。 */
fun buildPlatformPluginDetailUrl(origin: InstallationOriginDto?): String? {
    if (origin == null) return null
    return buildPlatformPluginDetailUrlFromId(origin.resourceId)
        ?: buildPlatformPluginDetailUrlFromId(origin.sourceUrl)
}

/** 市场条目的 `details_url` 可信时直接用，否则按 id 推导。 */
fun buildMarketDetailUrl(entry: PluginMarketEntryDto): String? {
    val details = entry.detailsUrl.trim()
    if (details.startsWith("http://") || details.startsWith("https://")) {
        return details
    }
    return buildPlatformPluginDetailUrlFromId(entry.id)
}

fun buildCatalogDetailUrl(entry: PluginCatalogEntryDto): String? =
    buildPlatformPluginDetailUrlFromId(entry.pluginId)
        ?: buildPlatformPluginDetailUrlFromId(entry.id)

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
