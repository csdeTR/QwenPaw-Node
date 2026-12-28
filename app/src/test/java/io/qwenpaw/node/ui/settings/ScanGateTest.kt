package io.qwenpaw.node.ui.settings

import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 扫码取帧门禁的回归：误识别后关闭弹窗必须能继续扫。
 */
class ScanGateTest {

    private fun flags() = Triple(AtomicBoolean(true), AtomicBoolean(false), AtomicBoolean(false))

    @Test
    fun `fresh scanner accepts the first frame`() {
        val (scanActive, handledScan, processing) = flags()
        assertTrue(ScanGate.shouldAnalyze(scanActive, handledScan, processing))
    }

    @Test
    fun `handled scan blocks further frames until resumed`() {
        val (scanActive, handledScan, processing) = flags()
        handledScan.set(true)
        assertFalse(ScanGate.shouldAnalyze(scanActive, handledScan, processing))

        ScanGate.resume(handledScan)

        processing.set(false)
        assertTrue(ScanGate.shouldAnalyze(scanActive, handledScan, processing))
    }

    @Test
    fun `inactive camera never analyzes`() {
        val (scanActive, handledScan, processing) = flags()
        scanActive.set(false)
        assertFalse(ScanGate.shouldAnalyze(scanActive, handledScan, processing))
    }

    @Test
    fun `busy frame is skipped`() {
        val (scanActive, handledScan, processing) = flags()
        processing.set(true)
        assertFalse(ScanGate.shouldAnalyze(scanActive, handledScan, processing))
    }
}
