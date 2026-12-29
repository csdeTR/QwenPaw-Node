package io.qwenpaw.node.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeRelayUrlTest {

    private val api = QwenPawApi()

    @Test
    fun `http connection yields ws url with service and ticket`() {
        val url = api.bridgeRelayUrl(Connection("http://10.10.0.211:8088", token = null), "echo", "tk-1")
        assertEquals("ws://10.10.0.211:8088/api/plugins/qwenpaw-node-bridge/relay/echo?ticket=tk-1", url)
    }

    @Test
    fun `https connection yields wss url`() {
        val url = api.bridgeRelayUrl(Connection("https://example.com:8443", token = null), "echo", "tk-2")
        assertTrue(url.startsWith("wss://example.com:8443/"))
        assertTrue(url.endsWith("?ticket=tk-2"))
    }

    @Test
    fun `ticket is query-encoded once`() {
        val url = api.bridgeRelayUrl(Connection("http://localhost:8088", token = null), "echo", "a b&c")
        assertTrue(url.endsWith("?ticket=a%20b%26c"))
    }
}