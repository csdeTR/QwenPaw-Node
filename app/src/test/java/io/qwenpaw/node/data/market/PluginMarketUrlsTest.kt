package io.qwenpaw.node.data.market

import io.qwenpaw.node.data.model.PluginMarketEntryDto
import io.qwenpaw.node.data.model.PluginMarketLocaleDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginMarketUrlsTest {

    @Test
    fun `market download url strips at and uses owner and name`() {
        val entry = PluginMarketEntryDto(id = "@alice/notes")
        assertEquals(
            "https://platform.agentscope.io/plugins/alice/notes/archive/zip/master",
            buildMarketDownloadUrl(entry),
        )
    }

    @Test
    fun `market download url accepts owner slash name`() {
        assertEquals(
            "https://platform.agentscope.io/plugins/alice/notes/archive/zip/master",
            buildMarketDownloadUrl(PluginMarketEntryDto(id = "alice/notes")),
        )
    }

    @Test
    fun `market download url returns empty for malformed id`() {
        assertEquals("", buildMarketDownloadUrl(PluginMarketEntryDto(id = "notes")))
        assertEquals("", buildMarketDownloadUrl(PluginMarketEntryDto(id = "@a/b/c")))
    }

    @Test
    fun `app detection checks every locale category`() {
        val app = PluginMarketEntryDto(
            locales = mapOf("zh" to PluginMarketLocaleDto(category = "App")),
        )
        val plugin = PluginMarketEntryDto(
            locales = mapOf("zh" to PluginMarketLocaleDto(category = "Agent Tool")),
        )
        assertTrue(isMarketApp(app))
        assertFalse(isMarketApp(plugin))
    }

    @Test
    fun `compat warning follows major label membership`() {
        assertFalse(compatWarning(emptyList(), "2.3.1"))
        assertFalse(compatWarning(listOf("2.x"), "2.3.1"))
        assertTrue(compatWarning(listOf("1.x"), "2.3.1"))
        assertFalse(compatWarning(listOf("1.x", "2.x"), "v2.3.1"))
        assertFalse(compatWarning(listOf("1.x"), "nightly"))
        assertFalse(compatWarning(listOf("1.x"), null))
        assertTrue(compatWarning(listOf("11.x"), "1.0.0"))
    }
}
