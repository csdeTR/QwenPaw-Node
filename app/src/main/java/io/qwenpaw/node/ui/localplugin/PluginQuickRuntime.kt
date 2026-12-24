package io.qwenpaw.node.ui.localplugin

import androidx.compose.runtime.compositionLocalOf

/** 首页快捷入口可选的插件页面；由宿主持有，首页与首页设置只读取。 */
data class PluginQuickEntry(
    val pluginId: String,
    val pageId: String,
    val label: String,
) {
    /** 持久化 id 形如 `plugin:<pluginId>:<pageId>`。 */
    val entryId: String get() = "plugin:$pluginId:$pageId"

    companion object {
        fun parse(entryId: String): PluginQuickEntry? {
            if (!entryId.startsWith("plugin:")) return null
            val rest = entryId.removePrefix("plugin:")
            val separator = rest.indexOf(':')
            if (separator <= 0 || separator >= rest.lastIndex) return null
            return PluginQuickEntry(
                pluginId = rest.substring(0, separator),
                pageId = rest.substring(separator + 1),
                label = "",
            )
        }
    }
}

val LocalPluginQuickEntries = compositionLocalOf { emptyList<PluginQuickEntry>() }
