package io.qwenpaw.node.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.design.QwenDialog
import kotlinx.coroutines.delay

/** 监听通配地址前的强制阅读确认；5 秒倒计时归零前不能关闭或确认。 */
@Composable
internal fun WildcardTunnelConfirmDialog(
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    var remaining by remember { mutableStateOf(5) }
    LaunchedEffect(Unit) {
        while (remaining > 0) {
            delay(1_000)
            remaining -= 1
        }
    }
    val ready = remaining <= 0
    QwenDialog(
        onDismissRequest = onCancel,
        title = stringResource(R.string.tunnel_wildcard_confirm_title),
        onClose = onCancel,
        onDismissAllowed = ready,
        contentPadding = PaddingValues(18.dp),
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    enabled = ready,
                    shape = RoundedCornerShape(11.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = onConfirm,
                    enabled = ready,
                    shape = RoundedCornerShape(11.dp),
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!ready) {
                Text(
                    text = stringResource(R.string.tunnel_wildcard_countdown, remaining),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
