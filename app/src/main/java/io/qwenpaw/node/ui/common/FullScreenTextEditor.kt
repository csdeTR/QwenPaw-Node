package io.qwenpaw.node.ui.common

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenTopBar

/** 全屏纯文本编辑页：标准顶栏 + 页面边距，保存与未保存确认由本组件负责。 */
@Composable
internal fun FullScreenTextEditor(
    title: String,
    draft: String,
    dirty: Boolean,
    saving: Boolean,
    saved: Boolean,
    error: String?,
    onDraftChange: (String) -> Unit,
    onSave: () -> Unit,
    onExit: () -> Unit,
    hint: String? = null,
    backEnabled: Boolean = true,
) {
    var confirmDiscard by remember { mutableStateOf(false) }

    fun requestExit() {
        if (saving) return
        if (dirty) confirmDiscard = true else onExit()
    }

    BackHandler(enabled = backEnabled) { requestExit() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = pageContentInsets(),
        topBar = {
            QwenTopBar(
                title = title,
                subtitle = if (saved && !dirty) {
                    stringResource(R.string.common_editor_saved)
                } else {
                    null
                },
                onBack = ::requestExit,
                action = stringResource(R.string.action_save),
                busy = saving,
                onAction = { if (dirty && !saving) onSave() },
            )
        },
    ) { padding ->
        QwenPage(modifier = Modifier.padding(padding)) {
            error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
            hint?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
            BasicTextField(
                value = draft,
                onValueChange = onDraftChange,
                enabled = !saving,
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 8.dp),
            )
        }
    }

    if (confirmDiscard) {
        ChoiceDialog(
            title = stringResource(R.string.common_editor_discard_title),
            message = stringResource(R.string.common_editor_discard_message),
            choices = listOf(stringResource(R.string.common_editor_discard_confirm)),
            onPick = {
                confirmDiscard = false
                onExit()
            },
            onDismiss = { confirmDiscard = false },
            dismissLabel = stringResource(R.string.common_editor_discard_keep),
        )
    }
}
