package io.qwenpaw.node.ui.chat

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Mermaid 缓存键与源码门禁测试。 */
class MermaidCacheKeyTest {

    private val source = "graph TD;\nA[开始] --> B{判断}\nB -->|是| C[结束]"

    @Test
    fun `same inputs produce same cache key`() {
        val first = cacheKey(source, dark = false, fontScale = 1f, widthPx = 720, density = 2f)
        val second = cacheKey(source, dark = false, fontScale = 1f, widthPx = 720, density = 2f)
        assertEquals(first, second)
        assertEquals(64, first.length)
    }

    @Test
    fun `theme change produces different cache key`() {
        val light = cacheKey(source, dark = false, fontScale = 1f, widthPx = 720, density = 2f)
        val dark = cacheKey(source, dark = true, fontScale = 1f, widthPx = 720, density = 2f)
        assertNotEquals(light, dark)
    }

    @Test
    fun `scale bucket change produces different cache key`() {
        val normal = cacheKey(source, dark = false, fontScale = 1f, widthPx = 720, density = 2f)
        val large = cacheKey(source, dark = false, fontScale = 1.1f, widthPx = 720, density = 2f)
        assertNotEquals(normal, large)
    }

    @Test
    fun `small scale jitter stays in the same bucket`() {
        val normal = cacheKey(source, dark = false, fontScale = 1f, widthPx = 720, density = 2f)
        val jitter = cacheKey(source, dark = false, fontScale = 1.01f, widthPx = 720, density = 2f)
        assertEquals(normal, jitter)
    }

    @Test
    fun `width bucket change produces different cache key`() {
        val narrow = cacheKey(source, dark = false, fontScale = 1f, widthPx = 320, density = 2f)
        val wide = cacheKey(source, dark = false, fontScale = 1f, widthPx = 480, density = 2f)
        assertNotEquals(narrow, wide)
    }

    @Test
    fun `width jitter inside one 16dp bucket shares cache key`() {
        val base = cacheKey(source, dark = false, fontScale = 1f, widthPx = 320, density = 2f)
        val jitter = cacheKey(source, dark = false, fontScale = 1f, widthPx = 328, density = 2f)
        assertEquals(base, jitter)
    }

    @Test
    fun `source change produces different cache key`() {
        val first = cacheKey(source, dark = false, fontScale = 1f, widthPx = 720, density = 2f)
        val second = cacheKey("$source\nC --> D", dark = false, fontScale = 1f, widthPx = 720, density = 2f)
        assertNotEquals(first, second)
    }

    @Test
    fun `validate source accepts content at the limit`() {
        assertNull(validateSource("graph TD; A-->B"))
        assertNull(validateSource("x".repeat(MAX_SOURCE_CHARS)))
        assertNotNull(validateSource("x".repeat(MAX_SOURCE_CHARS + 1)))
        assertNotNull(validateSource("   "))
    }
}

/** 超限源码在创建 WebView 之前就返回失败，避免无 mermaid 时初始化渲染器。 */
@RunWith(RobolectricTestRunner::class)
class MermaidRendererGuardTest {

    @Test
    fun `renderer is not created on construction`() {
        val renderer = MermaidRenderer(RuntimeEnvironment.getApplication())
        assertFalse(renderer.isCreated)
    }

    @Test
    fun `oversized source fails without creating a webview`() = runTest {
        val renderer = MermaidRenderer(RuntimeEnvironment.getApplication())
        val result = renderer.render(
            source = "x".repeat(MAX_SOURCE_CHARS + 1),
            dark = false,
            widthPx = 720,
            fontScale = 1f,
        )
        assertTrue(result is MermaidRenderResult.Failure)
        assertTrue((result as MermaidRenderResult.Failure).reason.contains("20"))
        assertFalse(renderer.isCreated)
    }
}
