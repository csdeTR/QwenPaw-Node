package io.qwenpaw.node.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressPortFixTest {

    @Test
    fun `ipv4 without port needs 8088`() {
        assertTrue(AddressPortFix.needsPortFix("192.168.1.10"))
        assertEquals("192.168.1.10:8088", AddressPortFix.withDefaultPort("192.168.1.10"))
    }

    @Test
    fun `ipv4 with other port is rewritten`() {
        assertTrue(AddressPortFix.needsPortFix("192.168.1.10:9000"))
        assertEquals(
            "192.168.1.10:8088",
            AddressPortFix.withDefaultPort("192.168.1.10:9000"),
        )
    }

    @Test
    fun `ipv4 with 8088 is left alone`() {
        assertFalse(AddressPortFix.needsPortFix("192.168.1.10:8088"))
        assertEquals(
            "192.168.1.10:8088",
            AddressPortFix.withDefaultPort("192.168.1.10:8088"),
        )
    }

    @Test
    fun `ipv6 without port needs 8088`() {
        assertTrue(AddressPortFix.needsPortFix("[::1]"))
        assertEquals("[::1]:8088", AddressPortFix.withDefaultPort("[::1]"))
    }

    @Test
    fun `ipv6 with other port is rewritten`() {
        assertTrue(AddressPortFix.needsPortFix("[fd42::1]:9000"))
        assertEquals(
            "[fd42::1]:8088",
            AddressPortFix.withDefaultPort("[fd42::1]:9000"),
        )
    }

    @Test
    fun `ipv6 with 8088 is left alone`() {
        assertFalse(AddressPortFix.needsPortFix("[fd42::1]:8088"))
    }

    @Test
    fun `scheme and path are preserved`() {
        assertEquals(
            "http://192.168.1.10:8088/qwenpaw",
            AddressPortFix.withDefaultPort("http://192.168.1.10/qwenpaw"),
        )
        assertEquals(
            "https://[fd42::1]:8088",
            AddressPortFix.withDefaultPort("https://[fd42::1]"),
        )
    }

    @Test
    fun `domains are never rewritten`() {
        assertFalse(AddressPortFix.needsPortFix("chat.example.com"))
        assertFalse(AddressPortFix.needsPortFix("chat.example.com:9000"))
        assertEquals(
            "chat.example.com:9000",
            AddressPortFix.withDefaultPort("chat.example.com:9000"),
        )
        assertFalse(AddressPortFix.needsPortFix("localhost:8088"))
    }

    @Test
    fun `full width punctuation is handled`() {
        assertEquals(
            "192.168.1.10:8088",
            AddressPortFix.withDefaultPort("192.168.1.10：9000"),
        )
    }
}