package io.qwenpaw.node.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.common.rememberBrowserConfirm

/**
 * 进入扫码前的说明：配对码由 QwenPaw Node Bridge 生成，不是 QwenPaw 自带能力。
 *
 * 首次启动页与设置页「添加实例」共用同一份说明，避免两处措辞或链接不一致。
 */
@Composable
internal fun BridgeScanDialog(
    onDismiss: () -> Unit,
    onContinue: () -> Unit,
    onOpenPair: (() -> Unit)? = null,
) {
    val confirmBrowser = rememberBrowserConfirm()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.wizard_scan_bridge_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.wizard_scan_bridge_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                if (onOpenPair != null) {
                    Text(
                        text = stringResource(R.string.wizard_scan_pair_link),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenPair)
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.wizard_scan_bridge_repo),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { confirmBrowser(io.qwenpaw.node.BuildConfig.BRIDGE_REPO_URL) }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onContinue) {
                Text(stringResource(R.string.connect_scan_continue))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.connect_scan_cancel))
            }
        },
    )
}
