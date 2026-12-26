package io.qwenpaw.node.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewBackGuardTest {
    @Test
    fun `前两次返回不触发提示`() {
        val guard = WebViewBackGuard(windowMs = 5_000, threshold = 3)
        assertFalse(guard.record(1_000))
        assertFalse(guard.record(1_500))
    }

    @Test
    fun `第三次在窗口内触发提示并清零`() {
        val guard = WebViewBackGuard(windowMs = 5_000, threshold = 3)
        guard.record(1_000)
        guard.record(1_500)
        assertTrue(guard.record(2_000))
        // 清零后重新计数，下一次不该立刻再触发。
        assertFalse(guard.record(2_100))
    }

    @Test
    fun `超出窗口重新计数`() {
        val guard = WebViewBackGuard(windowMs = 2_000, threshold = 3)
        guard.record(1_000)
        guard.record(1_500)
        assertFalse(guard.record(3_500))
        assertFalse(guard.record(3_800))
        assertTrue(guard.record(4_000))
    }

    @Test
    fun `阈值可配置`() {
        val guard = WebViewBackGuard(windowMs = 5_000, threshold = 2)
        assertFalse(guard.record(0))
        assertTrue(guard.record(100))
    }
}
