package io.qwenpaw.node.localplugin

import io.qwenpaw.node.localplugin.index.OFFICIAL_SOURCE_ID
import io.qwenpaw.node.localplugin.index.PluginSource
import io.qwenpaw.node.localplugin.index.PluginSourceCodec
import io.qwenpaw.node.localplugin.index.isValidSourceUrl
import io.qwenpaw.node.localplugin.index.officialSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginSourceStoreTest {

    @Test
    fun `codec round trip keeps fields and defaults`() {
        val source = PluginSource(
            id = "source-1",
            title = "示例来源",
            url = "https://example.com/plugins/index.json",
            enabled = true,
            sort = 2,
            addedAt = 123L,
            official = false,
        )
        val decoded = PluginSourceCodec.decode(PluginSourceCodec.encode(listOf(source)))
        assertEquals(listOf(source), decoded)
    }

    @Test
    fun `codec ignores unknown fields`() {
        val raw = """
            [{"id":"official","title":"QwenPaw","url":"https://example.com/index.json","future":1}]
        """.trimIndent()
        val decoded = PluginSourceCodec.decode(raw)
        assertEquals(1, decoded.size)
        assertEquals("official", decoded.single().id)
        assertTrue(decoded.single().official.not())
    }

    @Test
    fun `codec returns empty list for corrupt data`() {
        assertTrue(PluginSourceCodec.decode("not json").isEmpty())
        assertTrue(PluginSourceCodec.decode(null).isEmpty())
    }

    @Test
    fun `official source has fixed id`() {
        val source = officialSource("https://example.com/plugins/index.json")
        assertEquals(OFFICIAL_SOURCE_ID, source.id)
        assertEquals("QwenPaw Node", source.title)
        assertTrue(source.official)
        assertTrue(source.enabled)
    }

    @Test
    fun `only http and https urls are accepted`() {
        assertTrue(isValidSourceUrl("https://example.com/index.json"))
        assertTrue(isValidSourceUrl("http://example.com/index.json"))
        assertFalse(isValidSourceUrl("file:///tmp/index.json"))
        assertFalse(isValidSourceUrl("ftp://example.com/index.json"))
        assertFalse(isValidSourceUrl("content://x/y"))
        assertFalse(isValidSourceUrl("example.com/index.json"))
        assertFalse(isValidSourceUrl(""))
    }

    @Test
    fun `ensure official migrates legacy title and keeps sort and added time`() {
        val prefs = io.qwenpaw.node.data.terminal.FakeSharedPreferences()
        val user = PluginSource(
            id = "user-1",
            title = "私有市场",
            url = "https://example.com/user.json",
            enabled = true,
            sort = 0,
            addedAt = 123L,
        )
        val legacy = PluginSource(
            id = OFFICIAL_SOURCE_ID,
            title = "QP Node",
            url = "https://example.com/old.json",
            enabled = true,
            sort = 1,
            addedAt = 456L,
            official = true,
        )
        prefs.edit().putString("plugin_sources_json", PluginSourceCodec.encode(listOf(user, legacy))).commit()
        val store = io.qwenpaw.node.localplugin.index.PluginSourceStore(prefs, now = { 999L })

        val sources = store.ensureOfficial(officialSource("https://example.com/plugins/index.json"))

        val migrated = sources.single { it.id == OFFICIAL_SOURCE_ID }
        assertEquals("QwenPaw Node", migrated.title)
        assertEquals("https://example.com/plugins/index.json", migrated.url)
        assertEquals(1, migrated.sort)
        assertEquals(456L, migrated.addedAt)
        assertTrue(migrated.official)
        assertEquals("私有市场", sources.single { it.id == "user-1" }.title)
    }
}
