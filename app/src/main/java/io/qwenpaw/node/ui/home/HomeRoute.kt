package io.qwenpaw.node.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import io.qwenpaw.node.R
import io.qwenpaw.node.avatar.AgentBackgroundFrame
import io.qwenpaw.node.data.local.InstanceConfig
import io.qwenpaw.node.ui.AppState
import io.qwenpaw.node.ui.AppViewModel
import io.qwenpaw.node.ui.agents.AgentPresentationStore
import io.qwenpaw.node.ui.agents.AgentsUiState
import io.qwenpaw.node.ui.agents.pureAgentDescription
import io.qwenpaw.node.ui.chat.ChatUiState
import io.qwenpaw.node.ui.chat.ChatViewModel
import io.qwenpaw.node.ui.chat.timeLabel
import io.qwenpaw.node.ui.console.ConsoleAgentOption
import io.qwenpaw.node.ui.console.ConsoleCatalog
import io.qwenpaw.node.ui.console.ConsoleEntryId
import io.qwenpaw.node.ui.localplugin.LocalPluginQuickEntries
import io.qwenpaw.node.ui.localplugin.PluginQuickEntry
import io.qwenpaw.node.ui.theme.QwenIcons
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
    subtitles: List<String>,
    presentationStore: AgentPresentationStore,
    darkTheme: Boolean,
    avatarVersion: Long,
    defaultAgentAvatarFile: File?,
    userAvatarFile: File?,
    serverUserAvatar: File?,
    viewModel: AppViewModel,
    chatVm: ChatViewModel,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenChats: () -> Unit,
    onNewChat: () -> Unit,
    onOpenAgentConfig: () -> Unit,
    onOpenHomeSettings: () -> Unit,
    onOpenDiagnostics: () -> Unit = {},
    onQuickEntry: (String) -> Unit,
) {
    LaunchedEffect(activeInstance?.id, activeInstance?.agentId) {
        activeInstance?.agentId?.let(viewModel.agents::setCurrentAgent)
        viewModel.agents.refresh()
        viewModel.inbox.refresh()
        chatVm.refreshChats()
    }
    // 首页停留期间按真实探测更新服务器状态；离开首页后这个组合会被释放。
    LaunchedEffect(activeInstance?.id) {
        while (true) {
            viewModel.refreshServerLink()
            delay(30_000)
        }
    }

    val currentAgentId = activeInstance?.agentId ?: agentsState.currentAgentId
    val currentAgent = agentsState.rows.firstOrNull { it.agent.id == currentAgentId }?.agent
    val homeAgents = agentsState.rows
        .filter { it.agent.enabled && it.agent.availableInChat }
        .map { ConsoleAgentOption(id = it.agent.id, name = it.agent.name.ifBlank { it.agent.id }) }
    val instanceId = activeInstance?.id.orEmpty()
    val agentAvatarFile = remember(currentAgentId, instanceId, avatarVersion, defaultAgentAvatarFile) {
        presentationStore.avatar(instanceId, currentAgentId.orEmpty()) ?: defaultAgentAvatarFile
    }
    val presentationVersion by presentationStore.version.collectAsState()
    val agentBackground = remember(currentAgentId, instanceId, darkTheme, presentationVersion) {
        presentationStore.backgroundSelection(instanceId, currentAgentId.orEmpty(), darkTheme)
    }
    val agentBackgroundFile = agentBackground?.file
    val presentation = remember(currentAgentId, instanceId, presentationVersion) {
        presentationStore.get(instanceId, currentAgentId.orEmpty())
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
    val sessionToken = HomeTextSession.token
    val presets = subtitles
    val presetHitokoto = HomeTextSession.pick(presets)
    val remoteUrl = preferences.hitokotoUrl
    var remoteHitokoto by remember(sessionToken, remoteUrl, preferences.hitokotoSource) {
        mutableStateOf(HomeTextSession.cachedRemote(remoteUrl))
    }
    // 只在本轮应用会话里请求一次；切 tab 或回首页不会重复请求。
    LaunchedEffect(sessionToken, remoteUrl, preferences.hitokotoSource) {
        if (preferences.hitokotoSource != HitokotoSource.REMOTE) return@LaunchedEffect
        val cached = HomeTextSession.cachedRemote(remoteUrl)
        if (cached != null) {
            remoteHitokoto = cached
            return@LaunchedEffect
        }
        val fetched = withContext(Dispatchers.IO) { fetchHitokoto(remoteUrl) }
        HomeTextSession.putRemote(remoteUrl, fetched)
        remoteHitokoto = fetched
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
    val activeAddress = viewModel.activeAddressEntry()
    val orderedChats = chatState.chats
        .filterNot { it.archived }
        .sortedByDescending { chatTimeKey(it) }
    val defaultChatName = stringResource(R.string.main_default_chat_name)
    fun homeChat(chat: io.qwenpaw.node.data.model.ChatSpecDto) = HomeChatUi(
        id = chat.id,
        title = chat.name.ifBlank { defaultChatName },
        preview = chatState.previews[chat.id].orEmpty(),
        time = timeLabel(chat),
    )
    val recentChats = orderedChats.take(3).map(::homeChat)
    val localChat = lastChatId?.let { id -> orderedChats.firstOrNull { it.id == id } }
    val continueChoices = orderedChats.map(::homeChat)
    val agentDescription = agentsState.descriptions[currentAgentId]
        ?: currentAgent?.description?.let(::pureAgentDescription).orEmpty()
    HomeScreen(
        state = HomeUiState(
            preferences = preferences,
            server = HomeServerUi(
                name = activeInstance?.name?.ifBlank { chatState.boundServerName }
                    ?: chatState.boundServerName,
                address = serverAddress,
                addressAlias = activeAddress?.alias?.takeIf { it.isNotBlank() },
                addressType = activeAddress?.type,
                version = activeInstance?.serverVersion,
                pluginVersion = pluginVersion,
                connected = appState.connected,
                link = appState.serverLink,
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
                    plainSummary(agentDescription, 40)
                },
                model = homeAgentModelLabel(chatState.currentModelLabel, currentAgent?.activeModel?.model),
                approvalLabel = approvalLabel,
                thinkingLabel = "",
                avatarFile = agentAvatarFile,
                backgroundFile = agentBackgroundFile,
                backgroundFrame = agentBackground?.frame ?: AgentBackgroundFrame.DEFAULT,
                opacity = presentation.opacity,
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
            recentChats = recentChats,
            continueGlobal = recentChats.firstOrNull(),
            continueLocal = localChat?.let(::homeChat),
            continueChoices = continueChoices,
            quickGroups = quickGroups,
            userAvatarFile = userAvatarFile,
            serverUserAvatar = serverUserAvatar,
            useServerAvatar = appState.useServerAvatar,
            userName = appState.userName,
            hitokoto = hitokoto,
            subtitlePresets = presets,
        ),
        actions = HomeActions(
            onProfile = onOpenProfile,
            onSearch = onOpenSearch,
            onSwitchServer = onOpenSettings,
            onRefreshLink = viewModel::refreshServerLink,
            onOpenDiagnostics = onOpenDiagnostics,
            onOpenPending = {
                viewModel.inbox.refresh()
                onQuickEntry(QuickEntryIds.INBOX)
            },
            onOpenChat = onOpenChat,
            onOpenChats = onOpenChats,
            onNewChat = onNewChat,
            onOpenAgentConfig = onOpenAgentConfig,
            onSwitchAgent = viewModel.agents::useAsCurrent,
            onQuickEntry = onQuickEntry,
            onManageQuick = onOpenHomeSettings,
        ),
    )
}

/** 对话排序键：优先更新时间；缺失时退回最近完成与创建时间。 */
private fun chatTimeKey(chat: io.qwenpaw.node.data.model.ChatSpecDto): String =
    chat.updatedAt ?: chat.lastFinishedAt ?: chat.createdAt ?: ""

/**
 * 卡片上的主模型胶囊文案。
 *
 * [modelLabel] 是服务端返回的「有效模型」显示名：智能体跟随全局模型时，
 * 它本身就是全局默认模型的名称，因此这里不需要再区分来源。
 */
internal fun homeAgentModelLabel(modelLabel: String?, fallbackModelId: String?): String =
    modelLabel?.takeIf { it.isNotBlank() } ?: fallbackModelId.orEmpty()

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
        if (PluginQuickEntry.parse(entryId) != null) {
            val pluginEntry = LocalPluginQuickEntries.current.firstOrNull { it.entryId == entryId }
                ?: return null
            return HomeQuickUi(
                id = entryId,
                label = pluginEntry.label,
                icon = QwenIcons.blocks,
            )
        }
        val name = entryId.removePrefix("console:")
        val consoleId = ConsoleEntryId.entries.firstOrNull { it.name == name } ?: return null
        val entry = ConsoleCatalog.allEntries.firstOrNull { it.id == consoleId } ?: return null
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
        ConsoleEntryId.HEARTBEAT -> QwenIcons.clock
        ConsoleEntryId.AGENTS -> QwenIcons.users
        ConsoleEntryId.MODELS -> QwenIcons.zap
        ConsoleEntryId.LOCAL_MODELS -> QwenIcons.server
        ConsoleEntryId.SKILL_POOL -> QwenIcons.library
        ConsoleEntryId.SECURITY -> QwenIcons.shieldCheck
        ConsoleEntryId.ENVIRONMENTS -> QwenIcons.fileCode
        ConsoleEntryId.OFFLOAD -> QwenIcons.archive
        ConsoleEntryId.TOKEN_USAGE -> QwenIcons.barChart
        ConsoleEntryId.BACKUP -> QwenIcons.archive
        ConsoleEntryId.DEBUG -> QwenIcons.receiptText
        ConsoleEntryId.VOICE -> QwenIcons.mic
        ConsoleEntryId.TERMINAL -> QwenIcons.terminal
        ConsoleEntryId.EXTENSIONS -> QwenIcons.blocks
        ConsoleEntryId.LOCAL_PLUGINS -> QwenIcons.blocks
        ConsoleEntryId.MARKET -> QwenIcons.packageIcon
        ConsoleEntryId.APP_CENTER -> QwenIcons.blocks
    }
