package io.qwenpaw.node.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.design.qwenSheetMaxHeight
import io.qwenpaw.node.ui.chat.APPROVAL_OPTIONS
import io.qwenpaw.node.ui.chat.approvalVisual
import io.qwenpaw.node.ui.theme.QwenIcons
import java.time.ZoneId

/** 运行配置里可打开的底部弹层。 */
sealed interface RunSheet {
    data object Language : RunSheet
    data object Timezone : RunSheet
    data object Workspace : RunSheet
    data class Model(val kind: String) : RunSheet
    data object Approval : RunSheet
    data class MemoryOverview(val kind: String) : RunSheet
}

data class ModelPickerOption(
    val key: String,
    val label: String,
    val hint: String = "",
    val selected: Boolean = false,
)

private data class TimezoneOption(
    val id: String,
    @androidx.annotation.StringRes val labelRes: Int,
    val offset: String,
)

private val timezoneOptions = listOf(
    TimezoneOption("Asia/Shanghai", R.string.runconfig_tz_beijing, "UTC+08:00"),
    TimezoneOption("UTC", R.string.runconfig_tz_utc, "UTC+00:00"),
    TimezoneOption("Asia/Tokyo", R.string.runconfig_tz_tokyo, "UTC+09:00"),
    TimezoneOption("America/New_York", R.string.runconfig_tz_new_york, "UTC-05:00"),
    TimezoneOption("Europe/London", R.string.runconfig_tz_london, "UTC+00:00"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RunSheetHost(
    sheet: RunSheet?,
    language: String,
    timezone: String,
    projectDir: String,
    projectOptions: List<Pair<String, String>>,
    modelTitle: String,
    modelOptions: List<ModelPickerOption>,
    approvalLevel: String,
    memoryStatusJson: String,
    onDismiss: () -> Unit,
    onLanguage: (String) -> Unit,
    onTimezone: (String) -> Unit,
    onWorkspace: (String) -> Unit,
    onModel: (String, String) -> Unit,
    onApproval: (String) -> Unit,
) {
    if (sheet == null) return
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        when (sheet) {
            RunSheet.Language -> LanguageSheetContent(
                current = language,
                onPick = onLanguage,
                onDismiss = onDismiss,
            )
            RunSheet.Timezone -> TimezoneSheetContent(
                current = timezone,
                onPick = onTimezone,
                onDismiss = onDismiss,
            )
            RunSheet.Workspace -> WorkspaceSheetContent(
                current = projectDir,
                options = projectOptions,
                onApply = onWorkspace,
                onDismiss = onDismiss,
            )
            is RunSheet.Model -> ModelPickerSheetContent(
                title = modelTitle,
                options = modelOptions,
                onPick = { onModel(sheet.kind, it) },
                onDismiss = onDismiss,
            )
            RunSheet.Approval -> ApprovalSheetContent(
                current = approvalLevel,
                onPick = onApproval,
                onDismiss = onDismiss,
            )
            is RunSheet.MemoryOverview -> MemoryOverviewSheetContent(
                kind = sheet.kind,
                statusJson = memoryStatusJson,
                onDismiss = onDismiss,
            )
        }
    }
}

@Composable
internal fun SheetTitle(title: String, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDismiss) {
            Text(stringResource(R.string.action_close))
        }
    }
}

@Composable
private fun SheetColumn(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .qwenSheetMaxHeight(0.9f)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        content()
        Spacer(Modifier.size(12.dp))
    }
}

@Composable
private fun OptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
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
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (selected) {
            Text(
                text = stringResource(R.string.runconfig_sheet_selected),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
internal fun LanguageSheetContent(
    current: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    SheetColumn {
        SheetTitle(stringResource(R.string.runconfig_env_language), onDismiss)
        Text(
            text = stringResource(R.string.runconfig_language_sheet_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        listOf("zh" to R.string.lang_name_zh, "en" to R.string.lang_name_en)
            .forEach { (code, label) ->
                OptionRow(
                    title = stringResource(label),
                    subtitle = code,
                    selected = current == code,
                    icon = QwenIcons.languages,
                    onClick = { onPick(code) },
                )
            }
    }
}

@Composable
internal fun TimezoneSheetContent(
    current: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val deviceZone = remember { ZoneId.systemDefault().id }
    val deviceOffset = remember {
        java.time.ZoneId.systemDefault().rules.getOffset(java.time.Instant.now())
            .id.replace("Z", "+00:00")
            .let { if (it.startsWith("+")) "UTC$it" else "UTC$it" }
    }
    SheetColumn {
        SheetTitle(stringResource(R.string.runconfig_env_timezone), onDismiss)
        OptionRow(
            title = stringResource(R.string.runconfig_tz_use_device),
            subtitle = stringResource(R.string.runconfig_tz_follow_device),
            selected = false,
            icon = QwenIcons.clock,
            onClick = { onPick(deviceZone) },
        )
        Text(
            text = stringResource(R.string.runconfig_tz_common),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
        timezoneOptions.forEach { option ->
            OptionRow(
                title = stringResource(option.labelRes) + " " + option.offset,
                subtitle = option.id,
                selected = current == option.id,
                icon = QwenIcons.globe,
                onClick = { onPick(option.id) },
            )
        }
    }
}

@Composable
internal fun WorkspaceSheetContent(
    current: String,
    options: List<Pair<String, String>> = emptyList(),
    onApply: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(current) { mutableStateOf(current) }
    SheetColumn {
        SheetTitle(stringResource(R.string.runconfig_workspace_sheet_title), onDismiss)
        Text(
            text = stringResource(R.string.runconfig_workspace_sheet_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (options.isNotEmpty()) {
            Text(
                text = stringResource(R.string.runconfig_workspace_options),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            options.forEach { (path, label) ->
                OptionRow(
                    title = label.ifBlank { path },
                    subtitle = path,
                    selected = draft == path,
                    icon = QwenIcons.folder,
                    onClick = { draft = path },
                )
            }
        }
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            label = { Text(stringResource(R.string.runconfig_workspace_path)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
            TextButton(
                onClick = { onApply(draft.trim()) },
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.action_apply))
            }
        }
    }
}

@Composable
internal fun ModelPickerSheetContent(
    title: String,
    options: List<ModelPickerOption>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    SheetColumn {
        SheetTitle(title, onDismiss)
        Text(
            text = stringResource(R.string.runconfig_model_sheet_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (options.isEmpty()) {
            Text(
                text = stringResource(R.string.runconfig_model_sheet_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        options.forEach { option ->
            OptionRow(
                title = option.label,
                subtitle = option.hint,
                selected = option.selected,
                icon = QwenIcons.bot,
                onClick = { onPick(option.key) },
            )
        }
    }
}

@Composable
internal fun ApprovalSheetContent(
    current: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    SheetColumn {
        SheetTitle(stringResource(R.string.runconfig_section_approval), onDismiss)
        Text(
            text = stringResource(R.string.runconfig_approval_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        APPROVAL_OPTIONS.forEach { option ->
            val visual = approvalVisual(option.code)
            OptionRow(
                title = option.label,
                subtitle = option.hint,
                selected = current == option.code,
                icon = visual.icon,
                onClick = { onPick(option.code) },
            )
        }
    }
}

@Composable
internal fun MemoryOverviewSheetContent(
    kind: String,
    statusJson: String,
    onDismiss: () -> Unit,
) {
    val root = remember(statusJson) {
        runCatching {
            kotlinx.serialization.json.Json.parseToJsonElement(statusJson)
                .jsonObject
        }.getOrNull()
    }
    fun JsonObject?.obj(key: String): JsonObject? = this?.get(key) as? JsonObject
    fun JsonObject?.text(key: String): String? =
        (this?.get(key) as? kotlinx.serialization.json.JsonPrimitive)?.content
    val worker = root.obj("runtime").obj("worker")
    val recent = root.obj("runtime").obj("recent")
    val auto = root.obj("runtime").obj("auto_memory")
    val status = worker.text("status") ?: "-"
    val pending = worker.text("queue_pending") ?: "0"
    val running = worker.text("tasks_running") ?: "0"
    val interval = auto.text("interval") ?: "-"
    SheetColumn {
        SheetTitle(
            when (kind) {
                "jobs" -> stringResource(R.string.runconfig_memory_stat_jobs)
                "resources" -> stringResource(R.string.runconfig_memory_stat_resources)
                else -> stringResource(R.string.runconfig_memory_stat_status)
            },
            onDismiss,
        )
        when (kind) {
            "jobs" -> {
                MemoryKv(stringResource(R.string.runconfig_memory_auto_title), interval)
                MemoryKv(stringResource(R.string.runconfig_memory_processing), running)
                MemoryKv(stringResource(R.string.runconfig_memory_waiting), pending)
                MemoryKv(
                    stringResource(R.string.runconfig_memory_recent_task),
                    stringResource(R.string.runconfig_memory_none),
                )
            }
            "resources" -> {
                MemoryKv(
                    stringResource(R.string.runconfig_memory_component_estimate),
                    root.text("components_total") ?: "-",
                )
                MemoryKv(
                    stringResource(R.string.runconfig_memory_process_rss),
                    root.text("process_rss") ?: "-",
                )
                MemoryKv(
                    stringResource(R.string.runconfig_memory_note),
                    stringResource(R.string.runconfig_memory_note_hint),
                )
            }
            else -> {
                MemoryKv(stringResource(R.string.runconfig_memory_service_title), status)
                MemoryKv(stringResource(R.string.runconfig_memory_processing), running)
                MemoryKv(stringResource(R.string.runconfig_memory_waiting), pending)
                MemoryKv(
                    stringResource(R.string.runconfig_memory_recent_error),
                    recent.text("last_error") ?: stringResource(R.string.runconfig_memory_none),
                )
            }
        }
    }
}

@Composable
private fun MemoryKv(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
    }
}
