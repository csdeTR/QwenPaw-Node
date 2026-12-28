package io.qwenpaw.node.ui.navigation

import io.qwenpaw.node.data.validateBrowserUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 通用内置网页的路由编码与地址校验。
 */
class WebViewRouteTest {

    @Test
    fun `web url survives encode and decode`() {
        val url = "https://csdetr.github.io/QwenPaw-Node/guide/connect.html?a=1&b=%E4%B8%AD"
        val route = AppRoutes.webPage(url)
        assertTrue(route.startsWith("web?url="))
        val encoded = route.removePrefix("web?url=")
        assertEquals(url, AppRoutes.decodeArg(encoded))
    }

    @Test
    fun `encoded url contains no raw separators`() {
        val route = AppRoutes.webPage("https://a.example/b?x=1&y=2#frag")
        val encoded = route.removePrefix("web?url=")
        assertTrue(!encoded.contains('?') && !encoded.contains('&') && !encoded.contains('#'))
    }

    @Test
    fun `only http and https pass validation`() {
        assertEquals("https://a.example/x", validateBrowserUrl("https://a.example/x").url)
        assertEquals("http://10.0.0.1:8088", validateBrowserUrl("http://10.0.0.1:8088").url)
        assertNull(validateBrowserUrl("javascript:alert(1)").url)
        assertNull(validateBrowserUrl("file:///etc/passwd").url)
        assertNull(validateBrowserUrl("not a url").url)
        assertNull(validateBrowserUrl("").url)
    }
}
