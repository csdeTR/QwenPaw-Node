package io.qwenpaw.node.localplugin

import io.qwenpaw.node.localplugin.handlers.HandlerMatcher
import io.qwenpaw.node.localplugin.model.PluginHandlers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginHandlersTest {

    @Test
    fun `common language aliases are canonicalized`() {
        assertEquals("javascript", HandlerMatcher.canonicalLanguage("js"))
        assertEquals("typescript", HandlerMatcher.canonicalLanguage("TS"))
        assertEquals("python", HandlerMatcher.canonicalLanguage("py"))
        assertEquals("yaml", HandlerMatcher.canonicalLanguage("yml"))
        assertEquals("shell", HandlerMatcher.canonicalLanguage("sh"))
        assertEquals("markdown", HandlerMatcher.canonicalLanguage("md"))
        assertEquals("plantuml", HandlerMatcher.canonicalLanguage("puml"))
        assertEquals("kotlin", HandlerMatcher.canonicalLanguage(".kt"))
    }

    @Test
    fun `matching is case insensitive`() {
        val handlers = PluginHandlers(codeLanguages = listOf("JavaScript", "PUML"))
        assertTrue(HandlerMatcher.matchesCode(handlers, "js"))
        assertTrue(HandlerMatcher.matchesCode(handlers, "javascript"))
        assertTrue(HandlerMatcher.matchesCode(handlers, "plantuml"))
        assertFalse(HandlerMatcher.matchesCode(handlers, "python"))
    }

    @Test
    fun `mime supports exact and type wildcard`() {
        val handlers = PluginHandlers(mimeTypes = listOf("text/*", "application/x-plantuml"))
        assertTrue(HandlerMatcher.matchesMime(handlers, "text/plain"))
        assertTrue(HandlerMatcher.matchesMime(handlers, "text/markdown; charset=utf-8"))
        assertTrue(HandlerMatcher.matchesMime(handlers, "application/x-plantuml"))
        assertTrue(HandlerMatcher.matchesMime(handlers, "application/x-plantuml; charset=utf-8"))
        assertFalse(HandlerMatcher.matchesMime(handlers, "application/json"))
    }

    @Test
    fun `mime star star matches everything`() {
        val handlers = PluginHandlers(mimeTypes = listOf("*/*"))
        assertTrue(HandlerMatcher.matchesMime(handlers, "image/png"))
        assertTrue(HandlerMatcher.matchesMime(handlers, "text/plain"))
    }

    @Test
    fun `empty values never match`() {
        val handlers = PluginHandlers(codeLanguages = listOf(""), mimeTypes = listOf(""))
        assertFalse(HandlerMatcher.matchesCode(handlers, ""))
        assertFalse(HandlerMatcher.matchesMime(handlers, ""))
    }
}
