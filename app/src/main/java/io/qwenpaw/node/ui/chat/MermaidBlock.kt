package io.qwenpaw.node.ui.chat

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.theme.LocalChatFontScale
import io.qwenpaw.node.ui.theme.LocalQwenDarkTheme

/**
 * Mermaid 图表的内联容器。
 *
 * 渲染器是应用级懒单例：没有 mermaid 的对话不会创建 WebView；关闭设置里的
 * 「使用 WebView 渲染聊天内容」后这里只显示源码，不触碰渲染器。
 */
@Composable
internal fun MermaidBlock(source: String) {
    val enabled = LocalChatWebViewEnabled.current
    val renderer = LocalMermaidRenderer.current
    if (!enabled || renderer == null) {
        Column {
            CodeBlock(source, "mermaid", hint = stringResource(R.string.mermaid_disabled_hint))
        }
        return
    }

    val dark = LocalQwenDarkTheme.current
    val scale = LocalChatFontScale.current
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
    ) {
        val widthPx = with(LocalDensity.current) { maxWidth.roundToPx() }
        var result by remember(source, dark, widthPx, scale) {
            mutableStateOf<MermaidRenderResult?>(null)
        }
        var showViewer by remember(source) { mutableStateOf(false) }

        LaunchedEffect(source, dark, widthPx, scale) {
            result = renderer.render(source, dark, widthPx, scale)
        }

        when (val current = result) {
            null -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(
                    text = stringResource(R.string.mermaid_rendering),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            is MermaidRenderResult.Success -> {
                Image(
                    bitmap = current.bitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.mermaid_viewer_title),
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 480.dp)
                        .clickable { showViewer = true }
                        .padding(8.dp),
                )
                if (showViewer) {
                    MermaidViewerDialog(
                        bitmap = current.bitmap,
                        source = source,
                        onDismiss = { showViewer = false },
                    )
                }
            }

            is MermaidRenderResult.Failure -> Column {
                CodeBlock(source, "mermaid", hint = stringResource(R.string.mermaid_render_failed))
            }
        }
    }
}
