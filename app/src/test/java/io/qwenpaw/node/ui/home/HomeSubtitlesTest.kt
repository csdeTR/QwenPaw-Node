package io.qwenpaw.node.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeSubtitlesTest {

    @Test
    fun `codec round trip keeps empty list and special characters`() {
        val items = listOf("第一行", "带 \"引号\" 与 \\ 反斜杠", "  空格保留  ")
        val raw = HomeSubtitlesCodec.encode(items)
        assertEquals(items, HomeSubtitlesCodec.decode(raw))

        val empty = HomeSubtitlesCodec.encode(emptyList())
        assertEquals(emptyList<String>(), HomeSubtitlesCodec.decode(empty))
        assertNull(HomeSubtitlesCodec.decode("{broken"))
    }

    @Test
    fun `text parse trims lines and drops empty ones`() {
        val parsed = HomeSubtitlesText.parse("  第一条  \n\n第二条\n   \n第三条\n")
        assertEquals(listOf("第一条", "第二条", "第三条"), parsed)

        val empty = HomeSubtitlesText.parse(" \n\n ")
        assertEquals(emptyList<String>(), empty)
        assertEquals("第一条\n第二条", HomeSubtitlesText.format(listOf("第一条", "第二条")))
    }

    @Test
    fun `legacy preferences extract only an explicit array`() {
        assertNull(HomeSubtitlesCodec.legacyItems(null))
        assertNull(HomeSubtitlesCodec.legacyItems("{}"))
        assertNull(HomeSubtitlesCodec.legacyItems("""{"hitokotoPresets":null}"""))
        assertNull(HomeSubtitlesCodec.legacyItems("{broken"))

        assertEquals(
            listOf("a", "b"),
            HomeSubtitlesCodec.legacyItems("""{"fixedGreeting":"hi","hitokotoPresets":["a","b"]}"""),
        )
        assertEquals(emptyList<String>(), HomeSubtitlesCodec.legacyItems("""{"hitokotoPresets":[]}"""))
    }
}
