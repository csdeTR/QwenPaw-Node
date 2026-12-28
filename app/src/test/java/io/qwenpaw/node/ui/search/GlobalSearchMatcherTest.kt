package io.qwenpaw.node.ui.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 全局搜索的匹配规则：大小写、中文子串、空查询默认、会话条数与归档过滤。 */
class GlobalSearchMatcherTest {

    private val chats = listOf(
        GlobalChatHit("c1", "修复扫码问题", "", "2026-12-27T10:00:00", archived = false),
        GlobalChatHit("c2", "Weekly report", "", "2026-12-26T10:00:00", archived = false),
        GlobalChatHit("c3", "Older chat", "", "2026-12-20T10:00:00", archived = false),
        GlobalChatHit("c4", "Archived chat", "", "2026-12-28T10:00:00", archived = true),
        GlobalChatHit("c5", "Another", "", "2026-12-19T10:00:00", archived = false),
        GlobalChatHit("c6", "Sixth", "", "2026-12-18T10:00:00", archived = false),
        GlobalChatHit("c7", "Seventh", "", "2026-12-17T10:00:00", archived = false),
    )

    private val catalog = listOf(
        GlobalSearchItem(GlobalSearchKind.ENTRY, "entry:x", 0, titleOverride = "频道", route = "console/channels"),
        GlobalSearchItem(GlobalSearchKind.ENTRY, "entry:y", 0, titleOverride = "模型与提供商", route = "console/models"),
        GlobalSearchItem(
            GlobalSearchKind.SETTING, "setting:z", 0,
            titleOverride = "外观", subtitleOverride = "深浅色、字号", route = "settings?open=appearance",
        ),
        GlobalSearchItem(GlobalSearchKind.ACTION, "action:a", 0, titleOverride = "新建对话", route = null),
    )

    private fun match(query: String) = GlobalSearchMatcher.match(
        query = query,
        chats = chats,
        catalog = catalog,
        titleOf = { it.titleOverride.orEmpty() },
        subtitleOf = { it.subtitleOverride.orEmpty() },
    )

    @Test
    fun `empty query shows actions and five most recent chats`() {
        val result = match("")
        assertEquals(listOf(GlobalSearchKind.ACTION, GlobalSearchKind.CHAT), result.groups.map { it.kind })
        val chatGroup = result.groups.first { it.kind == GlobalSearchKind.CHAT }
        assertEquals(listOf("c1", "c2", "c3", "c5", "c6"), chatGroup.items.map { it.id.removePrefix("chat:") })
        assertFalse(result.moreChats)
    }

    @Test
    fun `archived chats never show up`() {
        val result = match("Archived")
        assertTrue(result.groups.isEmpty())
    }

    @Test
    fun `matching is case insensitive`() {
        val result = match("WEEKLY")
        val chatGroup = result.groups.first { it.kind == GlobalSearchKind.CHAT }
        assertEquals(listOf("c2"), chatGroup.items.map { it.id.removePrefix("chat:") })
    }

    @Test
    fun `chinese substring matches entry titles`() {
        val result = match("频道")
        val entryGroup = result.groups.first { it.kind == GlobalSearchKind.ENTRY }
        assertEquals(listOf("entry:x"), entryGroup.items.map { it.id })
    }

    @Test
    fun `subtitle is searchable`() {
        val result = match("字号")
        val settingGroup = result.groups.first { it.kind == GlobalSearchKind.SETTING }
        assertEquals(listOf("setting:z"), settingGroup.items.map { it.id })
    }

    @Test
    fun `more chats is flagged beyond the five item limit`() {
        val manyChats = (1..7).map {
            GlobalChatHit("m$it", "chat $it", "", "2026-12-1$it", archived = false)
        }
        val result = GlobalSearchMatcher.match(
            query = "chat",
            chats = manyChats,
            catalog = catalog,
            titleOf = { it.titleOverride.orEmpty() },
            subtitleOf = { it.subtitleOverride.orEmpty() },
        )
        val chatGroup = result.groups.first { it.kind == GlobalSearchKind.CHAT }
        assertEquals(5, chatGroup.items.size)
        assertTrue(result.moreChats)
    }

    @Test
    fun `no match returns no groups`() {
        assertTrue(match("绝对不存在的关键词").groups.isEmpty())
    }
}
