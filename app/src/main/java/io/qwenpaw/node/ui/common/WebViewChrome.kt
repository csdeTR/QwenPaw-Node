package io.qwenpaw.node.ui.common

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.validateBrowserUrl
import io.qwenpaw.node.ui.design.QwenActionSheet
import io.qwenpaw.node.ui.design.QwenSheetAction
import io.qwenpaw.node.ui.theme.QwenIcons

data class WebViewLoadState(
    val loading: Boolean = true,
    val progress: Int = 0,
    val error: String? = null,
)

@Composable
fun WebViewProgressBar(state: WebViewLoadState, modifier: Modifier = Modifier) {
    if (!state.loading || state.error != null) return
    LinearProgressIndicator(
        progress = { state.progress.coerceIn(0, 100) / 100f },
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun WebViewErrorPane(
    message: String,
    onRetry: () -> Unit,
    onOpenBrowser: (() -> Unit)?,
    modifier: Modifier = Modifier,
    detail: String? = null,
    onBack: (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.action_retry))
            }
            if (onOpenBrowser != null) {
                TextButton(onClick = onOpenBrowser) {
                    Text(stringResource(R.string.extensions_pawapp_open_browser))
                }
            }
            if (onBack != null) {
                TextButton(onClick = onBack) {
                    Text(stringResource(R.string.action_back))
                }
            }
        }
    }
}

/** WebView 页面统一的更多菜单：刷新始终可用，外部地址才提供复制与浏览器打开。 */
@Composable
fun WebViewMoreButton(
    currentUrl: String?,
    onRefresh: () -> Unit,
    onOpenBrowser: ((String) -> Unit)?,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var open by remember { mutableStateOf(false) }
    val shareUrl = remember(currentUrl) { validateBrowserUrl(currentUrl).url }

    androidx.compose.material3.IconButton(onClick = { open = true }) {
        androidx.compose.material3.Icon(
            imageVector = QwenIcons.moreVertical,
            contentDescription = stringResource(R.string.webview_more_title),
        )
    }

    if (open) {
        QwenActionSheet(
            title = stringResource(R.string.webview_more_title),
            actions = buildList {
                add(
                    QwenSheetAction(
                        label = stringResource(R.string.action_refresh),
                        icon = QwenIcons.refresh,
                        onClick = onRefresh,
                    ),
                )
                if (shareUrl != null) {
                    add(
                        QwenSheetAction(
                            label = stringResource(R.string.webview_copy_link),
                            icon = QwenIcons.copy,
                            onClick = {
                                clipboard.setText(AnnotatedString(shareUrl))
                                Toast.makeText(context, R.string.webview_link_copied, Toast.LENGTH_SHORT).show()
                            },
                        ),
                    )
                    if (onOpenBrowser != null) {
                        add(
                            QwenSheetAction(
                                label = stringResource(R.string.webview_open_external),
                                icon = QwenIcons.globe,
                                onClick = { onOpenBrowser(shareUrl) },
                            ),
                        )
                    }
                }
            },
            onDismiss = { open = false },
        )
    }
}
