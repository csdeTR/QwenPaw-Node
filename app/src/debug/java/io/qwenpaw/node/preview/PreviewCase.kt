package io.qwenpaw.node.preview

import androidx.compose.runtime.Composable

/** 预览容器里的一个页面变体。 */
data class PreviewCase(
    val id: String,
    val group: String,
    val title: String,
    val content: @Composable (PreviewLog) -> Unit,
)
