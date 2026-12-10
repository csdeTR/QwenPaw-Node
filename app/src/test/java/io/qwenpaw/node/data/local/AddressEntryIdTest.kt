package io.qwenpaw.node.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressEntryIdTest {

    @Test
    fun directIdIsStableAndUrlDependent() {
        val first = AddressEntry(url = "http://example.com:8088").ensureId()
        val second = AddressEntry(url = "http://example.com:8088/").ensureId()
        assertEquals(first.id, second.id)
        assertTrue(first.id.startsWith("a-"))
        assertNotEquals(first.id, AddressEntry(url = "http://other.com:8088").ensureId().id)
    }

    @Test
    fun sshIdUsesHostAndRemotePort() {
        val spec = SshTunnelSpec(host = "ssh.example.com", port = 22, user = "alice")
        val first = AddressEntry(type = AddressType.SSH, tunnel = spec).ensureId()
        val second = AddressEntry(
            type = AddressType.SSH,
            tunnel = spec.copy(remotePort = 9090),
        ).ensureId()
        assertTrue(first.id.startsWith("t-"))
        assertNotEquals(first.id, second.id)
    }

    @Test
    fun existingIdIsKept() {
        val entry = AddressEntry(url = "http://example.com", id = "fixed-id")
        assertEquals("fixed-id", entry.ensureId().id)
    }
}