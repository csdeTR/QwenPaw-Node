package io.qwenpaw.node.ui.diagnostics

import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.AddressType
import io.qwenpaw.node.data.local.SshTunnelSpec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsTunnelTest {

    private fun ssh(id: String) = AddressEntry(
        id = id,
        type = AddressType.SSH,
        tunnel = SshTunnelSpec(host = "h", user = "u"),
    )

    @Test
    fun `finds the running ssh entry`() {
        val entries = listOf(ssh("a"), ssh("b"))
        val found = runningTunnelEntry("i", entries) { _, addressId ->
            if (addressId == "b") "http://127.0.0.1:18080" else null
        }
        assertEquals("b", found?.id)
    }

    @Test
    fun `no running entry returns null`() {
        assertNull(runningTunnelEntry("i", listOf(ssh("a"))) { _, _ -> null })
    }

    @Test
    fun `restore decisions`() {
        assertEquals(
            TunnelRestore.STOP_TESTED,
            tunnelRestoreDecision(previousId = null, testedId = "b"),
        )
        assertEquals(
            TunnelRestore.NONE,
            tunnelRestoreDecision(previousId = "b", testedId = "b"),
        )
        assertEquals(
            TunnelRestore.RESTORE_PREVIOUS,
            tunnelRestoreDecision(previousId = "a", testedId = "b"),
        )
    }

    @Test
    fun `no previous tunnel stops the tested one`() = runBlocking {
        var stopped = false
        var started: String? = null
        val result = restoreTunnelAfterTest(
            instanceId = "i",
            tested = ssh("b"),
            previous = null,
            ensureStarted = { _, entry -> started = entry.id; "url" },
            stop = { stopped = true },
        )
        assertTrue(result)
        assertTrue(stopped)
        assertNull(started)
    }

    @Test
    fun `different previous tunnel is restored`() = runBlocking {
        var stopped = false
        var started: String? = null
        val result = restoreTunnelAfterTest(
            instanceId = "i",
            tested = ssh("b"),
            previous = ssh("a"),
            ensureStarted = { _, entry -> started = entry.id; "url" },
            stop = { stopped = true },
        )
        assertTrue(result)
        assertEquals("a", started)
        assertTrue(!stopped)
    }

    @Test
    fun `tested tunnel stays in place when it was the previous one`() = runBlocking {
        var touched = false
        val result = restoreTunnelAfterTest(
            instanceId = "i",
            tested = ssh("a"),
            previous = ssh("a"),
            ensureStarted = { _, _ -> touched = true; "url" },
            stop = { touched = true },
        )
        assertTrue(result)
        assertTrue(!touched)
    }
}
