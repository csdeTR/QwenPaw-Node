package io.qwenpaw.node.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.qwenpaw.node.R
import io.qwenpaw.node.font.FontState
import io.qwenpaw.node.font.MiSansSource
import io.qwenpaw.node.ui.chat.ActionStyle
import io.qwenpaw.node.ui.chat.AssistantCollapse
import io.qwenpaw.node.ui.chat.ToolDisplay
import io.qwenpaw.node.ui.chat.buildItems
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.theme.ChatFontScale
import io.qwenpaw.node.ui.theme.QwenIcons
import io.qwenpaw.node.ui.theme.ThemeMode

/** 外观引导的步骤总数。 */
internal const val APPEARANCE_STEP_COUNT = 3

/** 回退一步；已经在第一步时保持不动。 */
internal fun appearanceBackStep(step: Int): Int = if (step > 1) step - 1 else 1

/** 当前步骤是否还能继续；最后一步的主按钮改为「开始使用」。 */
internal fun appearanceStepCanAdvance(step: Int): Boolean = step < APPEARANCE_STEP_COUNT

/**
 * 首次外观引导。
 *
 * 只在全新安装首次连接成功后出现，分三步：主题与文字、聊天显示、页面布局。
 * 完成或跳过后不再出现；设置页可随时重新运行。所有控件与设置页共用同一套实现，
 * 避免两处口径不一致。
 */
@Composable
internal fun AppearanceOnboardingScreen(
    themeMode: ThemeMode,
    uiScale: Float,
    chatScale: Float,
    pagePadding: Int,
    cardRadius: Int,
    useMiSans: Boolean,
    miSansSource: MiSansSource,
    fontState: FontState,
    lockPortrait: Boolean,
    assistantCollapse: AssistantCollapse,
    showReasoning: Boolean,
    toolDisplay: ToolDisplay,
    showMessageStats: Boolean,
    actionStyle: ActionStyle,
    /** 预览与测试用；默认从头开始。 */
    initialStep: Int = 1,
    onThemeMode: (ThemeMode) -> Unit,
    onUiScale: (Float) -> Unit,
    onChatScale: (Float) -> Unit,
    onPagePadding: (Int) -> Unit,
    onCardRadius: (Int) -> Unit,
    onUseMiSans: (Boolean) -> Unit,
    onMiSansSource: (MiSansSource) -> Unit,
    onDownloadFont: () -> Unit,
    onRemoveFont: () -> Unit,
    onLockPortrait: (Boolean) -> Unit,
    onAssistantCollapse: (AssistantCollapse) -> Unit,
    onShowReasoning: (Boolean) -> Unit,
    onToolDisplay: (ToolDisplay) -> Unit,
    onShowMessageStats: (Boolean) -> Unit,
    onActionStyle: (ActionStyle) -> Unit,
    onFinish: () -> Unit,
    onSkip: () -> Unit,
) {
    var step by rememberSaveable { mutableStateOf(initialStep.coerceIn(1, APPEARANCE_STEP_COUNT)) }
    var showPageExceptions by rememberSaveable { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.navigationBars))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.appearance_onboarding_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(14.dp))
            StepIndicator(step = step, total = APPEARANCE_STEP_COUNT)
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(
                    when (step) {
                        1 -> R.string.appearance_onboarding_step1_title
                        2 -> R.string.appearance_onboarding_step2_title
                        else -> R.string.appearance_onboarding_step3_title
                    },
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(
                    when (step) {
                        1 -> R.string.appearance_onboarding_step1_subtitle
                        2 -> R.string.appearance_onboarding_step2_subtitle
                        else -> R.string.appearance_onboarding_step3_subtitle
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))

            when (step) {
                1 -> AppearanceBasicsStep(
                    themeMode = themeMode,
                    uiScale = uiScale,
                    useMiSans = useMiSans,
                    miSansSource = miSansSource,
                    fontState = fontState,
                    lockPortrait = lockPortrait,
                    onThemeMode = onThemeMode,
                    onUiScale = onUiScale,
                    onUseMiSans = onUseMiSans,
                    onMiSansSource = onMiSansSource,
                    onDownloadFont = onDownloadFont,
                    onRemoveFont = onRemoveFont,
                    onLockPortrait = onLockPortrait,
                )
                2 -> AppearanceChatStep(
                    chatScale = chatScale,
                    assistantCollapse = assistantCollapse,
                    showReasoning = showReasoning,
                    toolDisplay = toolDisplay,
                    showMessageStats = showMessageStats,
                    actionStyle = actionStyle,
                    onChatScale = onChatScale,
                    onAssistantCollapse = onAssistantCollapse,
                    onShowReasoning = onShowReasoning,
                    onToolDisplay = onToolDisplay,
                    onShowMessageStats = onShowMessageStats,
                    onActionStyle = onActionStyle,
                )
                else -> AppearanceLayoutStep(
                    pagePadding = pagePadding,
                    cardRadius = cardRadius,
                    onPagePadding = onPagePadding,
                    onCardRadius = onCardRadius,
                    onPageExceptions = { showPageExceptions = true },
                )
            }
            Spacer(Modifier.height(20.dp))

            if (step > 1) {
                Text(
                    text = stringResource(R.string.appearance_onboarding_back),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { step = appearanceBackStep(step) }
                        .padding(vertical = 10.dp),
                )
                Spacer(Modifier.height(4.dp))
            }
            PrimaryBarButton(
                text = if (appearanceStepCanAdvance(step)) {
                    stringResource(R.string.appearance_onboarding_next)
                } else {
                    stringResource(R.string.appearance_onboarding_start)
                },
                onClick = {
                    if (appearanceStepCanAdvance(step)) step += 1 else onFinish()
                },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.appearance_onboarding_skip),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onSkip)
                    .padding(vertical = 10.dp),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
    if (showPageExceptions) {
        PagePaddingExceptionSheet { showPageExceptions = false }
    }
}

/** 第一步：主题、界面字号、字体与屏幕方向。 */
@Composable
private fun AppearanceBasicsStep(
    themeMode: ThemeMode,
    uiScale: Float,
    useMiSans: Boolean,
    miSansSource: MiSansSource,
    fontState: FontState,
    lockPortrait: Boolean,
    onThemeMode: (ThemeMode) -> Unit,
    onUiScale: (Float) -> Unit,
    onUseMiSans: (Boolean) -> Unit,
    onMiSansSource: (MiSansSource) -> Unit,
    onDownloadFont: () -> Unit,
    onRemoveFont: () -> Unit,
    onLockPortrait: (Boolean) -> Unit,
) {
    QwenSectionHeader(stringResource(R.string.appearance_onboarding_section_theme))
    QwenCard {
        ThemeSelector(current = themeMode, onPick = onThemeMode)
    }
    Spacer(Modifier.height(14.dp))

    QwenSectionHeader(stringResource(R.string.appearance_onboarding_section_text))
    QwenCard {
        ScaleSlider(
            title = stringResource(R.string.settings_ui_scale_title),
            subtitle = stringResource(
                R.string.settings_ui_scale_subtitle,
                percent(uiScale),
            ),
            value = uiScale,
            min = io.qwenpaw.node.ui.theme.FontScaling.UI_MIN,
            max = io.qwenpaw.node.ui.theme.FontScaling.UI_MAX,
            onValueChange = onUiScale,
        )
    }
    Spacer(Modifier.height(14.dp))

    QwenSectionHeader(stringResource(R.string.appearance_onboarding_section_font))
    QwenCard {
        MiSansSection(
            useMiSans = useMiSans,
            source = miSansSource,
            fontState = fontState,
            onUseMiSans = onUseMiSans,
            onSource = onMiSansSource,
            onDownloadFont = onDownloadFont,
            onRemoveFont = {
                onRemoveFont()
                onUseMiSans(false)
            },
        )
    }
    Spacer(Modifier.height(14.dp))

    QwenSectionHeader(stringResource(R.string.appearance_onboarding_section_display))
    QwenCard {
        SwitchRow(
            title = stringResource(R.string.settings_lock_portrait_title),
            subtitle = stringResource(R.string.settings_lock_portrait_subtitle),
            checked = lockPortrait,
            onCheckedChange = onLockPortrait,
        )
    }
    Spacer(Modifier.height(14.dp))
}

/** 第二步：聊天字号、消息折叠、展示项与操作行，配一张小号聊天预览。 */
@Composable
private fun AppearanceChatStep(
    chatScale: Float,
    assistantCollapse: AssistantCollapse,
    showReasoning: Boolean,
    toolDisplay: ToolDisplay,
    showMessageStats: Boolean,
    actionStyle: ActionStyle,
    onChatScale: (Float) -> Unit,
    onAssistantCollapse: (AssistantCollapse) -> Unit,
    onShowReasoning: (Boolean) -> Unit,
    onToolDisplay: (ToolDisplay) -> Unit,
    onShowMessageStats: (Boolean) -> Unit,
    onActionStyle: (ActionStyle) -> Unit,
) {
    AppearanceChatPreview(
        assistantCollapse = assistantCollapse,
        showReasoning = showReasoning,
        toolDisplay = toolDisplay,
        showMessageStats = showMessageStats,
        actionStyle = actionStyle,
    )
    Spacer(Modifier.height(14.dp))

    QwenSectionHeader(stringResource(R.string.appearance_onboarding_section_text))
    QwenCard {
        ScaleSlider(
            title = stringResource(R.string.settings_chat_scale_title),
            subtitle = stringResource(
                R.string.settings_chat_scale_subtitle,
                percent(chatScale),
            ),
            value = chatScale,
            min = io.qwenpaw.node.ui.theme.FontScaling.CHAT_MIN,
            max = io.qwenpaw.node.ui.theme.FontScaling.CHAT_MAX,
            onValueChange = onChatScale,
        )
    }
    Spacer(Modifier.height(14.dp))

    QwenSectionHeader(stringResource(R.string.appearance_onboarding_section_display))
    QwenCard {
        SettingLabel(
            stringResource(R.string.settings_assistant_collapse_title),
            stringResource(R.string.settings_assistant_collapse_subtitle),
        )
        ChipRow {
            AssistantCollapse.entries.forEach { mode ->
                Chip(
                    text = when (mode) {
                        AssistantCollapse.EXPANDED ->
                            stringResource(R.string.settings_collapse_expanded)
                        AssistantCollapse.PROCESS_COLLAPSED ->
                            stringResource(R.string.settings_collapse_process)
                        AssistantCollapse.RESULT_COLLAPSED ->
                            stringResource(R.string.settings_collapse_result)
                    },
                    selected = assistantCollapse == mode,
                    onClick = { onAssistantCollapse(mode) },
                )
            }
        }
        Divider()
        SwitchRow(
            title = stringResource(R.string.settings_show_reasoning_title),
            subtitle = stringResource(R.string.settings_show_reasoning_subtitle),
            checked = showReasoning,
            onCheckedChange = onShowReasoning,
        )
        Divider()
        SettingLabel(
            stringResource(R.string.settings_tool_display_title),
            stringResource(R.string.settings_tool_display_subtitle),
        )
        ChipRow {
            ToolDisplay.entries.forEach { display ->
                Chip(
                    text = when (display) {
                        ToolDisplay.CARD ->
                            stringResource(R.string.settings_tool_display_card)
                        ToolDisplay.RAW ->
                            stringResource(R.string.settings_tool_display_raw)
                    },
                    selected = toolDisplay == display,
                    onClick = { onToolDisplay(display) },
                )
            }
        }
        Divider()
        SwitchRow(
            title = stringResource(R.string.settings_show_stats_title),
            subtitle = stringResource(R.string.settings_show_stats_subtitle),
            checked = showMessageStats,
            onCheckedChange = onShowMessageStats,
        )
        Divider()
        SettingLabel(
            stringResource(R.string.settings_action_row_title),
            stringResource(R.string.settings_action_row_subtitle),
        )
        ChipRow {
            ActionStyle.entries.forEach { style ->
                Chip(
                    text = when (style) {
                        ActionStyle.TEXT -> stringResource(R.string.settings_action_style_text)
                        ActionStyle.ICON -> stringResource(R.string.settings_action_style_icon)
                    },
                    selected = actionStyle == style,
                    onClick = { onActionStyle(style) },
                )
            }
        }
    }
}

/** 第三步：页面边距与卡片圆角。 */
@Composable
private fun AppearanceLayoutStep(
    pagePadding: Int,
    cardRadius: Int,
    onPagePadding: (Int) -> Unit,
    onCardRadius: (Int) -> Unit,
    onPageExceptions: () -> Unit,
) {
    AppearanceCardPreview(pagePadding = pagePadding)
    Spacer(Modifier.height(14.dp))

    QwenSectionHeader(stringResource(R.string.appearance_onboarding_section_layout))
    QwenCard {
        PageMarginSlider(valueDp = pagePadding, onValueChange = onPagePadding)
        Divider()
        CornerRadiusSlider(valueDp = cardRadius, onValueChange = onCardRadius)
        Divider()
        PagePaddingExceptionButton(onClick = onPageExceptions)
    }
}

/** 示例卡片：页面边距、卡片圆角与界面字号都会在这里立即生效。 */
@Composable
private fun AppearanceCardPreview(pagePadding: Int) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(vertical = 8.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = pagePadding.dp)) {
            QwenCard {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = stringResource(R.string.appearance_onboarding_preview_card_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.appearance_onboarding_preview_card_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
        }
    }
}

/** 小号聊天预览：一段完整对话，折叠、工具、用量与操作行都随设置实时变化。 */
@Composable
private fun AppearanceChatPreview(
    assistantCollapse: AssistantCollapse,
    showReasoning: Boolean,
    toolDisplay: ToolDisplay,
    showMessageStats: Boolean,
    actionStyle: ActionStyle,
) {
    val question = stringResource(R.string.appearance_preview_question)
    val reasoning1 = stringResource(R.string.appearance_preview_reasoning_1)
    val reply1 = stringResource(R.string.appearance_preview_reply_1)
    val reasoning2 = stringResource(R.string.appearance_preview_reasoning_2)
    val replyFinal = stringResource(R.string.appearance_preview_reply_final)
    val toolInput = stringResource(R.string.appearance_preview_tool_input)
    val toolOutput = stringResource(R.string.appearance_preview_tool_output)
    val messages = remember(
        question,
        reasoning1,
        reply1,
        reasoning2,
        replyFinal,
        toolInput,
        toolOutput,
    ) {
        appearancePreviewMessages(
            question = question,
            reasoning1 = reasoning1,
            reply1 = reply1,
            reasoning2 = reasoning2,
            replyFinal = replyFinal,
            toolInput = toolInput,
            toolOutput = toolOutput,
        )
    }
    val items = remember(messages, assistantCollapse, showReasoning) {
        buildItems(messages, assistantCollapse, showReasoning)
    }
    val appearance = io.qwenpaw.node.ui.chat.MessageAppearance(
        showStats = showMessageStats,
        actionStyle = actionStyle,
        toolDisplay = toolDisplay,
    )
    ChatFontScale {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items.forEach { item ->
                io.qwenpaw.node.ui.chat.ChatTimelineItem(
                    item = item,
                    appearance = appearance,
                )
            }
        }
    }
}