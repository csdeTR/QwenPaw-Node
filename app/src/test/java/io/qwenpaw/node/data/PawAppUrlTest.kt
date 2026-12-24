package io.qwenpaw.node.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PawAppUrlTest {

    @Test
    fun `missing iframe url falls back to apps route`() {
        assertEquals(
            "http://host:8088/apps/demo",
            resolvePawAppTargetUrl("http://host:8088/", "demo", null),
        )
    }

    @Test
    fun `root relative iframe stays on base`() {
        assertEquals(
            "http://host:8088/apps/demo/index.html?x=1",
            resolvePawAppTargetUrl("http://host:8088", "demo", "/apps/demo/index.html?x=1"),
        )
    }

    @Test
    fun `bare relative iframe gets a slash`() {
        assertEquals(
            "http://host:8088/apps/demo/index.html",
            resolvePawAppTargetUrl("http://host:8088", "demo", "apps/demo/index.html"),
        )
    }

    @Test
    fun `protocol relative iframe inherits base scheme`() {
        assertEquals(
            "https://cdn.example.com/a",
            resolvePawAppTargetUrl("https://host", "demo", "//cdn.example.com/a"),
        )
    }

    @Test
    fun `absolute iframe is preserved`() {
        assertEquals(
            "https://cdn.example.com/a",
            resolvePawAppTargetUrl("http://host:8088", "demo", "https://cdn.example.com/a"),
        )
    }

    @Test
    fun `loopback iframe is rewritten to public base`() {
        assertEquals(
            "https://tunnel.example/apps/demo?x=1#top",
            resolvePawAppTargetUrl("https://tunnel.example", "demo", "http://127.0.0.1:3000/apps/demo?x=1#top"),
        )
    }

    @Test
    fun `same origin ignores default port and path`() {
        assertTrue(isSameOriginUrl("http://host:80/console", "http://host/apps/a"))
        assertTrue(isSameOriginUrl("https://host:443", "https://host/path"))
        assertFalse(isSameOriginUrl("http://host:8000", "http://host"))
        assertFalse(isSameOriginUrl("http://host", "https://host"))
        assertFalse(isSameOriginUrl("http://host", "http://host.evil.com"))
    }
}
