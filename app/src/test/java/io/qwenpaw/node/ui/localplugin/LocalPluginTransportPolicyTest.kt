package io.qwenpaw.node.ui.localplugin

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalPluginTransportPolicyTest {

    @Test
    fun `not connected never allows mixed content`() {
        assertFalse(pluginAllowsMixedContent(null, emptySet()))
        assertFalse(pluginAllowsMixedContent("", emptySet()))
        assertFalse(pluginAllowsMixedContent("   ", emptySet()))
    }

    @Test
    fun `private and loopback hosts are trusted automatically`() {
        for (url in listOf(
            "http://10.10.0.211:8088",
            "http://localhost:8088",
            "http://127.0.0.1:8088",
            "http://[::1]:8088",
            "http://192.168.1.5:8088",
            "http://172.16.0.1:8088",
            "http://100.64.0.1:8088",
            "http://nas.local:8088",
        )) {
            assertTrue(url, pluginAllowsMixedContent(url, emptySet()))
        }
    }

    @Test
    fun `public host needs explicit trust`() {
        assertFalse(pluginAllowsMixedContent("http://203.0.113.7:8088", emptySet()))
        assertTrue(pluginAllowsMixedContent("http://203.0.113.7:8088", setOf("203.0.113.7")))
    }

    @Test
    fun `trust matching normalizes port case and whitespace`() {
        for (entry in listOf("203.0.113.7:9000", "203.0.113.7", " 203.0.113.7 ")) {
            assertTrue(entry, pluginAllowsMixedContent("http://203.0.113.7:8088", setOf(entry)))
        }
    }

    @Test
    fun `userinfo is stripped before judging`() {
        assertFalse(pluginAllowsMixedContent("http://user@203.0.113.7/", emptySet()))
    }

    @Test
    fun `unparseable host or trust entry never allows`() {
        assertFalse(pluginAllowsMixedContent("http://bad host/", emptySet()))
        assertFalse(pluginAllowsMixedContent("http://203.0.113.7:8088", setOf("???")))
    }

    @Test
    fun `https public host does not need relaxation`() {
        assertFalse(pluginAllowsMixedContent("https://203.0.113.7", emptySet()))
    }
}