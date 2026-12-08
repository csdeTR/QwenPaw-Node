package io.qwenpaw.node.avatar

import kotlinx.serialization.Serializable

/**
 * 智能体背景图的归一化取景参数。
 *
 * focus 是取景框中心在源图中的位置，zoom 是在铺满基准框之上的额外缩放。
 * 三个场景的卡片高度不同，但都按同一组 focus/zoom 各自铺满，因此取景保持一致。
 */
@Serializable
data class AgentBackgroundFrame(
    val focusX: Float = 0.5f,
    val focusY: Float = 0.5f,
    val zoom: Float = 1f,
) {

    fun normalized(): AgentBackgroundFrame {
        val x = focusX.takeIf { it.isFinite() } ?: 0.5f
        val y = focusY.takeIf { it.isFinite() } ?: 0.5f
        val z = zoom.takeIf { it.isFinite() } ?: 1f
        return copy(
            focusX = x.coerceIn(0f, 1f),
            focusY = y.coerceIn(0f, 1f),
            zoom = z.coerceIn(1f, MAX_ZOOM),
        )
    }

    companion object {
        const val MAX_ZOOM = 4f
        val DEFAULT = AgentBackgroundFrame()
    }
}