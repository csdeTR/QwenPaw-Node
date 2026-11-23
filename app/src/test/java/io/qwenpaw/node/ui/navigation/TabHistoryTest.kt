package io.qwenpaw.node.ui.navigation

import io.qwenpaw.node.ui.shell.AppTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TabHistoryTest {

    @Test
    fun visitKeepsCurrentAtEndWithoutAdjacentDuplicates() {
        val history = TabHistory().visit(AppTab.HOME).visit(AppTab.AGENTS)
        assertEquals(listOf(AppTab.HOME, AppTab.AGENTS), history.visited)
        assertEquals(AppTab.AGENTS, history.current)

        val again = history.visit(AppTab.AGENTS)
        assertEquals(history, again)
    }

    @Test
    fun revisitMovesTabToEnd() {
        val history = TabHistory(listOf(AppTab.HOME, AppTab.AGENTS, AppTab.CONSOLE))
            .visit(AppTab.AGENTS)
        assertEquals(listOf(AppTab.HOME, AppTab.CONSOLE, AppTab.AGENTS), history.visited)
    }

    @Test
    fun backReturnsPreviousTabAndTrimsHistory() {
        val history = TabHistory(listOf(AppTab.HOME, AppTab.AGENTS, AppTab.CONSOLE))
        val (next, target) = history.back()
        assertEquals(AppTab.AGENTS, target)
        assertEquals(listOf(AppTab.HOME, AppTab.AGENTS), next.visited)
        assertEquals(AppTab.AGENTS, next.current)
    }

    @Test
    fun backAtFirstTabDefersToSystem() {
        val history = TabHistory(listOf(AppTab.HOME))
        val (next, target) = history.back()
        assertNull(target)
        assertEquals(history, next)
    }

    @Test
    fun backAtEmptyHistoryDefersToSystem() {
        val (_, target) = TabHistory().back()
        assertNull(target)
    }

    @Test
    fun historyNeverExceedsTabCountOrCap() {
        var history = TabHistory()
        val tabs = AppTab.entries
        repeat(20) { index ->
            history = history.visit(tabs[index % tabs.size])
        }
        // 去重后每条 tab 最多出现一次，上限 8 只是防御性边界。
        assertEquals(tabs.size, history.visited.size)
        assertTrue(history.visited.size <= TabHistory.MAX)
    }

    /** 回到首页后再次进入，首页也不能重复堆在历史里。 */
    @Test
    fun repeatedHomeVisitsDoNotGrowHistory() {
        val history = TabHistory(listOf(AppTab.HOME, AppTab.AGENTS))
            .visit(AppTab.HOME)
            .visit(AppTab.AGENTS)
            .visit(AppTab.HOME)
        assertEquals(listOf(AppTab.AGENTS, AppTab.HOME), history.visited)
    }

    @Test
    fun retainFiltersRemovedTabs() {
        val history = TabHistory(listOf(AppTab.HOME, AppTab.AGENTS, AppTab.TERMINAL))
        val kept = history.retain(listOf(AppTab.HOME, AppTab.AGENTS, AppTab.CHATS, AppTab.CONSOLE))
        assertEquals(listOf(AppTab.HOME, AppTab.AGENTS), kept.visited)
        assertEquals(AppTab.AGENTS, kept.current)
    }

    @Test
    fun retainAllRemovedYieldsEmptyHistoryThenFallback() {
        val history = TabHistory(listOf(AppTab.TERMINAL))
        val kept = history.retain(listOf(AppTab.HOME, AppTab.AGENTS, AppTab.CHATS, AppTab.CONSOLE))
        assertEquals(TabHistory(), kept)
        assertEquals(listOf(AppTab.HOME), kept.fallback(AppTab.HOME).visited)
    }
}