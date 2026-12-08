package io.qwenpaw.node.avatar

import androidx.compose.foundation.Canvas
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.theme.QwenIcons
import kotlinx.coroutines.launch
import kotlin.math.min

/** 取景结果：头像用 sourceRect 裁图，背景用 frame 保存取景参数。 */
data class FrameCropResult(
    val frame: AgentBackgroundFrame,
    val sourceRect: IntArray?,
)

enum class FrameCropMode { AVATAR, BACKGROUND }

/**
 * 全屏取景页。
 *
 * 取景框居中；图片基于取景框铺满，可画到框外。框外压 50% 黑，仍能辨认。
 * 头像模式确认时返回源图裁剪区，背景模式只返回归一化焦点与缩放，不裁图。
 */
@Composable
fun FrameCropScreen(
    image: ImageBitmap,
    mode: FrameCropMode,
    title: String,
    initialFrame: AgentBackgroundFrame = AgentBackgroundFrame.DEFAULT,
    onCancel: () -> Unit,
    onConfirm: suspend (FrameCropResult) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val normalizedInitial = remember(initialFrame) { initialFrame.normalized() }
    var userZoom by remember(image, normalizedInitial) { mutableFloatStateOf(normalizedInitial.zoom) }
    var offset by remember(image, normalizedInitial) { mutableStateOf(Offset.Zero) }
    var offsetInitialized by remember(image, normalizedInitial) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var frameWidthPx by remember { mutableFloatStateOf(0f) }
    var frameHeightPx by remember { mutableFloatStateOf(0f) }
    BackHandler(enabled = !saving, onBack = onCancel)

    fun confirm() {
        if (saving || frameWidthPx <= 0f || frameHeightPx <= 0f) return
        saving = true
        val selected = CropGeometry.selectionFromView(
            imageWidth = image.width,
            imageHeight = image.height,
            frameWidth = frameWidthPx,
            frameHeight = frameHeightPx,
            userScale = userZoom,
            offsetX = offset.x,
            offsetY = offset.y,
        )
        val result = FrameCropResult(
            frame = selected,
            sourceRect = if (mode == FrameCropMode.AVATAR) {
                CropGeometry.cropRect(
                    imageWidth = image.width,
                    imageHeight = image.height,
                    frameWidth = frameWidthPx,
                    frameHeight = frameHeightPx,
                    userScale = userZoom,
                    offsetX = offset.x,
                    offsetY = offset.y,
                )
            } else {
                null
            },
        )
        scope.launch {
            onConfirm(result)
            saving = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CROP_BACKGROUND)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = QwenIcons.close,
                contentDescription = stringResource(R.string.action_cancel),
                tint = Color.White,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onCancel)
                    .padding(8.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(enabled = !saving) { confirm() }
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (saving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.action_save),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                    )
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            val availableW = constraints.maxWidth.toFloat()
            val availableH = constraints.maxHeight.toFloat()
            val frameW: Float
            val frameH: Float
            if (mode == FrameCropMode.AVATAR) {
                val side = min(availableW, availableH) * 0.88f
                frameW = side
                frameH = side
            } else {
                val maxW = availableW * 0.92f
                val maxH = availableH * 0.80f
                if (maxW / maxH > BACKGROUND_ASPECT) {
                    frameH = maxH
                    frameW = frameH * BACKGROUND_ASPECT
                } else {
                    frameW = maxW
                    frameH = frameW / BACKGROUND_ASPECT
                }
            }
            val frameLeft = (availableW - frameW) / 2f
            val frameTop = (availableH - frameH) / 2f

            LaunchedEffect(frameW, frameH) {
                frameWidthPx = frameW
                frameHeightPx = frameH
            }

            LaunchedEffect(image, frameW, frameH, normalizedInitial) {
                if (!offsetInitialized && frameW > 0f && frameH > 0f) {
                    val clamped = CropGeometry.offsetFromSelection(
                        imageWidth = image.width,
                        imageHeight = image.height,
                        frameWidth = frameW,
                        frameHeight = frameH,
                        frame = normalizedInitial,
                    )
                    offset = Offset(clamped.first, clamped.second)
                    offsetInitialized = true
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .pointerInput(image, frameW, frameH, normalizedInitial) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextZoom = (userZoom * zoom)
                                .coerceIn(1f, AgentBackgroundFrame.MAX_ZOOM)
                            val clamped = CropGeometry.clampOffset(
                                imageWidth = image.width,
                                imageHeight = image.height,
                                frameWidth = frameW,
                                frameHeight = frameH,
                                userScale = nextZoom,
                                offsetX = offset.x + pan.x,
                                offsetY = offset.y + pan.y,
                            )
                            userZoom = nextZoom
                            offset = Offset(clamped.first, clamped.second)
                        }
                    },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (frameW <= 0f || frameH <= 0f) return@Canvas
                    val scale = CropGeometry.effectiveScale(
                        imageWidth = image.width,
                        imageHeight = image.height,
                        frameWidth = frameW,
                        frameHeight = frameH,
                        userScale = userZoom,
                    )
                    val dstW = image.width * scale
                    val dstH = image.height * scale
                    val left = frameLeft + (frameW - dstW) / 2f + offset.x
                    val top = frameTop + (frameH - dstH) / 2f + offset.y

                    clipRect(0f, 0f, size.width, size.height) {
                        drawImage(
                            image = image,
                            srcOffset = IntOffset.Zero,
                            srcSize = IntSize(image.width, image.height),
                            dstOffset = IntOffset(left.toInt(), top.toInt()),
                            dstSize = IntSize(dstW.toInt(), dstH.toInt()),
                            filterQuality = FilterQuality.Medium,
                        )

                        val dim = Color.Black.copy(alpha = 0.5f)
                        drawRect(
                            color = dim,
                            topLeft = Offset(0f, 0f),
                            size = Size(size.width, frameTop.coerceAtLeast(0f)),
                        )
                        drawRect(
                            color = dim,
                            topLeft = Offset(0f, frameTop + frameH),
                            size = Size(size.width, (size.height - frameTop - frameH).coerceAtLeast(0f)),
                        )
                        drawRect(
                            color = dim,
                            topLeft = Offset(0f, frameTop),
                            size = Size(frameLeft.coerceAtLeast(0f), frameH),
                        )
                        drawRect(
                            color = dim,
                            topLeft = Offset(frameLeft + frameW, frameTop),
                            size = Size(
                                (size.width - frameLeft - frameW).coerceAtLeast(0f),
                                frameH,
                            ),
                        )

                        drawRect(
                            color = Color.White.copy(alpha = 0.85f),
                            topLeft = Offset(frameLeft, frameTop),
                            size = Size(frameW, frameH),
                            style = Stroke(width = 2.dp.toPx()),
                        )
                        val len = min(frameW, frameH) * 0.1f
                        val cornerWidth = 3.dp.toPx()
                        listOf(
                            Offset(frameLeft, frameTop),
                            Offset(frameLeft + frameW, frameTop),
                            Offset(frameLeft, frameTop + frameH),
                            Offset(frameLeft + frameW, frameTop + frameH),
                        ).forEach { point ->
                            val dx = if (point.x == frameLeft) len else -len
                            val dy = if (point.y == frameTop) len else -len
                            drawLine(Color.White, point, Offset(point.x + dx, point.y), cornerWidth)
                            drawLine(Color.White, point, Offset(point.x, point.y + dy), cornerWidth)
                        }
                    }
                }
            }
        }
    }
}

private val CROP_BACKGROUND = Color(0xFF101010)
private const val BACKGROUND_ASPECT = 16f / 9f