package io.qwenpaw.node.ui.common

/** 悬浮球的最终位置：左上角偏移与是否吸附在屏幕边缘（半隐）。 */
data class BallPlacement(val x: Float, val y: Float, val docked: Boolean)

/**
 * 计算悬浮球松手后的位置。
 *
 * 传入球心的触控坐标与容器尺寸，返回左上角偏移。球心距任一边不超过 [threshold]
 * 时吸附该边：中心落在边缘，视觉上收起一半并半透明；另一轴保证整球仍在屏内。
 * 四角同时满足时取距离更近的一边。
 */
fun dockBall(
    centerX: Float,
    centerY: Float,
    width: Float,
    height: Float,
    radius: Float,
    threshold: Float,
): BallPlacement {
    val cx = centerX.coerceIn(radius, maxOf(radius, width - radius))
    val cy = centerY.coerceIn(radius, maxOf(radius, height - radius))
    val leftDistance = cx
    val rightDistance = width - cx
    val topDistance = cy
    val bottomDistance = height - cy
    val nearest = minOf(leftDistance, rightDistance, topDistance, bottomDistance)
    if (nearest > threshold) {
        return BallPlacement(cx - radius, cy - radius, docked = false)
    }
    return when (nearest) {
        leftDistance -> BallPlacement(0f, offsetAlong(cy, height, radius), docked = true)
        rightDistance -> BallPlacement(maxOf(0f, width - radius * 2), offsetAlong(cy, height, radius), docked = true)
        topDistance -> BallPlacement(offsetAlong(cx, width, radius), 0f, docked = true)
        else -> BallPlacement(offsetAlong(cx, width, radius), maxOf(0f, height - radius * 2), docked = true)
    }
}

/** 沿吸附边方向的左上角偏移，保证球心不越过两端。 */
private fun offsetAlong(center: Float, size: Float, radius: Float): Float {
    val maxOffset = maxOf(0f, size - radius * 2)
    return (center - radius).coerceIn(0f, maxOffset)
}
