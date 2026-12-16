package io.qwenpaw.node.data.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TunnelEndpointTest {

    @Test
    fun `endpoint format puts ssh info in brackets before local to remote`() {
        assertEquals(
            "[10.43.20.28:22]0.0.0.0:18088→127.0.0.1:8088",
            formatTunnelEndpoint(
                localBind = "0.0.0.0",
                localPort = 18088,
                remoteHost = "127.0.0.1",
                remotePort = 8088,
                sshHost = "10.43.20.28",
                sshPort = 22,
                sshResolvedHost = "10.43.20.28",
            ),
        )
    }

    @Test
    fun `resolved domain shows ip and hostname in ssh info`() {
        assertEquals(
            "[10.43.20.28:22/example.cn:22]127.0.0.1:18088→127.0.0.1:8088",
            formatTunnelEndpoint(
                localBind = "127.0.0.1",
                localPort = 18088,
                remoteHost = "127.0.0.1",
                remotePort = 8088,
                sshHost = "example.cn",
                sshPort = 22,
                sshResolvedHost = "10.43.20.28",
            ),
        )
    }

    @Test
    fun `unresolved domain shows only configured host`() {
        assertEquals(
            "[example.cn:2222]127.0.0.1:18088→127.0.0.1:8088",
            formatTunnelEndpoint(
                localBind = "",
                localPort = 18088,
                remoteHost = "127.0.0.1",
                remotePort = 8088,
                sshHost = "example.cn",
                sshPort = 2222,
                sshResolvedHost = null,
            ),
        )
    }

    @Test
    fun `wildcard binds are detected and normalized`() {
        assertTrue(isWildcardTunnelBind("0.0.0.0"))
        assertTrue(isWildcardTunnelBind(" :: "))
        assertFalse(isWildcardTunnelBind("127.0.0.1"))
        assertFalse(isWildcardTunnelBind("192.168.1.20"))
        assertEquals("127.0.0.1", normalizeTunnelBind(""))
        assertEquals("::", normalizeTunnelBind("[::]"))
    }

    @Test
    fun `local url uses loopback for wildcard and bound host otherwise`() {
        val wildcard = SshTunnelState.Running(
            localBind = "0.0.0.0",
            localPort = 18088,
            sshHost = "10.43.20.28",
            sshPort = 22,
            remoteHost = "127.0.0.1",
            remotePort = 8088,
            since = 0L,
        )
        assertEquals("http://127.0.0.1:18088", wildcard.localUrl)

        val lan = wildcard.copy(localBind = "192.168.1.20")
        assertEquals("http://192.168.1.20:18088", lan.localUrl)

        val ipv6 = wildcard.copy(localBind = "::")
        assertEquals("http://[::1]:18088", ipv6.localUrl)
    }
}
