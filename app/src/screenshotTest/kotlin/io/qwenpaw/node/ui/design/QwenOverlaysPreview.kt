package io.qwenpaw.node.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.theme.QwenIcons
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@Composable
private fun OverlayPreview(content: @Composable () -> Unit) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFE5E7EB))
                .padding(16.dp),
        ) {
            content()
        }
    }
}

@PreviewTest
@Preview(name = "Qwen dialog default", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
fun QwenDialogDefaultPreview() {
    OverlayPreview {
        QwenDialogSurface(
            title = "确认操作",
            subtitle = "此操作会立即生效",
            onClose = {},
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = {}) { Text("取消") }
                    TextButton(onClick = {}) { Text("确认") }
                }
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("这里是弹窗正文，用于说明当前操作的影响。", style = MaterialTheme.typography.bodyMedium)
                Text("第二段正文与第一段保持相同的行距。", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@PreviewTest
@Preview(name = "Qwen dialog full width", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
fun QwenDialogFullWidthPreview() {
    OverlayPreview {
        QwenDialogSurface(
            title = "规则列表",
            subtitle = "按匹配顺序排列",
            onClose = {},
            maxHeight = 620.dp,
            scrollable = true,
            showDivider = true,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 14.dp,
                bottom = 14.dp,
            ),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("1. 允许访问工作区目录", style = MaterialTheme.typography.bodyMedium)
                Text("2. 拒绝写入系统目录", style = MaterialTheme.typography.bodyMedium)
                Text("3. 询问后再执行命令", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@PreviewTest
@Preview(name = "Qwen content sheet", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
fun QwenContentSheetPreview() {
    OverlayPreview {
        QwenSheetSurface(
            title = "选择模型",
            subtitle = "仅影响当前会话",
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("跟随全局模型", style = MaterialTheme.typography.bodyMedium)
                Text("Qwen3.8-Flash", style = MaterialTheme.typography.bodyMedium)
                Text("Qwen3-Max", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private val previewActions = listOf(
    QwenSheetAction(label = "刷新", icon = QwenIcons.refresh, onClick = {}),
    QwenSheetAction(label = "调整缩放级别", icon = QwenIcons.zoomIn, subtitle = "100%", onClick = {}),
    QwenSheetAction(label = "复制链接", icon = QwenIcons.copy, onClick = {}),
    QwenSheetAction(label = "在浏览器中打开", icon = QwenIcons.globe, onClick = {}),
    QwenSheetAction(label = "控制台悬浮按钮", icon = QwenIcons.eye, subtitle = "当前隐藏", selected = false, onClick = {}),
    QwenSheetAction(label = "退出全屏", icon = QwenIcons.minimize, onClick = {}),
    QwenSheetAction(label = "强制退出", icon = QwenIcons.close, subtitle = "关闭当前页面并返回上一级", danger = true, onClick = {}),
)

@PreviewTest
@Preview(name = "Qwen action sheet portrait", widthDp = 360, heightDp = 720, showBackground = true)
@Composable
fun QwenActionSheetPortraitPreview() {
    OverlayPreview {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            QwenActionSheetSurface(title = "更多", actions = previewActions)
        }
    }
}

@PreviewTest
@Preview(name = "Qwen action card landscape", widthDp = 854, heightDp = 384, showBackground = true)
@Composable
fun QwenActionSheetLandscapePreview() {
    OverlayPreview {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            QwenActionSheetSurface(
                title = "更多",
                actions = previewActions,
                compact = true,
                modifier = Modifier.width(480.dp),
            )
        }
    }
}

@PreviewTest
@Preview(name = "Wildcard tunnel confirm", widthDp = 360, heightDp = 620, showBackground = true)
@Composable
fun WildcardTunnelConfirmPreview() {
    OverlayPreview {
        QwenDialogSurface(
            title = stringResource(R.string.tunnel_wildcard_confirm_title),
            onClose = {},
            contentPadding = PaddingValues(18.dp),
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Button(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.tunnel_wildcard_confirm_action))
                    }
                }
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.tunnel_wildcard_confirm_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(R.string.tunnel_wildcard_countdown, 5),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
