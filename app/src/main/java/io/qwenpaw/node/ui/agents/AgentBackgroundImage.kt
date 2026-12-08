package io.qwenpaw.node.ui.agents

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import io.qwenpaw.node.avatar.AgentBackgroundFrame
import io.qwenpaw.node.avatar.CropGeometry
import java.io.File

/**
 * 智能体背景图。
 *
 * 三处卡片高度不同，但都按同一组归一化焦点与缩放各自铺满；焦点不在中心时
 * 夹取到不露底。自绘是为了让取景公式与调整页共用同一套几何。
 */
@Composable
internal fun AgentBackgroundImage(
    file: File?,
    frame: AgentBackgroundFrame,
    brightness: Float,
    blurDp: Float,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val request = remember(file, context) {
        ImageRequest.Builder(context)
            .data(file)
            .size(coil.size.Size.ORIGINAL)
            .build()
    }
    val painter = rememberAsyncImagePainter(
        model = request,
        contentScale = ContentScale.FillBounds,
    )
    // 读取 state 才会在图片加载完成时触发重组；否则自绘 Canvas 不会重画。
    val painterState = painter.state
    val intrinsic = painter.intrinsicSize
    val normalizedBrightness = brightness.coerceIn(0.5f, 1.4f)
    val filter = remember(normalizedBrightness) {
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    normalizedBrightness, 0f, 0f, 0f, 0f,
                    0f, normalizedBrightness, 0f, 0f, 0f,
                    0f, 0f, normalizedBrightness, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
    }
    val effectiveFilter = if (normalizedBrightness == 1f) null else filter
    val blur = if (blurDp > 0f) Modifier.blur(blurDp.coerceIn(0f, 10f).dp) else Modifier

    Canvas(
        modifier = modifier
            .then(blur)
            .clipToBounds(),
    ) {
        if (painterState !is AsyncImagePainter.State.Success) return@Canvas
        val imageWidth = intrinsic.width
        val imageHeight = intrinsic.height
        if (!imageWidth.isFinite() || !imageHeight.isFinite() || imageWidth <= 0f || imageHeight <= 0f) {
            return@Canvas
        }
        val transform = CropGeometry.renderTransform(
            imageWidth = imageWidth.toInt(),
            imageHeight = imageHeight.toInt(),
            boxWidth = size.width,
            boxHeight = size.height,
            frame = frame,
        )
        clipRect(0f, 0f, size.width, size.height) {
            translate(left = transform.left, top = transform.top) {
                with(painter) {
                    draw(
                        size = Size(transform.width, transform.height),
                        alpha = 1f,
                        colorFilter = effectiveFilter,
                    )
                }
            }
        }
    }
}