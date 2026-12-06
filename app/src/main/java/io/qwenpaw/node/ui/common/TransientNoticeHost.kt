package io.qwenpaw.node.ui.common

import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.qwenpaw.node.R

/**
 * 页面级反馈：成功与普通提示用 Toast，失败用弹窗。
 *
 * error 优先于 notice；弹窗确认或 Toast 展示后都会把状态清掉，
 * 因此不会在重组时重复出现，也不需要「清除提示」按钮。
 */
@Composable
fun TransientNoticeHost(
    error: String?,
    notice: String?,
    onDismiss: () -> Unit,
) {
    if (error != null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.action_failed)) },
            text = { Text(error) },
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
        return
    }
    val hint = notice ?: return
    val context = LocalContext.current
    LaunchedEffect(hint) {
        Toast.makeText(context, hint, Toast.LENGTH_SHORT).show()
        onDismiss()
    }
}
