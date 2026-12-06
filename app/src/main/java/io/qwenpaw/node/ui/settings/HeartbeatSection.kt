package io.qwenpaw.node.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.common.PlainTextEditor
import io.qwenpaw.node.ui.design.QwenCard

/** 心跳设置：开关、间隔、回复目标、活跃时段与超时，以及 HEARTBEAT.md 的编辑入口。 */
@Composable
internal fun HeartbeatSection(
    state: HeartbeatUiState,
    onEnabled: (Boolean) -> Unit,
    onEvery: (String) -> Unit,
    onTarget: (String) -> Unit,
    onActiveHours: (HeartbeatActiveHours?) -> Unit,
    onTimeout: (Int) -> Unit,
    onRun: () -> Unit,
    onRetry: () -> Unit,
) {
    // 保存成功后编辑器关闭，回到本页用一次性提示告知结果。
    val context = LocalContext.current
    state.editNotice?.let { notice ->
        LaunchedEffect(notice) {
            Toast.makeText(context, notice, Toast.LENGTH_SHORT).show()
            state.actions.consumeNotice()
        }
    }

    state.error?.let { error ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.action_retry))
            }
        }
    }

    val config = state.config
    if (state.loading && !state.loaded) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        }
        return
    }
    if (config == null) {
        if (!state.loading) {
            Text(
                text = stringResource(R.string.heartbeat_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(14.dp),
            )
        }
        return
    }

    QwenCard {
        SwitchRow(
            title = stringResource(R.string.heartbeat_enabled_title),
            subtitle = stringResource(R.string.heartbeat_enabled_hint),
            checked = config.enabled,
            enabled = !state.saving,
            onCheckedChange = onEnabled,
        )
        Divider()

        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                text = stringResource(R.string.heartbeat_interval),
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val options = HeartbeatCodec.intervalOptions.toMutableList()
                if (config.every !in options) options += config.every
                options.forEach { every ->
                    val hours = every.removeSuffix("h").toIntOrNull()
                    Chip(
                        text = if (hours != null) {
                            stringResource(R.string.heartbeat_interval_value, hours)
                        } else {
                            every
                        },
                        selected = config.every == every,
                        onClick = { if (!state.saving) onEvery(every) },
                    )
                }
            }
        }
        Divider()

        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.heartbeat_instruction_title),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.heartbeat_instruction_body),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    state.editOpeningError?.let { message ->
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = message,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                if (state.editOpening) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    TextButton(
                        enabled = !state.saving,
                        onClick = state.actions.beginEdit,
                    ) {
                        Text(stringResource(R.string.heartbeat_edit_action))
                    }
                }
            }
        }
        Divider()

        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                text = stringResource(R.string.heartbeat_target),
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "main" to R.string.heartbeat_target_main,
                    "last" to R.string.heartbeat_target_last,
                    "inbox" to R.string.heartbeat_target_inbox,
                ).forEach { (value, label) ->
                    Chip(
                        text = stringResource(label),
                        selected = config.target == value,
                        onClick = { if (!state.saving) onTarget(value) },
                    )
                }
            }
        }
        Divider()

        ActiveHoursRow(
            config = config,
            saving = state.saving,
            onSubmit = onActiveHours,
        )
        Divider()
        TimeoutRow(
            config = config,
            saving = state.saving,
            onSubmit = onTimeout,
        )
        Divider()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onRun) {
                Text(stringResource(R.string.heartbeat_run))
            }
        }
    }

    // 编辑态在整页之上打开；心跳页本身在滚动容器里，内嵌编辑器拿不到有界高度。
    if (state.edit != null) HeartbeatDocEditor(state)
}

/**
 * HEARTBEAT.md 的全屏编辑器。
 *
 * 外壳复用 [PlainTextEditor]：顶栏、等宽输入框与未保存确认都在那里。系统返回键不参与
 * 关闭，避免绕过未保存确认丢掉草稿；退出只走顶栏返回箭头。
 */
@Composable
private fun HeartbeatDocEditor(state: HeartbeatUiState) {
    val edit = state.edit ?: return
    Dialog(
        onDismissRequest = state.actions.cancelEdit,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            // 边到边由下面的 insets 自己补：decor 再让一次会重复留白。
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                PlainTextEditor(
                    title = stringResource(R.string.heartbeat_edit_title),
                    backDescription = stringResource(R.string.heartbeat_edit_back),
                    draft = edit.draft,
                    dirty = edit.dirty,
                    saving = edit.saving,
                    // 保存成功即关闭编辑器，页面提示由心跳页负责，「已保存」标记不会出现。
                    saved = false,
                    error = edit.error,
                    onDraftChange = state.actions.updateDraft,
                    onSave = state.actions.saveEdit,
                    onExit = state.actions.cancelEdit,
                    hint = stringResource(R.string.heartbeat_edit_hint),
                )
            }
        }
    }
}

@Composable
private fun ActiveHoursRow(
    config: HeartbeatConfig,
    saving: Boolean,
    onSubmit: (HeartbeatActiveHours?) -> Unit,
) {
    val saved = config.activeHours
    var enabled by rememberSaveable(saved?.start, saved?.end) {
        mutableStateOf(saved != null)
    }
    var start by rememberSaveable(saved?.start) { mutableStateOf(saved?.start ?: "08:00") }
    var end by rememberSaveable(saved?.end) { mutableStateOf(saved?.end ?: "22:00") }
    val valid = isClock(start) && isClock(end)

    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        SwitchRow(
            title = stringResource(R.string.heartbeat_active_hours),
            subtitle = stringResource(R.string.heartbeat_active_hours_hint),
            checked = enabled,
            enabled = !saving,
            onCheckedChange = { on ->
                enabled = on
                // 关掉即提交 null；打开时等用户确认起止时间再提交。
                if (!on) onSubmit(null)
            },
        )
        if (enabled) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = start,
                    onValueChange = {
                        if (it.length <= 5) start = it
                    },
                    label = { Text(stringResource(R.string.heartbeat_active_start)) },
                    singleLine = true,
                    isError = !isClock(start),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.width(120.dp),
                )
                OutlinedTextField(
                    value = end,
                    onValueChange = {
                        if (it.length <= 5) end = it
                    },
                    label = { Text(stringResource(R.string.heartbeat_active_end)) },
                    singleLine = true,
                    isError = !isClock(end),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.width(120.dp),
                )
            }
            if (!valid) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.heartbeat_time_format),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    enabled = valid && !saving,
                    onClick = { onSubmit(HeartbeatActiveHours(start, end)) },
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

@Composable
private fun TimeoutRow(
    config: HeartbeatConfig,
    saving: Boolean,
    onSubmit: (Int) -> Unit,
) {
    var text by rememberSaveable(config.timeoutSeconds) {
        mutableStateOf(config.timeoutSeconds.toString())
    }
    val parsed = text.toIntOrNull()
    val valid = parsed != null && parsed in 1..3600

    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(
            text = stringResource(R.string.heartbeat_timeout),
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    if (it.length <= 4 && it.all(Char::isDigit)) text = it
                },
                singleLine = true,
                isError = !valid,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.width(120.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.heartbeat_timeout_range),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            TextButton(
                enabled = valid && !saving,
                onClick = { parsed?.let(onSubmit) },
            ) {
                Text(stringResource(R.string.action_save))
            }
        }
    }
}

private fun isClock(text: String): Boolean =
    Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(text)
