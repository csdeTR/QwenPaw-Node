package io.qwenpaw.node.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.TimeLabels
import io.qwenpaw.node.ui.common.DestructiveActionDialog
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenChip
import io.qwenpaw.node.ui.design.QwenEmptyState
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenTabs
import io.qwenpaw.node.ui.design.QwenTextAction
import io.qwenpaw.node.ui.design.qwenSheetMaxHeight
import io.qwenpaw.node.ui.theme.QwenIcons

internal enum class ScannerTab { HISTORY, WHITELIST }

private const val RECORDS_PAGE = 20

/**
 * 技能扫描器：模式、超时、告警与白名单。
 *
 * 告警卡片按原型拆成独立卡；加入白名单会同时移除对应告警，
 * 删除与清空都使用服务端下标，避免分页后错位。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun SecurityScannerSection(
    state: SecurityUiState,
    onSkillScanner: (String) -> Unit,
    onSaveTimeout: (Int) -> Unit,
    onClearHistory: () -> Unit,
    onRemoveEntry: (Int) -> Unit,
    onAddWhitelist: (SkillScanRecord) -> Unit,
    onRemoveWhitelist: (String) -> Unit,
) {
    var tab by remember { mutableStateOf(ScannerTab.HISTORY) }
    var limit by remember { mutableStateOf(RECORDS_PAGE) }
    var showModeSheet by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<SkillScanRecord?>(null) }
    var clearConfirm by remember { mutableStateOf(false) }
    var pendingRemoval by remember { mutableStateOf<String?>(null) }

    QwenCard {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            ScannerModeRow(state = state) { showModeSheet = true }
            Spacer(Modifier.height(12.dp))
            TimeoutEditor(
                state = state,
                enabled = state.skillScannerMode != SKILL_SCANNER_OFF,
                onSave = onSaveTimeout,
            )
        }
    }

    Spacer(Modifier.height(10.dp))
    QwenTabs(
        segments = listOf(
            QwenSegment(
                ScannerTab.HISTORY.name,
                stringResource(R.string.security_scanner_history_title) +
                    " ${state.scanRecords.size}",
            ),
            QwenSegment(
                ScannerTab.WHITELIST.name,
                stringResource(R.string.security_scanner_whitelist_title),
            ),
        ),
        selected = tab.name,
        onSelect = { key ->
            tab = ScannerTab.entries.firstOrNull { it.name == key } ?: tab
            limit = RECORDS_PAGE
        },
        modifier = Modifier.padding(vertical = 2.dp),
    )
    Spacer(Modifier.height(8.dp))

    when (tab) {
        ScannerTab.HISTORY -> HistorySection(
            state = state,
            limit = limit,
            onClear = { clearConfirm = true },
            onRemove = onRemoveEntry,
            onDetail = { detail = it },
            onWhitelist = onAddWhitelist,
            onMore = { limit += RECORDS_PAGE },
        )
        ScannerTab.WHITELIST -> WhitelistSection(
            state = state,
            limit = limit,
            onRemove = { pendingRemoval = it },
            onMore = { limit += RECORDS_PAGE },
        )
    }

    Text(
        text = stringResource(R.string.security_scanner_whitelist_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
    )

    if (showModeSheet) {
        ScannerModeSheet(
            state = state,
            onPick = { mode ->
                showModeSheet = false
                onSkillScanner(mode)
            },
            onDismiss = { showModeSheet = false },
        )
    }
    detail?.let { record ->
        ScannerDetailSheet(record = record, onDismiss = { detail = null })
    }
    if (clearConfirm) {
        DestructiveActionDialog(
            title = stringResource(R.string.security_scanner_clear_confirm_title),
            message = stringResource(R.string.security_scanner_clear_confirm_message),
            confirmLabel = stringResource(R.string.security_scanner_history_clear),
            onConfirm = {
                clearConfirm = false
                onClearHistory()
            },
            onDismiss = { clearConfirm = false },
        )
    }
    pendingRemoval?.let { name ->
        DestructiveActionDialog(
            title = stringResource(R.string.security_scanner_remove_confirm_title),
            message = stringResource(R.string.security_scanner_remove_confirm_message),
            confirmLabel = stringResource(R.string.action_remove),
            onConfirm = {
                pendingRemoval = null
                onRemoveWhitelist(name)
            },
            onDismiss = { pendingRemoval = null },
        )
    }
}

@Composable
private fun ScannerModeRow(state: SecurityUiState, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !state.saving, onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = QwenIcons.shield,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier
                .padding(end = 10.dp)
                .size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.security_scanner_mode_title),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = scannerModeLabel(state.skillScannerMode),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = QwenIcons.chevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScannerModeSheet(
    state: SecurityUiState,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = listOf(
        Triple(SKILL_SCANNER_BLOCK, R.string.security_scanner_block, R.string.security_scanner_block_hint),
        Triple(SKILL_SCANNER_WARN, R.string.security_scanner_warn, R.string.security_scanner_warn_hint),
        Triple(SKILL_SCANNER_OFF, R.string.security_scanner_off, R.string.security_scanner_off_hint),
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .qwenSheetMaxHeight(0.9f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.security_scanner_mode_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.security_scanner_mode_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            options.forEach { (mode, label, hint) ->
                val selected = state.skillScannerMode == mode
                QwenCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .clickable(enabled = !state.saving) { onPick(mode) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (selected) QwenIcons.shieldCheck else QwenIcons.shield,
                            contentDescription = null,
                            tint = if (selected) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .padding(end = 10.dp)
                                .size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(label),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = stringResource(hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (selected) {
                            Text(
                                text = stringResource(R.string.security_scanner_mode_selected),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistorySection(
    state: SecurityUiState,
    limit: Int,
    onClear: () -> Unit,
    onRemove: (Int) -> Unit,
    onDetail: (SkillScanRecord) -> Unit,
    onWhitelist: (SkillScanRecord) -> Unit,
    onMore: () -> Unit,
) {
    if (state.scanRecords.isEmpty()) {
        QwenEmptyState(stringResource(R.string.security_scanner_history_empty))
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(
                R.string.security_scanner_history_count,
                state.scanRecords.size,
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (!state.saving) {
            QwenTextAction(
                label = stringResource(R.string.security_scanner_history_clear),
                onClick = onClear,
            )
        }
    }
    state.scanRecords.take(limit).forEach { record ->
        ScanRecordCard(
            record = record,
            enabled = !state.saving,
            onDetail = { onDetail(record) },
            onWhitelist = { onWhitelist(record) },
            onRemove = { onRemove(record.index) },
        )
    }
    if (state.scanRecords.size > limit) {
        QwenTextAction(
            label = stringResource(
                R.string.security_scanner_more,
                state.scanRecords.size - limit,
            ),
            onClick = onMore,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScanRecordCard(
    record: SkillScanRecord,
    enabled: Boolean,
    onDetail: () -> Unit,
    onWhitelist: () -> Unit,
    onRemove: () -> Unit,
) {
    QwenCard(modifier = Modifier.padding(top = 8.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = QwenIcons.alertTriangle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.skillName.ifBlank { "-" },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = scannerRecordMeta(record),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            FlowRow(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                QwenChip(
                    label = stringResource(R.string.security_scanner_detail_action),
                    selected = false,
                    icon = QwenIcons.eye,
                    enabled = enabled,
                    onClick = onDetail,
                )
                QwenChip(
                    label = stringResource(R.string.security_scanner_whitelist_add),
                    selected = false,
                    icon = QwenIcons.shieldCheck,
                    enabled = enabled && record.skillName.isNotBlank(),
                    onClick = onWhitelist,
                )
                QwenChip(
                    label = stringResource(R.string.security_scanner_history_remove),
                    selected = false,
                    icon = QwenIcons.delete,
                    enabled = enabled,
                    onClick = onRemove,
                )
            }
        }
    }
}

@Composable
private fun WhitelistSection(
    state: SecurityUiState,
    limit: Int,
    onRemove: (String) -> Unit,
    onMore: () -> Unit,
) {
    if (state.whitelistEntries.isEmpty()) {
        QwenEmptyState(stringResource(R.string.security_scanner_whitelist_empty))
        return
    }
    state.whitelistEntries.take(limit).forEach { entry ->
        QwenCard(modifier = Modifier.padding(top = 8.dp)) {
            Row(
                modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = QwenIcons.circleCheckBig,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.skillName,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = whitelistMeta(entry),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    enabled = !state.saving,
                    onClick = { onRemove(entry.skillName) },
                ) {
                    Icon(
                        imageVector = QwenIcons.delete,
                        contentDescription = stringResource(R.string.action_remove),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
    if (state.whitelistEntries.size > limit) {
        QwenTextAction(
            label = stringResource(
                R.string.security_scanner_more,
                state.whitelistEntries.size - limit,
            ),
            onClick = onMore,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScannerDetailSheet(record: SkillScanRecord, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .qwenSheetMaxHeight(0.9f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(
                    R.string.security_scanner_detail_title,
                    record.skillName.ifBlank { "-" },
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = scannerRecordMeta(record),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(12.dp))
            if (record.findings.isEmpty()) {
                Text(
                    text = stringResource(R.string.security_scanner_detail_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                record.findings.forEach { finding ->
                    QwenCard(modifier = Modifier.padding(bottom = 8.dp)) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = severityLabel(finding.severity),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = finding.title.ifBlank { record.skillName },
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (finding.filePath.isNotBlank()) {
                                DetailField(
                                    label = stringResource(R.string.security_scanner_detail_file),
                                    value = finding.lineNumber?.let { line ->
                                        stringResource(
                                            R.string.security_scanner_detail_file_line,
                                            finding.filePath,
                                            line,
                                        )
                                    } ?: finding.filePath,
                                    monospace = true,
                                )
                            }
                            if (finding.description.isNotBlank()) {
                                DetailField(
                                    label = stringResource(R.string.security_scanner_detail_description),
                                    value = finding.description,
                                )
                            }
                            if (finding.ruleId.isNotBlank()) {
                                DetailField(
                                    label = stringResource(R.string.security_scanner_detail_rule),
                                    value = finding.ruleId,
                                    monospace = true,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailField(label: String, value: String, monospace: Boolean = false) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = if (monospace) FontFamily.Monospace else null,
        )
    }
}

/**
 * 扫描超时的编辑行。
 *
 * 服务端约束为 5–300 秒，越界时不发请求：Pydantic 会以 422 拒绝，
 * 返回的错误对用户没有意义。草稿在服务端值变化时重置，保存后立即回到新值。
 */
@Composable
private fun TimeoutEditor(
    state: SecurityUiState,
    enabled: Boolean = true,
    onSave: (Int) -> Unit,
) {
    var draft by remember(state.skillScannerTimeout) {
        mutableStateOf(state.skillScannerTimeout.toString())
    }
    val parsed = draft.trim().toIntOrNull()
    val canSave = parsed != null &&
        parsed in SKILL_SCAN_TIMEOUT_MIN..SKILL_SCAN_TIMEOUT_MAX &&
        parsed != state.skillScannerTimeout &&
        enabled &&
        !state.saving
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.security_scanner_timeout_title),
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                singleLine = true,
                enabled = enabled && !state.saving,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            TextButton(
                enabled = canSave,
                onClick = { parsed?.let(onSave) },
            ) {
                Text(stringResource(R.string.security_scanner_timeout_save))
            }
        }
        Text(
            text = stringResource(R.string.security_scanner_timeout_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun scannerModeLabel(mode: String): String = stringResource(
    when (mode) {
        SKILL_SCANNER_BLOCK -> R.string.security_scanner_block
        SKILL_SCANNER_OFF -> R.string.security_scanner_off
        else -> R.string.security_scanner_warn
    },
)

@Composable
private fun scannerRecordMeta(record: SkillScanRecord): String {
    val action = stringResource(
        if (record.action == "warned") {
            R.string.security_scanner_action_warned
        } else {
            R.string.security_scanner_action_blocked
        },
    )
    val time = TimeLabels.fullStamp(record.blockedAt).orEmpty().ifBlank { record.blockedAt }
    return stringResource(R.string.security_scanner_record_meta, action, time)
}

@Composable
private fun whitelistMeta(entry: SkillWhitelistEntry): String {
    val time = TimeLabels.fullStamp(entry.addedAt).orEmpty().ifBlank { entry.addedAt }
    if (entry.contentHash.isBlank()) return time
    return stringResource(
        R.string.security_scanner_whitelist_meta,
        entry.contentHash.take(16),
        time,
    )
}
