package io.qwenpaw.node.ui.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.ui.theme.LocalCaptionColor

/**
 * 1.0 页面集的尺寸与语义色。
 *
 * 颜色不重复定义十六进制值，统一从主题的 colorScheme 取；主题本身已经与 demo 对齐。
 */
object QwenTokens {
    val pagePadding = 16.dp
    val cardRadius = 16.dp
    val cardPadding = 14.dp
    val sectionGap = 18.dp
    val rowIconSize = 34.dp
    val rowIconRadius = 10.dp
    val rowVerticalPadding = 11.dp
    val topBarHeight = 52.dp
    val stickyBarPadding = 12.dp

    @Composable
    fun accent(): Color = MaterialTheme.colorScheme.primary

    @Composable
    fun accentText(): Color = MaterialTheme.colorScheme.secondary

    @Composable
    fun caption(): Color = LocalCaptionColor.current
}
