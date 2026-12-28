package io.qwenpaw.node.ui.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.channel.ChannelField
import io.qwenpaw.node.data.channel.ChannelFieldError
import io.qwenpaw.node.data.channel.ChannelFieldType
import io.qwenpaw.node.data.channel.ChannelFormCatalog
import io.qwenpaw.node.data.channel.ChannelFormGroupSpec
import io.qwenpaw.node.data.channel.channelAvailabilityRes
import io.qwenpaw.node.data.channel.channelOptionLabelRes
import io.qwenpaw.node.data.channel.isChannelFieldHidden
import io.qwenpaw.node.ui.chat.OptionDialog
import io.qwenpaw.node.ui.chat.OptionItem
import io.qwenpaw.node.ui.common.ChoiceDialog
import io.qwenpaw.node.ui.common.ConsoleHint
import io.qwenpaw.node.ui.common.DestructiveActionDialog
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.design.QwenActionChip
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.theme.QwenIcons
import io.qwenpaw.node.ui.workspace.IconCircle

@Composable
fun ChannelConfigScreen(
    state: ChannelConfigUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSave: () -> Unit,
    onSetText: (String, String) -> Unit,
    onSetSwitch: (String, Boolean) -> Unit,
    onBeginSecret: (String) -> Unit,
    onSetSecret: (String, String) -> Unit,
    onClearSecret: (String) -> Unit,
    onCancelSecret: (String) -> Unit,
    onRefreshHealth: () -> Unit,
    onRequestRestart: () -> Unit,
    onConfirmRestart: () -> Unit,
    onDismissRestart: () -> Unit,
    onConfirmConflict: () -> Unit,
    onDismissConflict: () -> Unit,
    onDismissNotice: () -> Unit,
    onOpenQr: () -> Unit = {},
    onRetryQr: () -> Unit = {},
    onCloseQr: () -> Unit = {},
    onRepair: () -> Unit = {},
    onUpdatePlugin: () -> Unit = {},
    onOpenConsole: (() -> Unit)? = null,
    onOpenUrl: (String) -> Unit = {},
) {
    var selectingField by remember { mutableStateOf<Pair<ChannelField, List<String>>?>(null) }
    // 启用会拉起插件运行时并可能重建频道，先确认再发请求；安装与修复不弹。
    var confirmEnable by remember { mutableStateOf(false) }
    var showUnsaved by remember { mutableStateOf(false) }
    var pendingExit by remember { mutableStateOf(false) }
    var sawSaving by remember { mutableStateOf(false) }
    val dirty = state.values != state.initialValues
    BackHandler(enabled = dirty) { showUnsaved = true }
    LaunchedEffect(state.saving) {
        if (pendingExit) {
            if (state.saving) {
                sawSaving = true
            } else if (sawSaving && state.conflict == null && state.error == null) {
                pendingExit = false
                sawSaving = false
                onBack()
            }
        }
    }

    val docUrl = ChannelFormCatalog.docUrl(
        state.channelKey,
        Texts.locale.language.startsWith("zh"),
    )
    val formSpec = ChannelFormCatalog.forChannel(state.channelKey)
    val groupSpecs = buildList {
        addAll(formSpec?.groups.orEmpty())
        add(ChannelFormCatalog.presentationGroup(state.channelKey))
        ChannelFormCatalog.advancedGroup(state.channelKey)?.let { add(it) }
    }
    val expandedGroups = remember(state.channelKey) {
        mutableStateMapOf<String, Boolean>().apply {
            groupSpecs.forEach { put(it.key, it.defaultExpanded) }
        }
    }
    val fieldsByName = state.fields.associateBy { it.name }


    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = pageContentInsets(),
        topBar = {
            QwenTopBar(
                title = state.label.takeIf { it.isNotBlank() }?.let {
                    stringResource(R.string.channels_settings_title, it)
                } ?: stringResource(R.string.channel_config_title),
                onBack = {
                    if (dirty) showUnsaved = true else onBack()
                },
                action = if (state.fields.isNotEmpty() && !state.missingPlugin) {
                    stringResource(R.string.channel_config_save)
                } else {
                    null
                },
                busy = state.saving || state.busy,
                onAction = {
                    if (!state.busy && !state.missingPlugin && state.fields.isNotEmpty()) onSave()
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                state.loading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }

                // 插件没装或运行时缺失：配置 GET 必然失败，改给安装面板。
                state.missingPlugin -> MissingPluginPanel(
                    state = state,
                    onRetry = onRetry,
                    onRepair = onRepair,
                    onDismissNotice = onDismissNotice,
                    onOpenConsole = onOpenConsole,
                )

                state.loaded && state.fields.isEmpty() -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = state.error
                            ?: stringResource(R.string.channel_config_fields_missing),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (state.availability == "missing_code" || state.availability == "failed") {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.channel_config_install_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = onRetry) {
                        Text(stringResource(R.string.action_retry))
                    }
                }

                else -> QwenPage(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 6.dp)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Web 提示放在滚动区里：它只是说明，不该长期占住顶部可视空间。
                    ConsoleHint(onOpenConsole = onOpenConsole, modifier = Modifier)
                    if (docUrl != null || state.channelKey == "voice") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            docUrl?.let { url ->
                                TextButton(onClick = { onOpenUrl(url) }) {
                                    Text(
                                        stringResource(
                                            R.string.channels_doc_link,
                                            state.label.ifBlank { state.channelKey },
                                        ),
                                    )
                                }
                            }
                            if (state.channelKey == "voice") {
                                TextButton(onClick = { onOpenUrl("https://console.twilio.com") }) {
                                    Text(stringResource(R.string.channels_voice_twilio_link))
                                }
                            }
                        }
                    }
                    state.error?.let { message ->
                        NoticeRow(
                            text = message,
                            error = true,
                            onDismiss = onDismissNotice,
                        )
                    }
                    state.notice?.let { message ->
                        NoticeRow(
                            text = message,
                            error = false,
                            onDismiss = onDismissNotice,
                        )
                    }
                    state.configApplyState?.let { applyState ->
                        Text(
                            text = when (applyState) {
                                "applied" -> stringResource(
                                    if (state.configApplyRolledBack) {
                                        R.string.channel_config_apply_rolled_back
                                    } else {
                                        R.string.channel_config_apply_applied
                                    },
                                )
                                "failed" -> stringResource(
                                    R.string.channel_config_apply_failed,
                                    state.configApplyError.orEmpty(),
                                )
                                else -> stringResource(
                                    R.string.channel_config_apply_in_progress,
                                )
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (applyState == "failed") {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    if (!state.updateSource.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.channel_config_update_available,
                                    state.updateInstalledVersion.orEmpty().ifBlank { "?" },
                                    state.updateVersion.orEmpty(),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = onUpdatePlugin,
                                enabled = !state.repairing,
                            ) {
                                Text(
                                    if (state.repairing) {
                                        stringResource(R.string.channel_config_busy)
                                    } else {
                                        stringResource(R.string.channel_config_update_action)
                                    },
                                )
                            }
                        }
                    }
                    state.availability?.let { availability ->
                        ChannelAvailabilityCard(availability, state.diagnostic)
                    }
                    HealthCard(
                        state = state,
                        onRefresh = onRefreshHealth,
                        onRestart = onRequestRestart,
                    )
                    if (state.repairAction != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = repairStatusText(state.repairAction),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f),
                            )
                            if (state.repairAction == "repair") {
                                Text(
                                    text = stringResource(R.string.channel_config_repair_in_acl),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                TextButton(
                                    onClick = {
                                        if (state.repairAction == "enable") confirmEnable = true else onRepair()
                                    },
                                    enabled = !state.repairing,
                                ) { Text(repairActionLabel(state.repairAction)) }
                            }
                        }
                    }

                    formSpec?.alerts?.forEach { alert -> ChannelFormAlertCard(alert) }
                    fieldsByName["enabled"]?.takeIf {
                        !isChannelFieldHidden(state.channelKey, it.name)
                    }?.let { field ->
                        FieldRow(
                            field = field,
                            state = state,
                            onSetText = onSetText,
                            onSetSwitch = onSetSwitch,
                            onBeginSecret = onBeginSecret,
                            onSetSecret = onSetSecret,
                            onClearSecret = onClearSecret,
                            onCancelSecret = onCancelSecret,
                            onPickSelect = {},
                        )
                    }

                    if (formSpec != null) {
                        formSpec.qr?.takeIf { state.qrAvailable }?.let { qr ->
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(qr.labelRes),
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = onOpenQr) {
                                        Text(stringResource(qr.actionRes))
                                    }
                                }
                                Text(
                                    text = stringResource(qr.hintRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        formSpec.fields.forEach { spec ->
                            if (spec.visibleWhen?.invoke(state.values) == false) return@forEach
                            resolveChannelField(spec, fieldsByName)?.let { field ->
                                ChannelFormFieldRow(
                                    spec = spec,
                                    field = field,
                                    state = state,
                                    onSetText = onSetText,
                                    onSetSwitch = onSetSwitch,
                                    onBeginSecret = onBeginSecret,
                                    onSetSecret = onSetSecret,
                                    onClearSecret = onClearSecret,
                                    onCancelSecret = onCancelSecret,
                                    onPickSelect = { picked, options ->
                                        selectingField = picked to options
                                    },
                                )
                            }
                        }
                    } else if (state.qrAvailable) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.channel_qr_title),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onOpenQr) {
                                Text(stringResource(R.string.channel_qr_title))
                            }
                        }
                    }

                    formSpec?.groups.orEmpty().forEach { group ->
                        ChannelFormGroupCard(
                            group = group,
                            fieldsByName = fieldsByName,
                            state = state,
                            expanded = expandedGroups[group.key] == true,
                            onToggle = {
                                expandedGroups[group.key] = expandedGroups[group.key] != true
                            },
                            onSetText = onSetText,
                            onSetSwitch = onSetSwitch,
                            onBeginSecret = onBeginSecret,
                            onSetSecret = onSetSecret,
                            onClearSecret = onClearSecret,
                            onCancelSecret = onCancelSecret,
                            onPickSelect = { picked, options -> selectingField = picked to options },
                        )
                    }

                    if (formSpec == null) {
                        val commonNames = groupSpecs.flatMap { group ->
                            group.fields.map { it.name }
                        }.toSet() + "enabled"
                        state.fields.forEach { field ->
                            if (field.name !in commonNames) {
                                FieldRow(
                                    field = field,
                                    state = state,
                                    onSetText = onSetText,
                                    onSetSwitch = onSetSwitch,
                                    onBeginSecret = onBeginSecret,
                                    onSetSecret = onSetSecret,
                                    onClearSecret = onClearSecret,
                                    onCancelSecret = onCancelSecret,
                                    onPickSelect = { selectingField = field to field.options },
                                )
                            }
                        }
                    }

                    groupSpecs.filter { it.key == "presentation" || it.key == "advanced" }
                        .forEach { group ->
                            ChannelFormGroupCard(
                                group = group,
                                fieldsByName = fieldsByName,
                                state = state,
                                expanded = expandedGroups[group.key] == true,
                                onToggle = {
                                    expandedGroups[group.key] = expandedGroups[group.key] != true
                                },
                                onSetText = onSetText,
                                onSetSwitch = onSetSwitch,
                                onBeginSecret = onBeginSecret,
                                onSetSecret = onSetSecret,
                                onClearSecret = onClearSecret,
                                onCancelSecret = onCancelSecret,
                                onPickSelect = { picked, options ->
                                    selectingField = picked to options
                                },
                            )
                        }

                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            onClick = onRequestRestart,
                            enabled = !state.busy,
                        ) { Text(stringResource(R.string.channel_config_restart)) }
                        Spacer(Modifier.weight(1f))
                        TextButton(
                            onClick = onSave,
                            enabled = !state.saving && !state.busy,
                        ) { Text(stringResource(R.string.channel_config_save)) }
                    }
                }
            }
        }
    }

    state.auth?.let { auth ->
        ChannelQrPanel(
            auth = auth,
            name = state.label,
            label = formSpec?.qr?.let { stringResource(it.labelRes) },
            hint = formSpec?.qr?.let { stringResource(it.hintRes) },
            onRetry = onRetryQr,
            onClose = onCloseQr,
        )
    }

    selectingField?.let { (field, options) ->
        OptionDialog(
            title = fieldLabel(field),
            items = options.map { option ->
                OptionItem(
                    key = option,
                    label = fieldOptionLabel(field, option),
                )
            },
            onPick = { option ->
                onSetText(field.name, option)
                selectingField = null
            },
            onDismiss = { selectingField = null },
        )
    }

    state.conflict?.let { conflict ->
        AlertDialog(
            onDismissRequest = onDismissConflict,
            title = { Text(stringResource(R.string.channel_config_conflict_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.channel_config_conflict_message))
                    Spacer(Modifier.height(8.dp))
                    conflict.agents.forEach { agent ->
                        Text(
                            text = "- " + (agent.agentName.ifBlank { agent.agentId }),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onConfirmConflict) {
                    Text(stringResource(R.string.channel_config_conflict_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissConflict) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (state.confirmingRestart) {
        AlertDialog(
            onDismissRequest = onDismissRestart,
            title = { Text(stringResource(R.string.channel_config_restart_confirm_title)) },
            text = { Text(stringResource(R.string.channel_config_restart_confirm_message)) },
            confirmButton = {
                TextButton(onClick = onConfirmRestart) {
                    Text(stringResource(R.string.channel_config_restart))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissRestart) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (confirmEnable) {
        DestructiveActionDialog(
            title = stringResource(R.string.channels_enable_confirm_title),
            message = stringResource(R.string.channels_enable_confirm_message),
            impacts = emptyList(),
            confirmLabel = stringResource(R.string.channels_action_enable),
            undoable = false,
            confirmDanger = false,
            onConfirm = {
                confirmEnable = false
                onRepair()
            },
            onDismiss = { confirmEnable = false },
        )
    }
    if (showUnsaved) {
        ChoiceDialog(
            title = stringResource(R.string.channels_unsaved_title),
            message = stringResource(R.string.channels_unsaved_message),
            choices = listOf(
                stringResource(R.string.action_save),
                stringResource(R.string.action_discard),
            ),
            onPick = { choice ->
                showUnsaved = false
                if (choice == 0) {
                    pendingExit = true
                    onSave()
                } else {
                    onBack()
                }
            },
            onDismiss = { showUnsaved = false },
        )
    }
}

@Composable
private fun repairStatusText(action: String): String = when (action) {
    "install" -> stringResource(R.string.channels_status_missing_code)
    "enable" -> stringResource(R.string.channels_status_disabled_plugin)
    else -> stringResource(R.string.channels_status_validation_pending)
}

/**
 * 缺插件的安装面板。
 *
 * 这一状态下配置接口必然失败，显示通用错误只会让人以为配置坏了；
 * 面板只回答两件事：缺什么、点哪里安装。
 */
@Composable
private fun MissingPluginPanel(
    state: ChannelConfigUiState,
    onRetry: () -> Unit,
    onRepair: () -> Unit,
    onDismissNotice: () -> Unit,
    onOpenConsole: (() -> Unit)?,
) {
    QwenPage(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ConsoleHint(onOpenConsole = onOpenConsole, modifier = Modifier)
        state.error?.let { message ->
            NoticeRow(text = message, error = true, onDismiss = onDismissNotice)
        }
        state.notice?.let { message ->
            NoticeRow(text = message, error = false, onDismiss = onDismissNotice)
        }
        Text(
            text = stringResource(R.string.channel_config_missing_plugin_title),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = stringResource(
                if (state.availability == "missing_runtime") {
                    R.string.channel_config_missing_runtime_message
                } else {
                    R.string.channel_config_missing_plugin_message
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        state.diagnostic?.let { diagnostic ->
            Text(
                text = stringResource(R.string.channel_config_diagnostic, diagnostic),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.repairAction != null) {
                TextButton(onClick = onRepair, enabled = !state.repairing) {
                    Text(
                        if (state.repairing) {
                            stringResource(R.string.channel_config_busy)
                        } else {
                            stringResource(R.string.channels_install_plugin)
                        },
                    )
                }
            }
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.action_retry))
            }
        }
    }
}

@Composable
private fun repairActionLabel(action: String): String = when (action) {
    "install" -> stringResource(R.string.channels_install)
    "enable" -> stringResource(R.string.channels_action_enable)
    else -> stringResource(R.string.channels_action_repair)
}

@Composable
internal fun fieldLabel(field: ChannelField): String =
    field.labelRes?.let { stringResource(it) } ?: field.label

/** 说明文字：资源优先，服务端原文只作回退。 */
@Composable
internal fun fieldHelp(field: ChannelField): String? =
    field.helpRes?.let { stringResource(it) } ?: field.help

/** 输入提示：资源优先，服务端原文只作回退。 */
@Composable
internal fun fieldPlaceholder(field: ChannelField): String? =
    field.placeholderRes?.let { stringResource(it) } ?: field.placeholder

/** 选项显示名：已知选项翻成中文，未知协议值回退原文。 */
@Composable
internal fun fieldOptionLabel(field: ChannelField, value: String): String =
    channelOptionLabelRes(field.name, value)?.let { stringResource(it) } ?: value

/** 说明行的统一样式，四个分支共用。 */
@Composable
internal fun FieldHelpText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun FieldRow(
    field: ChannelField,
    state: ChannelConfigUiState,
    onSetText: (String, String) -> Unit,
    onSetSwitch: (String, Boolean) -> Unit,
    onBeginSecret: (String) -> Unit,
    onSetSecret: (String, String) -> Unit,
    onClearSecret: (String) -> Unit,
    onCancelSecret: (String) -> Unit,
    onPickSelect: () -> Unit,
    spec: io.qwenpaw.node.data.channel.ChannelFormFieldSpec? = null,
) {
    val helpText: @Composable () -> Unit = {
        val text = spec?.helpRes?.let { stringResource(it) } ?: fieldHelp(field)
        text?.let { FieldHelpText(it) }
    }
    when (spec?.control) {
        io.qwenpaw.node.data.channel.ChannelFormControl.SLIDER -> Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(fieldLabel(field), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                Text(
                    text = state.values.text[field.name].orEmpty().ifBlank { "0" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            androidx.compose.material3.Slider(
                value = state.values.text[field.name]?.toFloatOrNull()
                    ?.coerceIn(0f, 2000f) ?: 0f,
                onValueChange = { onSetText(field.name, it.toInt().toString()) },
                valueRange = 0f..2000f,
            )
            FieldError(field, state)
            helpText()
        }

        io.qwenpaw.node.data.channel.ChannelFormControl.TEXT -> Column {
            OutlinedTextField(
                value = state.values.text[field.name].orEmpty(),
                onValueChange = { onSetText(field.name, it) },
                label = { Text(fieldLabel(field)) },
                placeholder = fieldPlaceholder(field)?.let { { Text(it) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            FieldError(field, state)
            helpText()
        }

        io.qwenpaw.node.data.channel.ChannelFormControl.TEXTAREA -> Column {
            OutlinedTextField(
                value = state.values.text[field.name].orEmpty(),
                onValueChange = { onSetText(field.name, it) },
                label = { Text(fieldLabel(field)) },
                placeholder = fieldPlaceholder(field)?.let { { Text(it) } },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            FieldError(field, state)
            helpText()
        }

        io.qwenpaw.node.data.channel.ChannelFormControl.SELECT -> {
            val shown = field.copy(
                type = ChannelFieldType.SELECT,
                options = spec.options,
            )
            Column {
                Box {
                    OutlinedTextField(
                        value = fieldOptionLabel(
                            shown,
                            state.values.text[shown.name].orEmpty().ifBlank { spec.defaultValue },
                        ),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(fieldLabel(shown)) },
                        placeholder = fieldPlaceholder(shown)?.let { { Text(it) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onPickSelect),
                    )
                }
                helpText()
            }
        }

        else -> when (field.type) {
            ChannelFieldType.SWITCH -> Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(fieldLabel(field), style = MaterialTheme.typography.bodyMedium)
                    helpText()
                }
                Switch(
                    checked = state.values.switches[field.name] ?: false,
                    onCheckedChange = { onSetSwitch(field.name, it) },
                )
            }

            ChannelFieldType.PASSWORD -> {
                SecretField(
                    field = field,
                    state = state,
                    onBegin = { onBeginSecret(field.name) },
                    onSet = { onSetSecret(field.name, it) },
                    onClear = { onClearSecret(field.name) },
                    onCancel = { onCancelSecret(field.name) },
                )
            }

            ChannelFieldType.SELECT -> Column {
                Box {
                    OutlinedTextField(
                        value = fieldOptionLabel(
                            field,
                            state.values.text[field.name].orEmpty().ifBlank { spec?.defaultValue.orEmpty() },
                        ),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(fieldLabel(field)) },
                        placeholder = fieldPlaceholder(field)?.let { { Text(it) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    // readOnly 文本框自身会消费点击，用透明层承接并打开选择器。
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onPickSelect),
                    )
                }
                helpText()
            }

            ChannelFieldType.JSON -> Column {
                OutlinedTextField(
                    value = state.values.text[field.name].orEmpty(),
                    onValueChange = { onSetText(field.name, it) },
                    label = { Text(fieldLabel(field)) },
                    placeholder = {
                        Text(
                            fieldPlaceholder(field)
                                ?: if (field.jsonType == "array") "[]" else "{}",
                        )
                    },
                    minLines = 3,
                    maxLines = 10,
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    isError = state.fieldErrors[field.name] == ChannelFieldError.JSON ||
                        state.fieldErrors[field.name] == ChannelFieldError.JSON_TYPE,
                    modifier = Modifier.fillMaxWidth(),
                )
                FieldError(field, state)
                Text(
                    text = stringResource(
                        when (field.jsonType) {
                            "array" -> R.string.channel_config_json_array_hint
                            "object" -> R.string.channel_config_json_object_hint
                            else -> R.string.channel_config_json_any_hint
                        },
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                helpText()
            }

            ChannelFieldType.NUMBER, ChannelFieldType.TEXT -> Column {
                OutlinedTextField(
                    value = state.values.text[field.name].orEmpty(),
                    onValueChange = { onSetText(field.name, it) },
                    label = { Text(fieldLabel(field)) },
                    placeholder = fieldPlaceholder(field)?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = if (field.type == ChannelFieldType.NUMBER) {
                        KeyboardOptions(keyboardType = KeyboardType.Number)
                    } else {
                        KeyboardOptions.Default
                    },
                    isError = state.fieldErrors[field.name] == ChannelFieldError.NUMBER,
                    modifier = Modifier.fillMaxWidth(),
                )
                FieldError(field, state)
                helpText()
            }
        }
    }
}

@Composable
internal fun SecretField(
    field: ChannelField,
    state: ChannelConfigUiState,
    onBegin: () -> Unit,
    onSet: (String) -> Unit,
    onClear: () -> Unit,
    onCancel: () -> Unit,
) {
    val draft = state.values.secrets[field.name]
    val hasOriginal = draft?.hasOriginal == true
    Column {
        Text(fieldLabel(field), style = MaterialTheme.typography.bodyMedium)
        when {
            draft?.clearing == true -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.channel_config_secret_clear_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.channel_config_secret_cancel))
                }
            }

            draft?.replacing == true || !hasOriginal -> {
                OutlinedTextField(
                    value = draft?.replacement.orEmpty(),
                    onValueChange = onSet,
                    label = { Text(stringResource(R.string.channel_config_secret_new)) },
                    placeholder = fieldPlaceholder(field)?.let { { Text(it) } },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (hasOriginal) {
                            stringResource(R.string.channel_config_secret_keep_hint)
                        } else {
                            ""
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (hasOriginal) {
                        TextButton(onClick = onCancel) {
                            Text(stringResource(R.string.channel_config_secret_cancel))
                        }
                    }
                }
            }

            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.channel_config_secret_set),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                QwenActionChip(
                    text = stringResource(R.string.channel_config_secret_replace),
                    onClick = onBegin,
                )
                QwenActionChip(
                    text = stringResource(R.string.channel_config_secret_clear),
                    onClick = onClear,
                    danger = true,
                )
            }
        }
        fieldHelp(field)?.let { FieldHelpText(it) }
        FieldError(field, state)
    }
}

@Composable
internal fun FieldError(field: ChannelField, state: ChannelConfigUiState) {
    when (state.fieldErrors[field.name]) {
        ChannelFieldError.NUMBER -> Text(
            text = stringResource(R.string.channel_config_error_number),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
        )

        ChannelFieldError.JSON -> Text(
            text = stringResource(R.string.channel_config_error_json),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
        )

        ChannelFieldError.JSON_TYPE -> Text(
            text = stringResource(
                if (field.jsonType == "object") {
                    R.string.channel_config_error_json_object
                } else {
                    R.string.channel_config_error_json_array
                },
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
        )

        ChannelFieldError.REQUIRED -> Text(
            text = stringResource(R.string.channel_config_error_required),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
        )

        ChannelFieldError.RANGE -> Text(
            text = stringResource(R.string.channel_config_error_port_range),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
        )

        ChannelFieldError.NON_NEGATIVE -> Text(
            text = stringResource(R.string.channel_config_error_non_negative),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
        )

        ChannelFieldError.MIN_ONE -> Text(
            text = stringResource(R.string.channel_config_error_min_one),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
        )

        null -> Unit
    }
}

@Composable
private fun HealthCard(
    state: ChannelConfigUiState,
    onRefresh: () -> Unit,
    onRestart: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.channel_config_health_title),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRefresh) {
                Text(stringResource(R.string.channel_config_health_refresh))
            }
        }
        val health = state.health
        if (health == null) {
            Text(
                text = stringResource(R.string.channel_config_health_unknown),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                text = when (health.status) {
                    "healthy" -> stringResource(R.string.channel_config_health_healthy)
                    "unhealthy" -> stringResource(R.string.channel_config_health_unhealthy)
                    "disabled" -> stringResource(R.string.channel_config_health_disabled)
                    else -> health.status
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (health.status == "unhealthy") {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            if (health.detail.isNotBlank()) {
                Text(
                    text = stringResource(R.string.channel_config_health_detail, health.detail),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onRestart, enabled = !state.busy) {
                Text(stringResource(R.string.channel_config_restart))
            }
        }
    }
}

@Composable
private fun NoticeRow(text: String, error: Boolean, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (error) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (error) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDismiss) {
            Text(stringResource(R.string.action_close))
        }
    }
}
