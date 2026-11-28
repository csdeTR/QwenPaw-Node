package io.qwenpaw.node.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.theme.QwenIcons

internal data class ServerLanguageOption(val code: String, @StringRes val labelRes: Int)

/** 与服务端 `_VALID_LANGUAGES` 一一对应；少一个服务端就会 400。 */
internal val SERVER_LANGUAGES = listOf(
    ServerLanguageOption("zh", R.string.lang_name_zh),
    ServerLanguageOption("en", R.string.lang_name_en),
    ServerLanguageOption("ja", R.string.lang_name_ja),
    ServerLanguageOption("ru", R.string.lang_name_ru),
    ServerLanguageOption("pt-BR", R.string.lang_name_pt_br),
    ServerLanguageOption("id", R.string.lang_name_id),
    ServerLanguageOption("vi", R.string.lang_name_vi),
)

internal fun serverLanguageLabel(code: String): String =
    SERVER_LANGUAGES.firstOrNull { it.code == code }?.let { Texts.get(it.labelRes) } ?: code

/**
 * 服务端 Web 控制台语言的选择框。
 *
 * 这不是客户端语言：客户端界面目前只有简体中文。入口文案与说明都必须写明
 * 「服务端界面语言」，否则用户会以为切换后手机界面会跟着变。
 */
@Composable
internal fun LanguagePickerDialog(
    current: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    io.qwenpaw.node.ui.design.QwenActionSheet(
        title = stringResource(R.string.settings_nav_server_language),
        message = stringResource(R.string.serverlang_hint),
        actions = SERVER_LANGUAGES.map { option ->
            io.qwenpaw.node.ui.design.QwenSheetAction(
                label = stringResource(option.labelRes),
                selected = option.code == current,
                onClick = { onPick(option.code) },
            )
        },
        onDismiss = onDismiss,
    )
}
