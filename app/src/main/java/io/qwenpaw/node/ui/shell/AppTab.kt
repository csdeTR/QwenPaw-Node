package io.qwenpaw.node.ui.shell

import android.content.Context

/** 1.0 底栏可放置的内建入口。 */
enum class AppTab {
    HOME,
    AGENTS,
    CHATS,
    CONSOLE,
    TERMINAL,
    INBOX,
}

/**
 * 底栏上的一个槽位：内建入口或插件页面。
 *
 * 持久化与历史只使用 [wire]：内建项是枚举名，插件项是 `plugin:<pluginId>:<pageId>`。
 */
sealed interface TabSlot {
    val wire: String

    data class Builtin(val tab: AppTab) : TabSlot {
        override val wire: String get() = tab.name
    }

    data class Plugin(val pluginId: String, val pageId: String) : TabSlot {
        override val wire: String get() = "plugin:$pluginId:$pageId"
    }

    companion object {
        fun fromWire(value: String): TabSlot? {
            if (value.startsWith(PLUGIN_PREFIX)) {
                val rest = value.removePrefix(PLUGIN_PREFIX)
                val separator = rest.indexOf(':')
                if (separator <= 0 || separator == rest.lastIndex) return null
                return Plugin(rest.substring(0, separator), rest.substring(separator + 1))
            }
            return AppTab.entries.firstOrNull { it.name == value }?.let { Builtin(it) }
        }

        private const val PLUGIN_PREFIX = "plugin:"
    }
}

/** 底栏设置里的插件页面候选；只承载界面展示数据，不代表插件注册表。 */
data class PluginTabOption(val pluginId: String, val pageId: String, val title: String)

/**
 * 底栏配置。
 *
 * 首页必须存在但不必在第一位；其余入口可增减。顺序即底栏顺序。
 */
object AppTabConfig {
    val DEFAULT: List<TabSlot> = listOf(
        TabSlot.Builtin(AppTab.HOME),
        TabSlot.Builtin(AppTab.AGENTS),
        TabSlot.Builtin(AppTab.CHATS),
        TabSlot.Builtin(AppTab.CONSOLE),
    )
    const val MIN_TABS = 2

    /**
     * 去重并按可用性过滤插件项；至少保留两项且首页必须在场。
     *
     * [availablePluginKeys] 为 null 时不做插件可用性过滤；非 null 时元素为
     * [TabSlot.Plugin.wire]（也兼容 `pluginId:pageId`），不在集合里的插件项会被
     * 移除（插件已卸载或禁用）。
     */
    fun normalize(raw: List<TabSlot>, availablePluginKeys: Set<String>? = null): List<TabSlot> {
        val unique = raw.distinctBy { it.wire }
            .filter { slot ->
                when (slot) {
                    is TabSlot.Builtin -> true
                    is TabSlot.Plugin -> availablePluginKeys == null ||
                        slot.wire in availablePluginKeys ||
                        "${slot.pluginId}:${slot.pageId}" in availablePluginKeys
                }
            }
        val base = if (unique.size >= MIN_TABS) unique else DEFAULT
        val home = TabSlot.Builtin(AppTab.HOME)
        return if (home in base) base else listOf(home) + base
    }

    fun toggle(
        current: List<TabSlot>,
        slot: TabSlot,
        availablePluginKeys: Set<String>? = null,
    ): List<TabSlot> {
        if (slot == TabSlot.Builtin(AppTab.HOME)) return current
        val next = if (slot in current) {
            if (current.size <= MIN_TABS) return current
            current - slot
        } else {
            current + slot
        }
        return normalize(next, availablePluginKeys)
    }

    fun move(current: List<TabSlot>, from: Int, to: Int): List<TabSlot> {
        if (from !in current.indices || to !in current.indices || from == to) return current
        val next = current.toMutableList()
        val moved = next.removeAt(from)
        next.add(to, moved)
        return next
    }
}

/** 底栏配置的持久化。1.1 起支持插件页面；旧键保留，降级回 1.0 时不丢配置。 */
class AppTabPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("qwenpaw_ui", Context.MODE_PRIVATE)

    fun load(): List<TabSlot> {
        prefs.getString(KEY_1_1, null)?.let { raw ->
            return AppTabConfig.normalize(decodeTabSlots(raw))
        }
        // 1.0 只有内建枚举名；迁移后不删除旧键，旧版本仍能读到原配置。
        prefs.getString(KEY_1_0, null)?.let { raw ->
            return AppTabConfig.normalize(decodeLegacyTabSlots(raw))
        }
        return AppTabConfig.DEFAULT
    }

    fun save(tabs: List<TabSlot>) {
        prefs.edit().putString(KEY_1_1, encodeTabSlots(AppTabConfig.normalize(tabs))).apply()
    }

    private companion object {
        const val KEY_1_1 = "app_tabs_1_1"
        const val KEY_1_0 = "app_tabs_1_0"
    }
}

/** `app_tabs_1_1` 的线格式：逗号分隔的 [TabSlot.wire]。 */
internal fun decodeTabSlots(raw: String): List<TabSlot> =
    raw.split(',').mapNotNull { value -> TabSlot.fromWire(value) }

/** 1.0 旧键的线格式：逗号分隔的 [AppTab.name]。 */
internal fun decodeLegacyTabSlots(raw: String): List<TabSlot> =
    raw.split(',').mapNotNull { name ->
        AppTab.entries.firstOrNull { it.name == name }?.let { TabSlot.Builtin(it) }
    }

internal fun encodeTabSlots(tabs: List<TabSlot>): String = tabs.joinToString(",") { it.wire }
