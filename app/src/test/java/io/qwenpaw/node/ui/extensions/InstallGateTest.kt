package io.qwenpaw.node.ui.extensions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

class InstallGateTest {

    @Test
    fun `starts free`() {
        assertNull(InstallGate().lease.value)
    }

    @Test
    fun `first acquire succeeds and second fails`() {
        val gate = InstallGate()
        val lease = gate.tryAcquire("app:a")
        assertNotNull(lease)
        assertEquals("app:a", lease!!.label)
        assertNull(gate.tryAcquire("plugin:b"))
        assertEquals(lease, gate.lease.value)
    }

    @Test
    fun `releasing a foreign lease does nothing`() {
        val gate = InstallGate()
        val own = gate.tryAcquire("app:a")!!
        val other = InstallGate().tryAcquire("app:b")!!
        gate.release(other)
        assertEquals(own, gate.lease.value)
        assertNull(gate.tryAcquire("plugin:c"))
    }

    @Test
    fun `releasing own lease frees the gate`() {
        val gate = InstallGate()
        val lease = gate.tryAcquire("app:a")!!
        gate.release(lease)
        assertNull(gate.lease.value)
        assertNotNull(gate.tryAcquire("plugin:b"))
    }

    @Test
    fun `reset forces the gate open`() {
        val gate = InstallGate()
        gate.tryAcquire("app:a")
        gate.reset()
        assertNull(gate.lease.value)
        assertNotNull(gate.tryAcquire("plugin:b"))
    }

    @Test
    fun `concurrent acquires let exactly one through`() {
        val gate = InstallGate()
        val start = CountDownLatch(1)
        val done = CountDownLatch(16)
        val winners = java.util.Collections.synchronizedList(mutableListOf<InstallGate.Lease>())
        val pool = Executors.newFixedThreadPool(16)
        repeat(16) { index ->
            pool.execute {
                start.await()
                gate.tryAcquire("task:$index")?.let { winners += it }
                done.countDown()
            }
        }
        start.countDown()
        done.await()
        pool.shutdown()
        assertEquals(1, winners.size)
        assertEquals(winners.single(), gate.lease.value)
    }

    @Test
    fun `label is kept for diagnostics`() {
        val gate = InstallGate()
        val lease = gate.tryAcquire("plugin:url:https://example.com/a.zip")!!
        assertTrue(lease.label.startsWith("plugin:url:"))
    }
}
