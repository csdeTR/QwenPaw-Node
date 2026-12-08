package io.qwenpaw.node.avatar

import org.junit.Assert.assertEquals
import org.junit.Test

class AgentBackgroundFrameTest {

    @Test
    fun `normalize clamps focus and zoom`() {
        val value = AgentBackgroundFrame(focusX = -2f, focusY = 3f, zoom = 9f).normalized()
        assertEquals(0f, value.focusX, 1e-6f)
        assertEquals(1f, value.focusY, 1e-6f)
        assertEquals(AgentBackgroundFrame.MAX_ZOOM, value.zoom, 1e-6f)
    }

    @Test
    fun `normalize falls back for non finite values`() {
        val value = AgentBackgroundFrame(
            focusX = Float.NaN,
            focusY = Float.POSITIVE_INFINITY,
            zoom = Float.NEGATIVE_INFINITY,
        ).normalized()
        assertEquals(0.5f, value.focusX, 1e-6f)
        assertEquals(0.5f, value.focusY, 1e-6f)
        assertEquals(1f, value.zoom, 1e-6f)
    }
}