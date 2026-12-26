package io.qwenpaw.node.ui.common

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewCapsuleTest {
    @Test
    fun `隐藏时注入 display none 规则`() {
        val js = WebViewCapsule.injectJs(visible = false)
        assertTrue(js.contains("floatingCapsule"))
        assertTrue(js.contains("display:none !important"))
    }

    @Test
    fun `显示时清空规则内容`() {
        val js = WebViewCapsule.injectJs(visible = true)
        // 规则为空，注入的脚本只剩取元素与清空 textContent 的部分。
        assertFalse(js.contains("floatingCapsule"))
        assertFalse(js.contains("display:none !important"))
        assertTrue(js.contains("qwenpaw-capsule-style"))
    }

    @Test
    fun `重复注入复用同一个 style 元素`() {
        val js = WebViewCapsule.injectJs(visible = false)
        assertTrue(js.contains("getElementById"))
        assertTrue(js.contains("createElement"))
    }
}
