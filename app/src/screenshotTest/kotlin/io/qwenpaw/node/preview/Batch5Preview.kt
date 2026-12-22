package io.qwenpaw.node.preview

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.avatar.AvatarCropScreen
import io.qwenpaw.node.data.TokenCheck
import io.qwenpaw.node.data.VerifyResult
import io.qwenpaw.node.data.model.GitChangeDto
import io.qwenpaw.node.data.model.PoolModelDto
import io.qwenpaw.node.data.stream.ChatMessage
import io.qwenpaw.node.data.stream.Role
import io.qwenpaw.node.ui.chat.ChatUiState
import io.qwenpaw.node.ui.chat.ContextDetailSheet
import io.qwenpaw.node.ui.git.GitDiffScreen
import io.qwenpaw.node.ui.git.GitDiffView
import io.qwenpaw.node.ui.settings.ConnectScreen
import io.qwenpaw.node.ui.settings.ModelDetailDraft
import io.qwenpaw.node.ui.settings.ModelDetailScreen
import io.qwenpaw.node.ui.settings.ModelsAdminUiState
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@Composable
private fun Shell(content: @Composable () -> Unit) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT) { content() }
}

@PreviewTest
@Preview(name = "Connect 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ConnectPreview() {
    Shell {
        ConnectScreen(
            connecting = false,
            error = null,
            onConnect = {},
            onLoadAgents = { _, _, _, _ -> emptyList() },
            onVerifyHosts = { _, _, _ ->
                VerifyResult(baseUrl = "http://10.0.2.2:8088", version = "2.3.1", needsLogin = false)
            },
            onCheckAuth = { false },
            onCheckLogin = { _, _, _, _ -> null },
            onCheckToken = { _, _, _ -> TokenCheck.AuthDisabled },
            saved = emptyList(),
            onUseSaved = {},
        )
    }
}

@PreviewTest
@Preview(name = "AvatarCrop 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun AvatarCropPreview() {
    val bitmap = remember {
        Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(120, 170, 210))
        }
    }
    Shell {
        AvatarCropScreen(bitmap = bitmap, onCancel = {}, onSave = {})
    }
}

@PreviewTest
@Preview(name = "GitDiff 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun GitDiffPreview() {
    Shell {
        GitDiffScreen(
            diff = GitDiffView(
                title = "app/src/main/java/Demo.kt",
                text = "@@ -1,3 +1,4 @@\n fun demo() {\n-    old()\n+    new()\n+    added()\n }",
                truncated = false,
                change = GitChangeDto(path = "app/src/main/java/Demo.kt", status = "M"),
            ),
            busy = false,
            error = null,
            onDismissError = {},
            onStage = {},
            onUnstage = {},
            onDiscard = {},
            onRevert = {},
        )
    }
}

@PreviewTest
@Preview(name = "ModelDetail 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ModelDetailPreview() {
    Shell {
        ModelDetailScreen(
            state = ModelsAdminUiState(providerName = "Demo Provider"),
            model = PoolModelDto(id = "demo-model", name = "Demo Model"),
            draft = ModelDetailDraft(),
            onChange = {},
        )
    }
}

@PreviewTest
@Preview(name = "ContextDetail 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ContextDetailPreview() {
    Shell {
        ContextDetailSheet(
            state = ChatUiState(
                messages = listOf(
                    ChatMessage(id = "u1", role = Role.USER, kind = ChatMessage.Kind.TEXT, text = "请总结这份材料"),
                    ChatMessage(
                        id = "a1",
                        role = Role.ASSISTANT,
                        kind = ChatMessage.Kind.TEXT,
                        text = "这份材料主要讨论了三件事：构建、测试与发布。",
                    ),
                ),
                contextUsage = 0.42,
                contextTokens = 42_000,
                contextMax = 100_000,
            ),
            onDismiss = {},
        )
    }
}
