package io.qwenpaw.node.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewBallDockTest {

    private val width = 400f
    private val height = 800f
    private val radius = 26f
    private val threshold = 40f

    @Test
    fun `free position keeps ball fully inside`() {
        val placement = dockBall(200f, 400f, width, height, radius, threshold)

        assertFalse(placement.docked)
        assertEquals(174f, placement.x, 0.01f)
        assertEquals(374f, placement.y, 0.01f)
    }

    @Test
    fun `dragging past the right edge docks half off screen`() {
        val placement = dockBall(395f, 400f, width, height, radius, threshold)

        assertTrue(placement.docked)
        assertEquals(width - radius * 2, placement.x, 0.01f)
        assertEquals(374f, placement.y, 0.01f)
    }

    @Test
    fun `dragging past the left edge docks half off screen`() {
        val placement = dockBall(5f, 300f, width, height, radius, threshold)

        assertTrue(placement.docked)
        assertEquals(0f, placement.x, 0.01f)
        assertEquals(274f, placement.y, 0.01f)
    }

    @Test
    fun `top and bottom edges dock with the other axis kept inside`() {
        val top = dockBall(200f, 3f, width, height, radius, threshold)
        assertTrue(top.docked)
        assertEquals(0f, top.y, 0.01f)
        assertEquals(174f, top.x, 0.01f)

        val bottom = dockBall(200f, 799f, width, height, radius, threshold)
        assertTrue(bottom.docked)
        assertEquals(height - radius * 2, bottom.y, 0.01f)
        assertEquals(174f, bottom.x, 0.01f)
    }

    @Test
    fun `corner picks the nearest edge and clamps along it`() {
        val nearRightBottom = dockBall(398f, 795f, width, height, radius, threshold)

        assertTrue(nearRightBottom.docked)
        assertEquals(width - radius * 2, nearRightBottom.x, 0.01f)
        assertEquals(height - radius * 2, nearRightBottom.y, 0.01f)
    }

    @Test
    fun `just outside the threshold stays free`() {
        val placement = dockBall(41f, 400f, width, height, radius, threshold)

        assertFalse(placement.docked)
    }

    @Test
    fun `out of bounds drag stays inside the container`() {
        val placement = dockBall(-100f, 2000f, width, height, radius, threshold)

        assertTrue(placement.docked)
        assertEquals(0f, placement.x, 0.01f)
        assertEquals(height - radius * 2, placement.y, 0.01f)
    }

    @Test
    fun `tiny container does not produce negative offsets`() {
        val placement = dockBall(10f, 10f, 30f, 30f, radius, threshold)

        assertTrue(placement.docked)
        assertEquals(0f, placement.x, 0.01f)
        assertEquals(0f, placement.y, 0.01f)
    }
}
