package io.qwenpaw.node.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import io.qwenpaw.node.R
import io.qwenpaw.node.data.local.InstanceConfig
import io.qwenpaw.node.ui.AppState
import io.qwenpaw.node.ui.AppViewModel
import io.qwenpaw.node.ui.agents.AgentPresentationStore
import io.qwenpaw.node.ui.agents.AgentsUiState
import io.qwenpaw.node.ui.chat.ChatUiState
import io.qwenpaw.node.ui.chat.ChatViewModel
import io.qwenpaw.node.ui.chat.timeLabel
import io.qwenpaw.node.ui.console.ConsoleAgentOption
import io.qwenpaw.node.ui.console.ConsoleCatalog
import io.qwenpaw.node.ui.console.ConsoleEntryId
import io.qwenpaw.node.ui.theme.QwenIcons
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun HomeRoute(
    activeInstance: InstanceConfig?,
    appState: AppState,
    chatState: ChatUiState,
    agentsState: AgentsUiState,
    inboxUnread: Int,
    lastChatId: String?,
    preferences: HomePreferences,
    presentationStore: AgentPresentationStore,
    darkTheme: Boolean,
    userAvatarFile: File?,
    viewModel: AppViewModel,
    chatVm: ChatViewModel,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenChats: () -> Unit,
    onNewChat: () -> Unit,
    onOpenAgentConfig: () -> Unit,
    onOpenHomeSettings: () -> Unit,
    onQuickEntry: (String) -> Unit,
) {
    LaunchedEffect(activeInstance?.id, activeInstance?.agentId) {
        activeInstance?.agentId?.let(viewModel.agents::setCurrentAgent)
        viewModel.agents.refresh()
        viewModel.inbox.refresh()
        chatVm.refreshChats()
    }

    val currentAgentId = activeInstance?.agentId ?: agentsState.currentAgentId
    val currentAgent = agentsState.rows.firstOrNull { it.agent.id == currentAgentId }?.agent
    val homeAgents = agentsState.rows
        .filter { it.agent.enabled }
        .map { ConsoleAgentOption(id = it.agent.id, name = it.agent.name.ifBlank { it.agent.id }) }
    val agentAvatarFile = remember(currentAgentId) {
        presentationStore.avatar(currentAgentId.orEmpty())
    }
    val agentBackgroundFile = remember(currentAgentId, darkTheme) {
        presentationStore.background(currentAgentId.orEmpty(), darkTheme)
    }
    val presentation = remember(currentAgentId) {
        presentationStore.get(currentAgentId.orEmpty())
    }
    val pluginVersion = (appState.bridgeStatus as? io.qwenpaw.node.data.plugin.BridgeStatus.Ready)
        ?.info?.pluginVersion
    val approvalLabel = when (chatState.approvalLevel?.uppercase()) {
        "STRICT" -> stringResource(R.string.chattop_approval_strict)
        "SMART" -> stringResource(R.string.chattop_approval_smart)
        "JEV" -> stringResource(R.string.chattop_approval_jev)
        "AUTO" -> stringResource(R.string.chattop_approval_auto)
        "OFF" -> stringResource(R.string.chattop_approval_off)
        else -> ""
    }
    val hiddenQuick = preferences.hiddenQuickIds
    val quickGroups = preferences.quickGroups.map { group ->
        HomeQuickGroupUi(
            id = group.id,
            name = group.name.ifBlank { stringResource(R.string.home_default_group) },
            entries = group.entryIds
                .filterNot { it in hiddenQuick }
                .mapNotNull { entryId -> quickEntryUi(entryId) },
        )
    }
    val presetHitokoto = stringResource(R.string.home_hitokoto_preset_text)
    var remoteHitokoto by remember(preferences.hitokotoUrl, preferences.hitokotoSource) {
        mutableStateOf<String?>(null)
    }
    // 来源与地址一起作为请求键：切到预置要清掉旧结果，切回远程要重新请求。
    LaunchedEffect(preferences.hitokotoUrl, preferences.hitokotoSource) {
        remoteHitokoto = if (preferences.hitokotoSource == HitokotoSource.REMOTE) {
            withContext(Dispatchers.IO) { fetchHitokoto(preferences.hitokotoUrl) }
        } else {
            null
        }
    }
    val hitokoto = if (preferences.subtitleMode == HomeSubtitleMode.HITOKOTO) {
        if (preferences.hitokotoSource == HitokotoSource.PRESET) {
            presetHitokoto
        } else {
            remoteHitokoto ?: presetHitokoto
        }
    } else {
        null
    }
    val serverAddress = viewModel.activeBaseUrl().orEmpty()
        .removePrefix("https://")
        .removePrefix("http://")
        .trimEnd('/')
    HomeScreen(
        state = HomeUiState(
            preferences = preferences,
            server = HomeServerUi(
                name = activeInstance?.name?.ifBlank { chatState.boundServerName }
                    ?: chatState.boundServerName,
                address = serverAddress,
                version = activeInstance?.serverVersion,
                pluginVersion = pluginVersion,
                connected = appState.connected,
            ),
            agent = HomeAgentUi(
                id = currentAgentId.orEmpty(),
                name = currentAgent?.name?.ifBlank { chatState.agentName } ?: chatState.agentName,
                role = if (currentAgent == null ||
                    currentAgent.id == "default" ||
                    currentAgent.name.equals("Default", ignoreCase = true)
                ) {
                    stringResource(R.string.home_default_agent_role)
                } else {
                    plainSummary(currentAgent.description, 40)
                },
                model = chatState.currentModelLabel ?: currentAgent?.activeModel?.model.orEmpty(),
                approvalLabel = approvalLabel,
                thinkingLabel = "",
                avatarFile = agentAvatarFile,
                backgroundFile = agentBackgroundFile,
                brightness = presentation.brightness,
                blurDp = presentation.blurDp,
            ),
            agents = homeAgents,
            pending = buildList {
                val approvals = chatState.pendingApprovals.size
                if (approvals > 0) {
                    add(
                        HomePendingUi(
                            kind = HomePendingKind.APPROVALS,
                            title = stringResource(R.string.home_pending_approvals, approvals),
                            subtitle = stringResource(R.string.home_pending_approvals_sub),
                            count = approvals,
                        ),
                    )
                }
                if (inboxUnread > 0) {
                    add(
                        HomePendingUi(
                            kind = HomePendingKind.INBOX,
                            title = stringResource(R.string.home_pending_inbox),
                            subtitle = stringResource(R.string.home_pending_inbox_sub, inboxUnread),
                            count = inboxUnread,
                        ),
                    )
                }
            },
            recentChats = chatState.chats.take(3).map { chat ->
                HomeChatUi(
                    id = chat.id,
                    title = chat.name.ifBlank { stringResource(R.string.main_default_chat_name) },
                    preview = chatState.previews[chat.id].orEmpty(),
                    time = timeLabel(chat),
                )
            },
            quickGroups = quickGroups,
            userAvatarFile = userAvatarFile,
            userName = appState.userName,
            hitokoto = hitokoto,
        ),
        actions = HomeActions(
            onProfile = onOpenProfile,
            onSwitchServer = onOpenSettings,
            onOpenPending = {
                viewModel.inbox.refresh()
                onQuickEntry(QuickEntryIds.INBOX)
            },
            onOpenChat = onOpenChat,
            onOpenChats = onOpenChats,
            onNewChat = onNewChat,
            onContinueChat = {
                val chatId = chatState.currentChatId ?: lastChatId
                if (chatId != null) onOpenChat(chatId) else onNewChat()
            },
            onOpenAgentConfig = onOpenAgentConfig,
            onSwitchAgent = viewModel.agents::useAsCurrent,
            onQuickEntry = onQuickEntry,
            onManageQuick = onOpenHomeSettings,
        ),
    )
}

private fun fetchHitokoto(urlText: String): String? {
    if (urlText.isBlank()) return null
    return runCatching {
        val connection = (URL(urlText).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5_000
            readTimeout = 5_000
            requestMethod = "GET"
        }
        try {
            if (connection.responseCode !in 200..299) return null
            val body = connection.inputStream.bufferedReader().use { reader ->
                val buffer = CharArray(8_192)
                val builder = StringBuilder()
                var total = 0
                while (true) {
                    val read = reader.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > 64 * 1024) break
                    builder.append(buffer, 0, read)
                }
                builder.toString()
            }
            org.json.JSONObject(body).optString("hitokoto").takeIf { it.isNotBlank() }
        } finally {
            connection.disconnect()
        }
    }.getOrNull()
}

private fun plainSummary(raw: String, limit: Int = 72): String {
    val cleaned = raw
        .replace(Regex("[*_`#>|\\[\\]]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
    return if (cleaned.length <= limit) cleaned else cleaned.take(limit).trimEnd() + "…"
}

@Composable
private fun quickEntryUi(entryId: String): HomeQuickUi? = when (entryId) {
    QuickEntryIds.NEW_CHAT -> HomeQuickUi(
        id = entryId,
        label = stringResource(R.string.home_new_chat),
        icon = QwenIcons.plus,
    )
    QuickEntryIds.TERMINAL -> HomeQuickUi(
        id = entryId,
        label = stringResource(R.string.tab_terminal),
        icon = QwenIcons.terminal,
    )
    QuickEntryIds.WORKSPACE -> HomeQuickUi(
        id = entryId,
        label = stringResource(R.string.settings_nav_workspace),
        icon = QwenIcons.folder,
    )
    QuickEntryIds.INBOX -> HomeQuickUi(
        id = entryId,
        label = stringResource(R.string.tab_inbox),
        icon = QwenIcons.mailCheck,
    )
    QuickEntryIds.SETTINGS -> HomeQuickUi(
        id = entryId,
        label = stringResource(R.string.home_settings_entry_settings),
        icon = QwenIcons.settings,
    )
    else -> {
        val name = entryId.removePrefix("console:")
        val consoleId = ConsoleEntryId.entries.firstOrNull { it.name == name } ?: return null
        val entry = ConsoleCatalog.scopes
            .flatMap { it.entries }
            .firstOrNull { it.id == consoleId }
            ?: return null
        HomeQuickUi(
            id = entryId,
            label = stringResource(entry.titleRes),
            icon = quickEntryIcon(consoleId),
        )
    }
}

private fun quickEntryIcon(id: ConsoleEntryId): androidx.compose.ui.graphics.vector.ImageVector =
    when (id) {
        ConsoleEntryId.RUNNING_CONFIG -> QwenIcons.settings
        ConsoleEntryId.TOOLS -> QwenIcons.wrench
        ConsoleEntryId.SKILLS -> QwenIcons.sparkles
        ConsoleEntryId.MCP -> QwenIcons.blocks
        ConsoleEntryId.ACP -> QwenIcons.workflow
        ConsoleEntryId.CHANNELS -> QwenIcons.messageSquare
        ConsoleEntryId.IMPORT -> QwenIcons.download
        ConsoleEntryId.WORKSPACE -> QwenIcons.folder
        ConsoleEntryId.GIT -> QwenIcons.code
        ConsoleEntryId.CHECKPOINT -> QwenIcons.clock
        ConsoleEntryId.CRON -> QwenIcons.calendarClock
        ConsoleEntryId.AGENTS -> QwenIcons.users
        ConsoleEntryId.MODELS -> QwenIcons.zap
        ConsoleEntryId.LOCAL_MODELS -> QwenIcons.server
        ConsoleEntryId.SKILL_POOL -> QwenIcons.library
        ConsoleEntryId.SECURITY -> QwenIcons.shieldCheck
        ConsoleEntryId.ACL -> QwenIcons.users
        ConsoleEntryId.ENVIRONMENTS -> QwenIcons.fileCode
        ConsoleEntryId.OFFLOAD -> QwenIcons.archive
        ConsoleEntryId.TOKEN_USAGE -> QwenIcons.barChart
        ConsoleEntryId.BACKUP -> QwenIcons.archive
        ConsoleEntryId.TERMINAL -> QwenIcons.terminal
        ConsoleEntryId.BROWSER -> QwenIcons.globe
        ConsoleEntryId.MARKET -> QwenIcons.packageIcon
        ConsoleEntryId.APP_CENTER -> QwenIcons.blocks
    }
