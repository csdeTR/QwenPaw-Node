package io.qwenpaw.node.ui.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppTabConfigTest {

    @Test
    fun homeIsAlwaysPresentAfterNormalize() {
        // 首页必须存在，但允许用户把它放在非第一位。
        assertEquals(listOf(AppTab.AGENTS, AppTab.HOME), AppTabConfig.normalize(listOf(AppTab.AGENTS, AppTab.HOME)))
        // 少于两项时回到默认四项。
        assertEquals(AppTabConfig.DEFAULT, AppTabConfig.normalize(listOf(AppTab.AGENTS)))
        assertEquals(AppTabConfig.DEFAULT, AppTabConfig.normalize(emptyList()))
    }

    @Test
    fun atLeastTwoEntriesRemain() {
        val two = listOf(AppTab.HOME, AppTab.AGENTS)
        val stillTwo = AppTabConfig.toggle(two, AppTab.AGENTS)
        assertEquals(two, stillTwo)
        assertTrue(AppTab.AGENTS in stillTwo)
    }

    @Test
    fun homeCannotBeRemoved() {
        val tabs = listOf(AppTab.HOME, AppTab.AGENTS, AppTab.CHATS)
        assertEquals(tabs, AppTabConfig.toggle(tabs, AppTab.HOME))
    }

    @Test
    fun toggleAddsAndRemoves() {
        val base = listOf(AppTab.HOME, AppTab.AGENTS, AppTab.CHATS, AppTab.CONSOLE)
        val removed = AppTabConfig.toggle(base, AppTab.CHATS)
        assertFalse(AppTab.CHATS in removed)
        val added = AppTabConfig.toggle(removed, AppTab.CHATS)
        assertTrue(AppTab.CHATS in added)
        // 重新加回时追加在末尾，顺序与用户操作一致。
        assertEquals(AppTab.CHATS, added.last())
    }

    @Test
    fun moveReordersWithinBounds() {
        val base = listOf(AppTab.HOME, AppTab.AGENTS, AppTab.CHATS, AppTab.CONSOLE)
        assertEquals(
            listOf(AppTab.HOME, AppTab.CHATS, AppTab.AGENTS, AppTab.CONSOLE),
            AppTabConfig.move(base, 2, 1),
        )
        assertEquals(base, AppTabConfig.move(base, 0, 0))
        assertEquals(base, AppTabConfig.move(base, -1, 2))
        assertEquals(base, AppTabConfig.move(base, 1, 9))
    }
}
