package io.qwenpaw.node.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfPageSizeTest {

    @Test
    fun `regular page keeps width and scales height`() {
        val (width, height) = pdfPageSize(595, 842)
        assertEquals(720, width)
        assertTrue(height in 1018..1020)
    }

    @Test
    fun `tall page is capped at 1600 and width shrinks`() {
        val (width, height) = pdfPageSize(100, 5000)
        assertEquals(1600, height)
        assertEquals(32, width)
    }

    @Test
    fun `wide page keeps proportional height`() {
        val (width, height) = pdfPageSize(2000, 1000)
        assertEquals(720, width)
        assertEquals(360, height)
    }

    @Test
    fun `invalid dimensions do not produce zero`() {
        val (width, height) = pdfPageSize(0, 0)
        assertEquals(720, width)
        assertEquals(720, height)
    }
}
