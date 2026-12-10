package io.qwenpaw.node.data.terminal

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TunnelPortPickerTest {

    @Test
    fun `valid range accepts bounds`() {
        assertTrue(TunnelPortPicker.valid(18080, 18099))
        assertTrue(TunnelPortPicker.valid(1024, 1524))
        assertFalse(TunnelPortPicker.valid(1023, 18099))
        assertFalse(TunnelPortPicker.valid(18080, 65536))
        assertFalse(TunnelPortPicker.valid(18090, 18080))
        assertFalse(TunnelPortPicker.valid(1024, 65535))
    }

    @Test
    fun `pick skips occupied ports`() {
        val occupied = setOf(18080, 18081)
        val picked = TunnelPortPicker.pick(
            min = 18080,
            max = 18083,
            isFree = { it !in occupied },
            random = Random(1),
        )
        assertEquals(true, picked in setOf(18082, 18083))
    }

    @Test
    fun `pick returns null when the whole range is occupied`() {
        val picked = TunnelPortPicker.pick(18080, 18082, isFree = { false }, random = Random(2))
        assertNull(picked)
    }

    @Test
    fun `pick returns null for an invalid range`() {
        assertNull(TunnelPortPicker.pick(18090, 18080, isFree = { true }))
        assertNull(TunnelPortPicker.pick(0, 10, isFree = { true }))
    }

    @Test
    fun `pick treats a throwing probe as unavailable`() {
        val picked = TunnelPortPicker.pick(
            min = 18080,
            max = 18081,
            isFree = { error("bind failed") },
            random = Random(3),
        )
        assertNull(picked)
    }
}