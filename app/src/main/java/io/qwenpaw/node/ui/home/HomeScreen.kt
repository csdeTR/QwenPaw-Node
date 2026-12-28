package io.qwenpaw.node.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.agents.AgentBackgroundImage
import io.qwenpaw.node.ui.ServerLinkState
import io.qwenpaw.node.ui.chat.OptionDialog
import io.qwenpaw.node.ui.chat.OptionItem
import io.qwenpaw.node.ui.console.AgentSwitchDialog
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenDivider
import io.qwenpaw.node.ui.design.QwenEmptyState
import io.qwenpaw.node.ui.design.QwenListRow
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.design.QwenTag
import io.qwenpaw.node.ui.design.QwenTextAction
import io.qwenpaw.node.ui.design.QwenTokens
import io.qwenpaw.node.ui.theme.LocalCardRadius
import io.qwenpaw.node.ui.theme.LocalPagePadding
import io.qwenpaw.node.ui.theme.LocalUiScale
import io.qwenpaw.node.ui.theme.QwenIcons
import java.io.File
import java.time.LocalDateTime

@Composable
fun HomeScreen(
    state: HomeUiState,
    actions: HomeActions,
    modifier: Modifier = Modifier,
    /** 预览可注入固定时间；正常运行时使用当前时间。 */
    nowProvider: () -> LocalDateTime = { LocalDateTime.now() },
) {
    val preferences = state.preferences
    val scrollState = rememberScrollState()
    val compact by remember { derivedStateOf { scrollState.value > 72 } }
    var now by remember { mutableStateOf(nowProvider()) }
    LaunchedEffect(preferences.date.second) {
        while (true) {
            now = nowProvider()
            delay(if (preferences.date.second) 1_000L else 30_000L)
        }
    }
    val dateLabels = homeDateLabels()
    val dateText = preferences.dateText(now, dateLabels)
    val greeting = homeGreeting(preferences, now.hour)
    val subtitle = homeSubtitle(preferences, state.hitokoto)
    var showAgentSwitch by remember { mutableStateOf(false) }
    var showContinue by remember { mutableStateOf(false) }
    var continueChoice by remember { mutableStateOf<String?>(null) }
    var showContinuePicker by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .statusBarsPadding()
                .padding(horizontal = LocalPagePadding.current),
        ) {
            HomeHeader(
                dateText = dateText,
                greeting = greeting,
                greetingSizeSp = preferences.greetingSizeSp,
                greetingWeight = preferences.greetingWeight,
                subtitle = subtitle,
                subtitleRandom = showSubtitleReroll(preferences),
                onRerollSubtitle = {
                    HomeTextSession.reroll(state.subtitlePresets, subtitle)
                },
                avatarFile = state.userAvatarFile,
                serverAvatarFile = state.serverUserAvatar,
                useServerAvatar = state.useServerAvatar,
                userName = state.userName,
                onProfile = actions.onProfile,
                onSearch = actions.onSearch,
            )
            Spacer(Modifier.height(6.dp))
            var currentCardRendered = false
            preferences.cardOrder.forEach { card ->
                if (card !in preferences.hiddenCards) {
                    when (card) {
                        HomeCard.SERVER, HomeCard.AGENT -> {
                            // 服务器与智能体合并为一张“当前连接与智能体”卡；
                            // 卡片顺序取两者中先出现的位置，隐藏其中一段仍保留另一段。
                            if (!currentCardRendered) {
                                currentCardRendered = true
                                Spacer(Modifier.height(QwenTokens.sectionGap))
                                HomeConnectionCard(
                                    server = state.server,
                                    agent = state.agent,
                                    showServer = HomeCard.SERVER !in preferences.hiddenCards,
                                    showAgent = HomeCard.AGENT !in preferences.hiddenCards,
                                    hasAgents = state.agents.size > 1,
                                    onSwitchServer = actions.onSwitchServer,
                                    onRefreshLink = actions.onRefreshLink,
                                    onOpenDiagnostics = actions.onOpenDiagnostics,
                                    onContinue = {
                                        val fallback = state.continueGlobal?.id
                                        if (fallback == null) {
                                            actions.onNewChat()
                                        } else {
                                            continueChoice = fallback
                                            showContinue = true
                                        }
                                    },
                                    onNewChat = actions.onNewChat,
                                    onSwitchAgent = { showAgentSwitch = true },
                                )
                            }
                        }

                        HomeCard.PENDING -> {
                            if (state.pending.isNotEmpty()) {
                                Spacer(Modifier.height(QwenTokens.sectionGap))
                                HomePendingSection(state.pending, actions.onOpenPending)
                            }
                        }

                        HomeCard.RECENT -> {
                            Spacer(Modifier.height(QwenTokens.sectionGap))
                            HomeRecentSection(
                                chats = state.recentChats,
                                onOpenChat = actions.onOpenChat,
                                onOpenAll = actions.onOpenChats,
                            )
                        }

                        HomeCard.QUICK -> {
                            Spacer(Modifier.height(QwenTokens.sectionGap))
                            HomeQuickSection(
                                groups = state.quickGroups,
                                onEntry = actions.onQuickEntry,
                                onManage = actions.onManageQuick,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }

        AnimatedVisibility(
            visible = compact,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            HomeCompactBar(
                avatarFile = state.userAvatarFile,
                serverAvatarFile = state.serverUserAvatar,
                useServerAvatar = state.useServerAvatar,
                userName = state.userName,
                subtitle = subtitle,
                onProfile = actions.onProfile,
                onSearch = actions.onSearch,
            )
        }
    }

    if (showAgentSwitch) {
        AgentSwitchDialog(
            agents = state.agents,
            currentAgentId = state.agent.id,
            onPick = { id ->
                showAgentSwitch = false
                actions.onSwitchAgent(id)
            },
            onDismiss = { showAgentSwitch = false },
        )
    }

    if (showContinue) {
        val global = state.continueGlobal
        val local = state.continueLocal
        val picked = state.continueChoices.firstOrNull { it.id == continueChoice }
        AlertDialog(
            onDismissRequest = { showContinue = false },
            title = { Text(stringResource(R.string.home_continue_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    global?.let { chat ->
                        ContinueChoiceRow(
                            label = stringResource(R.string.home_continue_global),
                            title = chat.title,
                            detail = chat.time,
                            selected = continueChoice == chat.id,
                            onClick = { continueChoice = chat.id },
                        )
                    }
                    local?.let { chat ->
                        ContinueChoiceRow(
                            label = stringResource(R.string.home_continue_local),
                            title = chat.title,
                            detail = chat.time,
                            selected = continueChoice == chat.id,
                            onClick = { continueChoice = chat.id },
                        )
                    }
                    if (state.continueChoices.isNotEmpty()) {
                        ContinueChoiceRow(
                            label = stringResource(R.string.home_continue_pick),
                            title = picked?.takeIf { it.id != global?.id && it.id != local?.id }?.title
                                .orEmpty(),
                            detail = picked?.takeIf { it.id != global?.id && it.id != local?.id }?.time
                                .orEmpty(),
                            selected = continueChoice != null &&
                                continueChoice != global?.id &&
                                continueChoice != local?.id,
                            onClick = { showContinuePicker = true },
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.home_continue_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = continueChoice != null,
                    onClick = {
                        continueChoice?.let(actions.onOpenChat)
                        showContinue = false
                    },
                ) { Text(stringResource(R.string.home_continue_action)) }
            },
            dismissButton = {
                TextButton(onClick = { showContinue = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showContinuePicker) {
        OptionDialog(
            title = stringResource(R.string.home_continue_pick_title),
            items = state.continueChoices.map { chat ->
                OptionItem(
                    key = chat.id,
                    label = chat.title,
                    sublabel = chat.time,
                    selected = continueChoice == chat.id,
                )
            },
            onPick = { id ->
                continueChoice = id
                showContinuePicker = false
            },
            onDismiss = { showContinuePicker = false },
        )
    }
}

@Composable
private fun ContinueChoiceRow(
    label: String?,
    title: String,
    detail: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (!label.isNullOrBlank()) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = listOf(title, detail).filter { it.isNotBlank() }.joinToString("  "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (detail.isNotBlank()) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (selected) {
            Icon(
                imageVector = QwenIcons.check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun homeDateLabels(): HomeDateLabels = HomeDateLabels(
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
private fun homeGreeting(preferences: HomePreferences, hour: Int): String {
    val fixedDefault = stringResource(R.string.home_default_greeting)
    if (preferences.greetingMode == HomeGreetingMode.FIXED) {
        return preferences.fixedGreeting.ifBlank { fixedDefault }
    }
    val custom = preferences.autoGreeting
    val fallback = when {
        hour in 5 until 11 -> stringResource(R.string.home_auto_morning)
        hour in 11 until 13 -> stringResource(R.string.home_auto_noon)
        hour in 13 until 18 -> stringResource(R.string.home_auto_afternoon)
        hour in 18 until 23 -> stringResource(R.string.home_auto_evening)
        else -> stringResource(R.string.home_auto_night)
    }
    val authored = when {
        hour in 5 until 11 -> custom.morning
        hour in 11 until 13 -> custom.noon
        hour in 13 until 18 -> custom.afternoon
        hour in 18 until 23 -> custom.evening
        else -> custom.night
    }
    return authored.ifBlank { fallback }
}

@Composable
private fun homeSubtitle(preferences: HomePreferences, hitokoto: String?): String {
    if (preferences.subtitleMode == HomeSubtitleMode.HITOKOTO && !hitokoto.isNullOrBlank()) {
        return hitokoto
    }
    return preferences.fixedSubtitle.ifBlank { stringResource(R.string.home_default_subtitle) }
}

@Composable
private fun HomeHeader(
    dateText: String,
    greeting: String,
    greetingSizeSp: Int,
    greetingWeight: Int,
    subtitle: String,
    subtitleRandom: Boolean,
    onRerollSubtitle: () -> Unit,
    avatarFile: File?,
    serverAvatarFile: File?,
    useServerAvatar: Boolean,
    userName: String,
    onProfile: () -> Unit,
    onSearch: () -> Unit,
) {
    val uiScale = LocalUiScale.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (dateText.isNotBlank()) {
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.labelSmall,
                    color = QwenTokens.caption(),
                )
                Spacer(Modifier.height(5.dp))
            }
            Text(
                text = greeting,
                fontSize = (greetingSizeSp * uiScale).sp,
                fontWeight = FontWeight(greetingWeight),
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = (greetingSizeSp * 1.2f * uiScale).sp,
            )
            Spacer(Modifier.height(4.dp))
            if (subtitleRandom) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onRerollSubtitle)
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = QwenIcons.refresh,
                        contentDescription = stringResource(R.string.home_subtitle_reroll),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                }
            } else {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        HomeSearchButton(onClick = onSearch)
        Spacer(Modifier.width(4.dp))
        UserAvatar(
            file = avatarFile,
            serverFile = serverAvatarFile,
            useServerAvatar = useServerAvatar,
            name = userName,
            size = 46.dp,
            onClick = onProfile,
        )
    }
}

@Composable
private fun ContinueChatButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 38.dp),
        shape = RoundedCornerShape(11.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
        ),
    ) {
        Icon(
            imageVector = QwenIcons.messageSquare,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.home_continue))
    }
}

@Composable
private fun NewChatButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 38.dp),
        shape = RoundedCornerShape(11.dp),
    ) {
        Icon(
            imageVector = QwenIcons.plus,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.home_new_chat))
    }
}

@Composable
private fun HomeCompactBar(
    avatarFile: File?,
    serverAvatarFile: File?,
    useServerAvatar: Boolean,
    userName: String,
    subtitle: String,
    onProfile: () -> Unit,
    onSearch: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .heightIn(min = 52.dp)
                    .padding(horizontal = LocalPagePadding.current),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.tab_home),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                UserAvatar(
                    file = avatarFile,
                    serverFile = serverAvatarFile,
                    useServerAvatar = useServerAvatar,
                    name = userName,
                    size = 34.dp,
                    onClick = onProfile,
                )
            }
            QwenDivider()
        }
    }
}

@Composable
internal fun HomeConnectionCard(
    server: HomeServerUi,
    agent: HomeAgentUi,
    showServer: Boolean,
    showAgent: Boolean,
    hasAgents: Boolean,
    onSwitchServer: () -> Unit,
    onRefreshLink: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onContinue: () -> Unit,
    onNewChat: () -> Unit,
    onSwitchAgent: () -> Unit,
) {
    val shape = RoundedCornerShape(LocalCardRadius.current)
    val surface = MaterialTheme.colorScheme.surface

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        if (agent.backgroundFile != null) {
            AgentBackgroundImage(
                file = agent.backgroundFile,
                frame = agent.backgroundFrame,
                opacity = agent.opacity,
                blurDp = agent.blurDp,
                modifier = Modifier.matchParentSize(),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            if (showServer) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = QwenIcons.server,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = server.name.ifBlank { server.address },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.width(7.dp))
                            val statusLabel = when {
                                !server.connected -> stringResource(R.string.home_disconnected)
                                server.link == ServerLinkState.ONLINE ->
                                    stringResource(R.string.home_connected)
                                server.link == ServerLinkState.OFFLINE ->
                                    stringResource(R.string.home_connect_failed)
                                else -> stringResource(R.string.home_connecting)
                            }
                            StatusPill(
                                label = statusLabel,
                                active = server.link == ServerLinkState.ONLINE,
                                error = server.connected && server.link == ServerLinkState.OFFLINE,
                            )
                            if (server.connected && server.link == ServerLinkState.OFFLINE) {
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .combinedClickable(
                                            onClick = onRefreshLink,
                                            onLongClick = onOpenDiagnostics,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = QwenIcons.refresh,
                                        contentDescription = stringResource(
                                            R.string.home_refresh_link_description,
                                        ),
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.secondary,
                                    )
                                }
                            }
                        }
                        val addressLabel = server.addressAlias?.takeIf { it.isNotBlank() }
                            ?: server.address
                        if (addressLabel.isNotBlank() && addressLabel != server.name) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = addressLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                server.addressType?.let { type ->
                                    Spacer(Modifier.width(6.dp))
                                    QwenTag(
                                        text = stringResource(
                                            if (type == io.qwenpaw.node.data.local.AddressType.DIRECT) {
                                                R.string.address_type_direct
                                            } else {
                                                R.string.address_type_ssh
                                            },
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    QwenTextAction(
                        label = stringResource(R.string.home_switch),
                        onClick = onSwitchServer,
                    )
                }
            }
            if (showServer && showAgent) {
                Spacer(Modifier.height(10.dp))
                QwenDivider()
                Spacer(Modifier.height(10.dp))
            }
            if (showAgent) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AgentAvatar(file = agent.avatarFile, size = 46.dp)
                Spacer(Modifier.width(11.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = agent.name.ifBlank { agent.id },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(7.dp))
                    }
                    if (agent.role.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = agent.role,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val pills = buildList {
                        if (agent.approvalLabel.isNotBlank()) add(agent.approvalLabel)
                        if (agent.model.isNotBlank()) add(agent.model)
                        if (agent.thinkingLabel.isNotBlank()) add(agent.thinkingLabel)
                    }
                    if (pills.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            pills.forEach { AgentTag(it) }
                        }
                    }
                }
                if (hasAgents) {
                    QwenTextAction(
                        label = stringResource(R.string.home_switch),
                        onClick = onSwitchAgent,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            // 1.6 倍字号下两个半宽按钮放不下「继续对话」，会折成两行；
            // 此时改为纵向铺满，宁可多占一行高度也不让按钮内部断字。
            if (LocalUiScale.current >= 1.3f) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ContinueChatButton(onContinue, Modifier.fillMaxWidth())
                    NewChatButton(onNewChat, Modifier.fillMaxWidth())
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ContinueChatButton(onContinue, Modifier.weight(1f))
                    NewChatButton(onNewChat, Modifier.weight(1f))
                }
            }
            }
            if (showServer &&
                (!server.version.isNullOrBlank() || !server.pluginVersion.isNullOrBlank())
            ) {
                Spacer(Modifier.height(10.dp))
                QwenDivider()
                Spacer(Modifier.height(7.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    if (!server.version.isNullOrBlank()) {
                        Text(
                            text = stringResource(R.string.home_server_version, server.version),
                            style = MaterialTheme.typography.labelSmall,
                            color = QwenTokens.caption(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (!server.version.isNullOrBlank() && !server.pluginVersion.isNullOrBlank()) {
                        Spacer(Modifier.width(8.dp))
                    }
                    if (!server.pluginVersion.isNullOrBlank()) {
                        Text(
                            text = stringResource(
                                R.string.home_plugin_version,
                                server.pluginVersion,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = QwenTokens.caption(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomePendingSection(
    items: List<HomePendingUi>,
    onOpen: (HomePendingKind) -> Unit,
) {
    val total = items.sumOf { it.count }
    QwenSectionHeader(stringResource(R.string.home_pending)) {
        Text(
            text = stringResource(R.string.home_count_items, total),
            style = MaterialTheme.typography.labelSmall,
            color = QwenTokens.caption(),
        )
    }
    QwenCard {
        items.forEachIndexed { index, item ->
            QwenListRow(
                title = item.title,
                subtitle = item.subtitle,
                icon = if (item.kind == HomePendingKind.APPROVALS) {
                    QwenIcons.shieldCheck
                } else {
                    QwenIcons.messageSquare
                },
                onClick = { onOpen(item.kind) },
            ) {
                if (item.count > 0) {
                    CountPill(item.count)
                    Spacer(Modifier.width(4.dp))
                }
                Icon(
                    imageVector = QwenIcons.chevronRight,
                    contentDescription = null,
                    tint = QwenTokens.caption(),
                    modifier = Modifier.size(16.dp),
                )
            }
            if (index < items.lastIndex) {
                QwenDivider()
            }
        }
    }
}

@Composable
private fun HomeRecentSection(
    chats: List<HomeChatUi>,
    onOpenChat: (String) -> Unit,
    onOpenAll: () -> Unit,
) {
    QwenSectionHeader(stringResource(R.string.home_recent)) {
        QwenTextAction(
            label = stringResource(R.string.home_all),
            onClick = onOpenAll,
        )
    }
    QwenCard {
        if (chats.isEmpty()) {
            QwenEmptyState(stringResource(R.string.home_empty_chats))
        } else {
            chats.forEachIndexed { index, chat ->
                QwenListRow(
                    title = chat.title,
                    subtitle = chat.preview,
                    icon = QwenIcons.messageSquare,
                    onClick = { onOpenChat(chat.id) },
                ) {
                    Text(
                        text = chat.time,
                        style = MaterialTheme.typography.labelSmall,
                        color = QwenTokens.caption(),
                    )
                }
                if (index < chats.lastIndex) {
                    QwenDivider()
                }
            }
        }
    }
}

@Composable
private fun HomeQuickSection(
    groups: List<HomeQuickGroupUi>,
    onEntry: (String) -> Unit,
    onManage: (() -> Unit)?,
) {
    QwenSectionHeader(stringResource(R.string.home_quick)) {
        if (onManage != null) {
            QwenTextAction(
                label = stringResource(R.string.home_manage),
                onClick = onManage,
            )
        }
    }
    if (groups.isEmpty() || groups.all { it.entries.isEmpty() }) {
        QwenCard {
            QwenEmptyState(stringResource(R.string.home_empty_quick))
        }
        return
    }
    groups.forEach { group ->
        QwenCard {
            Column(modifier = Modifier.padding(QwenTokens.cardPadding)) {
                if (group.name.isNotBlank()) {
                    Text(
                        text = group.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = QwenTokens.caption(),
                    )
                    Spacer(Modifier.height(6.dp))
                }
                group.entries.chunked(4).forEach { rowEntries ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        rowEntries.forEach { entry ->
                            QuickEntry(
                                entry = entry,
                                modifier = Modifier.weight(1f),
                                onClick = { onEntry(entry.id) },
                            )
                        }
                        repeat(4 - rowEntries.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun QuickEntry(
    entry: HomeQuickUi,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = entry.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = entry.label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HomeSearchButton(onClick: () -> Unit, size: Dp = 46.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = QwenIcons.search,
            contentDescription = stringResource(R.string.search_global_title),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(if (size > 40.dp) 22.dp else 19.dp),
        )
    }
}

@Composable
private fun UserAvatar(
    file: File?,
    serverFile: File?,
    useServerAvatar: Boolean,
    name: String,
    size: Dp,
    onClick: () -> Unit,
) {
    val source = io.qwenpaw.node.ui.chat.resolveUserAvatar(
        hasLocal = file != null,
        serverEnabled = useServerAvatar,
        hasServerImage = serverFile != null,
    )
    var serverFailed by remember(serverFile) { mutableStateOf(false) }
    val renderFile = io.qwenpaw.node.ui.chat.chooseAvatarFile(
        source = source,
        local = file,
        server = serverFile,
        serverFailed = serverFailed,
    )
    var failed by remember(renderFile) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (renderFile != null && !failed) {
            AsyncImage(
                model = renderFile,
                contentDescription = stringResource(R.string.home_profile),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onSuccess = { failed = false },
                onError = {
                    failed = true
                    if (source == io.qwenpaw.node.ui.chat.UserAvatarSource.SERVER) {
                        serverFailed = true
                    }
                },
            )
        } else {
            Text(
                text = name.trim().take(1).ifBlank { "Q" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun AgentAvatar(file: File?, size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (file != null) {
            AsyncImage(
                model = file,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Image(
                painter = painterResource(R.drawable.agent_default),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun StatusPill(label: String, active: Boolean, error: Boolean = false) {
    val background = when {
        error -> MaterialTheme.colorScheme.errorContainer
        active -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val textColor = when {
        error -> MaterialTheme.colorScheme.onErrorContainer
        active -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(background)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = textColor,
        )
    }
}

@Composable
private fun CountPill(count: Int) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 7.dp, vertical = 1.dp),
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.secondary,
        )
    }
}

@Composable
private fun AgentTag(label: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
