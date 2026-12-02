package io.qwenpaw.node.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class FirstRunEntryTest {

    @Test
    fun `scan pair opens wizard`() {
        assertEquals(
            ConnectEntryStage.WIZARD,
            nextEntryStage(ConnectEntryStage.SCANNING, pairReceived = true, scanning = true),
        )
    }

    @Test
    fun `cancelled scan returns to choices`() {
        assertEquals(
            ConnectEntryStage.CHOOSER,
            nextEntryStage(ConnectEntryStage.SCANNING, pairReceived = false, scanning = false),
        )
    }

    @Test
    fun `other stages stay unchanged`() {
        assertEquals(
            ConnectEntryStage.CHOOSER,
            nextEntryStage(ConnectEntryStage.CHOOSER, pairReceived = true, scanning = false),
        )
        assertEquals(
            ConnectEntryStage.WIZARD,
            nextEntryStage(ConnectEntryStage.WIZARD, pairReceived = false, scanning = false),
        )
    }
}
