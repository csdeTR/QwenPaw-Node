package io.qwenpaw.node.ui.chat

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenSegmented
import io.qwenpaw.node.ui.theme.QwenIcons

/** 全屏查看 Mermaid 图表：双指缩放、拖动，支持切换到源码并选中复制。 */
@Composable
fun MermaidViewerDialog(
    bitmap: Bitmap,
    source: String,
    onDismiss: () -> Unit,
) {
    var mode by remember { mutableStateOf(MermaidViewerMode.CHART) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    val clipboard = LocalClipboardManager.current
    val chartLabel = stringResource(R.string.mermaid_viewer_chart)
    val sourceLabel = stringResource(R.string.mermaid_viewer_source)
    val segments = remember(chartLabel, sourceLabel) {
        listOf(
            QwenSegment(MermaidViewerMode.CHART.key, chartLabel, QwenIcons.image),
            QwenSegment(MermaidViewerMode.SOURCE.key, sourceLabel, QwenIcons.code),
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface),
        ) {
            when (mode) {
                MermaidViewerMode.CHART -> Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.mermaid_viewer_title),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 72.dp, start = 12.dp, end = 12.dp, bottom = 16.dp)
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offsetX,
                            translationY = offsetY,
                        )
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 6f)
                                if (scale > 1f) {
                                    offsetX += pan.x
                                    offsetY += pan.y
                                } else {
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            }
                        },
                )

                MermaidViewerMode.SOURCE -> SelectionContainer {
                    Text(
                        text = source,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        softWrap = false,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 72.dp, start = 16.dp, end = 16.dp, bottom = 16.dp)
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState()),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .statusBarsPadding()
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QwenSegmented(
                    segments = segments,
                    selected = mode.key,
                    onSelect = { key ->
                        mode = if (key == MermaidViewerMode.SOURCE.key) {
                            MermaidViewerMode.SOURCE
                        } else {
                            MermaidViewerMode.CHART
                        }
                    },
                    modifier = Modifier.width(220.dp),
                )
                Spacer(Modifier.weight(1f))
                if (mode == MermaidViewerMode.SOURCE) {
                    IconButton(onClick = { clipboard.setText(AnnotatedString(source)) }) {
                        Icon(
                            imageVector = QwenIcons.copy,
                            contentDescription = stringResource(R.string.markdown_action_copy_code),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = QwenIcons.close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

/** 查看器模式：图表或源码。 */
private enum class MermaidViewerMode(val key: String) {
    CHART("chart"),
    SOURCE("source"),
}
