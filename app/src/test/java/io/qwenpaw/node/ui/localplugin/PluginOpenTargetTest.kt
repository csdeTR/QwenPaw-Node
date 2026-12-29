package io.qwenpaw.node.ui.localplugin

import io.qwenpaw.node.localplugin.model.Placement
import io.qwenpaw.node.localplugin.registry.PluginPageRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PluginOpenTargetTest {

    private fun page(pageId: String, placement: Placement = Placement.HOME) = PluginPageRef(
        pluginId = "io.example.one",
        pluginName = "Example",
        pageId = pageId,
        title = pageId,
        iconFile = null,
        placement = placement,
        sourceId = "official",
    )

    @Test
    fun `single page opens directly regardless of default`() {
        val page = page("index")
        assertEquals(page, resolveDefaultPluginPage(listOf(page), "docs"))
    }

    @Test
    fun `multi page default opens directly`() {
        val index = page("index")
        val docs = page("docs")
        assertEquals(docs, resolveDefaultPluginPage(listOf(index, docs), "docs"))
    }

    @Test
    fun `multi page without default falls back to picker`() {
        val pages = listOf(page("index"), page("docs"))
        assertNull(resolveDefaultPluginPage(pages, ""))
    }

    @Test
    fun `stale default falls back to picker`() {
        val pages = listOf(page("index"), page("docs"))
        assertNull(resolveDefaultPluginPage(pages, "removed"))
    }

    @Test
    fun `placement duplicates are collapsed by page id`() {
        val home = page("index", Placement.HOME)
        val tab = page("index", Placement.TAB)
        assertEquals(listOf(home), distinctPluginPages(listOf(home, tab)))
    }
}
