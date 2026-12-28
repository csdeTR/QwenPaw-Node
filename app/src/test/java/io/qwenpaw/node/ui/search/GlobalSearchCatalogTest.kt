package io.qwenpaw.node.ui.search

import io.qwenpaw.node.ui.console.ConsoleCatalog
import io.qwenpaw.node.ui.console.ConsoleEntryId
import io.qwenpaw.node.ui.console.ConsoleEntryRoutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 目录与映射的穷举核对。
 *
 * 新增一个控制台入口却忘记补路由，会让搜索结果点下去没有任何反应；
 * 这里对枚举全量检查，比界面点一遍更可靠。
 */
class GlobalSearchCatalogTest {

    @Test
    fun `every console entry route resolves`() {
        ConsoleEntryId.entries.forEach { entry ->
            val route = ConsoleEntryRoutes.routeOf(entry)
            assertTrue("empty route for $entry", route.isNotBlank())
            assertFalse("route for $entry should not be a pattern", route.contains("{"))
        }
    }

    @Test
    fun `catalog entries all carry a route`() {
        GlobalSearchCatalog.entries.forEach { item ->
            assertNotNull("missing route for ${item.id}", item.route)
            assertTrue(item.route!!.isNotBlank())
        }
    }

    @Test
    fun `catalog covers every console catalog entry`() {
        assertEquals(
            ConsoleCatalog.allEntries.map { "entry:${it.id.name}" },
            GlobalSearchCatalog.entries.map { it.id },
        )
    }

    @Test
    fun `settings targets carry settings routes`() {
        GlobalSearchCatalog.settings.forEach { item ->
            assertTrue("bad route for ${item.id}: ${item.route}", item.route!!.startsWith("settings?open="))
        }
    }

    @Test
    fun `actions keep their fixed order`() {
        assertEquals(
            listOf(
                "action:new_chat",
                "action:chat_search",
                "action:terminal",
                "action:inbox",
                "action:workspace",
                "action:voice",
            ),
            GlobalSearchCatalog.actions.map { it.id },
        )
    }
}
