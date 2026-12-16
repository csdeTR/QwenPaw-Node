package io.qwenpaw.node.ui.common

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.design.QwenNoticeCard

/**
 * 管理页顶部的常驻说明。地址不可用时只显示文字，不给无效按钮。
 *
 * 默认给水平 16dp 留白；调用方自身已经留过水平间距时传 `modifier = Modifier`
 * 或只加垂直间距，避免出现「四边有看不见的边框」一样的双重挤压。
 */
@Composable
fun ConsoleHint(
    onOpenConsole: (() -> Unit)? = null,
    modifier: Modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
) {
    QwenNoticeCard(
        text = stringResource(R.string.web_hint_console),
        modifier = modifier,
        actionLabel = if (onOpenConsole != null) {
            stringResource(R.string.web_notice_open_console)
        } else {
            null
        },
        onAction = onOpenConsole,
    )
}
