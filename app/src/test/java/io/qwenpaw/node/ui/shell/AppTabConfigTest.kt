package io.qwenpaw.node.ui.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppTabConfigTest {

    @Test
    fun `home is mandatory but keeps its position`() {
        val tabs = AppTabConfig.normalize(listOf(AppTab.CHATS, AppTab.HOME, AppTab.CONSOLE))
        assertEquals(listOf(AppTab.CHATS, AppTab.HOME, AppTab.CONSOLE), tabs)

        val missingHome = AppTabConfig.normalize(listOf(AppTab.CHATS, AppTab.TERMINAL))
        assertEquals(AppTab.HOME, missingHome.first())
    }

    @Test
    fun `duplicates collapse and empty list falls back to default`() {
        assertEquals(
            listOf(AppTab.HOME, AppTab.AGENTS),
            AppTabConfig.normalize(listOf(AppTab.HOME, AppTab.AGENTS, AppTab.AGENTS)),
        )
        assertEquals(AppTabConfig.DEFAULT, AppTabConfig.normalize(emptyList()))
    }

    @Test
    fun `home cannot be toggled off`() {
        val current = listOf(AppTab.HOME, AppTab.AGENTS)
        assertEquals(current, AppTabConfig.toggle(current, AppTab.HOME))
    }

    @Test
    fun `toggle respects minimum and appends new entries`() {
        val two = listOf(AppTab.HOME, AppTab.AGENTS)
        assertEquals(two, AppTabConfig.toggle(two, AppTab.AGENTS))
        assertEquals(
            listOf(AppTab.HOME, AppTab.AGENTS, AppTab.TERMINAL),
            AppTabConfig.toggle(two, AppTab.TERMINAL),
        )
    }

    @Test
    fun `move reorders without losing entries`() {
        val tabs = AppTabConfig.move(AppTabConfig.DEFAULT, 0, 3)
        assertEquals(listOf(AppTab.AGENTS, AppTab.CHATS, AppTab.CONSOLE, AppTab.HOME), tabs)
        assertTrue(AppTab.HOME in tabs)
    }
}
