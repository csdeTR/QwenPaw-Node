package io.qwenpaw.node.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.ui.search.GlobalChatHit
import io.qwenpaw.node.ui.search.GlobalSearchScreen
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

private val previewChats = listOf(
    GlobalChatHit("c1", "修复扫码问题", "", "2026-12-27T10:00:00", archived = false),
    GlobalChatHit("c2", "每周汇报", "", "2026-12-26T10:00:00", archived = false),
)

@PreviewTest
@Preview(name = "Global search empty 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun GlobalSearchEmptyPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        GlobalSearchScreen(
            chats = previewChats,
            onBack = {},
            onOpenItem = {},
            onOpenAllChats = {},
        )
    }
}

@PreviewTest
@Preview(name = "Global search no result 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun GlobalSearchNoResultPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        GlobalSearchScreen(
            chats = emptyList(),
            onBack = {},
            onOpenItem = {},
            onOpenAllChats = {},
        )
    }
}
