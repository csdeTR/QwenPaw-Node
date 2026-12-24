package io.qwenpaw.node.ui.common

/**
 * WebView 整页缩放。
 *
 * 统一用 CSS 的 `zoom` 缩放 `documentElement`，文字、图片与布局一起变化。
 * 不使用 `WebSettings.textZoom` 或 `initialScale`，避免与页面自身的 viewport
 * 叠加出双重缩放；页面内跳转后也只需重新注入同一段脚本。
 */
object WebViewZoom {
    const val MIN = 50
    const val MAX = 200
    const val STEP = 10
    const val DEFAULT = 100

    fun clamp(percent: Int): Int = percent.coerceIn(MIN, MAX)

    fun injectJs(percent: Int): String {
        val scale = clamp(percent) / 100.0
        return "document.documentElement.style.zoom='$scale';void 0;"
    }
}
