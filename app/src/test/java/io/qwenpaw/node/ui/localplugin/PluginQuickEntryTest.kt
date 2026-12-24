package io.qwenpaw.node.ui.localplugin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PluginQuickEntryTest {

    @Test
    fun `parse round trips plugin entry ids`() {
        val entry = PluginQuickEntry.parse("plugin:io.example.notes:index")
        assertEquals("io.example.notes", entry?.pluginId)
        assertEquals("index", entry?.pageId)
        assertEquals("plugin:io.example.notes:index", entry?.entryId)
    }

    @Test
    fun `parse rejects malformed ids`() {
        assertNull(PluginQuickEntry.parse("console:TOOLS"))
        assertNull(PluginQuickEntry.parse("plugin:"))
        assertNull(PluginQuickEntry.parse("plugin:onlyid"))
        assertNull(PluginQuickEntry.parse("plugin:onlyid:"))
    }
}
