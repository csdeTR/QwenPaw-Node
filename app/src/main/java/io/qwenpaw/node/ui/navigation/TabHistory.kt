package io.qwenpaw.node.ui.navigation

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import io.qwenpaw.node.ui.shell.AppTab

/**
 * 一级 tab 的访问历史。
 *
 * 底栏互切不保留逐 tab 的返回栈，用户按返回应回到「上一个看过的 tab」：
 * 首页 → 智能体 → 控制台，返回回智能体，再返回回首页，最后才交给系统退出。
 * 记录的是最近访问顺序，末尾是当前 tab；不允许相邻重复。
 */
data class TabHistory(val visited: List<AppTab> = emptyList()) {

    val current: AppTab? get() = visited.lastOrNull()

    /** 切到某个 tab：把它挪到末尾，去掉更早的同名记录。 */
    fun visit(tab: AppTab): TabHistory {
        if (visited.lastOrNull() == tab) return this
        val next = (visited - tab).toMutableList()
        next.add(tab)
        return TabHistory(trimmed(next))
    }

    /** 从底层返回上一个 tab；只剩当前项时返回 null，交给系统退出。 */
    fun back(): Pair<TabHistory, AppTab?> {
        if (visited.size <= 1) return this to null
        val next = visited.dropLast(1)
        return TabHistory(next) to next.last()
    }

    /** 底栏配置变化后过滤掉已不存在的 tab。 */
    fun retain(tabs: List<AppTab>): TabHistory {
        val kept = visited.filter { it in tabs }
        return TabHistory(if (kept.isEmpty()) emptyList() else keepLast(kept))
    }

    fun fallback(currentTab: AppTab): TabHistory =
        if (visited.isEmpty()) TabHistory(listOf(currentTab)) else this

    private fun keepLast(items: List<AppTab>): List<AppTab> {
        val ordered = ArrayList<AppTab>(items.size)
        items.forEach { tab ->
            ordered.remove(tab)
            ordered.add(tab)
        }
        return trimmed(ordered)
    }

    companion object {
        const val MAX = 8

        private fun trimmed(items: List<AppTab>): List<AppTab> =
            if (items.size <= MAX) items else items.takeLast(MAX)

        val Saver: Saver<TabHistory, *> = listSaver(
            save = { history -> history.visited.map { it.name } },
            restore = { names ->
                TabHistory(
                    names.mapNotNull { name -> AppTab.entries.firstOrNull { it.name == name } },
                )
            },
        )
    }
}