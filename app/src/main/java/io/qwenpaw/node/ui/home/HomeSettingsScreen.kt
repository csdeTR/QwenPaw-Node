package io.qwenpaw.node.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.console.ConsoleCatalog
import io.qwenpaw.node.ui.localplugin.LocalPluginQuickEntries
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenChip
import io.qwenpaw.node.ui.design.QwenDivider
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.design.QwenSwitchRow
import io.qwenpaw.node.ui.design.QwenTokens
import io.qwenpaw.node.ui.theme.LocalPagePadding
import io.qwenpaw.node.ui.theme.LocalUiScale
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.navigation.PageOverlay
import io.qwenpaw.node.ui.theme.QwenIcons
import java.time.LocalDateTime
import kotlin.math.roundToInt

@Composable
fun HomeSettingsScreen(
    preferences: HomePreferences,
    onPreferencesChange: (HomePreferences) -> Unit,
    onBack: () -> Unit,
    subtitles: List<String> = emptyList(),
    onSubtitlesChange: (List<String>?) -> Unit = {},
    /** 预览可注入固定时间；正常运行时使用当前时间。 */
    nowProvider: () -> LocalDateTime = { LocalDateTime.now() },
) {
    var editingSubtitles by rememberSaveable { mutableStateOf(false) }
    var subtitlesOverlayActive by remember { mutableStateOf(false) }
    BackHandler(enabled = subtitlesOverlayActive) {
        if (editingSubtitles) editingSubtitles = false
    }

    fun apply(next: HomePreferences) = onPreferencesChange(next.normalized())

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        QwenTopBar(
            title = stringResource(R.string.home_settings_title),
            subtitle = stringResource(R.string.home_settings_subtitle),
            onBack = { if (!subtitlesOverlayActive) onBack() },
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LocalPagePadding.current)
                .padding(top = 12.dp, bottom = 28.dp),
        ) {
            HomePreview(preferences, subtitles, nowProvider)
            Spacer(Modifier.height(QwenTokens.sectionGap))
            QwenSectionHeader(stringResource(R.string.home_settings_section_greeting))
            PreferenceCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QwenChip(
                        label = stringResource(R.string.home_settings_mode_fixed),
                        selected = preferences.greetingMode == HomeGreetingMode.FIXED,
                        onClick = {
                            apply(preferences.copy(greetingMode = HomeGreetingMode.FIXED))
                        },
                    )
                    QwenChip(
                        label = stringResource(R.string.home_settings_mode_auto),
                        selected = preferences.greetingMode == HomeGreetingMode.AUTO,
                        onClick = {
                            apply(preferences.copy(greetingMode = HomeGreetingMode.AUTO))
                        },
                    )
                }
                Spacer(Modifier.height(10.dp))
                if (preferences.greetingMode == HomeGreetingMode.FIXED) {
                    OutlinedTextField(
                        value = preferences.fixedGreeting,
                        onValueChange = { apply(preferences.copy(fixedGreeting = it)) },
                        label = { Text(stringResource(R.string.home_settings_greeting_fixed)) },
                        placeholder = { Text(stringResource(R.string.home_default_greeting)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    AutoGreetingEditor(preferences, ::apply)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "${stringResource(R.string.home_settings_greeting_size)} ${preferences.greetingSizeSp}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = preferences.greetingSizeSp.toFloat(),
                    onValueChange = { apply(preferences.copy(greetingSizeSp = it.roundToInt())) },
                    valueRange = 24f..38f,
                    steps = 13,
                )
                Text(
                    text = "${stringResource(R.string.home_settings_greeting_weight)} ${preferences.greetingWeight}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = preferences.greetingWeight.toFloat(),
                    onValueChange = { apply(preferences.copy(greetingWeight = it.roundToInt())) },
                    valueRange = 400f..800f,
                    steps = 3,
                )
            }

            Spacer(Modifier.height(QwenTokens.sectionGap))
            QwenSectionHeader(stringResource(R.string.home_settings_section_subtitle))
            PreferenceCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QwenChip(
                        label = stringResource(R.string.home_settings_subtitle_fixed),
                        selected = preferences.subtitleMode == HomeSubtitleMode.FIXED,
                        onClick = {
                            apply(preferences.copy(subtitleMode = HomeSubtitleMode.FIXED))
                        },
                    )
                    QwenChip(
                        label = stringResource(R.string.home_settings_hitokoto),
                        selected = preferences.subtitleMode == HomeSubtitleMode.HITOKOTO,
                        onClick = {
                            apply(preferences.copy(subtitleMode = HomeSubtitleMode.HITOKOTO))
                        },
                    )
                }
                Spacer(Modifier.height(10.dp))
                if (preferences.subtitleMode == HomeSubtitleMode.FIXED) {
                    OutlinedTextField(
                        value = preferences.fixedSubtitle,
                        onValueChange = { apply(preferences.copy(fixedSubtitle = it)) },
                        label = { Text(stringResource(R.string.home_settings_subtitle_fixed)) },
                        placeholder = { Text(stringResource(R.string.home_default_subtitle)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QwenChip(
                            label = stringResource(R.string.home_settings_hitokoto_preset),
                            selected = preferences.hitokotoSource == HitokotoSource.PRESET,
                            onClick = {
                                apply(preferences.copy(hitokotoSource = HitokotoSource.PRESET))
                            },
                        )
                        QwenChip(
                            label = stringResource(R.string.home_settings_hitokoto_remote),
                            selected = preferences.hitokotoSource == HitokotoSource.REMOTE,
                            onClick = {
                                apply(preferences.copy(hitokotoSource = HitokotoSource.REMOTE))
                            },
                        )
                    }
                    if (preferences.hitokotoSource == HitokotoSource.PRESET) {
                        Spacer(Modifier.height(10.dp))
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = HomeSubtitlesText.format(subtitles),
                                onValueChange = {},
                                readOnly = true,
                                label = {
                                    Text(stringResource(R.string.home_settings_hitokoto_presets_label))
                                },
                                supportingText = {
                                    Text(stringResource(R.string.home_settings_hitokoto_presets_hint))
                                },
                                minLines = 4,
                                maxLines = 8,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clickable { editingSubtitles = true },
                            )
                        }
                    }
                    // 接口地址只属于「远程」来源：预置文案来自应用内资源，
                    // 放一个地址输入框会让用户以为两者都要配。
                    if (showHitokotoUrl(preferences)) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = preferences.hitokotoUrl,
                            onValueChange = { apply(preferences.copy(hitokotoUrl = it)) },
                            label = { Text(stringResource(R.string.home_settings_hitokoto_url)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            Spacer(Modifier.height(QwenTokens.sectionGap))
            QwenSectionHeader(stringResource(R.string.home_settings_section_date))
            QwenCard {
                Column {
                    val toggles = listOf(
                        Triple(stringResource(R.string.home_settings_date_year), preferences.date.year) { v: Boolean -> preferences.date.copy(year = v) },
                        Triple(stringResource(R.string.home_settings_date_month), preferences.date.month) { v: Boolean -> preferences.date.copy(month = v) },
                        Triple(stringResource(R.string.home_settings_date_day), preferences.date.day) { v: Boolean -> preferences.date.copy(day = v) },
                        Triple(stringResource(R.string.home_settings_date_hour), preferences.date.hour) { v: Boolean -> preferences.date.copy(hour = v) },
                        Triple(stringResource(R.string.home_settings_date_minute), preferences.date.minute) { v: Boolean -> preferences.date.copy(minute = v) },
                        Triple(stringResource(R.string.home_settings_date_second), preferences.date.second) { v: Boolean -> preferences.date.copy(second = v) },
                        Triple(stringResource(R.string.home_settings_date_weekday), preferences.date.weekday) { v: Boolean -> preferences.date.copy(weekday = v) },
                    )
                    toggles.forEachIndexed { index, (label, checked, update) ->
                        QwenSwitchRow(
                            title = label,
                            checked = checked,
                            onCheckedChange = { apply(preferences.copy(date = update(it))) },
                        )
                        if (index < toggles.lastIndex) QwenDivider()
                    }
                }
            }

            Spacer(Modifier.height(QwenTokens.sectionGap))
            QwenSectionHeader(stringResource(R.string.home_settings_section_cards))
            QwenCard {
                Column {
                    preferences.cardOrder.forEachIndexed { index, card ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = QwenTokens.cardPadding, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = cardLabel(card),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    apply(preferences.copy(cardOrder = preferences.cardOrder.moved(index, -1)))
                                },
                                enabled = index > 0,
                            ) {
                                Icon(
                                    imageVector = QwenIcons.chevronUp,
                                    contentDescription = stringResource(R.string.agents_action_move_up),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    apply(preferences.copy(cardOrder = preferences.cardOrder.moved(index, 1)))
                                },
                                enabled = index < preferences.cardOrder.lastIndex,
                            ) {
                                Icon(
                                    imageVector = QwenIcons.chevronDown,
                                    contentDescription = stringResource(R.string.agents_action_move_down),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Switch(
                                checked = card !in preferences.hiddenCards,
                                onCheckedChange = { visible ->
                                    apply(
                                        preferences.copy(
                                            hiddenCards = if (visible) {
                                                preferences.hiddenCards - card
                                            } else {
                                                preferences.hiddenCards + card
                                            },
                                        ),
                                    )
                                },
                            )
                        }
                        if (index < preferences.cardOrder.lastIndex) QwenDivider()
                    }
                }
            }

            Spacer(Modifier.height(QwenTokens.sectionGap))
            QuickSection(preferences, ::apply)
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = {
                apply(HomePreferences())
                onSubtitlesChange(null)
            }) {
                Text(stringResource(R.string.home_settings_reset))
            }
        }
    }

    PageOverlay(
        targetState = if (editingSubtitles) HomeSubtitlesText.format(subtitles) else null,
        contentKey = { it },
        label = "home-subtitles-editor",
        onActiveChange = { subtitlesOverlayActive = it },
    ) { initialText ->
        HomeSubtitlesEditorScreen(
            initialText = initialText,
            onSave = { raw ->
                onSubtitlesChange(HomeSubtitlesText.parse(raw))
                editingSubtitles = false
            },
            onExit = { editingSubtitles = false },
            backEnabled = editingSubtitles,
        )
    }
    }
}

@Composable
private fun PreferenceCard(content: @Composable ColumnScope.() -> Unit) {
    QwenCard {
        Column(
            modifier = Modifier.padding(QwenTokens.cardPadding),
            content = content,
        )
    }
}

@Composable
private fun AutoGreetingEditor(
    preferences: HomePreferences,
    onChange: (HomePreferences) -> Unit,
) {
    val fields = listOf(
        Triple(stringResource(R.string.home_settings_greeting_morning), preferences.autoGreeting.morning, "morning"),
        Triple(stringResource(R.string.home_settings_greeting_noon), preferences.autoGreeting.noon, "noon"),
        Triple(stringResource(R.string.home_settings_greeting_afternoon), preferences.autoGreeting.afternoon, "afternoon"),
        Triple(stringResource(R.string.home_settings_greeting_evening), preferences.autoGreeting.evening, "evening"),
        Triple(stringResource(R.string.home_settings_greeting_night), preferences.autoGreeting.night, "night"),
    )
    fields.forEach { (label, value, key) ->
        OutlinedTextField(
            value = value,
            onValueChange = { next ->
                val auto = when (key) {
                    "morning" -> preferences.autoGreeting.copy(morning = next)
                    "noon" -> preferences.autoGreeting.copy(noon = next)
                    "afternoon" -> preferences.autoGreeting.copy(afternoon = next)
                    "evening" -> preferences.autoGreeting.copy(evening = next)
                    else -> preferences.autoGreeting.copy(night = next)
                }
                onChange(preferences.copy(autoGreeting = auto))
            },
            label = { Text(label) },
            placeholder = { Text(stringResource(R.string.home_default_greeting)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        )
    }
}

@Composable
private fun QuickSection(
    preferences: HomePreferences,
    onChange: (HomePreferences) -> Unit,
) {
    var pickerGroupId by remember { mutableStateOf<String?>(null) }
    QwenSectionHeader(stringResource(R.string.home_settings_section_quick))
    preferences.quickGroups.forEachIndexed { groupIndex, group ->
        QuickGroupCard(
            group = group,
            groupIndex = groupIndex,
            groupCount = preferences.quickGroups.size,
            onRename = { name ->
                onChange(
                    preferences.copy(
                        quickGroups = preferences.quickGroups.map {
                            if (it.id == group.id) it.copy(name = name) else it
                        },
                    ),
                )
            },
            onMoveGroup = { offset ->
                onChange(preferences.copy(quickGroups = preferences.quickGroups.moved(groupIndex, offset)))
            },
            onDeleteGroup = {
                if (preferences.quickGroups.size > 1) {
                    onChange(
                        preferences.copy(
                            quickGroups = preferences.quickGroups.filterNot { it.id == group.id },
                        ),
                    )
                }
            },
            onMoveEntry = { entryIndex, offset ->
                onChange(
                    preferences.copy(
                        quickGroups = preferences.quickGroups.map {
                            if (it.id == group.id) {
                                it.copy(entryIds = it.entryIds.moved(entryIndex, offset))
                            } else {
                                it
                            }
                        },
                    ),
                )
            },
            onRemoveEntry = { entryId ->
                onChange(
                    preferences.copy(
                        quickGroups = preferences.quickGroups.map {
                            if (it.id == group.id) {
                                it.copy(entryIds = it.entryIds - entryId)
                            } else {
                                it
                            }
                        },
                    ),
                )
            },
            onAddEntry = { pickerGroupId = group.id },
        )
        Spacer(Modifier.height(10.dp))
    }
    TextButton(
        onClick = {
            onChange(
                preferences.copy(
                    quickGroups = preferences.quickGroups + QuickGroup(
                        id = "g${System.currentTimeMillis()}",
                        name = "",
                        entryIds = emptyList(),
                    ),
                ),
            )
        },
    ) {
        Text(stringResource(R.string.home_settings_add_group))
    }

    val pickerId = pickerGroupId
    if (pickerId != null) {
        QuickEntryPicker(
            existingIds = preferences.quickGroups.flatMap { it.entryIds }.toSet(),
            onPick = { entryId ->
                onChange(
                    preferences.copy(
                        quickGroups = preferences.quickGroups.map {
                            if (it.id == pickerId && entryId !in it.entryIds) {
                                it.copy(entryIds = it.entryIds + entryId)
                            } else {
                                it
                            }
                        },
                        hiddenQuickIds = preferences.hiddenQuickIds - entryId,
                    ),
                )
                pickerGroupId = null
            },
            onDismiss = { pickerGroupId = null },
        )
    }
}

@Composable
private fun QuickGroupCard(
    group: QuickGroup,
    groupIndex: Int,
    groupCount: Int,
    onRename: (String) -> Unit,
    onMoveGroup: (Int) -> Unit,
    onDeleteGroup: () -> Unit,
    onMoveEntry: (Int, Int) -> Unit,
    onRemoveEntry: (String) -> Unit,
    onAddEntry: () -> Unit,
) {
    QwenCard {
        Column(modifier = Modifier.padding(QwenTokens.cardPadding)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = group.name,
                    onValueChange = onRename,
                    label = { Text(stringResource(R.string.home_settings_group_name)) },
                    placeholder = { Text(stringResource(R.string.home_default_group)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onMoveGroup(-1) }, enabled = groupIndex > 0) {
                    Icon(
                        imageVector = QwenIcons.chevronUp,
                        contentDescription = stringResource(R.string.agents_action_move_up),
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = { onMoveGroup(1) }, enabled = groupIndex < groupCount - 1) {
                    Icon(
                        imageVector = QwenIcons.chevronDown,
                        contentDescription = stringResource(R.string.agents_action_move_down),
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onDeleteGroup, enabled = groupCount > 1) {
                    Icon(
                        imageVector = QwenIcons.delete,
                        contentDescription = stringResource(R.string.home_settings_remove_group),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (group.entryIds.isEmpty()) {
                Text(
                    text = stringResource(R.string.home_settings_empty_group),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
            } else {
                group.entryIds.forEachIndexed { entryIndex, entryId ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = quickOptionIcon(entryId),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(
                            text = quickOptionLabel(entryId),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { onMoveEntry(entryIndex, -1) },
                            enabled = entryIndex > 0,
                        ) {
                            Icon(
                                imageVector = QwenIcons.chevronUp,
                                contentDescription = stringResource(R.string.agents_action_move_up),
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        IconButton(
                            onClick = { onMoveEntry(entryIndex, 1) },
                            enabled = entryIndex < group.entryIds.lastIndex,
                        ) {
                            Icon(
                                imageVector = QwenIcons.chevronDown,
                                contentDescription = stringResource(R.string.agents_action_move_down),
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        IconButton(onClick = { onRemoveEntry(entryId) }) {
                            Icon(
                                imageVector = QwenIcons.close,
                                contentDescription = stringResource(R.string.action_delete),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
            TextButton(onClick = onAddEntry) {
                Text(stringResource(R.string.home_settings_add_entry))
            }
        }
    }
}

private data class QuickOption(val id: String, val label: String, val icon: ImageVector)

@Composable
private fun QuickEntryPicker(
    existingIds: Set<String>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val builtin = listOf(
        QuickOption(QuickEntryIds.NEW_CHAT, stringResource(R.string.home_new_chat), QwenIcons.plus),
        QuickOption(QuickEntryIds.TERMINAL, stringResource(R.string.tab_terminal), QwenIcons.terminal),
        QuickOption(QuickEntryIds.WORKSPACE, stringResource(R.string.settings_nav_workspace), QwenIcons.folder),
        QuickOption(QuickEntryIds.INBOX, stringResource(R.string.tab_inbox), QwenIcons.mailCheck),
        QuickOption(QuickEntryIds.SETTINGS, stringResource(R.string.home_settings_entry_settings), QwenIcons.settings),
    )
    val pluginOptions = LocalPluginQuickEntries.current.map { entry ->
        QuickOption(entry.entryId, entry.label, QwenIcons.blocks)
    }
    val consoleOptions = ConsoleCatalog.scopes.map { scope ->
        stringResource(scope.titleRes) to scope.entries.map { entry ->
            val id = "console:${entry.id.name}"
            QuickOption(id, stringResource(entry.titleRes), quickOptionIcon(id))
        }
    } + listOf(
        stringResource(R.string.console_entry_node_plugins) to ConsoleCatalog.shortcuts.map { entry ->
            val id = "console:${entry.id.name}"
            QuickOption(id, stringResource(entry.titleRes), quickOptionIcon(id))
        },
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.home_settings_pick_entry)) },
        text = {
            Column(
                modifier = Modifier
                    .height(420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                PickerGroup(stringResource(R.string.home_default_group), builtin, existingIds, onPick)
                if (pluginOptions.isNotEmpty()) {
                    PickerGroup(
                        stringResource(R.string.local_plugin_manage_title),
                        pluginOptions,
                        existingIds,
                        onPick,
                    )
                }
                consoleOptions.forEach { (title, options) ->
                    PickerGroup(title, options, existingIds, onPick)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun PickerGroup(
    title: String,
    options: List<QuickOption>,
    existingIds: Set<String>,
    onPick: (String) -> Unit,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
    )
    options.forEach { option ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = option.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = option.label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            if (option.id in existingIds) {
                Text(
                    text = stringResource(R.string.home_settings_entry_added),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                TextButton(onClick = { onPick(option.id) }) {
                    Text(stringResource(R.string.action_add))
                }
            }
        }
    }
}

@Composable
private fun HomePreview(
    preferences: HomePreferences,
    subtitles: List<String>,
    nowProvider: () -> LocalDateTime,
) {
    val now = remember { nowProvider() }
    val labels = previewDateLabels()
    val uiScale = LocalUiScale.current
    QwenSectionHeader(stringResource(R.string.home_settings_preview))
    QwenCard {
        Column(modifier = Modifier.padding(QwenTokens.cardPadding)) {
            Text(
                text = preferences.dateText(now, labels),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = previewGreeting(preferences, now.hour),
                fontSize = (preferences.greetingSizeSp * uiScale).sp,
                fontWeight = FontWeight(preferences.greetingWeight),
                lineHeight = (preferences.greetingSizeSp * 1.2f * uiScale).sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = homeSubtitlePreview(preferences, subtitles),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 接口地址只在「一言 + 第三方地址」时出现；预置与固定文案都不需要它。 */
internal fun showHitokotoUrl(preferences: HomePreferences): Boolean =
    preferences.subtitleMode == HomeSubtitleMode.HITOKOTO &&
        preferences.hitokotoSource == HitokotoSource.REMOTE

/** 随机文案可以手动换一条；固定副标题没有刷新入口。 */
internal fun showSubtitleReroll(preferences: HomePreferences): Boolean =
    preferences.subtitleMode == HomeSubtitleMode.HITOKOTO

/**
 * 预览用副标题。远程一句话要等首页真正请求回来才有内容，设置页只显示
 * 来源与请求地址，不伪装成已经取到；预置来源直接显示预置文案。
 */
@Composable
internal fun homeSubtitlePreview(
    preferences: HomePreferences,
    subtitles: List<String> = emptyList(),
): String =
    when {
        preferences.subtitleMode != HomeSubtitleMode.HITOKOTO ->
            preferences.fixedSubtitle.ifBlank { stringResource(R.string.home_default_subtitle) }
        preferences.hitokotoSource == HitokotoSource.PRESET ->
            subtitles.firstOrNull()
                ?: stringResource(R.string.home_default_subtitle)
        else -> stringResource(R.string.home_settings_hitokoto_remote_preview)
    }

@Composable
private fun previewGreeting(preferences: HomePreferences, hour: Int): String {
    if (preferences.greetingMode == HomeGreetingMode.FIXED) {
        return preferences.fixedGreeting.ifBlank {
            stringResource(R.string.home_default_greeting)
        }
    }
    val fallback = when {
        hour in 5 until 11 -> stringResource(R.string.home_auto_morning)
        hour in 11 until 13 -> stringResource(R.string.home_auto_noon)
        hour in 13 until 18 -> stringResource(R.string.home_auto_afternoon)
        hour in 18 until 23 -> stringResource(R.string.home_auto_evening)
        else -> stringResource(R.string.home_auto_night)
    }
    val custom = when {
        hour in 5 until 11 -> preferences.autoGreeting.morning
        hour in 11 until 13 -> preferences.autoGreeting.noon
        hour in 13 until 18 -> preferences.autoGreeting.afternoon
        hour in 18 until 23 -> preferences.autoGreeting.evening
        else -> preferences.autoGreeting.night
    }
    return custom.ifBlank { fallback }
}

@Composable
private fun previewDateLabels(): HomeDateLabels = HomeDateLabels(
    yearSuffix = stringResource(R.string.home_date_year),
    monthSuffix = stringResource(R.string.home_date_month),
    daySuffix = stringResource(R.string.home_date_day),
    weekdayPrefix = stringResource(R.string.home_date_week_prefix),
    weekdayNames = listOf(
        stringResource(R.string.home_week_monday),
        stringResource(R.string.home_week_tuesday),
        stringResource(R.string.home_week_wednesday),
        stringResource(R.string.home_week_thursday),
        stringResource(R.string.home_week_friday),
        stringResource(R.string.home_week_saturday),
        stringResource(R.string.home_week_sunday),
    ),
    locale = io.qwenpaw.node.ui.i18n.Texts.locale,
)

@Composable
private fun cardLabel(card: HomeCard): String = when (card) {
    HomeCard.SERVER -> stringResource(R.string.home_settings_card_server)
    HomeCard.AGENT -> stringResource(R.string.home_settings_card_agent)
    HomeCard.PENDING -> stringResource(R.string.home_settings_card_pending)
    HomeCard.RECENT -> stringResource(R.string.home_settings_card_recent)
    HomeCard.QUICK -> stringResource(R.string.home_settings_card_quick)
}

@Composable
private fun quickOptionLabel(entryId: String): String = when (entryId) {
    QuickEntryIds.NEW_CHAT -> stringResource(R.string.home_new_chat)
    QuickEntryIds.TERMINAL -> stringResource(R.string.tab_terminal)
    QuickEntryIds.WORKSPACE -> stringResource(R.string.settings_nav_workspace)
    QuickEntryIds.INBOX -> stringResource(R.string.tab_inbox)
    QuickEntryIds.SETTINGS -> stringResource(R.string.home_settings_entry_settings)
    else -> {
        val name = entryId.removePrefix("console:")
        val entry = ConsoleCatalog.allEntries.firstOrNull { it.id.name == name }
        if (entry != null) stringResource(entry.titleRes) else entryId
    }
}

private fun quickOptionIcon(entryId: String): ImageVector = when (entryId) {
    QuickEntryIds.NEW_CHAT -> QwenIcons.plus
    QuickEntryIds.TERMINAL -> QwenIcons.terminal
    QuickEntryIds.WORKSPACE -> QwenIcons.folder
    QuickEntryIds.INBOX -> QwenIcons.mailCheck
    QuickEntryIds.SETTINGS -> QwenIcons.settings
    else -> when (entryId.removePrefix("console:")) {
        "TOOLS" -> QwenIcons.wrench
        "SKILLS" -> QwenIcons.sparkles
        "MODELS" -> QwenIcons.zap
        "AGENTS" -> QwenIcons.users
        "TERMINAL" -> QwenIcons.terminal
        "WORKSPACE" -> QwenIcons.folder
        "SECURITY" -> QwenIcons.shieldCheck
        "BACKUP" -> QwenIcons.archive
        "TOKEN_USAGE" -> QwenIcons.barChart
        "BROWSER" -> QwenIcons.globe
        "CRON" -> QwenIcons.calendarClock
        "EXTENSIONS", "LOCAL_PLUGINS", "MARKET" -> QwenIcons.blocks
        "APP_CENTER" -> QwenIcons.layers
        else -> QwenIcons.settings
    }
}

private fun <T> List<T>.moved(index: Int, offset: Int): List<T> {
    val target = index + offset
    if (index !in indices || target !in indices) return this
    return toMutableList().apply {
        val item = removeAt(index)
        add(target, item)
    }
}
