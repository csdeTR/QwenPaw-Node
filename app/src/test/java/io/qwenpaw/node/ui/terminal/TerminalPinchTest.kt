package io.qwenpaw.node.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

class TerminalPinchTest {

    @Test
    fun `pinch out increases font size proportionally`() {
        assertEquals(13, pinchFontSize(13, 100f, 100f))
        assertEquals(14, pinchFontSize(13, 100f, 108f))
        assertEquals(18, pinchFontSize(13, 100f, 140f))
    }

    @Test
    fun `pinch in decreases font size and clamps to minimum`() {
        assertEquals(12, pinchFontSize(13, 100f, 92f))
        assertEquals(9, pinchFontSize(13, 100f, 60f))
    }

    @Test
    fun `pinch out clamps to maximum`() {
        assertEquals(24, pinchFontSize(13, 100f, 300f))
        assertEquals(24, pinchFontSize(24, 100f, 110f))
    }

    @Test
    fun `invalid spans keep start size within range`() {
        assertEquals(13, pinchFontSize(13, 0f, 150f))
        assertEquals(13, pinchFontSize(13, 100f, -1f))
        assertEquals(13, pinchFontSize(13, Float.NaN, 150f))
        assertEquals(24, pinchFontSize(40, 100f, 0f))
        assertEquals(9, pinchFontSize(3, 100f, 0f))
    }
}
