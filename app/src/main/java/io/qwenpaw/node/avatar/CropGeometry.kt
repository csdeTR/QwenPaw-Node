package io.qwenpaw.node.avatar

/**
 * 裁剪取景框与源图之间的坐标换算。
 *
 * 抽成纯函数是为了能在 JVM 单测里验证：手势拖动与缩放最容易出「拖到底还能拖」
 * 或「取景区域偏出图片」这类问题，而在 Composable 里没法断言。
 *
 * 坐标系约定：
 * - 源图以像素为单位，原点在左上角，宽 [imageWidth] 高 [imageHeight]。
 * - 取景框是矩形 [frameWidth] × [frameHeight]，原点也在左上角。
 * - 图片默认按「铺满取景框」缩放并居中，[userScale] 是在此基础上的额外缩放。
 */
object CropGeometry {

    /** 图片铺满正方形取景框所需的基础缩放。 */
    fun baseScale(imageWidth: Int, imageHeight: Int, viewSize: Float): Float =
        baseScale(imageWidth, imageHeight, viewSize, viewSize)

    /** 图片铺满矩形取景框所需的基础缩放。 */
    fun baseScale(
        imageWidth: Int,
        imageHeight: Int,
        frameWidth: Float,
        frameHeight: Float,
    ): Float {
        if (imageWidth <= 0 || imageHeight <= 0 || frameWidth <= 0f || frameHeight <= 0f) return 1f
        return maxOf(frameWidth / imageWidth, frameHeight / imageHeight)
    }

    /** 实际生效的缩放：基础缩放乘用户手势缩放。 */
    fun effectiveScale(
        imageWidth: Int,
        imageHeight: Int,
        viewSize: Float,
        userScale: Float,
    ): Float = effectiveScale(imageWidth, imageHeight, viewSize, viewSize, userScale)

    /** 实际生效的缩放：基础缩放乘用户手势缩放。 */
    fun effectiveScale(
        imageWidth: Int,
        imageHeight: Int,
        frameWidth: Float,
        frameHeight: Float,
        userScale: Float,
    ): Float {
        val zoom = userScale.takeIf { it.isFinite() }?.coerceAtLeast(1f) ?: 1f
        return baseScale(imageWidth, imageHeight, frameWidth, frameHeight) * zoom
    }

    /** 把平移量限制在合法范围内，使图片始终覆盖整个正方形取景框。 */
    fun clampOffset(
        imageWidth: Int,
        imageHeight: Int,
        viewSize: Float,
        userScale: Float,
        offsetX: Float,
        offsetY: Float,
    ): Pair<Float, Float> = clampOffset(
        imageWidth = imageWidth,
        imageHeight = imageHeight,
        frameWidth = viewSize,
        frameHeight = viewSize,
        userScale = userScale,
        offsetX = offsetX,
        offsetY = offsetY,
    )

    /** 把平移量限制在合法范围内，使图片始终覆盖整个矩形取景框。 */
    fun clampOffset(
        imageWidth: Int,
        imageHeight: Int,
        frameWidth: Float,
        frameHeight: Float,
        userScale: Float,
        offsetX: Float,
        offsetY: Float,
    ): Pair<Float, Float> {
        val scale = effectiveScale(imageWidth, imageHeight, frameWidth, frameHeight, userScale)
        val maxX = ((imageWidth * scale - frameWidth) / 2f).takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
        val maxY = ((imageHeight * scale - frameHeight) / 2f).takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
        val x = offsetX.takeIf { it.isFinite() } ?: 0f
        val y = offsetY.takeIf { it.isFinite() } ?: 0f
        return x.coerceIn(-maxX, maxX) to y.coerceIn(-maxY, maxY)
    }

    /**
     * 正方形取景框对应到源图的像素区域。
     *
     * 返回 `intArrayOf(x, y, size)`，`size` 是正方形边长。调用方再把这个区域
     * 缩放到头像输出尺寸。取值全部夹在图片范围内，避免 `createBitmap` 抛异常。
     */
    fun cropRect(
        imageWidth: Int,
        imageHeight: Int,
        viewSize: Float,
        userScale: Float,
        offsetX: Float,
        offsetY: Float,
    ): IntArray {
        val rect = cropRect(
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            frameWidth = viewSize,
            frameHeight = viewSize,
            userScale = userScale,
            offsetX = offsetX,
            offsetY = offsetY,
        )
        return intArrayOf(rect[0], rect[1], minOf(rect[2], rect[3]))
    }

    /**
     * 矩形取景框对应到源图的像素区域。
     *
     * 返回 `intArrayOf(x, y, width, height)`。取值全部夹在图片范围内。
     */
    fun cropRect(
        imageWidth: Int,
        imageHeight: Int,
        frameWidth: Float,
        frameHeight: Float,
        userScale: Float,
        offsetX: Float,
        offsetY: Float,
    ): IntArray {
        if (imageWidth <= 0 || imageHeight <= 0 || frameWidth <= 0f || frameHeight <= 0f) {
            return intArrayOf(0, 0, 1, 1)
        }
        val scale = effectiveScale(imageWidth, imageHeight, frameWidth, frameHeight, userScale)
        val left = (frameWidth - imageWidth * scale) / 2f + offsetX
        val top = (frameHeight - imageHeight * scale) / 2f + offsetY
        val rawX = (0f - left) / scale
        val rawY = (0f - top) / scale
        val width = (frameWidth / scale).toInt().coerceIn(1, imageWidth)
        val height = (frameHeight / scale).toInt().coerceIn(1, imageHeight)
        val x = rawX.toInt().coerceIn(0, imageWidth - width)
        val y = rawY.toInt().coerceIn(0, imageHeight - height)
        return intArrayOf(x, y, width, height)
    }

    /**
     * 取景框中心映射回源图的归一化焦点与缩放。
     *
     * 背景图保存这组参数后，首页与资料页的卡片无论高度如何变化，
     * 都按同一焦点各自铺满，取景保持一致。
     */
    fun selectionFromView(
        imageWidth: Int,
        imageHeight: Int,
        frameWidth: Float,
        frameHeight: Float,
        userScale: Float,
        offsetX: Float,
        offsetY: Float,
    ): AgentBackgroundFrame {
        if (imageWidth <= 0 || imageHeight <= 0 || frameWidth <= 0f || frameHeight <= 0f) {
            return AgentBackgroundFrame.DEFAULT
        }
        val scale = effectiveScale(imageWidth, imageHeight, frameWidth, frameHeight, userScale)
        val left = (frameWidth - imageWidth * scale) / 2f + offsetX
        val top = (frameHeight - imageHeight * scale) / 2f + offsetY
        val focusX = ((frameWidth / 2f - left) / (imageWidth * scale)).coerceIn(0f, 1f)
        val focusY = ((frameHeight / 2f - top) / (imageHeight * scale)).coerceIn(0f, 1f)
        val zoom = userScale.takeIf { it.isFinite() }?.coerceIn(1f, AgentBackgroundFrame.MAX_ZOOM) ?: 1f
        return AgentBackgroundFrame(focusX, focusY, zoom)
    }

    /** 由已存取景参数反解手势位移，使再次打开调整页时从上次取景开始。 */
    fun offsetFromSelection(
        imageWidth: Int,
        imageHeight: Int,
        frameWidth: Float,
        frameHeight: Float,
        frame: AgentBackgroundFrame,
    ): Pair<Float, Float> {
        val normalized = frame.normalized()
        val scale = effectiveScale(imageWidth, imageHeight, frameWidth, frameHeight, normalized.zoom)
        val offsetX = (0.5f - normalized.focusX) * imageWidth * scale
        val offsetY = (0.5f - normalized.focusY) * imageHeight * scale
        return clampOffset(
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            frameWidth = frameWidth,
            frameHeight = frameHeight,
            userScale = normalized.zoom,
            offsetX = offsetX,
            offsetY = offsetY,
        )
    }

    /** 按容器尺寸计算封面铺满所需的缩放与图片左上角位置；焦点不在中心时夹取到不露底。 */
    fun renderTransform(
        imageWidth: Int,
        imageHeight: Int,
        boxWidth: Float,
        boxHeight: Float,
        frame: AgentBackgroundFrame,
    ): RenderTransform {
        if (imageWidth <= 0 || imageHeight <= 0 || boxWidth <= 0f || boxHeight <= 0f) {
            return RenderTransform(1f, 0f, 0f, imageWidth.toFloat(), imageHeight.toFloat())
        }
        val normalized = frame.normalized()
        val scale = maxOf(boxWidth / imageWidth, boxHeight / imageHeight) * normalized.zoom
        val width = imageWidth * scale
        val height = imageHeight * scale
        val left = (boxWidth / 2f - normalized.focusX * width)
            .coerceIn(minOf(boxWidth - width, 0f), 0f)
        val top = (boxHeight / 2f - normalized.focusY * height)
            .coerceIn(minOf(boxHeight - height, 0f), 0f)
        return RenderTransform(scale, left, top, width, height)
    }
}

data class RenderTransform(
    val scale: Float,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)