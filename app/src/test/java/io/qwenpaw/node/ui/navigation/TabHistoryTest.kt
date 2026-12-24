package io.qwenpaw.node.ui.navigation

import io.qwenpaw.node.ui.shell.AppTab
import io.qwenpaw.node.ui.shell.TabSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TabHistoryTest {

    private fun tab(tab: AppTab) = TabSlot.Builtin(tab)

    @Test
    fun visitKeepsCurrentAtEndWithoutAdjacentDuplicates() {
        val history = TabHistory().visit(tab(AppTab.HOME)).visit(tab(AppTab.AGENTS))
        assertEquals(listOf(tab(AppTab.HOME), tab(AppTab.AGENTS)), history.visited)
        assertEquals(tab(AppTab.AGENTS), history.current)

        val again = history.visit(tab(AppTab.AGENTS))
        assertEquals(history, again)
    }

    @Test
    fun revisitMovesTabToEnd() {
        val history = TabHistory(listOf(tab(AppTab.HOME), tab(AppTab.AGENTS), tab(AppTab.CONSOLE)))
            .visit(tab(AppTab.AGENTS))
        assertEquals(
            listOf(tab(AppTab.HOME), tab(AppTab.CONSOLE), tab(AppTab.AGENTS)),
            history.visited,
        )
    }

    @Test
    fun backReturnsPreviousTabAndTrimsHistory() {
        val history = TabHistory(
            listOf(tab(AppTab.HOME), tab(AppTab.AGENTS), tab(AppTab.CONSOLE)),
        )
        val (next, target) = history.back()
        assertEquals(tab(AppTab.AGENTS), target)
        assertEquals(listOf(tab(AppTab.HOME), tab(AppTab.AGENTS)), next.visited)
        assertEquals(tab(AppTab.AGENTS), next.current)
    }

    @Test
    fun backAtFirstTabDefersToSystem() {
        val history = TabHistory(listOf(tab(AppTab.HOME)))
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
        val tabs = AppTab.entries.map { tab(it) }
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
        val history = TabHistory(listOf(tab(AppTab.HOME), tab(AppTab.AGENTS)))
            .visit(tab(AppTab.HOME))
            .visit(tab(AppTab.AGENTS))
            .visit(tab(AppTab.HOME))
        assertEquals(listOf(tab(AppTab.AGENTS), tab(AppTab.HOME)), history.visited)
    }

    @Test
    fun retainFiltersRemovedTabs() {
        val history = TabHistory(
            listOf(tab(AppTab.HOME), tab(AppTab.AGENTS), tab(AppTab.TERMINAL)),
        )
        val kept = history.retain(
            listOf(
                tab(AppTab.HOME),
                tab(AppTab.AGENTS),
                tab(AppTab.CHATS),
                tab(AppTab.CONSOLE),
            ),
        )
        assertEquals(listOf(tab(AppTab.HOME), tab(AppTab.AGENTS)), kept.visited)
        assertEquals(tab(AppTab.AGENTS), kept.current)
    }

    @Test
    fun retainAllRemovedYieldsEmptyHistoryThenFallback() {
        val history = TabHistory(listOf(tab(AppTab.TERMINAL)))
        val kept = history.retain(
            listOf(
                tab(AppTab.HOME),
                tab(AppTab.AGENTS),
                tab(AppTab.CHATS),
                tab(AppTab.CONSOLE),
            ),
        )
        assertEquals(TabHistory(), kept)
        assertEquals(listOf(tab(AppTab.HOME)), kept.fallback(tab(AppTab.HOME)).visited)
    }

    @Test
    fun pluginSlotsParticipateInHistory() {
        val plugin = TabSlot.Plugin("io.example.plantuml", "main")
        val history = TabHistory().visit(tab(AppTab.HOME)).visit(plugin)
        assertEquals(listOf(tab(AppTab.HOME), plugin), history.visited)
        val (next, target) = history.back()
        assertEquals(tab(AppTab.HOME), target)
        assertEquals(listOf(tab(AppTab.HOME)), next.visited)
    }
}
