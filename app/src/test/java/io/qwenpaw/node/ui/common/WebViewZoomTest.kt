package io.qwenpaw.node.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewZoomTest {

    @Test
    fun `clamp keeps value inside range`() {
        assertEquals(WebViewZoom.MIN, WebViewZoom.clamp(0))
        assertEquals(WebViewZoom.MIN, WebViewZoom.clamp(-20))
        assertEquals(WebViewZoom.MAX, WebViewZoom.clamp(1000))
        assertEquals(130, WebViewZoom.clamp(130))
    }

    @Test
    fun `default is one hundred percent`() {
        assertEquals(100, WebViewZoom.DEFAULT)
        assertTrue(WebViewZoom.injectJs(WebViewZoom.DEFAULT).contains("zoom='1.0'"))
    }

    @Test
    fun `inject js writes a css zoom scale`() {
        assertEquals("document.documentElement.style.zoom='0.5';void 0;", WebViewZoom.injectJs(50))
        assertEquals("document.documentElement.style.zoom='1.25';void 0;", WebViewZoom.injectJs(125))
        assertEquals("document.documentElement.style.zoom='2.0';void 0;", WebViewZoom.injectJs(200))
    }

    @Test
    fun `inject js clamps out of range values`() {
        assertEquals("document.documentElement.style.zoom='0.5';void 0;", WebViewZoom.injectJs(-5))
        assertEquals("document.documentElement.style.zoom='2.0';void 0;", WebViewZoom.injectJs(999))
    }

    @Test
    fun `step divides slider range evenly`() {
        assertEquals(0, (WebViewZoom.MAX - WebViewZoom.MIN) % WebViewZoom.STEP)
        assertEquals(15, (WebViewZoom.MAX - WebViewZoom.MIN) / WebViewZoom.STEP)
        assertEquals(14, (WebViewZoom.MAX - WebViewZoom.MIN) / WebViewZoom.STEP - 1)
    }
}
