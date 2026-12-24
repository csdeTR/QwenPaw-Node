package io.qwenpaw.node.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.ui.common.WebViewFullscreenBall
import io.qwenpaw.node.ui.common.WebViewZoomDialog
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@Composable
private fun WebViewChromePreviewShell(content: @Composable () -> Unit) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT, uiScale = 1f) {
        content()
    }
}

@PreviewTest
@Preview(name = "WebView zoom dialog 360", widthDp = 360, heightDp = 720, showBackground = true)
@Composable
fun WebViewZoomDialogPreview() {
    WebViewChromePreviewShell {
        WebViewZoomDialog(percent = 150, onPercentChange = {}, onDismiss = {})
    }
}

@PreviewTest
@Preview(name = "WebView fullscreen ball 360", widthDp = 360, heightDp = 720, showBackground = true)
@Composable
fun WebViewFullscreenBallPreview() {
    WebViewChromePreviewShell {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            WebViewFullscreenBall(onTap = {})
        }
    }
}
