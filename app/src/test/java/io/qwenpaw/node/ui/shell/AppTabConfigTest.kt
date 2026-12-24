package io.qwenpaw.node.ui.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppTabConfigTest {

    private fun tab(tab: AppTab) = TabSlot.Builtin(tab)

    private fun plugin(pluginId: String, pageId: String) = TabSlot.Plugin(pluginId, pageId)

    @Test
    fun homeIsAlwaysPresentAfterNormalize() {
        // 首页必须存在，但允许用户把它放在非第一位。
        assertEquals(
            listOf(tab(AppTab.AGENTS), tab(AppTab.HOME)),
            AppTabConfig.normalize(listOf(tab(AppTab.AGENTS), tab(AppTab.HOME))),
        )
        // 缺少首页时补到第一位。
        assertEquals(
            listOf(tab(AppTab.HOME), tab(AppTab.AGENTS), tab(AppTab.CHATS)),
            AppTabConfig.normalize(listOf(tab(AppTab.AGENTS), tab(AppTab.CHATS))),
        )
        // 少于两项时回到默认四项。
        assertEquals(AppTabConfig.DEFAULT, AppTabConfig.normalize(listOf(tab(AppTab.AGENTS))))
        assertEquals(AppTabConfig.DEFAULT, AppTabConfig.normalize(emptyList()))
    }

    @Test
    fun atLeastTwoEntriesRemain() {
        val two = listOf(tab(AppTab.HOME), tab(AppTab.AGENTS))
        val stillTwo = AppTabConfig.toggle(two, tab(AppTab.AGENTS))
        assertEquals(two, stillTwo)
        assertTrue(tab(AppTab.AGENTS) in stillTwo)
    }

    @Test
    fun homeCannotBeRemoved() {
        val tabs = listOf(tab(AppTab.HOME), tab(AppTab.AGENTS), tab(AppTab.CHATS))
        assertEquals(tabs, AppTabConfig.toggle(tabs, tab(AppTab.HOME)))
    }

    @Test
    fun toggleAddsAndRemoves() {
        val base = listOf(tab(AppTab.HOME), tab(AppTab.AGENTS), tab(AppTab.CHATS), tab(AppTab.CONSOLE))
        val removed = AppTabConfig.toggle(base, tab(AppTab.CHATS))
        assertFalse(tab(AppTab.CHATS) in removed)
        val added = AppTabConfig.toggle(removed, tab(AppTab.CHATS))
        assertTrue(tab(AppTab.CHATS) in added)
        // 重新加回时追加在末尾，顺序与用户操作一致。
        assertEquals(tab(AppTab.CHATS), added.last())
    }

    @Test
    fun moveReordersWithinBounds() {
        val base = listOf(tab(AppTab.HOME), tab(AppTab.AGENTS), tab(AppTab.CHATS), tab(AppTab.CONSOLE))
        assertEquals(
            listOf(tab(AppTab.HOME), tab(AppTab.CHATS), tab(AppTab.AGENTS), tab(AppTab.CONSOLE)),
            AppTabConfig.move(base, 2, 1),
        )
        assertEquals(base, AppTabConfig.move(base, 0, 0))
        assertEquals(base, AppTabConfig.move(base, -1, 2))
        assertEquals(base, AppTabConfig.move(base, 1, 9))
    }

    @Test
    fun normalizeDeduplicatesByWire() {
        val duplicate = listOf(
            tab(AppTab.HOME),
            plugin("io.example.plantuml", "main"),
            plugin("io.example.plantuml", "main"),
            tab(AppTab.AGENTS),
        )
        assertEquals(
            listOf(tab(AppTab.HOME), plugin("io.example.plantuml", "main"), tab(AppTab.AGENTS)),
            AppTabConfig.normalize(duplicate),
        )
    }

    @Test
    fun unavailablePluginsAreRemovedWhenKeysProvided() {
        val tabs = listOf(
            tab(AppTab.HOME),
            plugin("io.example.a", "main"),
            plugin("io.example.b", "main"),
            tab(AppTab.AGENTS),
        )
        assertEquals(
            listOf(tab(AppTab.HOME), plugin("io.example.a", "main"), tab(AppTab.AGENTS)),
            AppTabConfig.normalize(tabs, setOf("plugin:io.example.a:main")),
        )
        // 过滤后不足两项时回落默认配置。
        assertEquals(
            AppTabConfig.DEFAULT,
            AppTabConfig.normalize(
                listOf(tab(AppTab.HOME), plugin("io.example.a", "main")),
                emptySet(),
            ),
        )
        // 传 null 时保留插件项，供设置页展示已配置但暂时不可用的槽位。
        assertEquals(tabs, AppTabConfig.normalize(tabs, null))
    }

    @Test
    fun togglePluginAppliesAvailabilityFilter() {
        val base = listOf(tab(AppTab.HOME), tab(AppTab.AGENTS), tab(AppTab.CHATS))
        val added = AppTabConfig.toggle(
            base,
            plugin("io.example.a", "main"),
            setOf("plugin:io.example.a:main"),
        )
        assertEquals(plugin("io.example.a", "main"), added.last())
        val filtered = AppTabConfig.toggle(
            added,
            tab(AppTab.CONSOLE),
            emptySet(),
        )
        assertFalse(plugin("io.example.a", "main") in filtered)
    }
}
