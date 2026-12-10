package io.qwenpaw.node.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NetworkProbeTargetTest {

    @Test
    fun `explicit port wins`() {
        assertEquals(TcpTarget("10.0.0.2", 8088), NetworkProbe.tcpTarget("http://10.0.0.2:8088"))
    }

    @Test
    fun `https defaults to 443`() {
        assertEquals(TcpTarget("example.com", 443), NetworkProbe.tcpTarget("https://example.com/path"))
    }

    @Test
    fun `http defaults to 80`() {
        assertEquals(TcpTarget("example.com", 80), NetworkProbe.tcpTarget("http://example.com"))
    }

    @Test
    fun `ipv6 brackets are stripped`() {
        assertEquals(TcpTarget("::1", 8080), NetworkProbe.tcpTarget("http://[::1]:8080"))
    }

    @Test
    fun `invalid or hostless input returns null`() {
        assertNull(NetworkProbe.tcpTarget("not a url"))
        assertNull(NetworkProbe.tcpTarget("http://"))
    }
}
