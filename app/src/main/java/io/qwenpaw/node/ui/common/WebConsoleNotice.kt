package io.qwenpaw.node.ui.common

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.design.QwenNoticeCard

/**
 * 本进程内已经看过的 Web 提示页。
 *
 * 按进程而不是按偏好持久化：用户要求 App 关闭重开后重新提示，
 * 因此这里刻意不写 SharedPreferences。
 */
private val seenPages = mutableSetOf<String>()

/** 截图预览与预览容器不弹首次进入的 Web 提示，避免弹层遮住页面本身。 */
val LocalSuppressWebEntryDialog = staticCompositionLocalOf { false }

/**
 * Web 管理页的首次进入提示。
 *
 * 每个页面第一次进入时弹一次；无论用户选择继续还是去 Web 控制台，
 * 之后本进程内都不再弹。页面自己还要放一个 [ConsoleHint] 作为常驻说明。
 */
@Composable
fun WebEntryDialog(pageKey: String, onOpenConsole: (() -> Unit)? = null) {
    if (LocalSuppressWebEntryDialog.current) return
    var visible by remember(pageKey) { mutableStateOf(pageKey !in seenPages) }
    if (!visible) return
    fun dismiss() {
        seenPages += pageKey
        visible = false
    }
    io.qwenpaw.node.ui.design.QwenActionSheet(
        title = stringResource(R.string.web_notice_title),
        message = stringResource(R.string.web_notice_message),
        actions = buildList {
            add(
                io.qwenpaw.node.ui.design.QwenSheetAction(
                    label = stringResource(R.string.web_notice_continue),
                    onClick = ::dismiss,
                ),
            )
            if (onOpenConsole != null) {
                add(
                    io.qwenpaw.node.ui.design.QwenSheetAction(
                        label = stringResource(R.string.web_notice_open_console),
                        onClick = {
                            dismiss()
                            onOpenConsole()
                        },
                    ),
                )
            }
        },
        onDismiss = ::dismiss,
    )
}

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
