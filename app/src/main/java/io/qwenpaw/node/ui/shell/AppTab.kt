package io.qwenpaw.node.ui.shell

import android.content.Context

/** 1.0 底栏可放置的入口。 */
enum class AppTab {
    HOME,
    AGENTS,
    CHATS,
    CONSOLE,
    TERMINAL,
    INBOX,
}

/**
 * 底栏配置。
 *
 * 首页必须存在但不必在第一位；其余入口可增减。顺序即底栏顺序。
 */
object AppTabConfig {
    val DEFAULT = listOf(AppTab.HOME, AppTab.AGENTS, AppTab.CHATS, AppTab.CONSOLE)
    const val MIN_TABS = 2

    fun normalize(raw: List<AppTab>): List<AppTab> {
        val unique = raw.filterIndexed { index, tab -> raw.indexOf(tab) == index }
        val base = if (unique.size >= MIN_TABS) unique else DEFAULT
        return if (AppTab.HOME in base) base else listOf(AppTab.HOME) + base
    }

    fun toggle(current: List<AppTab>, tab: AppTab): List<AppTab> {
        if (tab == AppTab.HOME) return current
        val next = if (tab in current) {
            if (current.size <= MIN_TABS) return current
            current - tab
        } else {
            current + tab
        }
        return normalize(next)
    }

    fun move(current: List<AppTab>, from: Int, to: Int): List<AppTab> {
        if (from !in current.indices || to !in current.indices || from == to) return current
        val next = current.toMutableList()
        val moved = next.removeAt(from)
        next.add(to, moved)
        return next
    }
}

/** 底栏配置的持久化。 */
class AppTabPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("qwenpaw_ui", Context.MODE_PRIVATE)

    fun load(): List<AppTab> {
        val raw = prefs.getString(KEY, null) ?: return AppTabConfig.DEFAULT
        val parsed = raw.split(",")
            .mapNotNull { name -> AppTab.entries.firstOrNull { it.name == name } }
        return AppTabConfig.normalize(parsed)
    }

    fun save(tabs: List<AppTab>) {
        prefs.edit().putString(KEY, AppTabConfig.normalize(tabs).joinToString(",") { it.name }).apply()
    }

    private companion object {
        const val KEY = "app_tabs_1_0"
    }
}
