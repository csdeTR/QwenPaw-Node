package io.qwenpaw.node.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.i18n.AppLanguage
import io.qwenpaw.node.ui.theme.QwenIcons

/**
 * 应用界面语言的选择框。
 *
 * 与服务端的「服务端界面语言」是两个设置：这里只改变本应用。
 * 说明文案必须写明这一点，否则两个「语言」入口会互相混淆。
 */
@Composable
internal fun AppLanguagePickerDialog(
    current: AppLanguage,
    onPick: (AppLanguage) -> Unit,
    onDismiss: () -> Unit,
) {
    io.qwenpaw.node.ui.design.QwenActionSheet(
        title = stringResource(R.string.settings_app_language_title),
        message = stringResource(R.string.settings_app_language_hint),
        actions = AppLanguage.entries.map { option ->
            io.qwenpaw.node.ui.design.QwenSheetAction(
                label = stringResource(option.labelRes),
                selected = option == current,
                onClick = { onPick(option) },
            )
        },
        onDismiss = onDismiss,
    )
}
