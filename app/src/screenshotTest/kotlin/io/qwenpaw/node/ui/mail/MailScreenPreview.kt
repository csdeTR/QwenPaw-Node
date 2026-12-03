package io.qwenpaw.node.ui.mail

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

private val configuredState = MailUiState(
    loaded = true,
    mode = "personal",
    name = "bot",
    suffix = "163.com",
    provider = "163",
    hasAuthCode = true,
    pushMode = "rules_only",
    accessControl = true,
    pendingCount = 2,
)

@Composable
private fun PreviewMail(state: MailUiState) {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        MailScreen(
            state = state,
            onBack = {},
            onEnsureLoaded = {},
            onRefresh = {},
            onPushMode = {},
            onAccessControl = {},
            onOpenAccessControl = {},
            onDismissNotice = {},
            onSaveConfig = { _, _, _, _, _, _, _ -> },
        )
    }
}

@PreviewTest
@Preview(name = "Mail configured 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun MailScreenPreview() {
    PreviewMail(configuredState)
}

@PreviewTest
@Preview(name = "Mail empty 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun MailScreenEmptyPreview() {
    PreviewMail(MailUiState(loaded = true))
}

@PreviewTest
@Preview(name = "Mail manage 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun MailManagePreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        MailManageContent(
            state = configuredState,
            onSave = { _, _, _, _, _, _, _ -> },
            onDismiss = {},
        )
    }
}
