package io.qwenpaw.node.ui.mail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.design.QwenTextAction
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.settings.SwitchRow
import io.qwenpaw.node.ui.theme.QwenIcons

private val pushModes = listOf(
    "off" to R.string.mail_push_off,
    "rules_only" to R.string.mail_push_rules,
    "rules_then_agent" to R.string.mail_push_rules_then,
    "agent_all" to R.string.mail_push_all,
)

/** 邮件：邮箱管理、状态与访问控制入口。 */
@Composable
fun MailScreen(
    state: MailUiState,
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit,
    onRefresh: () -> Unit = {},
    onPushMode: (String) -> Unit,
    onAccessControl: (Boolean) -> Unit,
    onOpenAccessControl: () -> Unit,
    onDismissNotice: () -> Unit,
    onSaveConfig: (String, String, String, String, String, String, Boolean) -> Unit =
        { _, _, _, _, _, _, _ -> },
) {
    LaunchedEffect(Unit) { onEnsureLoaded() }
    var manageOpen by remember { mutableStateOf(false) }
    var pushOpen by remember { mutableStateOf(false) }
    val modeLabel = stringResource(
        when (state.mode) {
            "personal" -> R.string.mail_mode_personal
            "dedicated" -> R.string.mail_mode_dedicated
            else -> R.string.mail_mode_none
        },
    )
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.mail_title),
                subtitle = stringResource(R.string.mail_subtitle),
                onBack = onBack,
            )
        },
    ) { padding ->
        QwenPage(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            state.error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
            state.notice?.let { message ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f),
                    )
                    QwenTextAction(
                        label = stringResource(R.string.mail_dismiss),
                        onClick = onDismissNotice,
                    )
                }
            }

            QwenCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = QwenIcons.mailCheck,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .weight(1f),
                    ) {
                        Text(
                            text = stringResource(R.string.mail_manage_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = modeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    QwenTextAction(
                        label = stringResource(R.string.mail_manage_action),
                        onClick = { manageOpen = true },
                    )
                }
                if (state.configured) {
                    Divider()
                    InfoRow(stringResource(R.string.mail_name), state.name)
                    InfoRow(stringResource(R.string.mail_suffix), state.suffix)
                }
            }

            QwenSectionHeader(stringResource(R.string.mail_section_status))
            QwenCard {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (state.configured) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.outline
                                    },
                                ),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(
                                    if (state.configured) {
                                        R.string.mail_status_unknown
                                    } else {
                                        R.string.mail_status_unconfigured
                                    },
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = stringResource(
                                    if (state.configured) {
                                        R.string.mail_status_unknown_hint
                                    } else {
                                        R.string.mail_manage_note
                                    },
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        QwenTextAction(
                            label = stringResource(R.string.mail_refresh),
                            onClick = onRefresh,
                        )
                    }
                    if (state.configured) {
                        Spacer(Modifier.height(6.dp))
                        InfoRow(stringResource(R.string.mail_address), state.address)
                        InfoRow(
                            stringResource(R.string.mail_provider),
                            state.provider.ifBlank { "—" },
                        )
                        InfoRow(
                            stringResource(R.string.mail_protocol_label),
                            stringResource(R.string.mail_status_protocol),
                        )
                    }
                }
            }

            QwenSectionHeader(stringResource(R.string.mail_section_reply))
            QwenCard {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = state.configured && !state.saving) {
                                pushOpen = true
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = QwenIcons.bell,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier
                                .padding(end = 10.dp)
                                .size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.mail_push_label),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = pushModeLabel(state.pushMode),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (state.configured) {
                            Icon(
                                imageVector = QwenIcons.chevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (state.configured && state.pushMode != "off") {
                        Divider()
                        SwitchRow(
                            title = stringResource(R.string.mail_access_switch),
                            subtitle = stringResource(R.string.mail_access_switch_hint),
                            checked = state.accessControl,
                            onCheckedChange = onAccessControl,
                        )
                    }
                }
            }
            Text(
                text = stringResource(R.string.mail_reply_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 6.dp),
            )

            QwenSectionHeader(stringResource(R.string.mail_section_access))
            QwenCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenAccessControl)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = QwenIcons.shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.mail_access_title),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = stringResource(R.string.mail_access_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (state.pendingCount > 0) {
                        Text(
                            text = state.pendingCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.error)
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                    Spacer(Modifier.size(4.dp))
                    Icon(
                        imageVector = QwenIcons.chevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(
                text = stringResource(R.string.mail_manage_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }

    if (manageOpen) {
        MailManageSheet(
            state = state,
            onSave = { mode, name, suffix, authCode, provider, push, access ->
                onSaveConfig(mode, name, suffix, authCode, provider, push, access)
                manageOpen = false
            },
            onDismiss = { manageOpen = false },
        )
    }
    if (pushOpen) {
        MailPushSheet(
            current = state.pushMode,
            onPick = {
                onPushMode(it)
                pushOpen = false
            },
            onDismiss = { pushOpen = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MailManageSheet(
    state: MailUiState,
    onSave: (String, String, String, String, String, String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        MailManageContent(state = state, onSave = onSave, onDismiss = onDismiss)
    }
}

@Composable
internal fun MailManageContent(
    state: MailUiState,
    onSave: (String, String, String, String, String, String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var mode by remember(state.mode) { mutableStateOf(state.mode) }
    var name by remember(state.name) { mutableStateOf(state.name) }
    var suffix by remember(state.suffix) { mutableStateOf(state.suffix) }
    var authCode by remember { mutableStateOf("") }
    var provider by remember(state.provider) { mutableStateOf(state.provider) }
    var push by remember(state.pushMode) { mutableStateOf(state.pushMode) }
    var access by remember(state.accessControl) { mutableStateOf(state.accessControl) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.94f)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.mail_manage_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = stringResource(R.string.mail_manage_sheet_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.mail_sheet_mode_title),
            style = MaterialTheme.typography.labelMedium,
        )
        listOf(
            "none" to R.string.mail_mode_none,
            "personal" to R.string.mail_mode_personal,
            "dedicated" to R.string.mail_mode_dedicated,
        ).forEach { (id, labelRes) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { mode = id }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                if (mode == id) {
                    Icon(
                        imageVector = QwenIcons.check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        if (mode != "none") {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.mail_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = suffix,
                onValueChange = { suffix = it },
                label = { Text(stringResource(R.string.mail_suffix)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = authCode,
                onValueChange = { authCode = it },
                label = { Text(stringResource(R.string.mail_auth_code)) },
                supportingText = { Text(stringResource(R.string.mail_auth_code_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = provider,
                onValueChange = { provider = it },
                label = { Text(stringResource(R.string.mail_provider)) },
                supportingText = { Text(stringResource(R.string.mail_provider_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = stringResource(R.string.mail_sheet_push_title),
                style = MaterialTheme.typography.labelMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pushModes.forEach { (code, labelRes) ->
                    io.qwenpaw.node.ui.design.QwenChip(
                        label = stringResource(labelRes),
                        selected = push == code,
                        onClick = { push = code },
                    )
                }
            }
            SwitchRow(
                title = stringResource(R.string.mail_access_switch),
                subtitle = stringResource(R.string.mail_access_switch_hint),
                checked = access,
                onCheckedChange = { access = it },
            )
        }
        Button(
            enabled = !state.saving,
            onClick = { onSave(mode, name, suffix, authCode, provider, push, access) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.action_save))
        }
        Spacer(Modifier.height(8.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MailPushSheet(
    current: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.mail_sheet_push_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            pushModes.forEach { (code, labelRes) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { onPick(code) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (current == code) {
                        Icon(
                            imageVector = QwenIcons.check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun pushModeLabel(mode: String): String = stringResource(
    when (mode) {
        "rules_only" -> R.string.mail_push_rules
        "rules_then_agent" -> R.string.mail_push_rules_then
        "agent_all" -> R.string.mail_push_all
        else -> R.string.mail_push_off
    },
)
