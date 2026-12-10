package io.qwenpaw.node.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenDivider
import io.qwenpaw.node.ui.design.QwenListRow
import io.qwenpaw.node.ui.design.QwenNoticeCard
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.design.qwenSheetMaxHeight
import io.qwenpaw.node.ui.theme.QwenIcons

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
internal fun PagePaddingExceptionButton(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.settings_page_margin_unaffected_title),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = stringResource(R.string.settings_page_margin_unaffected_entry),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = QwenIcons.chevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PagePaddingExceptionSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .qwenSheetMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_page_margin_unaffected_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            QwenNoticeCard(stringResource(R.string.settings_page_margin_unaffected_hint))
            Spacer(Modifier.height(8.dp))
            QwenSectionHeader(stringResource(R.string.settings_page_margin_group_immersive))
            QwenCard { ExceptionRows(PagePaddingExceptions.immersive) }
            Spacer(Modifier.height(8.dp))
            QwenSectionHeader(stringResource(R.string.settings_page_margin_group_fixed))
            QwenCard { ExceptionRows(PagePaddingExceptions.fixed) }
            Spacer(Modifier.height(8.dp))
            QwenNoticeCard(stringResource(R.string.settings_page_margin_overlays_hint))
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onDismiss)
                    .padding(vertical = 12.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) {
                Text(
                    text = stringResource(R.string.action_close),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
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
