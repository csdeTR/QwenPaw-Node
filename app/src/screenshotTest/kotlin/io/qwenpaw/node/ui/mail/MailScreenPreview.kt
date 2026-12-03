package io.qwenpaw.node.ui.mail

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@PreviewTest
@Preview(name = "Mail", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun MailScreenPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        MailScreen(
            state = MailUiState(
                loaded = true,
                mode = "personal",
                address = "bot@163.com",
                pushMode = "rules_only",
                accessControl = true,
                pendingCount = 2,
            ),
            onBack = {},
            onEnsureLoaded = {},
            onRefresh = {},
            onPushMode = {},
            onAccessControl = {},
            onOpenAccessControl = {},
            onDismissNotice = {},
        )
    }
}
