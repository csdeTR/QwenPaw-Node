package io.qwenpaw.node.preview

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.common.WebViewErrorPane
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

/**
 * 通用内置网页的失败态。
 *
 * WebView 本体在 Robolectric 预览里不渲染，这里只验证外壳与错误面板。
 */
@PreviewTest
@Preview(name = "WebView error 360", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
fun WebViewErrorPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        Scaffold(
            contentWindowInsets = pageContentInsets(),
            topBar = {
                QwenTopBar(
                    title = stringResource(R.string.webview_document_title),
                    onBack = {},
                )
            },
        ) { padding ->
            WebViewErrorPane(
                message = stringResource(R.string.webview_load_failed),
                onRetry = {},
                onOpenBrowser = {},
                modifier = Modifier.fillMaxSize(),
                onBack = {},
            )
        }
    }
}
