package io.qwenpaw.node.ui.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@PreviewTest
@Preview(name = "Bridge scan notice 360", widthDp = 360, heightDp = 260, showBackground = true)
@Composable
fun BridgeScanNoticePreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        BridgeScanNotice(
            onOpenRepo = {},
            modifier = Modifier.padding(16.dp),
            onOpenPair = {},
        )
    }
}