package io.qwenpaw.node.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenDivider
import io.qwenpaw.node.ui.design.QwenListRow
import io.qwenpaw.node.ui.design.QwenNoticeCard
import io.qwenpaw.node.ui.design.QwenSectionHeader

data class PagePaddingException(
    @StringRes val titleRes: Int,
    @StringRes val reasonRes: Int,
)

object PagePaddingExceptions {
    val immersive = listOf(
        PagePaddingException(
            R.string.settings_page_margin_page_chat,
            R.string.settings_page_margin_reason_chat,
        ),
        PagePaddingException(
            R.string.settings_page_margin_page_checkpoint,
            R.string.settings_page_margin_reason_checkpoint,
        ),
        PagePaddingException(
            R.string.inbox_title,
            R.string.settings_page_margin_reason_inbox,
        ),
        PagePaddingException(
            R.string.terminal_default_title,
            R.string.settings_page_margin_reason_terminal,
        ),
        PagePaddingException(
            R.string.settings_page_margin_page_git_diff,
            R.string.settings_page_margin_reason_git_diff,
        ),
        PagePaddingException(
            R.string.qr_scan_title,
            R.string.settings_page_margin_reason_qr,
        ),
        PagePaddingException(
            R.string.language_gate_title,
            R.string.settings_page_margin_reason_language,
        ),
        PagePaddingException(
            R.string.avatar_crop_title,
            R.string.settings_page_margin_reason_avatar,
        ),
    )

    val fixed = listOf(
        PagePaddingException(
            R.string.settings_section_font_preview,
            R.string.settings_page_margin_reason_font_preview,
        ),
        PagePaddingException(
            R.string.settings_page_margin_page_workspace_preview,
            R.string.settings_page_margin_reason_workspace_preview,
        ),
        PagePaddingException(
            R.string.settings_page_margin_page_plugin_config,
            R.string.settings_page_margin_reason_plugin_config,
        ),
        PagePaddingException(
            R.string.settings_page_margin_page_heartbeat,
            R.string.settings_page_margin_reason_heartbeat,
        ),
    )
}

@Composable
internal fun PagePaddingExceptionList() {
    QwenSectionHeader(stringResource(R.string.settings_page_margin_unaffected_title))
    QwenNoticeCard(stringResource(R.string.settings_page_margin_unaffected_hint))
    Spacer(Modifier.height(8.dp))
    QwenSectionHeader(stringResource(R.string.settings_page_margin_group_immersive))
    QwenCard { ExceptionRows(PagePaddingExceptions.immersive) }
    Spacer(Modifier.height(8.dp))
    QwenSectionHeader(stringResource(R.string.settings_page_margin_group_fixed))
    QwenCard { ExceptionRows(PagePaddingExceptions.fixed) }
    Spacer(Modifier.height(8.dp))
    QwenNoticeCard(stringResource(R.string.settings_page_margin_overlays_hint))
}

@Composable
private fun ExceptionRows(rows: List<PagePaddingException>) {
    rows.forEachIndexed { index, item ->
        QwenListRow(
            title = stringResource(item.titleRes),
            subtitle = stringResource(item.reasonRes),
        )
        if (index != rows.lastIndex) {
            QwenDivider()
        }
    }
}
