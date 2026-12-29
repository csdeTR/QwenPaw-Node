package io.qwenpaw.node

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import io.qwenpaw.node.R
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.ui.AppVisibility
import io.qwenpaw.node.ui.AppViewModel
import io.qwenpaw.node.ui.chat.ChatListScreen
import io.qwenpaw.node.ui.chat.ChatScreen
import io.qwenpaw.node.ui.chat.ChatUiState
import io.qwenpaw.node.ui.chat.LocalChatWebViewEnabled
import io.qwenpaw.node.ui.chat.LocalMermaidRenderer
import io.qwenpaw.node.ui.chat.SearchScreen
import io.qwenpaw.node.localplugin.registry.PluginPageRef
import io.qwenpaw.node.localplugin.runtime.PluginPayload
import io.qwenpaw.node.localplugin.model.Placement
import io.qwenpaw.node.ui.localplugin.LocalPluginQuickEntries
import io.qwenpaw.node.ui.localplugin.LocalPluginSendHost
import io.qwenpaw.node.ui.localplugin.PluginQuickEntry
import io.qwenpaw.node.ui.localplugin.PluginSendHost
import io.qwenpaw.node.ui.chat.timeLabel
import io.qwenpaw.node.ui.navigation.AppNavHost
import io.qwenpaw.node.ui.navigation.AppNavigator
import io.qwenpaw.node.ui.navigation.AppPage
import io.qwenpaw.node.ui.navigation.AppPageRoutes
import io.qwenpaw.node.ui.navigation.AppRoutes
import io.qwenpaw.node.ui.navigation.PageOverlay
import io.qwenpaw.node.ui.navigation.SettingsOpen
import io.qwenpaw.node.ui.navigation.TabHistory
import androidx.navigation.compose.currentBackStackEntryAsState
import io.qwenpaw.node.ui.home.HomeActions
import io.qwenpaw.node.ui.home.HomePreferencesStore
import io.qwenpaw.node.ui.home.HomeRoute
import io.qwenpaw.node.ui.home.HomeSubtitlesStore
import io.qwenpaw.node.ui.home.HomeSettingsScreen
import io.qwenpaw.node.ui.home.QuickEntryIds

import io.qwenpaw.node.ui.i18n.AppLocale
import io.qwenpaw.node.ui.i18n.LanguageGateScreen
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.settings.AgentPickerDialog
import io.qwenpaw.node.ui.settings.ConnectScreen
import io.qwenpaw.node.ui.settings.SettingsScreen
import io.qwenpaw.node.ui.settings.toSettingsPage
import io.qwenpaw.node.ui.shell.AppTab
import io.qwenpaw.node.ui.shell.AppTabBar
import io.qwenpaw.node.ui.shell.AppTabConfig
import io.qwenpaw.node.ui.shell.AppTabPreferences
import io.qwenpaw.node.ui.shell.TabSlot
import io.qwenpaw.node.ui.console.ConsoleAgentOption
import io.qwenpaw.node.ui.console.ConsoleEntryId
import io.qwenpaw.node.ui.console.ConsolePage
import io.qwenpaw.node.ui.console.ConsoleRoute
import io.qwenpaw.node.ui.console.ConsoleRouteCallbacks
import io.qwenpaw.node.ui.console.ConsoleScopeId
import io.qwenpaw.node.ui.theme.QwenIcons
import io.qwenpaw.node.ui.theme.QwenPawTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onStart() {
        val enteringForeground = AppVisibility.visibleCount == 0
        super.onStart()
        AppVisibility.onStart()
        if (enteringForeground) {
            io.qwenpaw.node.ui.home.HomeTextSession.beginSession()
        }
    }

    override fun onStop() {
        AppVisibility.onStop()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 进程可能从旧语言启动，Activity 重建时这里刷新一次，存活的 ViewModel 才能取到新语言。
        Texts.install(this)
        handleTerminalIntent(intent)
        handleChatIntent(intent)
        // 先按持久化偏好定方向，避免首帧先横屏再转竖屏。
        applyLockPortrait(AppViewModel.readLockPortrait(this))
        val app = application as QwenPawApp
        setContent {
            val viewModel: AppViewModel = viewModel(
                factory = AppViewModel.factory(this, app),
            )
            val appState by viewModel.state.collectAsState()
            val gatewayTunnelState by app.tunnelGateway.state.collectAsState()
            (gatewayTunnelState as? io.qwenpaw.node.data.terminal.SshTunnelState.NeedHostKey)?.let { pending ->
                AlertDialog(
                    onDismissRequest = { app.tunnelGateway.stop() },
                    title = { Text(stringResource(R.string.tunnel_hostkey_title)) },
                    text = {
                        Text(
                            stringResource(
                                R.string.tunnel_hostkey_body,
                                pending.host,
                                pending.port,
                                pending.fingerprint,
                            ),
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = { app.tunnelGateway.confirmHostKey() }) {
                            Text(stringResource(R.string.tunnel_hostkey_confirm))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { app.tunnelGateway.stop() }) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    },
                )
            }
            if (gatewayTunnelState is io.qwenpaw.node.data.terminal.SshTunnelState.NeedSecurityConfirm) {
                io.qwenpaw.node.ui.settings.WildcardTunnelConfirmDialog(
                    onCancel = { app.tunnelGateway.stop() },
                    onConfirm = { app.tunnelGateway.acknowledgeWildcard() },
                )
            }
            // 用户在外观设置里切换「锁定竖屏」后立即生效。
            LaunchedEffect(appState.lockPortrait) {
                applyLockPortrait(appState.lockPortrait)
            }
            val instances by viewModel.instances.collectAsState()
            val activeId by viewModel.activeId.collectAsState()
            val chatVm = viewModel.chat()
            val chatState by chatVm.state.collectAsState()
            // MiSans 是运行时下载的；系统来源则按文件加载，两者都只在用户开启时生效。
            val misans by viewModel.miSansFamily.collectAsState()
            val systemMiSans by viewModel.systemMiSansFamily.collectAsState()
            val activeMiSans = when {
                !appState.useMiSans -> null
                appState.miSansSource == io.qwenpaw.node.font.MiSansSource.SYSTEM -> systemMiSans
                else -> misans
            }

            // 生成回复时按设置保持屏幕常亮。
            val view = androidx.compose.ui.platform.LocalView.current
            LaunchedEffect(chatState.running, appState.keepScreenOn) {
                view.keepScreenOn = appState.keepScreenOn && chatState.running
            }

            QwenPawTheme(
                mode = appState.themeMode,
                uiScale = appState.uiScale,
                chatScale = appState.chatScale,
                pagePadding = appState.pagePadding.dp,
                cardRadius = appState.cardRadius.dp,
                misans = activeMiSans,
            ) {
                if (appState.appLanguage == null) {
                    // 全新安装的首屏：先选语言，再进入连接或聊天流程。
                    LanguageGateScreen(
                        onConfirm = { tag ->
                            viewModel.setAppLanguage(tag)
                            Texts.install(this@MainActivity)
                            // 首屏选择后立刻按新偏好重建，attachBaseContext 会重新包装语言。
                            recreate()
                        },
                    )
                } else {
                    // 根 Surface 保证页面滑动时不会透出窗口底色；配色由主题统一提供。
                    androidx.compose.material3.Surface(
                        modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                        color = androidx.compose.material3.MaterialTheme.colorScheme.background,
                    ) {
                        androidx.compose.runtime.CompositionLocalProvider(
                            io.qwenpaw.node.ui.settings.LocalMiSansSource provides appState.miSansSource,
                            io.qwenpaw.node.ui.settings.LocalSetMiSansSource provides viewModel::setMiSansSource,
                        ) {
                            QwenPawNav(
                                appState = appState,
                                chatState = chatState,
                                instances = instances,
                                activeId = activeId,
                                viewModel = viewModel,
                                chatVm = chatVm,
                                app = app,
                            )
                        }
                    }
                }
            }

            // 通知权限（Android 13+），用于后台回复完成提示。
            // 语言未选定前不申请：系统弹窗会盖在语言选择页上。
            if (appState.appLanguage != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val launcher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { }
                LaunchedEffect(Unit) {
                    if (ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS,
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleTerminalIntent(intent)
        handleChatIntent(intent)
    }

    private fun handleTerminalIntent(intent: Intent?) {
        if (intent?.action != ACTION_OPEN_TERMINAL) return
        io.qwenpaw.node.notify.TerminalSessionNotifier.requestOpen()
        intent.action = null
    }

    private fun handleChatIntent(intent: Intent?) {
        if (intent?.action != ACTION_OPEN_CHAT) return
        val chatId = intent.getStringExtra(EXTRA_CHAT_ID)?.takeIf { it.isNotBlank() }
        if (chatId != null) {
            io.qwenpaw.node.notify.ChatOutputNotifier.requestOpen(chatId)
        }
        intent.action = null
        intent.removeExtra(EXTRA_CHAT_ID)
    }

    private fun applyLockPortrait(locked: Boolean) {
        requestedOrientation = if (locked) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    companion object {
        const val ACTION_OPEN_TERMINAL = "io.qwenpaw.node.action.OPEN_TERMINAL"
        const val ACTION_OPEN_CHAT = "io.qwenpaw.node.action.OPEN_CHAT"
        const val EXTRA_CHAT_ID = "chat_id"
    }
}

/** 配套插件的发布包地址；安装引导与 Harness 补装共用。 */
private const val BRIDGE_ZIP_URL =
    "https://github.com/csdeTR/QwenPaw-Node-Bridge/releases/latest/download/qwenpaw-node-bridge.zip"


@Composable
private fun QwenPawNav(
    appState: io.qwenpaw.node.ui.AppState,
    chatState: ChatUiState,
    instances: List<io.qwenpaw.node.data.local.InstanceConfig>,
    activeId: String?,
    viewModel: AppViewModel,
    chatVm: io.qwenpaw.node.ui.chat.ChatViewModel,
    app: QwenPawApp,
) {
    val context = LocalContext.current
    // 终端页离开时输入法可能仍挂在窗口上；用窗口 InsetsController 收起比
    // SoftwareKeyboardController 更可靠（后者依赖焦点节点，pop 时已经失效）。
    fun hideIme() {
        val window = (context as? android.app.Activity)?.window ?: return
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            .hide(androidx.core.view.WindowInsetsCompat.Type.ime())
    }
    val appTabPreferences = remember { AppTabPreferences(context) }
    var appTabs by remember { mutableStateOf(appTabPreferences.load()) }
    // 1.0 导航以 NavController 为唯一页面状态：一级 tab 根与二级页共用一个返回栈。
    val navController = androidx.navigation.compose.rememberNavController()
    var tabHistory by rememberSaveable(stateSaver = TabHistory.Saver) {
        mutableStateOf(TabHistory(listOf(TabSlot.Builtin(AppTab.HOME))))
    }
    val currentEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentEntry?.destination?.route
    val currentPage = AppPageRoutes.pageOfPattern(currentRoute)
    val routeArgs = currentEntry?.arguments
    val selectedTab = AppRoutes.tabOfRoute(
        currentRoute,
        routeArgs?.getString("pluginId"),
        routeArgs?.getString("pageId"),
    )?.takeIf { it in appTabs }
    // 编辑资料页的父级：从控制台「智能体配置」进入时返回那里，而不是无脑 pop。
    val agentProfileParent = remember { mutableStateOf<String?>(null) }
    val navigator = AppNavigator(
        navController = navController,
        tabs = { appTabs },
        history = { tabHistory },
        onHistoryChange = { tabHistory = it },
    )
    val pluginSnapshot by app.pluginRegistry.state.collectAsState()
    LaunchedEffect(pluginSnapshot) {
        val available = pluginSnapshot.pages
            .filter { it.placement == Placement.TAB }
            .map { "${it.pluginId}:${it.pageId}" }
            .toSet()
        val normalized = AppTabConfig.normalize(appTabs, available)
        if (normalized != appTabs) {
            appTabs = normalized
            appTabPreferences.save(normalized)
        }
    }
    val pluginQuickEntries = remember(pluginSnapshot) {
        pluginSnapshot.pages
            .filter { it.placement == Placement.HOME }
            .distinctBy { it.pluginId to it.pageId }
            .map { page ->
                PluginQuickEntry(
                    pluginId = page.pluginId,
                    pageId = page.pageId,
                    label = if (page.pluginName == page.title) page.pluginName else "${page.pluginName} - ${page.title}",
                )
            }
    }
    // 「发送到插件」只投递意图，由这里统一消费并打开目标页，避免聊天组件依赖导航器。
    var pendingPluginPage by remember { mutableStateOf<Pair<String, String>?>(null) }
    val pluginSendHost = remember(app) {
        object : PluginSendHost {
            @Composable
            override fun codeTargets(language: String): List<PluginPageRef> {
                val snapshot by app.pluginRegistry.state.collectAsState()
                return remember(snapshot, language) {
                    if (language.isBlank()) emptyList() else app.pluginRegistry.matchCode(language)
                }
            }

            @Composable
            override fun attachmentTargets(mime: String): List<PluginPageRef> {
                val snapshot by app.pluginRegistry.state.collectAsState()
                return remember(snapshot, mime) {
                    if (mime.isBlank()) emptyList() else app.pluginRegistry.matchMime(mime)
                }
            }

            override fun send(target: PluginPageRef, payload: PluginPayload) {
                app.pluginPayloadHolder.post(payload)
                pendingPluginPage = target.pluginId to target.pageId
            }
        }
    }
    LaunchedEffect(pendingPluginPage) {
        pendingPluginPage?.let { (pluginId, pageId) ->
            navigator.open(AppRoutes.localPluginPage(pluginId, pageId))
            pendingPluginPage = null
        }
    }
    // 关闭聊天页 WebView 渲染后立即释放离屏 WebView；重新开启时等到真的出现图表再创建。
    LaunchedEffect(appState.useWebViewForChat) {
        if (!appState.useWebViewForChat) app.mermaidRenderer.dispose()
    }
    // 系统返回统一走导航器：二级页 pop、tab 根按历史回退，首页再交给系统。
    // 之前 NavHost 自行 pop 会绕过 TabHistory，智能体子页返回时会落到历史里的对话 tab。
    BackHandler {
        if (!navigator.back()) (context as? android.app.Activity)?.finish()
    }
    // 参数页在进程重建后从路由参数恢复；正常跳转时由调用点先写入 ViewModel。
    val channelConfigKey = routeArgs?.getString("key")?.takeIf { currentPage == AppPage.CHANNEL_CONFIG }
    val channelAclChannel = routeArgs?.getString("channel")?.ifBlank { null }
        ?.takeIf {
            currentPage == AppPage.CHANNEL_ACL_PENDING ||
                currentPage == AppPage.CHANNEL_ACL_ACCESS
        }
    val skillConfigKey = routeArgs?.getString("name")?.takeIf { currentPage == AppPage.SKILL_CONFIG }
    val modelAdminKey = routeArgs?.getString("id")?.takeIf { currentPage == AppPage.MODEL_ADMIN }
    val managedPluginId = routeArgs?.getString("id")?.takeIf { currentPage == AppPage.PLUGIN_MANAGE }
    // 路由里的 open 参数只消费一次：设置页自己把分区切过去后，后续重组与返回
    // 都不应再被同一个参数拉回资料/服务器分区。记的是入口 id 而不是布尔，
    // 进程重建后 NavController 恢复同一个 id，参数也不会被重复消费。
    var settingsOpenConsumedEntry by rememberSaveable { mutableStateOf<String?>(null) }
    val routeOpen = if (settingsOpenConsumedEntry == currentEntry?.id) {
        null
    } else {
        SettingsOpen.fromWire(routeArgs?.getString("open"))
    }
    val homePreferencesStore = remember { HomePreferencesStore(context) }
    var homePreferences by remember {
        mutableStateOf(homePreferencesStore.load().normalized())
    }
    val homeSubtitlesStore = remember { HomeSubtitlesStore(context) }
    var homeSubtitles by remember {
        mutableStateOf(homeSubtitlesStore.effective())
    }
    val agentPresentationStore = remember { io.qwenpaw.node.ui.agents.AgentPresentationStore(context) }
    // 智能体背景与首页卡片跟随实际生效的明暗，而不是再解析一次主题模式。
    val darkTheme = io.qwenpaw.node.ui.theme.LocalQwenDarkTheme.current
    val scope = rememberCoroutineScope()
    val confirmBrowser = io.qwenpaw.node.ui.common.rememberBrowserConfirm()
    // Web 进入提示与「去 Web 控制台」共用一个打开动作；地址不可用时不给无效按钮。
    val openConsole: (() -> Unit)? = viewModel.activeBaseUrl()?.let { base ->
        { confirmBrowser(base) }
    }
    val chatVmState = chatState
    var pickingAgent by remember { mutableStateOf<io.qwenpaw.node.data.local.InstanceConfig?>(null) }
    // 「关闭检查更新」的两步跳转：先落到设置-关于，再在那里弹二次确认。
    var openAboutOnEnter by remember { mutableStateOf(false) }
    var pendingDisableUpdateCheck by remember { mutableStateOf(false) }
    // 原文页要显示的那条消息。与页面标识一起构成页面状态，
    // 单独存一份而不是塞进页面枚举的参数里，是为了让枚举本身保持无载荷。
    var sourceText by remember { mutableStateOf<String?>(null) }
    val lastChatId by viewModel.lastChatId.collectAsState()
    LaunchedEffect(Unit) {
        io.qwenpaw.node.notify.TerminalSessionNotifier.openRequests.collect {
            if (currentPage != AppPage.TERMINAL) navigator.open(AppRoutes.TERMINAL)
            io.qwenpaw.node.notify.TerminalSessionNotifier.consumeOpen()
        }
    }
    LaunchedEffect(Unit) {
        io.qwenpaw.node.notify.ChatOutputNotifier.openRequests.collect { chatId ->
            chatVm.openChat(chatId)
            if (currentPage != AppPage.CHAT) navigator.open(AppRoutes.CHAT)
            io.qwenpaw.node.notify.ChatOutputNotifier.consumeOpen()
        }
    }

    // 对话切换后记下来，下次启动恢复到这个对话。
    LaunchedEffect(activeId, chatVmState.currentChatId) {
        viewModel.rememberLastChat(activeId, chatVmState.currentChatId)
    }

    // 从扩展市场装完插件回到设置页时，立即重探一次，开关不必等下次前台恢复。
    // 插件更新检查跟在 bridgeStatus 之后：冷启动时探测可能还没回来，
    // 只看 screen 会让第一次进入聊天页白跑一次判定。
    LaunchedEffect(currentPage, appState.bridgeStatus) {
        if (currentPage == AppPage.SETTINGS || currentPage == AppPage.AGENT_PROFILE) {
            viewModel.refreshBridgeStatus()
        }
        // 进入对话列表或聊天页时问一次插件更新；6 小时冷却由 ViewModel 判定。
        if (currentPage == AppPage.LIST || currentPage == AppPage.CHAT) viewModel.checkPluginUpdateIfDue()
    }

    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_START) {
                viewModel.refreshBridgeStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 每日首次启动静默查一次 APK 新版本。判定读的是已落盘的检查日期，
    // 因此同一天内反复冷启动只发一次请求。
    LaunchedEffect(Unit) {
        val today = io.qwenpaw.node.data.update.todayStamp(java.time.ZoneId.systemDefault())
        if (appState.autoUpdateCheck &&
            io.qwenpaw.node.data.update.shouldCheckDaily(appState.lastUpdateCheckDate, today)
        ) {
            viewModel.checkForUpdates(silent = true)
        }
    }

    // 手动检查的结论（已是最新 / 失败原因）用 Toast 说一次，读走即清空。
    LaunchedEffect(appState.updateNotice) {
        appState.updateNotice?.let { message ->
            toast(context, message)
            viewModel.consumeUpdateNotice()
        }
    }

    // ChatViewModel 的轻量提示（归档 / 删除 / 批量操作 / 新审批）。
    //
    // 这里必须有人订阅：notifications 是带缓冲的 SharedFlow，没有收集方时
    // tryEmit 的返回值被丢弃，用户点完归档只会看到对话消失、没有任何反馈。
    // 放在 Nav 层而不是某个页面里，是因为这些操作在列表、聊天页、已归档页都可能触发。
    LaunchedEffect(chatVm) {
        chatVm.notifications.collect { message -> toast(context, message) }
    }

    // 可撤销操作的提示条状态。放在 Nav 层与 notifications 同理：
    // 归档可能从列表页、聊天页、已归档页触发，三个页面都要能看到撤销入口。
    val undoController = remember { io.qwenpaw.node.ui.common.UndoController() }
    LaunchedEffect(chatVm) {
        chatVm.undoOffers.collect { offer -> undoController.offer(offer.message, offer.onUndo) }
    }

    // 当前实例对应的连接，图片加载与导出都要用。
    //
    // 必须走 resolvedBaseUrl 而不是 primaryBaseUrl：多地址实例下，
    // 实际可用的地址可能不是列表第一个，用第一个会让图片加载与导出
    // 连到一条已经不通的路上，表现为「聊天正常但图片一直转圈」。
    val connection = remember(instances, activeId) {
        (instances.firstOrNull { it.id == activeId } ?: instances.firstOrNull())?.let {
            io.qwenpaw.node.data.remote.Connection(
                app.instanceRepository.resolvedBaseUrl(it),
                it.token,
                it.agentId,
                it.basicAuth,
            )
        }
    }
    val localPluginViewModel = remember(app, connection) {
        io.qwenpaw.node.ui.localplugin.LocalPluginViewModel(
            context = context,
            store = app.pluginStore,
            registry = app.pluginRegistry,
            sourceStore = app.pluginSourceStore,
            installer = app.pluginInstaller,
            indexClient = app.pluginIndexClient,
            dataStore = app.pluginDataStore,
            connection = { connection },
            api = app.api,
        )
    }
    DisposableEffect(localPluginViewModel) {
        onDispose { localPluginViewModel.close() }
    }
    val imageLoader = remember { io.qwenpaw.node.ui.chat.ChatImageLoader() }
    // 设置页的 rememberSaveable 状态（当前分区、各分页的滚动位置）。
    // AnimatedContent 会销毁离开页面的组合；没有这个 holder，从设置进入
    // 工作区 / 备份 / 检查点 / 用量 / 模型再返回时，会回到一级列表顶部。
    val settingsStateHolder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val usageState by viewModel.usage.state.collectAsState()
    val modelsState by viewModel.models.state.collectAsState()
    val skillsState by viewModel.skills.state.collectAsState()
    val mcpState by viewModel.mcp.state.collectAsState()
    val aclState by viewModel.acl.state.collectAsState()
    val marketState by viewModel.market.state.collectAsState()
    val inboxState by viewModel.inbox.state.collectAsState()
    val channelState by viewModel.channels.state.collectAsState()
    val localModelsState by viewModel.localModels.state.collectAsState()
    val pluginManageState by viewModel.pluginManage.state.collectAsState()
    val dependencyUpgradeState by viewModel.dependencyUpgrade.state.collectAsState()
    val allowNoAuthHostsState by viewModel.allowNoAuthHosts.state.collectAsState()
    // 全文检索状态单独一条流，与对话页状态无关。
    val searchState by chatVm.search.collectAsState()
    val inboxUnread = inboxState.unreadCount
    val toolsState by viewModel.settingsConfig.tools.collectAsState()
    val envsState by viewModel.settingsConfig.envs.collectAsState()
    val offloadState by viewModel.settingsConfig.offload.collectAsState()
    val runningConfigState by viewModel.settingsConfig.runningConfig.collectAsState()
    val securityState by viewModel.settingsConfig.security.collectAsState()
    val serverSettingsState by viewModel.settingsConfig.serverSettings.collectAsState()
    val voiceServerState by viewModel.settingsConfig.voice.collectAsState()
    val agentsState by viewModel.agents.state.collectAsState()
    val acpState by viewModel.runtime.acp.collectAsState()
    val harnessState by viewModel.runtime.harness.collectAsState()
    val agentExtrasState by viewModel.runtime.agentExtras.collectAsState()
    val portabilityState by viewModel.portability.state.collectAsState()
    val appCenterState by viewModel.appCenter.state.collectAsState()
    val cronState by viewModel.cron.state.collectAsState()
    val heartbeatState by viewModel.heartbeat.state.collectAsState()
    val activeInstance = instances.firstOrNull { it.id == activeId } ?: instances.firstOrNull()
    val consoleAgentId = activeInstance?.agentId ?: agentsState.currentAgentId ?: "default"
    val consoleAgents = remember(agentsState.rows) {
        agentsState.rows.map { row ->
            ConsoleAgentOption(
                id = row.agent.id,
                name = row.agent.name.ifBlank { row.agent.id },
            )
        }
    }
    val consoleAgentName = consoleAgents.firstOrNull { it.id == consoleAgentId }?.name ?: consoleAgentId
    val consoleServerName = activeInstance?.name?.takeIf { it.isNotBlank() } ?: "QwenPaw"
    val consoleServerAddress = activeInstance?.addresses?.firstOrNull()?.url
        ?.let { io.qwenpaw.node.data.displayAddress(it) }
        .orEmpty()
    // 工作区文件的状态单独一条流，与设置页无关。
    val workspaceState by viewModel.workspace.state.collectAsState()
    val remotePathStore = remember { io.qwenpaw.node.ui.workspace.RemotePathPickerStore() }
    val backupState by viewModel.backup.state.collectAsState()
    val checkpointState by viewModel.checkpoint.state.collectAsState()
    val fontState by viewModel.fontState.collectAsState()
    // 当前网络类型与 WiFi 名称：地址编辑区据此提示「这条现在会被优先使用」。
    val netSnapshot by app.networkMonitor.current.collectAsState()
    // 头像文件版本：设置里换完头像返回聊天页，靠它触发重读。
    val avatarVersion by app.avatarStore.version.collectAsState()
    // 对话图标版本：换完图标返回列表，行据此重新读图。
    val iconVersion by app.chatIconStore.version.collectAsState()
    // 服务端头像的本地缓存文件，冷启动直接读盘，联网后再刷新。
    val serverAvatarFile by viewModel.serverAvatarFile.collectAsState()
    val serverAvatarHistory by viewModel.serverAvatarHistory.collectAsState()

    val messageAppearance = io.qwenpaw.node.ui.chat.MessageAppearance(
        avatarStore = app.avatarStore,
        avatarVersion = avatarVersion,
        userName = appState.userName,
        agentName = connection?.agentId ?: stringResource(R.string.main_agent_default_name),
        showStats = appState.showMessageStats,
        serverUserAvatar = serverAvatarFile,
        useServerAvatar = appState.useServerAvatar,
        actionStyle = appState.actionStyle,
        agentAvatarFile = connection?.agentId?.let { agentPresentationStore.avatar(activeId.orEmpty(), it) },
        toolDisplay = appState.toolDisplay,
    )

    // 导出统一走系统分享：用户自己决定交给哪个应用处理，
// 客户端不在用户存储里留副本，也就不需要 FileProvider 与存储权限。
    // 文本在内存里直接交给 ACTION_SEND，没有「选位置」这一步，自然没有
    // 「Activity 被重建后文本丢失」的问题。

    val speech = remember(context) { io.qwenpaw.node.voice.VoiceInput(context) }
    DisposableEffect(speech) {
        onDispose { speech.close() }
    }
    val transcriber = remember { io.qwenpaw.node.voice.ServerTranscriber(app.api) }
    // 端上识别能力由变体决定：full 有 sherpa，_no-sherpa 恒为不可用。
    val localAsr = app.localAsr
    val localModel by localAsr.modelState.collectAsState()

    // 日志导入：读外部文本后替换日志页内容，用于查看别人分享的日志。
    val logImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) {
            toast(context, context.getString(R.string.main_import_cancelled))
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val text = withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use {
                        it.readBytes().toString(Charsets.UTF_8)
                    }
                }.getOrNull()
            }
            if (text == null) {
                toast(context, context.getString(R.string.main_read_file_failed))
            } else {
                viewModel.importLog(text)
                toast(context, context.getString(R.string.main_log_loaded))
            }
        }
    }
    val voiceState by speech.state.collectAsState()
    val voiceStartedAt by speech.startedAt.collectAsState()
    val voicePartial by speech.partial.collectAsState()

    // ---------------- 头像 ----------------
    //
    // 选中哪一类头像（user / agent）与刚读到的图片都放在 rememberSaveable 里：
    // 系统相册是另一个 Activity，低内存下本页可能被回收重建，
    // 用普通 remember 会让「选完图回来什么都没发生」。
    var avatarTarget by rememberSaveable { mutableStateOf<String?>(null) }
    // 裁剪用的位图没法 Saveable，重建时退回未选状态即可（用户再选一次）。
    var cropping by remember { mutableStateOf<io.qwenpaw.node.avatar.AvatarSource?>(null) }
    var croppingKind by remember { mutableStateOf<String?>(null) }
    // 为某个对话选图标时记下 chatId；非空表示这次裁剪的产物属于对话图标，
    // 而不是头像。两者共用裁剪页，靠这个字段决定存到哪个 store。
    var croppingChatId by remember { mutableStateOf<String?>(null) }
    var croppingInstanceId by remember { mutableStateOf<String?>(null) }
    var pendingIconChatId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingIconInstanceId by remember { mutableStateOf<String?>(null) }

    // 对话图标只接受静态图：列表行是 34dp 的小方块，动图在那里看不出动画，
    // 只会让滚动时每一行都在解码。因此这条链路不走 GIF 分支。
    val pickChatIcon = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val chatId = pendingIconChatId
        pendingIconChatId = null
        if (uri == null || chatId == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes == null) {
                toast(context, context.getString(R.string.main_read_image_failed))
                return@launch
            }
            val decoded = withContext(kotlinx.coroutines.Dispatchers.IO) {
                io.qwenpaw.node.avatar.AvatarIntake.decode(bytes)
            }
            if (decoded == null) {
                toast(context, context.getString(R.string.main_image_unreadable))
                return@launch
            }
            croppingChatId = chatId
            croppingInstanceId = pendingIconInstanceId
            pendingIconInstanceId = null
            cropping = io.qwenpaw.node.avatar.AvatarSource(
                animated = false,
                bitmap = decoded,
                bytes = bytes,
            )
        }
    }

    val pickAvatar = rememberLauncherForActivityResult(
        // 头像只要静态图或 GIF，不要视频，所以是 ImageOnly。
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val kind = avatarTarget
        avatarTarget = null
        if (uri == null || kind == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes == null) {
                toast(context, context.getString(R.string.main_read_image_failed))
                return@launch
            }
            if (io.qwenpaw.node.avatar.AvatarIntake.isGif(bytes)) {
                // GIF 不裁剪：项目没有动图解码能力，裁剪后只剩首帧，
                // 等于把用户的动图毁掉。原样保存，至少换成支持动图的版本时还在。
                val saved = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    app.avatarStore.saveAnimated(kind, bytes)
                }
                toast(
                    context,
                    if (saved) {
                        context.getString(R.string.main_gif_saved)
                    } else {
                        context.getString(R.string.action_save_failed)
                    },
                )
                return@launch
            }
            val decoded = withContext(kotlinx.coroutines.Dispatchers.IO) {
                io.qwenpaw.node.avatar.AvatarIntake.decode(bytes)
            }
            if (decoded == null) {
                toast(context, context.getString(R.string.main_image_unreadable))
                return@launch
            }
            croppingKind = kind
            cropping = io.qwenpaw.node.avatar.AvatarSource(
                animated = false,
                bitmap = decoded,
                bytes = bytes,
            )
        }
    }
    // 服务端头像上传：与本地头像裁剪分开，直接读原图原样上传（服务端只校验格式与 2 MB 上限）。
    val pickServerAvatar = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes == null) {
                toast(context, context.getString(R.string.main_read_image_failed))
                return@launch
            }
            if (bytes.size > 2 * 1024 * 1024) {
                toast(context, context.getString(R.string.main_server_avatar_too_large))
                return@launch
            }
            val mime = context.contentResolver.getType(uri) ?: "image/png"
            viewModel.uploadServerAvatar(bytes, mime)
        }
    }
    var showVoiceIntro by remember { mutableStateOf(false) }
    // 扫码页是全屏覆盖层，与头像裁剪同层：扫完回到原表单，输入不会丢。
    var scanningPair by remember { mutableStateOf(false) }
    // 未连接时导航图尚未建立，内置网页不能走路由，改用覆盖层；已连接路径保持不变。
    var webOverlayUrl by remember { mutableStateOf<String?>(null) }
    // 归档提示按自然日抑制。用 state 而非每次直接读 prefs，
    // 勾选后当次就能立刻生效，不必等下一次重组。
    var archiveTipVisible by remember { mutableStateOf(viewModel.shouldShowArchiveTip()) }
    // 点击麦克风但服务端转写不可用：说明原因，不发起录音。
    var voiceUnavailable by remember {
        mutableStateOf<io.qwenpaw.node.data.transcription.TranscriptionStatus?>(null)
    }
    // 第一次选了「关闭」后，询问是否顺带隐藏按钮。
    var showHideVoiceButton by remember { mutableStateOf(false) }
    // 本地识别未下载模型时的一级提示。
    var showVoiceModelRequired by remember { mutableStateOf(false) }

    /**
     * 「说完自动停止」的生效条件。
     *
     * 只有本地识别 + 点一下模式才启用：按住说话本来就是松手即停，
     * 服务端转写则是整段上传，断句没有意义。
     */
    fun voiceAutoStopNow(): Boolean =
        appState.voiceSource == io.qwenpaw.node.ui.VoiceSource.LOCAL &&
            appState.voiceTrigger == io.qwenpaw.node.ui.VoiceTrigger.TAP &&
            appState.voiceAutoStop

    /** 转写结果追加进草稿，不覆盖用户已输入的文字。 */
    fun appendDraft(text: String) {
        val existing = chatVmState.draft
        val merged = if (existing.isBlank()) text else "$existing$text"
        chatVm.updateDraft(merged)
    }

    /** 录音结束后的上传与结果填充（服务端转写）。 */
    fun transcribe(file: File) {
        val conn = connection
        if (conn == null) {
            speech.resetToIdle()
            toast(context, context.getString(R.string.main_server_not_connected))
            return
        }
        speech.markTranscribing()
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { transcriber.transcribe(conn, file) }
            }
            result
                .onSuccess { text -> appendDraft(text) }
                .onFailure { e ->
                    toast(context, e.message ?: context.getString(R.string.main_transcribe_failed))
                }
            speech.resetToIdle()
        }
    }

    /** 端上识别：边录边出字，结束时填入草稿。 */
    fun beginLocalRecording() {
        val engine = localAsr.createEngine(endpointing = voiceAutoStopNow())
        if (engine == null) {
            toast(context, context.getString(R.string.main_model_incomplete))
            return
        }
        speech.start(
            target = io.qwenpaw.node.voice.VoiceTarget.Local(
                engine = engine,
                autoStop = voiceAutoStopNow(),
                onPartial = {},
                onFinal = { text -> appendDraft(text) },
            ),
            onError = { message ->
                speech.resetToIdle()
                toast(context, message)
            },
        )
    }

    fun beginUploadRecording() {
        speech.start(
            target = io.qwenpaw.node.voice.VoiceTarget.Upload(
                onRecorded = { file, reachedLimit ->
                    if (reachedLimit) {
                        toast(
                            context,
                            context.getString(
                                R.string.main_recording_limit,
                                io.qwenpaw.node.voice.VoiceInput.MAX_DURATION_MS / 1000,
                            ),
                        )
                    }
                    transcribe(file)
                },
            ),
            onError = { message ->
                speech.resetToIdle()
                toast(context, message)
            },
        )
    }

    /** 按当前来源开录。本地识别不看服务端，只有上传才需要先确认服务端可用。 */
    fun beginRecording() {
        if (appState.voiceSource == io.qwenpaw.node.ui.VoiceSource.LOCAL && localAsr.available) {
            beginLocalRecording()
        } else {
            beginUploadRecording()
        }
    }

    val askMic = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) beginRecording() else toast(context, context.getString(R.string.main_no_mic_permission))
    }

    /**
     * 点麦克风。
     *
     * 本地识别不依赖服务端，直接开录；服务端转写要先确认可用，
     * 否则用户会白录一段再等一次失败上传。
     */
    fun startVoice() {
        // 本地识别要先有模型：未下载时弹说明并引导去设置。
        if (appState.voiceSource == io.qwenpaw.node.ui.VoiceSource.LOCAL && localAsr.available) {
            if (localModel !is io.qwenpaw.node.voice.LocalModelState.Ready) {
                showVoiceModelRequired = true
                return
            }
            if (!speech.hasPermission()) {
                askMic.launch(Manifest.permission.RECORD_AUDIO)
                return
            }
            beginLocalRecording()
            return
        }
        when (val status = appState.transcribeStatus) {
            io.qwenpaw.node.data.transcription.TranscriptionStatus.Ready -> Unit
            // 还没问出来（首次进入、或 401 期间）先探一次，拿到结论再决定。
            io.qwenpaw.node.data.transcription.TranscriptionStatus.Unknown -> {
                viewModel.refreshTranscribeStatus { result ->
                    if (result.canRecord) {
                        if (speech.hasPermission()) beginUploadRecording() else askMic.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        voiceUnavailable = result
                    }
                }
                return
            }
            else -> {
                voiceUnavailable = status
                return
            }
        }
        if (!speech.hasPermission()) {
            askMic.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        beginUploadRecording()
    }

    fun openConsoleEntry(entry: ConsoleEntryId) {
        // 路由映射在 ConsoleEntryRoutes；这里只保留两处副作用。
        when (entry) {
            ConsoleEntryId.TOKEN_USAGE -> viewModel.usage.ensureLoaded()
            ConsoleEntryId.TERMINAL -> viewModel.terminal.open()
            else -> Unit
        }
        navigator.open(io.qwenpaw.node.ui.console.ConsoleEntryRoutes.routeOf(entry))
    }

    // 附件同时支持图片与文档。用 ACTION_GET_CONTENT 而不是 OpenDocument：
    // 后者由系统文档提供器接管，小米上固定进自家文件管理器、选不到第三方来源；
    // 前者会先让用户挑应用，能选 CX / NP 文件管理器、WPS、相册等。
    // 单个文件失败只跳过它，不打断其余附件。
    val pickFiles = rememberLauncherForActivityResult(
        io.qwenpaw.node.ui.common.GetMultipleContent(),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            var failed = 0
            uris.forEach { uri ->
                val url = uploadAttachment(context, app, uri)
                if (url != null) chatVm.addAttachment(url) else failed++
            }
            if (failed > 0) {
                toast(
                    context,
                    context.resources.getQuantityString(
                        R.plurals.main_attach_upload_failed,
                        failed,
                        failed,
                    ),
                )
            }
        }
    }

    // 扫码页是覆盖层，但**不能让下层退出组合**：早期用早返回渲染，打开扫码后
    // 连接页被整个销毁，取消回来时引导进度与已填内容全丢。改用全屏 Dialog 叠在上面。
    if (scanningPair) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { scanningPair = false },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            io.qwenpaw.node.ui.settings.QrScanScreen(
                onBack = { scanningPair = false },
                onDecoded = { pair ->
                    scanningPair = false
                    viewModel.applyScannedPair(pair)
                },
                onOpenDocs = {
                    scanningPair = false
                    webOverlayUrl = io.qwenpaw.node.ui.common.WebLinks.DOCS_CONNECT_URL
                },
            )
        }
    }

    // 内置网页同样用覆盖层呈现：未连接时没有导航图，已连接时也无需为文档单开路由。
    webOverlayUrl?.let { url ->
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { webOverlayUrl = null },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            io.qwenpaw.node.ui.common.WebViewScreen(
                url = url,
                onBack = { webOverlayUrl = null },
                onOpenBrowser = { target -> confirmBrowser(target) },
            )
        }
    }

    if (appState.storageDegraded) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.storage_degraded_title)) },
            text = { Text(stringResource(R.string.storage_degraded_body)) },
            confirmButton = {
                TextButton(onClick = { viewModel.resetDegradedStorage() }) {
                    Text(stringResource(R.string.storage_degraded_reset))
                }
            },
        )
    }

    if (!appState.connected) {
        ConnectScreen(
            connecting = appState.connecting,
            error = appState.connectError,
            onConnect = { draft ->
                viewModel.connect(draft)
            },
            onLoadAgents = { hosts, user, pass, basic ->
                viewModel.loadAgents(hosts, user, pass, basic)
            },
            onVerifyHosts = { hosts, basic, onAttempt ->
                viewModel.verifyHosts(hosts, onAttempt, basicAuth = basic)
            },
            onCheckAuth = { address -> viewModel.authRequired(address) },
            onCheckLogin = { address, user, pass, basic ->
                viewModel.checkLogin(address, user, pass, basic)
            },
            onCheckToken = { hosts, token, basic ->
                viewModel.checkToken(hosts, token, basic)
            },
            saved = instances,
            onUseSaved = { viewModel.useSaved(it) },
            // 受信任的主机不再弹地址安全提示。
            isTrustedHost = viewModel::isTrustedHost,
            scannedPair = appState.scannedPair,
            onConsumeScannedPair = viewModel::consumeScannedPair,
            onOpenScanner = { scanningPair = true },
            onOpenPair = { webOverlayUrl = io.qwenpaw.node.ui.common.WebLinks.PAIR_TOOL_URL },
            onLoadAgentsWithToken = { hosts, token, basic ->
                viewModel.loadAgentsWithToken(hosts, token, basic)
            },
            scanning = scanningPair,
            onEnsureTunnels = { instanceId, entries ->
                val urls = mutableMapOf<String, String>()
                // 同时只保活一条隧道：按列表顺序试，第一条起来就停手；
                // 依次启动所有隧道会互相踢掉，最后只剩末尾一条可用。
                for (entry in entries) {
                    val ready = entry.ensureId()
                    val url = app.tunnelGateway.ensureStarted(instanceId, ready)
                    if (url != null) {
                        urls[ready.id] = url
                        break
                    }
                }
                urls
            },
            onStopTunnels = { app.tunnelGateway.stop() },
        )
        return
    }

    // 全新安装首次连接成功后先走一次外观引导；完成后或跳过后才进入主界面。
    if (!appState.appearanceOnboarded) {
        if (appState.appearancePromptPending) {
            AlertDialog(
                onDismissRequest = { viewModel.setAppearanceOnboarded(true) },
                title = { Text(stringResource(R.string.appearance_onboarding_prompt_title)) },
                text = { Text(stringResource(R.string.appearance_onboarding_prompt_text)) },
                confirmButton = {
                    TextButton(onClick = { viewModel.setAppearancePromptPending(false) }) {
                        Text(stringResource(R.string.appearance_onboarding_prompt_now))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.setAppearanceOnboarded(true) }) {
                        Text(stringResource(R.string.appearance_onboarding_prompt_later))
                    }
                },
            )
            return
        }
        io.qwenpaw.node.ui.settings.AppearanceOnboardingScreen(
            themeMode = appState.themeMode,
            uiScale = appState.uiScale,
            chatScale = appState.chatScale,
            pagePadding = appState.pagePadding,
            cardRadius = appState.cardRadius,
            useMiSans = appState.useMiSans,
            miSansSource = appState.miSansSource,
            fontState = fontState,
            lockPortrait = appState.lockPortrait,
            assistantCollapse = appState.assistantCollapse,
            showReasoning = appState.showReasoning,
            toolDisplay = appState.toolDisplay,
            showMessageStats = appState.showMessageStats,
            actionStyle = appState.actionStyle,
            onThemeMode = { mode ->
                val changed = appState.themeMode != mode
                viewModel.setThemeMode(mode)
                if (changed) (context as? android.app.Activity)?.recreate()
            },
            onUiScale = viewModel::setUiScale,
            onChatScale = viewModel::setChatScale,
            onPagePadding = viewModel::setPagePadding,
            onCardRadius = viewModel::setCardRadius,
            onUseMiSans = viewModel::setUseMiSans,
            onMiSansSource = viewModel::setMiSansSource,
            onDownloadFont = { viewModel.downloadFont() },
            onRemoveFont = { viewModel.removeFont() },
            onLockPortrait = viewModel::setLockPortrait,
            onAssistantCollapse = viewModel::setAssistantCollapse,
            onShowReasoning = viewModel::setShowReasoning,
            onToolDisplay = viewModel::setToolDisplay,
            onShowMessageStats = viewModel::setShowMessageStats,
            onActionStyle = viewModel::setActionStyle,
            onFinish = { viewModel.setAppearanceOnboarded(true) },
            onSkip = { viewModel.setAppearanceOnboarded(true) },
        )
        return
    }

    appState.pendingInstanceSwitch?.let { target ->
        val otherInstance = stringResource(R.string.main_terminal_switch_other)
        AlertDialog(
            onDismissRequest = viewModel::cancelInstanceSwitch,
            title = { Text(stringResource(R.string.main_terminal_running_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.main_terminal_switch_message,
                        target.name.ifBlank { otherInstance },
                    ),
                )
            },
            confirmButton = {
                Row {
                    TextButton(
                        onClick = {
                            viewModel.cancelInstanceSwitch()
                            viewModel.terminal.open()
                            navigator.open(AppRoutes.TERMINAL)
                        },
                    ) { Text(stringResource(R.string.main_open_terminal_page)) }
                    TextButton(onClick = viewModel::confirmInstanceSwitch) {
                        Text(stringResource(R.string.main_stop_terminal))
                    }
                    TextButton(onClick = viewModel::cancelInstanceSwitch) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            },
        )
    }

    // 头像裁剪是一个全屏模态层：放在页面切换之前，盖住任何页面，底层页面保持组合。
    val pendingCrop = cropping
    val cropSession = pendingCrop?.bitmap?.let { bitmap ->
        AvatarCropSession(bitmap, croppingKind, croppingChatId, croppingInstanceId)
    }
    var cropOverlayActive by remember { mutableStateOf(false) }
    BackHandler(enabled = cropOverlayActive) {
        if (cropSession != null) {
            cropping = null
            croppingKind = null
            croppingChatId = null
            croppingInstanceId = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    // 页面切换：淡入 + 轻推。方向分三种情况：
    //
    // 1. 进出对话列表（LIST）：它是「抽屉」，从左侧滑入、向左侧退出。
    //    早先统一按「深入从右」处理，点左上角时列表从右边弹出，与按钮在左边的
    //    视觉暗示相反，看起来像是打开了另一个更深的页面。
    // 2. 其余前向：从右侧轻推。
    // 3. 其余返回：从左侧轻推。
    //
    // 抽屉位移取半屏，子页取三分之一屏：位移太小在快速动画里会被看成单纯的淡入，
    // 看不出滑动方向。
    // 首页、列表与控制台分支体积大，单独放成 composable lambda，避免 NavHost 内容
    // lambda 超过 JVM 方法上限（64 KB）。
    val homeContent: @Composable () -> Unit = {
        HomeRoute(
            activeInstance = instances.firstOrNull { it.id == activeId },
            appState = appState,
            chatState = chatVmState,
            agentsState = agentsState,
            inboxUnread = inboxUnread,
            lastChatId = lastChatId,
            preferences = homePreferences,
            subtitles = homeSubtitles,
            presentationStore = agentPresentationStore,
            darkTheme = darkTheme,
            avatarVersion = avatarVersion,
            defaultAgentAvatarFile = remember(avatarVersion) {
                app.avatarStore.fileFor(io.qwenpaw.node.avatar.AvatarStore.KIND_AGENT)
            },
            userAvatarFile = remember(avatarVersion) {
                app.avatarStore.fileFor(io.qwenpaw.node.avatar.AvatarStore.KIND_USER)
            },
            serverUserAvatar = serverAvatarFile,
            viewModel = viewModel,
            chatVm = chatVm,
            onOpenSettings = { navigator.open(AppRoutes.settings(SettingsOpen.SERVER)) },
            onOpenProfile = { navigator.open(AppRoutes.settings(SettingsOpen.PROFILE)) },
            onOpenSearch = { navigator.open(AppRoutes.GLOBAL_SEARCH) },
            onOpenDiagnostics = { navigator.open(AppRoutes.diagnostics(activeId ?: "")) },
            onOpenChat = { chatId ->
                chatVm.openChat(chatId)
                navigator.open(AppRoutes.CHAT)
            },
            onOpenChats = { navigator.openTab(TabSlot.Builtin(AppTab.CHATS)) },
            onNewChat = {
                chatVm.createChat()
                navigator.open(AppRoutes.CHAT)
            },
            onOpenAgentConfig = { navigator.open(AppRoutes.CONSOLE_AGENT) },
            onOpenHomeSettings = { navigator.open(AppRoutes.HOME_SETTINGS) },
            onQuickEntry = { entryId ->
                when (entryId) {
                    QuickEntryIds.NEW_CHAT -> {
                        chatVm.createChat()
                        navigator.open(AppRoutes.CHAT)
                    }
                    QuickEntryIds.TERMINAL -> {
                        viewModel.terminal.open()
                        navigator.open(AppRoutes.TERMINAL)
                    }
                    QuickEntryIds.WORKSPACE -> navigator.open(AppRoutes.CONSOLE_WORKSPACE)
                    QuickEntryIds.INBOX -> {
                        viewModel.inbox.refresh()
                        navigator.open(AppRoutes.INBOX_FULL)
                    }
                    QuickEntryIds.SETTINGS -> navigator.open(AppRoutes.settings())
                    else -> {
                        PluginQuickEntry.parse(entryId)?.let { pluginEntry ->
                            navigator.open(AppRoutes.localPluginPage(pluginEntry.pluginId, pluginEntry.pageId))
                            return@HomeRoute
                        }
                        val name = entryId.removePrefix("console:")
                        ConsoleEntryId.entries.firstOrNull { it.name == name }?.let { entry ->
                            openConsoleEntry(entry)
                        }
                    }
                }
            },
        )
    }
    // 聊天与设置分支体积大，单独放成 composable lambda，避免导航 lambda 超过 JVM 方法上限。
    val chatContent: @Composable () -> Unit = {

                ChatScreen(
                    state = chatVmState,
                    voiceState = voiceState,
                    voiceStartedAt = voiceStartedAt,
                    voicePartial = voicePartial,
                    // 可见性只看开关；服务端转写是否可用另行传入，用于点击时的提示与弱化显示。
                    voiceVisible = appState.voiceEnabled,
                    // 两个来源任一可用就不弱化：本地识别不看服务端配置。
                    voiceAvailable = appState.transcribeStatus.canRecord,
                    voiceLocalReady = appState.voiceSource == io.qwenpaw.node.ui.VoiceSource.LOCAL &&
                        localModel is io.qwenpaw.node.voice.LocalModelState.Ready,
                    imageLoader = imageLoader,
                    connection = connection,
                    // 聊天的返回是二级页 pop，回到进入它的首页/列表/智能体。
                    onBack = { navigator.back() },
                    voiceHoldMode = appState.voiceTrigger == io.qwenpaw.node.ui.VoiceTrigger.HOLD,
                    assistantCollapse = appState.assistantCollapse,
                    showReasoning = appState.showReasoning,
                    showHeadline = appState.showHeadline,
                    onDraftValueChange = chatVm::updateDraftValue,
                    onSend = { chatVm.send() },
                    commands = chatVmState.slashCommands,
                    onStop = chatVm::stop,
                    onAttach = { pickFiles.launch(Unit) },
                    onVoiceStart = { startVoice() },
                    onVoiceStop = { speech.stop() },
                    onVoiceCancel = { speech.resetToIdle() },
                    onRemoveAttachment = chatVm::removeAttachment,
                    onApprove = chatVm::approve,
                    onDeny = chatVm::deny,
                    onRetry = chatVm::retry,
                    onSendOfflinePending = chatVm::confirmPendingOfflineSend,
                    onDiscardOfflinePending = chatVm::discardPendingOfflineSend,
                    onDismissOfflinePrompt = chatVm::dismissOfflineRecoveryPrompt,
                    onRename = { name ->
                        chatVmState.currentChatId?.let { chatVm.renameChat(it, name) }
                    },
                    onDelete = {
                        chatVmState.currentChatId?.let { chatVm.deleteChat(it) }
                        // 删除后停在聊天页，ViewModel 会自动接上一个对话。
                    },
                    onDeleteEmptyChat = { id -> chatVm.deleteChatOnExit(id) },
                    onTogglePin = {
                        chatVmState.currentChatId?.let { chatVm.togglePin(it) }
                    },
                    onArchive = {
                        chatVmState.currentChatId?.let { chatVm.archiveChat(it) }
                    },
                    onExport = {
                        val name = chatVmState.currentChatName
                            .ifBlank { context.getString(R.string.main_default_chat_name) }
                            .take(40)
                        shareText(context, "$name.md", chatVm.exportMarkdown())
                    },
                    onSetThinking = { level, budget -> chatVm.setThinking(level, budget) },
                    onSetGroup = { groupId ->
                        chatVmState.currentChatId?.let { chatVm.setChatGroup(it, groupId) }
                    },
                    onPickModel = { providerId, model -> chatVm.setModel(providerId, model) },
                    onPickApproval = { level ->
                        // 审批模式是智能体级配置，改动会影响该智能体的全部对话。
                        (connection?.agentId ?: "default").let { agentId ->
                            chatVm.setApprovalLevel(agentId, level)
                        }
                    },
                    onSetProjectDir = { path -> chatVm.setProjectDir(path) },
                    onOpenFiles = { navigator.open(io.qwenpaw.node.ui.navigation.AppRoutes.CHAT_FILES) },
                    onSetSessionProjectDir = { path -> chatVm.setSessionProjectDir(path) },
                    onCreateBrowsedDir = { parent, name -> chatVm.createBrowsedDir(parent, name) },
                    onDismissError = chatVm::clearError,
                    // 顶栏「连接中断，点击重连」走这条：重绑地址 + 重载当前对话。
                    onRefresh = { viewModel.refreshAll() },
                    onOpenChatFontPreview = {
                        navigator.open(AppRoutes.settings(SettingsOpen.APPEARANCE_PREVIEW))
                    },
                    onOpenMessageDisplay = {
                        navigator.open(AppRoutes.settings(SettingsOpen.MESSAGES))
                    },
                    appearance = messageAppearance,
                    renderUserMarkdown = appState.renderUserMarkdown,
                    renderAssistantMarkdown = appState.renderAssistantMarkdown,
                    onBrowseDirs = { path -> chatVm.browseProjectDirs(path) },
                    onToolOpen = { id ->
                        chatVm.refreshToolCalls()
                        chatVm.openToolStream(id)
                    },
                    onToolClose = chatVm::closeToolStream,
                    onToolDeadline = chatVm::refreshToolCalls,
                    onCancelTool = { id -> chatVm.cancelTool(id) },
                    onOffloadTool = chatVm::offloadTool,
                    onExtendTool = chatVm::extendTool,
                    onPendingScrollHandled = chatVm::clearPendingScroll,
                    onOpenSource = { text ->
                        sourceText = text
                        navigator.open(AppRoutes.CHAT_SOURCE)
                    },
                    onForkTurn = { message ->
                        val chatId = chatVmState.currentChatId
                        val turnId = message.turnId
                        if (chatId != null && turnId != null) {
                            chatVm.forkFromTurn(chatId, turnId)
                        }
                    },
                )
                }
    val settingsContent: @Composable () -> Unit = {
settingsStateHolder.SaveableStateProvider("settings") {
                SettingsScreen(
                    instances = instances,
                    activeId = activeId,
                    themeMode = appState.themeMode,
                    uiScale = appState.uiScale,
                    chatScale = appState.chatScale,
                    useMiSans = appState.useMiSans,
                    compactList = appState.compactList,
                    keepScreenOn = appState.keepScreenOn,
                    appVersion = BuildConfig.VERSION_NAME,
                    onBack = { navigator.back() },
                    autoUpdateCheck = appState.autoUpdateCheck,
                    onAutoUpdateCheck = viewModel::setAutoUpdateCheck,
                    onCheckUpdate = { viewModel.checkForUpdates(silent = false) },
                    openAboutOnEnter = openAboutOnEnter || routeOpen == SettingsOpen.ABOUT,
                    onConsumeOpenAboutOnEnter = {
                        openAboutOnEnter = false
                        settingsOpenConsumedEntry = currentEntry?.id
                    },
                    openProfileOnEnter = routeOpen == SettingsOpen.PROFILE,
                    onConsumeOpenProfileOnEnter = { settingsOpenConsumedEntry = currentEntry?.id },
                    openServerOnEnter = routeOpen == SettingsOpen.SERVER,
                    onConsumeOpenServerOnEnter = { settingsOpenConsumedEntry = currentEntry?.id },
                    openMessagesOnEnter = routeOpen == SettingsOpen.MESSAGES,
                    onConsumeOpenMessagesOnEnter = { settingsOpenConsumedEntry = currentEntry?.id },
                    openAppearancePreviewOnEnter = routeOpen == SettingsOpen.APPEARANCE_PREVIEW,
                    onConsumeOpenAppearancePreviewOnEnter = { settingsOpenConsumedEntry = currentEntry?.id },
                    openPageOnEnter = routeOpen?.toSettingsPage(),
                    onConsumeOpenPageOnEnter = { settingsOpenConsumedEntry = currentEntry?.id },
                    pendingDisableUpdateCheck = pendingDisableUpdateCheck,
                    onConsumePendingDisableUpdateCheck = { pendingDisableUpdateCheck = false },
                    onOpenHomeSettings = { navigator.open(AppRoutes.HOME_SETTINGS) },
                    onOpenTabBarSettings = { navigator.open(AppRoutes.SETTINGS_TABBAR) },
                    onOpenSshKeys = { navigator.open(AppRoutes.sshKeys()) },
                onEnsureTunnels = { instanceId, entries ->
                    val urls = mutableMapOf<String, String>()
                    for (entry in entries) {
                        val ready = entry.ensureId()
                        val url = app.tunnelGateway.ensureStarted(instanceId, ready)
                        if (url != null) {
                            urls[ready.id] = url
                            break
                        }
                    }
                    urls
                },
                    onStopTunnels = { app.tunnelGateway.stop() },
                    onSwitch = { id -> viewModel.switchTo(id) },
                    onRemove = viewModel::remove,
                    onEditWithCredentials = viewModel::editInstanceWithCredentials,
                    onPickAgent = { pickingAgent = it },
                    addConnecting = appState.connecting,
                    addError = appState.connectError,
                    onLoadAgents = { hosts, user, pass, basic ->
                        viewModel.loadAgents(hosts, user, pass, basic)
                    },
                    onLoadAgentsFor = { viewModel.loadAgentsFor(it) },
                    scannedPair = appState.scannedPair,
                    onConsumeScannedPair = viewModel::consumeScannedPair,
                    onOpenScanner = { scanningPair = true },
                    onOpenPair = { navigator.open(AppRoutes.webPage(io.qwenpaw.node.ui.common.WebLinks.PAIR_TOOL_URL)) },
                    scanning = scanningPair,
                    onLoadAgentsWithToken = { hosts, token, basic ->
                        viewModel.loadAgentsWithToken(hosts, token, basic)
                    },
                    onVerifyHosts = { hosts, basic, onAttempt, token, instanceId ->
                        viewModel.verifyHosts(
                            hosts,
                            onAttempt,
                            instanceId = instanceId,
                            basicAuth = basic,
                            token = token,
                        )
                    },
                    onCheckAuth = { address -> viewModel.authRequired(address) },
                    onCheckLogin = { address, user, pass, basic ->
                        viewModel.checkLogin(address, user, pass, basic)
                    },
                    onCheckToken = { hosts, token, basic ->
                        viewModel.checkToken(hosts, token, basic)
                    },
                    onChooseAddress = { id, url -> viewModel.chooseAddress(id, url) },
                    onChooseSessionAddress = { id, url ->
                        viewModel.chooseSessionAddress(id, url)
                    },
                    // 直接读 appState（由 collectAsState 提供）而不是调 ViewModel 上的普通函数：
                    // 后者返回的是当前值快照，Compose 观察不到它变化，用户点完「本次使用」
                    // 界面会停在「自动选择」。
                    sessionAddressOf = { id -> appState.sessionPicks[id] },
                    currentNetKind = netSnapshot.kind,
                    currentSsid = netSnapshot.ssid,
                    repository = app.instanceRepository,
                    network = netSnapshot,
                    online = app.networkMonitor.online.collectAsState().value,
                    onAdd = { draft, onResult ->
                        viewModel.connect(draft, onResult)
                    },
                    onThemeMode = { mode ->
                        val changed = appState.themeMode != mode
                        viewModel.setThemeMode(mode)
                        // 手动切换后按平台标准重建 Activity：窗口底色、系统栏图标
                        // 与 values-night 资源都要按新模式重新解析，不能只改 Compose 状态。
                        if (changed) (context as? android.app.Activity)?.recreate()
                    },
                    onUiScale = viewModel::setUiScale,
                    onChatScale = viewModel::setChatScale,
                    onPagePadding = viewModel::setPagePadding,
                    cardRadius = appState.cardRadius,
                    onCardRadius = viewModel::setCardRadius,
                    onRunAppearanceOnboarding = { viewModel.setAppearanceOnboarded(false) },
                    onUseMiSans = viewModel::setUseMiSans,
                    onCompactList = viewModel::setCompactList,
                    onKeepScreenOn = viewModel::setKeepScreenOn,
                    lockPortrait = appState.lockPortrait,
                    onLockPortrait = viewModel::setLockPortrait,
                    useWebViewForChat = appState.useWebViewForChat,
                    onUseWebViewForChat = viewModel::setUseWebViewForChat,
                    appLanguage = appState.appLanguage ?: io.qwenpaw.node.ui.i18n.AppLocale.DEFAULT_TAG,
                    onAppLanguage = { tag ->
                        val changed = (appState.appLanguage
                            ?: io.qwenpaw.node.ui.i18n.AppLocale.DEFAULT_TAG) != tag
                        viewModel.setAppLanguage(tag)
                        if (changed) {
                            Texts.install(context)
                            (context as? android.app.Activity)?.recreate()
                        }
                    },
                    securityHintsEnabled = appState.securityHintsEnabled,
                    onSecurityHintsEnabled = viewModel::setSecurityHintsEnabled,
                    trustedHosts = appState.trustedHosts,
                    onAddTrustedHost = viewModel::addTrustedHost,
                    onRemoveTrustedHost = viewModel::removeTrustedHost,
                    isTrustedHost = viewModel::isTrustedHost,
                    sshTrustedHosts = appState.sshTrustedHosts,
                    onAddTrustedHostForSsh = viewModel::addTrustedHostForSsh,
                    onConfirmSshTrust = viewModel::confirmSshTrust,
                    bridgeStatus = appState.bridgeStatus,
                    onRefreshBridge = viewModel::refreshBridgeStatus,
                    onInstallBridge = {
                        viewModel.market.openInstallUrlDialog(BRIDGE_ZIP_URL)
                        navigator.open(AppRoutes.CONSOLE_MARKET)
                    },
                    onLogout = viewModel::logout,
                    onUpdateProfile = viewModel::updateProfile,
                    voiceEnabled = appState.voiceEnabled,
                    onVoiceEnabled = { on ->
                        viewModel.setVoiceEnabled(on)
                        // 打开开关时先说明录音会上传到服务端，不再有模型下载这一步。
                        if (on) showVoiceIntro = true
                    },
                    voiceTrigger = appState.voiceTrigger,
                    onVoiceTrigger = viewModel::setVoiceTrigger,
                    voiceSource = appState.voiceSource,
                    onVoiceSource = { source ->
                        viewModel.setVoiceSource(source)
                        // 切到服务端转写时顺手探一次，切过去就能看到是否可用。
                        if (source == io.qwenpaw.node.ui.VoiceSource.SERVER) {
                            viewModel.refreshTranscribeStatus()
                        }
                    },
                    localAsrAvailable = localAsr.available,
                    localModel = localModel,
                    onDownloadModel = { scope.launch { localAsr.download() } },
                    onRemoveModel = { localAsr.remove() },
                    voiceAutoStop = appState.voiceAutoStop,
                    onVoiceAutoStop = viewModel::setVoiceAutoStop,
                    transcribeStatus = appState.transcribeStatus,
                    onRefreshTranscribe = { viewModel.refreshTranscribeStatus() },
                    voiceServer = voiceServerState,
                    onAudioMode = viewModel.settingsConfig::setAudioMode,
                    onTranscriptionProviderType = viewModel.settingsConfig::setTranscriptionProviderType,
                    onTranscriptionProvider = viewModel.settingsConfig::setTranscriptionProvider,
                    onTranscriptionModel = viewModel.settingsConfig::setTranscriptionModel,
                    onLoadVoiceSettings = { viewModel.settingsConfig.loadVoiceSettings() },
                    assistantCollapse = appState.assistantCollapse,
                    onAssistantCollapse = viewModel::setAssistantCollapse,
                    fontState = fontState,
                    onDownloadFont = { viewModel.downloadFont() },
                    onRemoveFont = { viewModel.removeFont() },
                    logEnabled = appState.logEnabled,
                    onLogEnabled = viewModel::setLogEnabled,
                    logKinds = appState.logKinds,
                    onToggleLogKind = viewModel::toggleLogKind,
                    onOpenLogs = { navigator.open(AppRoutes.RUN_LOG) },
                    onExportLogs = {
                        shareText(
                            context,
                            context.getString(R.string.main_export_log_file),
                            viewModel.exportLog(),
                        )
                    },
                    showMessageStats = appState.showMessageStats,
                    onShowMessageStats = viewModel::setShowMessageStats,
                    showReasoning = appState.showReasoning,
                    onShowReasoning = viewModel::setShowReasoning,
                    showHeadline = appState.showHeadline,
                    onShowHeadline = viewModel::setShowHeadline,
                    toolDisplay = appState.toolDisplay,
                    onToolDisplay = viewModel::setToolDisplay,
                    notifyApproval = appState.notifyApproval,
                    onNotifyApproval = viewModel::setNotifyApproval,
                    notifyReplyDone = appState.notifyReplyDone,
                    onNotifyReplyDone = viewModel::setNotifyReplyDone,
                    notifyInbox = appState.notifyInbox,
                    onNotifyInbox = viewModel::setNotifyInbox,
                    userName = appState.userName,
                    onUserName = viewModel::setUserName,
                    avatarStore = app.avatarStore,
                    avatarVersion = avatarVersion,
                    onPickAvatar = { kind ->
                        avatarTarget = kind
                        pickAvatar.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onRemoveAvatar = { kind ->
                        app.avatarStore.clear(kind)
                        toast(context, context.getString(R.string.main_avatar_removed))
                    },
                    useServerAvatar = appState.useServerAvatar,
                    onUseServerAvatar = viewModel::setUseServerAvatar,
                    serverAvatarFile = serverAvatarFile,
                    onRefreshServerAvatar = viewModel::refreshServerAvatar,
                    serverAvatarHistory = serverAvatarHistory,
                    onSelectServerAvatar = viewModel::selectServerAvatar,
                    onUploadServerAvatar = {
                        pickServerAvatar.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    actionStyle = appState.actionStyle,
                    onActionStyle = viewModel::setActionStyle,
                    renderUserMarkdown = appState.renderUserMarkdown,
                    onRenderUserMarkdown = viewModel::setRenderUserMarkdown,
                    renderAssistantMarkdown = appState.renderAssistantMarkdown,
                    onRenderAssistantMarkdown = viewModel::setRenderAssistantMarkdown,
                    config = settingsConfigFor(
                        viewModel = viewModel,
                        serverSettings = serverSettingsState,
                    ),
                )
            }
    }

    LaunchedEffect(appTabs, currentRoute) {
        navigator.ensureTabAvailable(appTabs)
        navigator.syncTabHistory()
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalChatWebViewEnabled provides appState.useWebViewForChat,
        LocalMermaidRenderer provides app.mermaidRenderer,
        LocalPluginSendHost provides pluginSendHost,
        LocalPluginQuickEntries provides pluginQuickEntries,
    ) {
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        AppNavHost(
            navController = navController,
            appTabs = appTabs,
            tabSwitch = { navigator.tabSwitchSnapshot() },
        ) { current ->
        when (current) {
            AppPage.HOME -> homeContent()
            AppPage.LIST -> {
                // 列表页要显示收件箱未读角标，而角标只在进过收件箱后才有值；
                // 每次落到列表页拉一次，代价是一页事件（默认 30 条）。
                LaunchedEffect(Unit) { viewModel.inbox.refresh() }
                ChatListScreen(
                    instanceId = activeId.orEmpty(),
                    chats = chatVmState.chats,
                    loading = chatVmState.loading,
                    compact = appState.compactList,
                    previews = chatVmState.previews,
                    archivedCount = chatVmState.archivedChats.size,
                    onOpen = { chatId ->
                        chatVm.openChat(chatId)
                        navigator.open(AppRoutes.CHAT)
                    },
                    onCreate = {
                        chatVm.createChat()
                        navigator.open(AppRoutes.CHAT)
                    },
                    onRename = chatVm::renameChat,
                    onDelete = chatVm::deleteChat,
                    onTogglePin = chatVm::togglePin,
                    onArchive = chatVm::archiveChat,
                    onBatchArchive = chatVm::batchArchive,
                    onBatchDelete = chatVm::batchDelete,
                    onOpenArchived = {
                        chatVm.refreshArchivedChats()
                        navigator.open(AppRoutes.CHAT_ARCHIVED)
                    },
                    onOpenTokenUsage = {
                        viewModel.usage.ensureLoaded()
                        navigator.open(AppRoutes.TOKEN_USAGE)
                    },
                    onOpenTerminal = {
                        viewModel.terminal.open()
                        navigator.open(AppRoutes.TERMINAL)
                    },
                    onOpenInbox = {
                        // 进入前刷新一次：未读数与列表内容都要是当前的。
                        viewModel.inbox.refresh()
                        navigator.open(AppRoutes.INBOX_FULL)
                    },
                    inboxUnread = inboxUnread,
                    onOpenSettings = { navigator.open(AppRoutes.settings()) },
                    showArchiveTip = archiveTipVisible,
                    onSuppressArchiveTip = {
                        viewModel.suppressArchiveTipToday()
                        archiveTipVisible = false
                    },
                    onRefresh = {
                        // 列表页要的是列表本身，不是当前对话：这里直接刷新对话列表。
                        chatVm.refreshChats()
                    },
                    groupMode = appState.groupMode,
                    onGroupMode = viewModel::setGroupMode,
                    groups = chatVmState.groups,
                    collapsed = appState.collapsedGroups,
                    onToggleCollapse = { key ->
                        viewModel.setGroupCollapsed(key, key !in appState.collapsedGroups)
                    },
                    onCreateGroup = { name ->
                        chatVm.createGroup(name) { ok ->
                            if (!ok) toast(context, context.getString(R.string.main_create_group_failed))
                        }
                    },
                    onRenameGroup = chatVm::renameGroup,
                    onDeleteGroup = chatVm::deleteGroup,
                    onReorderGroup = chatVm::moveGroup,
                    onMoveChatToGroup = chatVm::setChatGroup,
                    iconStore = app.chatIconStore,
                    iconVersion = iconVersion,
                    onPickIconImage = { chatId ->
                        pendingIconChatId = chatId
                        pendingIconInstanceId = activeId
                        pickChatIcon.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onOpenGlobalSearch = run {
                        // 判定标准集中在这里：插件在 info 里声明 search 即自动开放。
                        val supportsSearch =
                            (appState.bridgeStatus as? io.qwenpaw.node.data.plugin.BridgeStatus.Ready)
                                ?.info?.supports("search") == true
                        if (supportsSearch) {
                            { navigator.open(AppRoutes.CHAT_SEARCH) }
                        } else {
                            null
                        }
                    },
                )
            }

            AppPage.SEARCH -> {
                SearchScreen(
                    state = searchState,
                    // 命中带的是 history.db 的 session_id，与对话 id 不是同一个值，
                    // 两种键都放进映射表，命中才能显示对话名。
                    chatNames = chatVmState.chats.associate { it.id to it.name } +
                        chatVmState.chats.associate { it.sessionId to it.name },
                    onBack = { navigator.back() },
                    onSearch = chatVm::search,
                    onLoadMore = chatVm::loadMoreSearch,
                    onOpenHit = { hit ->
                        chatVm.openChatAtMessage(hit.sessionId, hit.msgId)
                        navigator.open(AppRoutes.CHAT)
                    },
                )
            }

            AppPage.GLOBAL_SEARCH -> {
                io.qwenpaw.node.ui.search.GlobalSearchRoute(
                    chats = chatVmState.chats,
                    onBack = { navigator.back() },
                    onOpenEntry = { openConsoleEntry(it) },
                    onOpenRoute = { navigator.open(it) },
                    onRunAction = { action ->
                        when (action) {
                            "new_chat" -> {
                                chatVm.createChat()
                                navigator.open(AppRoutes.CHAT)
                            }
                            "chat_search" -> navigator.open(AppRoutes.CHAT_SEARCH)
                            "terminal" -> openConsoleEntry(ConsoleEntryId.TERMINAL)
                            "inbox" -> {
                                viewModel.inbox.refresh()
                                navigator.open(AppRoutes.INBOX_FULL)
                            }
                            "workspace" -> navigator.open(AppRoutes.CONSOLE_WORKSPACE)
                            "voice" -> navigator.open(AppRoutes.CONSOLE_VOICE)
                        }
                    },
                    onOpenChat = { chatId ->
                        chatVm.openChat(chatId)
                        navigator.open(AppRoutes.CHAT)
                    },
                    onOpenAllChats = { navigator.openTab(TabSlot.Builtin(AppTab.CHATS)) },
                )
            }

            AppPage.WORKSPACE -> {
                LaunchedEffect(Unit) { viewModel.workspace.ensureLoaded() }
                WorkspaceRoute(
                    viewModel = viewModel,
                    state = workspaceState,
                    fromChat = false,
                    onBack = { navigator.back() },
                    onOpenGit = { navigator.open(AppRoutes.CONSOLE_WORKSPACE_GIT) },
                    onOpenCheckpoint = { navigator.open(AppRoutes.CONSOLE_CHECKPOINT) },
                    onOpenAgentSettings = { navigator.open(AppRoutes.CONSOLE_RUNTIME_ADVANCED) },
                    onOpenWorkspacePicker = {
                        navigator.open(AppRoutes.CONSOLE_WORKSPACE_PICKER)
                    },
                )
            }

            AppPage.CHAT_FILES -> {
                WorkspaceRoute(
                    viewModel = viewModel,
                    state = workspaceState,
                    fromChat = true,
                    chatState = chatVmState,
                    onBack = { navigator.back() },
                    onOpenGit = {},
                    onOpenCheckpoint = {},
                    onOpenAgentSettings = {},
                    onOpenWorkspacePicker = {
                        viewModel.chat().resetWorkspacePickerDraft()
                        navigator.open(AppRoutes.CHAT_WORKSPACE_PICKER)
                    },
                )
            }

            AppPage.WORKSPACE_PICKER_AGENT -> WorkspacePickerAgentRoute(
                viewModel = viewModel,
                state = workspaceState,
                remoteStore = remotePathStore,
                navigator = navigator,
            )

            AppPage.WORKSPACE_PICKER_CHAT -> WorkspacePickerChatRoute(
                viewModel = viewModel,
                state = chatVmState,
                remoteStore = remotePathStore,
                navigator = navigator,
            )

            AppPage.REMOTE_PATH_PICKER -> RemotePathPickerRoute(
                viewModel = viewModel,
                store = remotePathStore,
                navigator = navigator,
            )

            AppPage.VOICE -> {
                val voiceServer by viewModel.settingsConfig.voice.collectAsState()
                io.qwenpaw.node.ui.settings.VoiceTranscriptionScreen(
                    state = voiceServer,
                    onBack = { navigator.back() },
                    onLoad = { viewModel.settingsConfig.loadVoiceSettings(force = true) },
                    onAudioMode = viewModel.settingsConfig::setAudioMode,
                    onProviderType = viewModel.settingsConfig::setTranscriptionProviderType,
                    onProvider = viewModel.settingsConfig::setTranscriptionProvider,
                    onModel = viewModel.settingsConfig::setTranscriptionModel,
                    onInstallLocalWhisper = viewModel.settingsConfig::installLocalWhisper,
                    onEnableLocalWhisper = viewModel.settingsConfig::enableLocalWhisper,
                    onRefreshLocalWhisper = viewModel.settingsConfig::refreshLocalWhisper,
                )
            }

            AppPage.DEBUG -> {
                val debugState by viewModel.debug.state.collectAsState()
                io.qwenpaw.node.ui.console.DebugScreen(
                    state = debugState,
                    onBack = { navigator.back() },
                    onRefresh = { viewModel.debug.refresh() },
                )
            }

            AppPage.BACKUP -> {
                LaunchedEffect(Unit) { viewModel.backup.ensureLoaded() }
                io.qwenpaw.node.ui.backup.BackupScreen(
                    state = backupState,
                    onBack = { navigator.back() },
                    onOpenCreate = { navigator.open(AppRoutes.CONSOLE_BACKUP_CREATE) },
                    actions = backupActions(viewModel),
                )
            }

            AppPage.BACKUP_CREATE -> {
                LaunchedEffect(Unit) { viewModel.backup.ensureLoaded() }
                io.qwenpaw.node.ui.backup.BackupCreateScreen(
                    state = backupState,
                    actions = backupActions(viewModel),
                    onBack = { navigator.back() },
                )
            }

            AppPage.CHECKPOINT -> {
                LaunchedEffect(Unit) { viewModel.checkpoint.ensureLoaded() }
                // 只读对话页是检查点的下一层：打开会话时切到 CHECKPOINT_CHAT，
                // 返回时弹出这一页，自然回到检查点页。
                LaunchedEffect(checkpointState.viewingSession?.sessionKey) {
                    if (checkpointState.viewingSession != null) {
                        navigator.open(AppRoutes.CONSOLE_CHECKPOINT_CHAT)
                    }
                }
                io.qwenpaw.node.ui.checkpoint.CheckpointScreen(
                    state = checkpointState,
                    onBack = { navigator.back() },
                    actions = io.qwenpaw.node.ui.checkpoint.CheckpointActions(
                        refresh = viewModel.checkpoint::refresh,
                        toggleAuto = viewModel.checkpoint::toggleAuto,
                        openSnapshot = viewModel.checkpoint::openSnapshot,
                        closeSnapshot = viewModel.checkpoint::closeSnapshot,
                        setSnapshotName = viewModel.checkpoint::setSnapshotName,
                        dismissSnapshot = viewModel.checkpoint::dismissSnapshot,
                        submitSnapshot = viewModel.checkpoint::submitSnapshot,
                        openRestore = viewModel.checkpoint::openRestore,
                        dismissRestore = viewModel.checkpoint::dismissRestore,
                        setIncludeMemory = viewModel.checkpoint::setIncludeMemory,
                        setIncludeFiles = viewModel.checkpoint::setIncludeFiles,
                        toggleFile = viewModel.checkpoint::toggleFile,
                        selectAllFiles = viewModel.checkpoint::selectAllFiles,
                        clearFiles = viewModel.checkpoint::clearFiles,
                        loadPreview = viewModel.checkpoint::loadPreview,
                        applyRestore = viewModel.checkpoint::applyRestore,
                        updateGcDraft = viewModel.checkpoint::updateGcDraft,
                        saveGcSettings = viewModel.checkpoint::saveGcSettings,
                        previewGc = viewModel.checkpoint::previewGc,
                        applyGc = viewModel.checkpoint::applyGc,
                        requestReset = viewModel.checkpoint::requestReset,
                        dismissReset = viewModel.checkpoint::dismissReset,
                        confirmReset = viewModel.checkpoint::confirmReset,
                        dismissNotice = viewModel.checkpoint::dismissNotice,
                        dismissError = viewModel.checkpoint::dismissError,
                    ),
                )
            }

            AppPage.CHECKPOINT_CHAT -> {
                val viewing = checkpointState.viewingSession
                if (viewing == null) {
                    // 快照刚创建成功或已返回：这一帧之后由状态驱动切回检查点页。
                    LaunchedEffect(Unit) { navigator.popTo(AppRoutes.CONSOLE_CHECKPOINT) }
                } else {
                    CheckpointChatPane(
                        viewing = viewing,
                        checkpointState = checkpointState,
                        chatState = chatVmState,
                        chatVm = chatVm,
                        imageLoader = imageLoader,
                        connection = connection,
                        appearance = messageAppearance,
                        assistantCollapse = appState.assistantCollapse,
                        renderUserMarkdown = appState.renderUserMarkdown,
                        renderAssistantMarkdown = appState.renderAssistantMarkdown,
                        showReasoning = appState.showReasoning,
                        onBack = {
                            viewModel.checkpoint.closeSnapshot()
                            navigator.popTo(AppRoutes.CONSOLE_CHECKPOINT)
                        },
                        snapshotName = viewModel.checkpoint::setSnapshotName,
                        submitSnapshot = viewModel.checkpoint::submitSnapshot,
                        dismissSnapshot = viewModel.checkpoint::dismissSnapshot,
                    )
                }
            }

            AppPage.CHAT -> chatContent()
            // 一条消息的原始 Markdown，从「选择文本」的询问里进入。
            AppPage.MESSAGE_SOURCE -> io.qwenpaw.node.ui.chat.MessageSourceScreen(
                text = sourceText.orEmpty(),
                onBack = { navigator.back() },
            )

            AppPage.ARCHIVED -> {
                io.qwenpaw.node.ui.chat.ArchivedScreen(
                    chats = chatVmState.archivedChats,
                    onBack = { navigator.back() },
                    onUnarchive = { chatId ->
                        chatVm.unarchiveChat(chatId)
                    },
                    onDelete = { chatId ->
                        chatVm.deleteChat(chatId)
                    },
                    onBatchUnarchive = { ids -> chatVm.batchUnarchive(ids) },
                    onBatchDelete = { ids -> chatVm.batchDelete(ids) },
                )
            }

            AppPage.TOKEN_USAGE -> {
                io.qwenpaw.node.ui.stats.UsageScreen(
                    state = usageState,
                    onBack = { navigator.back() },
                    onRange = viewModel.usage::setRange,
                    onRetry = viewModel.usage::refresh,
                    onCustomRange = viewModel.usage::setCustomRange,
                )
            }

            AppPage.PORTABILITY -> {
                // 目标智能体由路由参数决定：创建后导入用新 id，卡片菜单用该行 id。
                val targetAgent = routeArgs?.getString("agentId")?.takeIf { it.isNotBlank() }
                LaunchedEffect(targetAgent) {
                    viewModel.portability.setTargetAgent(targetAgent)
                }
                io.qwenpaw.node.ui.agents.PortabilityImportScreen(
                    state = portabilityState,
                    targetAgentName = agentsState.rows
                        .firstOrNull { it.agent.id == targetAgent }?.agent?.name,
                    agents = agentsState.rows.map { it.agent },
                    onBack = { navigator.back() },
                    onEnsureLoaded = viewModel.portability::load,
                    onSelectTargetAgent = viewModel.portability::setTargetAgent,
                    onToggleSource = viewModel.portability::toggleSource,
                    onCreateJob = viewModel.portability::createJob,
                    onToggleAsset = viewModel.portability::toggleAsset,
                    onSessions = viewModel.portability::setSessions,
                    onAllowPluginExecution = viewModel.portability::setAllowPluginExecution,
                    onToReview = viewModel.portability::toReview,
                    onBackToInventory = viewModel.portability::backToInventory,
                    onBackToSources = viewModel.portability::backToSources,
                    onStartImport = viewModel.portability::startImport,
                    onRetryFailed = viewModel.portability::retryFailed,
                    onCancel = viewModel.portability::cancel,
                    onStopPolling = viewModel.portability::stopPolling,
                    onDismissNotice = viewModel.portability::dismissNotice,
                )
            }

            AppPage.CHANNEL -> {
                io.qwenpaw.node.ui.channels.ChannelScreen(
                    state = channelState,
                    onBack = { navigator.back() },
                    onEnsureLoaded = { viewModel.channels.refresh() },
                    onRefresh = { viewModel.channels.refresh(force = true) },
                    onRepairChannel = viewModel.channels::repairChannel,
                    onOpenConfig = { key, name ->
                        viewModel.channelConfig.open(key, name)
                        navigator.open(AppRoutes.channelConfig(key, name))
                    },
                    onOpenDetail = { key, name ->
                        navigator.open(AppRoutes.channelDetail(key, name))
                    },
                    onConsumeNotice = viewModel.channels::consumeNotice,
                    onOpenConsole = openConsole,
                    acl = aclState,
                    onRefreshAcl = {
                        viewModel.acl.setTab(io.qwenpaw.node.ui.acl.AclTab.CHAT)
                        viewModel.acl.refresh()
                    },
                    onOpenAclPending = {
                        navigator.open(AppRoutes.channelAclPending())
                    },
                    onOpenAclAccess = {
                        navigator.open(AppRoutes.channelAclAccess())
                    },
                )
            }

            AppPage.CHANNEL_DETAIL -> {
                val key = routeArgs?.getString("key").orEmpty()
                val name = routeArgs?.getString("name").orEmpty().ifBlank { key }
                val row = channelState.channels.firstOrNull { it.key == key }
                val pending = aclState.chatPending.count { it.channel == key }
                val aclCount = aclState.chatChannels[key]?.whitelist?.size ?: 0
                io.qwenpaw.node.ui.channels.ChannelDetailScreen(
                    title = name,
                    row = row,
                    pending = pending,
                    aclCount = aclCount,
                    onBack = { navigator.back() },
                    onOpenConfig = {
                        viewModel.channelConfig.open(key, name)
                        navigator.open(AppRoutes.channelConfig(key, name))
                    },
                    onOpenAclPending = {
                        navigator.open(AppRoutes.channelAclPending(key))
                    },
                    onOpenAclAccess = {
                        navigator.open(AppRoutes.channelAclAccess(key))
                    },
                    onRefresh = { viewModel.channels.refresh(force = true) },
                    refreshing = channelState.loading,
                )
            }

            AppPage.CHANNEL_ACL_PENDING -> ChannelAclPendingRoute(
                viewModel = viewModel,
                initialChannel = channelAclChannel,
                onBack = { navigator.back() },
            )

            AppPage.CHANNEL_ACL_ACCESS -> ChannelAclAccessRoute(
                viewModel = viewModel,
                initialChannel = channelAclChannel,
                onBack = { navigator.back() },
            )

            AppPage.CHANNEL_CONFIG -> ChannelConfigPage(
                viewModel = viewModel,
                onBack = {
                    viewModel.channelConfig.clear()
                    navigator.back()
                },
                retryKey = { channelConfigKey },
                openConsole = openConsole,
                onOpenUrl = { url -> navigator.open(AppRoutes.webPage(url)) },
            )

            AppPage.LOCAL_MODELS -> {
                io.qwenpaw.node.ui.localmodels.LocalModelsScreen(
                    state = localModelsState,
                    onBack = { navigator.back() },
                    onEnsureLoaded = { viewModel.localModels.refresh() },
                    onStopPolling = viewModel.localModels::stopPolling,
                    onInstallRuntime = viewModel.localModels::installRuntime,
                    onDownloadModel = viewModel.localModels::downloadModel,
                    onCancel = viewModel.localModels::cancelActive,
                    onConsumeMessage = viewModel.localModels::consumeMessage,
                    onOpenConsole = openConsole,
                    onDeleteModel = viewModel.localModels::deleteModel,
                    onStartServer = viewModel.localModels::startServer,
                    onStopServer = viewModel.localModels::stopServer,
                    onCheckUpdate = viewModel.localModels::checkUpdate,
                    onUpdateRuntime = viewModel.localModels::updateRuntime,
                    onSaveConfig = viewModel.localModels::saveConfig,
                    onConfigDraftChange = viewModel.localModels::updateConfigDraft,
                    onReloadConfig = { viewModel.localModels.loadConfig(force = true) },
                    onInstallPlugin = viewModel.localModels::installPlugin,
                    onRefreshPlugin = viewModel.localModels::refreshPlugin,
                )
            }

            AppPage.PLUGIN_MANAGE -> PluginManagePage(
                viewModel = viewModel,
                state = pluginManageState,
                pluginId = managedPluginId,
                onBack = { navigator.back() },
                onOpenDependency = { operationId ->
                    viewModel.dependencyUpgrade.open(operationId)
                    navigator.open(AppRoutes.CONSOLE_DEPENDENCY)
                },
                onOpenConsole = openConsole,
            )

            AppPage.LOCAL_PLUGIN_MANAGE -> io.qwenpaw.node.ui.localplugin.LocalPluginManageRoute(
                viewModel = localPluginViewModel,
                onBack = { navigator.back() },
                onOpenMarket = { navigator.open(AppRoutes.LOCAL_PLUGIN_MARKET) },
                onOpenPluginPage = { pluginId, pageId ->
                    navigator.open(AppRoutes.localPluginPage(pluginId, pageId))
                },
                onOpenTabBarSettings = { navigator.open(AppRoutes.SETTINGS_TABBAR) },
            )

            AppPage.LOCAL_PLUGIN_MARKET -> io.qwenpaw.node.ui.localplugin.LocalPluginMarketRoute(
                viewModel = localPluginViewModel,
                onBack = { navigator.back() },
            )

            AppPage.LOCAL_PLUGIN_PAGE -> {
                val pluginId = routeArgs?.getString("pluginId").orEmpty()
                val pageId = routeArgs?.getString("pageId").orEmpty()
                io.qwenpaw.node.ui.localplugin.LocalPluginPageScreen(
                    pluginId = pluginId,
                    pageId = pageId,
                    pluginStore = app.pluginStore,
                    registry = app.pluginRegistry,
                    dataStore = app.pluginDataStore,
                    payloadHolder = app.pluginPayloadHolder,
                    api = app.api,
                    connection = { connection },
                    trustedHosts = appState.trustedHosts,
                    onBack = { navigator.back() },
                    onOpenPage = { nextPluginId, nextPageId ->
                        navigator.open(AppRoutes.localPluginPage(nextPluginId, nextPageId))
                    },
                    onOpenBrowser = { url -> confirmBrowser(url) },
                )
            }

            AppPage.DEPENDENCY_UPGRADE -> DependencyUpgradePage(
                viewModel = viewModel,
                state = dependencyUpgradeState,
                onBack = { navigator.back() },
                onOpenConsole = openConsole,
            )

            AppPage.RUNTIME -> RuntimeRoute(
                viewModel = viewModel,
                onBack = { navigator.back() },
                onOpenMcp = { navigator.open(AppRoutes.CONSOLE_MCP) },
            )

            AppPage.RUNTIME_ADVANCED -> RuntimeRoute(
                viewModel = viewModel,
                onBack = { navigator.back() },
                advanced = true,
                onOpenMcp = { navigator.open(AppRoutes.CONSOLE_MCP) },
            )

            AppPage.AGENTS, AppPage.AGENT_MANAGE -> AgentsRoute(
                viewModel = viewModel,
                state = agentsState,
                appState = appState,
                chatState = chatVmState,
                defaultAgentAvatarFile = app.avatarStore.fileFor(
                    io.qwenpaw.node.avatar.AvatarStore.KIND_AGENT,
                ),
                activeAgentId = instances.firstOrNull { it.id == activeId }?.agentId,
                exportState = backupState.agentExport,
                darkTheme = darkTheme,
                presentationStore = agentPresentationStore,
                instanceId = activeId.orEmpty(),
                onBack = if (current == AppPage.AGENT_MANAGE) {
                    { navigator.back() }
                } else {
                    null
                },
                onOpenManage = { navigator.open(AppRoutes.AGENT_MANAGE) },
                onOpenCreate = { navigator.open(AppRoutes.AGENT_CREATE) },
                onOpenConfig = { id ->
                    viewModel.agents.useAsCurrent(id)
                    navigator.open(AppRoutes.CONSOLE_AGENT)
                },
                onOpenProfile = { id ->
                    agentProfileParent.value = null
                    navigator.open(AppRoutes.agentProfile(id))
                },
                onOpenAgentEdit = { id -> navigator.open(AppRoutes.agentEdit(id)) },
                onOpenChat = { chatId ->
                    chatVm.openChat(chatId)
                    navigator.open(AppRoutes.CHAT)
                },
                onNewChat = {
                    chatVm.createChat()
                    navigator.open(AppRoutes.CHAT)
                },
                onOpenPortability = { agentId ->
                    navigator.open(AppRoutes.agentPortability(agentId))
                },
            )
            AppPage.AGENT_PROFILE -> AgentProfileRoute(
                agent = agentsState.rows
                    .firstOrNull { it.agent.id == routeArgs?.getString("agentId") }?.agent,
                chats = chatVmState.chats,
                defaultAgentAvatarFile = app.avatarStore.fileFor(
                    io.qwenpaw.node.avatar.AvatarStore.KIND_AGENT,
                ),
                viewModel = viewModel,
                presentationStore = agentPresentationStore,
                instanceId = (activeInstance?.id ?: activeId).orEmpty(),
                connection = connection,
                pluginDataStore = app.pluginDataStore,
                pluginIds = app.pluginStore.list().map { it.id },
                agentDataSupported =
                    (appState.bridgeStatus as? io.qwenpaw.node.data.plugin.BridgeStatus.Ready)
                        ?.info?.supports("agent_data") == true,
                instanceName = activeInstance?.name.orEmpty(),
                instanceAlias = activeInstance?.let {
                    app.instanceRepository.activeEntry(it)?.alias?.takeIf { alias -> alias.isNotBlank() }
                },
                instanceAddress = activeInstance?.let { instance ->
                    val entry = app.instanceRepository.activeEntry(instance)
                    when (entry?.type) {
                        io.qwenpaw.node.data.local.AddressType.SSH ->
                            entry.tunnel?.let { "${it.remoteHost}:${it.remotePort}" }.orEmpty()
                        else -> app.instanceRepository.resolvedBaseUrl(instance)
                    }
                }.orEmpty(),
                previewModelLabel = io.qwenpaw.node.ui.home.homeAgentModelLabel(
                    chatVmState.currentModelLabel,
                    agentsState.rows
                        .firstOrNull { it.agent.id == routeArgs?.getString("agentId") }
                        ?.agent?.activeModel?.model,
                ),
                previewApprovalLevel = chatVmState.approvalLevel,
                previewServer = activeInstance?.let { instance ->
                    val entry = app.instanceRepository.activeEntry(instance)
                    val address = app.instanceRepository.resolvedBaseUrl(instance)
                        .removePrefix("https://")
                        .removePrefix("http://")
                        .trimEnd('/')
                    io.qwenpaw.node.ui.home.HomeServerUi(
                        name = instance.name.ifBlank { chatVmState.boundServerName },
                        address = address,
                        addressAlias = entry?.alias?.takeIf { it.isNotBlank() },
                        addressType = entry?.type,
                        version = instance.serverVersion,
                        pluginVersion = (appState.bridgeStatus as? io.qwenpaw.node.data.plugin.BridgeStatus.Ready)
                            ?.info?.pluginVersion,
                        connected = appState.connected,
                        link = appState.serverLink,
                    )
                },
                onBack = {
                    val parent = agentProfileParent.value
                    agentProfileParent.value = null
                    if (parent == null || !navigator.popTo(parent)) navigator.back()
                },
            )
            AppPage.AGENT_EDIT -> AgentEditRoute(
                viewModel = viewModel,
                agentId = routeArgs?.getString("agentId").orEmpty(),
                onBack = { navigator.back() },
                onOpenMailAcl = {
                    viewModel.acl.setTab(io.qwenpaw.node.ui.acl.AclTab.MAIL)
                    navigator.open(AppRoutes.CONSOLE_ACL)
                },
                onOpenMarket = { navigator.open(AppRoutes.CONSOLE_MARKET) },
            )
            AppPage.RUNNING_CONFIG -> RunningConfigRoute(
                viewModel = viewModel,
                state = runningConfigState,
                workspaceState = workspaceState,
                onBack = { navigator.back() },
            )

            AppPage.SECURITY -> settingsStateHolder.SaveableStateProvider("security") {
                SecurityRoute(
                    viewModel = viewModel,
                    state = securityState,
                    noAuthHosts = allowNoAuthHostsState,
                    remoteStore = remotePathStore,
                    navigator = navigator,
                )
            }

            AppPage.MODELS -> {
                // 每次进入重拉：默认模型可能在别处改过（聊天页切模型、Web 控制台），
                // 用 ensureLoaded 会一直显示上次进入时的值。
                LaunchedEffect(Unit) { viewModel.models.refresh() }
                io.qwenpaw.node.ui.settings.ModelsScreen(
                    state = modelsState,
                    onBack = { navigator.back() },
                    onPickDefault = { scope, providerId, model ->
                        viewModel.models.setDefault(scope, providerId, model)
                    },
                    onRetry = viewModel.models::refresh,
                    onDismissNotice = viewModel.models::dismissNotice,
                    onOpenConsole = openConsole,
                    onOpenProvider = { providerId ->
                        viewModel.modelsAdmin.open(providerId)
                        navigator.open(AppRoutes.modelProvider(providerId))
                    },
                    onOpenProviderAdd = {
                        viewModel.providerAdd.begin()
                        navigator.open(AppRoutes.CONSOLE_PROVIDER_ADD)
                    },
                    onOpenModelDefaults = {
                        viewModel.modelDefaults.openAsGlobal()
                        viewModel.modelDefaults.ensureLoaded()
                        navigator.open(AppRoutes.CONSOLE_MODEL_DEFAULTS)
                    },
                    onSelectTab = viewModel.models::setTab,
                )
            }

            AppPage.PROVIDER_ADD -> ProviderAddPage(
                viewModel = viewModel,
                onBack = { navigator.back() },
                onSaved = {
                    viewModel.models.setTab(io.qwenpaw.node.data.model.ProviderScope.LOCAL)
                    viewModel.models.refresh()
                    navigator.back()
                },
            )

            AppPage.MODEL_DEFAULTS -> ModelDefaultsPage(
                viewModel = viewModel,
                onBack = {
                    viewModel.modelDefaults.clear()
                    navigator.back()
                },
            )

            AppPage.MODEL_ADMIN -> ModelsAdminPage(
                viewModel = viewModel,
                onBack = {
                    viewModel.modelsAdmin.clear()
                    navigator.back()
                },
                retryKey = { modelAdminKey },
                openConsole = openConsole,
                onOpenUrl = { url -> confirmBrowser(url) },
            )

            AppPage.SKILLS -> SkillsRoute(
                viewModel = viewModel,
                state = skillsState,
                onBack = { navigator.back() },
                onOpenConfig = { name ->
                    viewModel.skillConfig.open(name)
                    navigator.open(AppRoutes.skillConfig(name))
                },
                onOpenPoolAdmin = { navigator.open(AppRoutes.CONSOLE_SKILL_POOL) },
                onOpenConsole = openConsole,
            )

            AppPage.SKILL_CONFIG -> SkillConfigPage(
                viewModel = viewModel,
                onBack = {
                    viewModel.skillConfig.clear()
                    navigator.back()
                },
                retryKey = { skillConfigKey },
                openConsole = openConsole,
            )

            AppPage.SKILL_POOL -> SkillPoolPage(
                viewModel = viewModel,
                onBack = {
                    viewModel.skillPool.clear()
                    navigator.back()
                },
                onOpenEditor = { name ->
                    if (name == null) {
                        viewModel.skillPool.beginCreate()
                    } else {
                        viewModel.skillPool.beginEdit(name)
                    }
                    navigator.open(AppRoutes.skillPoolEdit(name))
                },
                onOpenBuiltin = {
                    viewModel.skillPool.openBuiltinLibrary()
                    navigator.open(AppRoutes.skillPoolBuiltin())
                },
                onOpenImport = { navigator.open(AppRoutes.CONSOLE_SKILL_POOL_IMPORT) },
                openConsole = openConsole,
            )

            AppPage.SKILL_POOL_EDIT -> SkillPoolEditorPage(
                viewModel = viewModel,
                onBack = {
                    viewModel.skillPool.cancelEditor()
                    navigator.back()
                },
                onSaved = { navigator.back() },
            )

            AppPage.SKILL_POOL_BUILTIN -> SkillPoolBuiltinPage(
                viewModel = viewModel,
                onBack = {
                    viewModel.skillPool.closeBuiltinLibrary()
                    navigator.back()
                },
            )

            AppPage.SKILL_POOL_IMPORT -> SkillPoolImportPage(
                viewModel = viewModel,
                onBack = {
                    viewModel.skillPool.closeUpload()
                    navigator.back()
                },
                onImported = { navigator.back() },
            )

            AppPage.MCP -> McpAdminPage(
                viewModel = viewModel,
                state = mcpState,
                onBack = { navigator.back() },
                onOpenConsole = openConsole,
            )

            AppPage.CONSOLE_EXTENSIONS -> ExtensionsRoute(
                viewModel = viewModel,
                marketState = marketState,
                appState = appCenterState,
                serverVersion = activeInstance?.serverVersion,
                initialTab = if (currentRoute == AppRoutes.CONSOLE_MARKET) {
                    io.qwenpaw.node.ui.extensions.ExtensionsTab.PLUGINS
                } else {
                    io.qwenpaw.node.ui.extensions.ExtensionsTab.APPS
                },
                onBack = { navigator.back() },
                onOpenPawApp = { appId -> navigator.open(AppRoutes.pawApp(appId)) },
                onOpenPluginManage = { pluginId ->
                    viewModel.pluginManage.open(pluginId)
                    navigator.open(AppRoutes.plugin(pluginId))
                },
                onOpenDependency = { operationId ->
                    viewModel.dependencyUpgrade.open(operationId)
                    navigator.open(AppRoutes.CONSOLE_DEPENDENCY)
                },
            )

            AppPage.PAW_APP_HOST -> PawAppHostRoute(
                viewModel = viewModel,
                appId = routeArgs?.getString("id").orEmpty(),
                serverVersion = activeInstance?.serverVersion,
                onBack = { navigator.back() },
                onOpenBrowser = { url -> confirmBrowser(url) },
            )

            AppPage.WEB_VIEW -> io.qwenpaw.node.ui.common.WebViewScreen(
                url = routeArgs?.getString("url").orEmpty(),
                onBack = { navigator.back() },
                onOpenBrowser = { url -> confirmBrowser(url) },
            )

            AppPage.ACL -> {
                LaunchedEffect(Unit) { viewModel.acl.refresh() }
                io.qwenpaw.node.ui.acl.AclScreen(
                    state = aclState,
                    onBack = { navigator.back() },
                    onRefresh = viewModel.acl::refresh,
                    onSetTab = viewModel.acl::setTab,
                    onToggleSelected = viewModel.acl::toggleSelected,
                    onAct = viewModel.acl::act,
                    onRemark = viewModel.acl::remark,
                    onRemoveMember = viewModel.acl::removeMember,
                    onAddMemberFull = viewModel.acl::addMemberFull,
                    onEditEntry = viewModel.acl::editEntry,
                    onResumeProcessing = viewModel.acl::resumeProcessing,
                    onMailFilter = viewModel.acl::setMailFilter,
                    onDismissNotice = viewModel.acl::dismissNotice,
                    currentAgentId = instances.firstOrNull { it.id == activeId }?.agentId
                        ?: "default",
                    onOpenConsole = openConsole,
                    onOpenMcp = { navigator.open(AppRoutes.CONSOLE_MCP) },
                )
            }

            AppPage.INBOX -> {
                io.qwenpaw.node.ui.inbox.InboxScreen(
                    state = inboxState,
                    onBack = if (AppRoutes.isTabRoot(currentRoute)) null else ({ navigator.back() }),
                    onRefresh = viewModel.inbox::refresh,
                    onLoadMore = viewModel.inbox::loadMore,
                    onMarkAllRead = viewModel.inbox::markAllRead,
                    onMarkRead = viewModel.inbox::markRead,
                    onDelete = viewModel.inbox::delete,
                    onDismissError = viewModel.inbox::dismissError,
                    onSourceFilter = viewModel.inbox::setSourceFilter,
                    onAgentFilter = viewModel.inbox::setAgentFilter,
                    onLoadAgents = viewModel.inbox::loadAgentOptions,
                )
            }

            AppPage.TERMINAL -> {
                val terminalState by viewModel.terminal.state.collectAsState()
                io.qwenpaw.node.ui.terminal.TerminalScreen(
                    state = terminalState,
                    actions = io.qwenpaw.node.ui.terminal.TerminalActions(
                        open = viewModel.terminal::open,
                        chooseLocal = viewModel.terminal::chooseLocal,
                        chooseSsh = viewModel.terminal::chooseSsh,
                        chooseDirect = viewModel.terminal::chooseDirect,
                        switchSource = viewModel.terminal::switchSource,
                        dismissSource = viewModel.terminal::dismissSourceDialog,
                        newTab = viewModel.terminal::newTab,
                        selectTab = viewModel.terminal::selectTab,
                        closeActive = viewModel.terminal::closeActive,
                        onLeave = viewModel.terminal::onLeave,
                        respondHostKey = viewModel.terminal::respondHostKey,
                        clearHostKey = viewModel.terminal::clearHostKey,
                        dismissNotice = viewModel.terminal::dismissNotice,
                        dismissError = viewModel.terminal::dismissError,
                        reconnect = viewModel.terminal::reconnect,
                        selectShell = viewModel.terminal::selectShell,
                        setAsDefault = viewModel.terminal::setAsDefaultChecked,
                        setFontSize = viewModel.terminal::setFontSize,
                        renameTab = viewModel.terminal::renameTab,
                    ),
                    onBack = {
                        hideIme()
                        viewModel.terminal.onLeave()
                        navigator.back()
                    },
                    showBack = !AppRoutes.isTabRoot(currentRoute),
                )
            }

            AppPage.GIT -> {
                val gitState by viewModel.git.state.collectAsState()
                io.qwenpaw.node.ui.git.GitScreen(
                    state = gitState,
                    actions = io.qwenpaw.node.ui.git.GitActions(
                        open = viewModel.git::open,
                        acknowledge = viewModel.git::acknowledgeNotice,
                        refresh = viewModel.git::load,
                        showDiff = viewModel.git::showDiff,
                        showCommitDiff = viewModel.git::showCommitDiff,
                        stage = viewModel.git::stage,
                        unstage = viewModel.git::unstage,
                        commit = viewModel.git::commit,
                        updateMessage = viewModel.git::updateMessage,
                        selectTab = viewModel.git::selectTab,
                        dismissDiff = viewModel.git::dismissDiff,
                        dismissError = viewModel.git::dismissError,
                        dismissNotice = viewModel.git::dismissNotice,
                        openCommitSheet = viewModel.git::openCommitSheet,
                        dismissCommitSheet = viewModel.git::dismissCommitSheet,
                        requestCheckout = viewModel.git::requestCheckout,
                        confirmCheckout = viewModel.git::confirmCheckout,
                        dismissCheckout = viewModel.git::dismissCheckout,
                        requestDiscard = viewModel.git::requestDiscard,
                        confirmDiscard = viewModel.git::confirmDiscard,
                        dismissDiscard = viewModel.git::dismissDiscard,
                        requestRevert = viewModel.git::requestRevert,
                        confirmRevert = viewModel.git::confirmRevert,
                        dismissRevert = viewModel.git::dismissRevert,
                    ),
                    onBack = { navigator.back() },
                    serverName = consoleServerName,
                    onOpenConsole = openConsole,
                )
            }

            AppPage.CONSOLE, AppPage.CONSOLE_AGENT, AppPage.CONSOLE_GLOBAL,
            AppPage.TOOLS, AppPage.ENVIRONMENTS,
            AppPage.OFFLOAD, AppPage.CRON, AppPage.CRON_EDIT, AppPage.CONSOLE_HEARTBEAT -> ConsoleRoute(
                page = consolePageOf(current) ?: ConsolePage.HOME,
                serverName = consoleServerName,
                serverAddress = consoleServerAddress,
                agentName = consoleAgentName,
                agents = consoleAgents,
                currentAgentId = consoleAgentId,
                toolsState = toolsState,
                envsState = envsState,
                offloadState = offloadState,
                cronState = cronState,
                heartbeatState = heartbeatState,
                callbacks = ConsoleRouteCallbacks(
                    onSwitchAgent = { viewModel.agents.useAsCurrent(it) },
                    onOpenScope = { scope ->
                        navigator.open(
                            when (scope) {
                                ConsoleScopeId.AGENT -> AppRoutes.CONSOLE_AGENT
                                ConsoleScopeId.GLOBAL -> AppRoutes.CONSOLE_GLOBAL
                            },
                        )
                    },
                    onOpenEntry = { openConsoleEntry(it) },
                    onOpenLocalPlugins = { navigator.open(AppRoutes.LOCAL_PLUGIN_MANAGE) },
                    onOpenAppSettings = { navigator.open(AppRoutes.settings()) },
                    onOpenSearch = { navigator.open(AppRoutes.GLOBAL_SEARCH) },
                    // 控制台首页是 tab 根：作用域的返回直接 pop 回它。
                    onBackHome = { navigator.openTab(TabSlot.Builtin(AppTab.CONSOLE)) },
                    onBackScope = { navigator.back() },
                    onBackAgentList = { navigator.back() },
                    onBackAgentScope = { navigator.back() },
                    onBackGlobalScope = { navigator.back() },
                    onBackCron = { navigator.back() },
                    onEnsureAgents = {
                        viewModel.agents.setCurrentAgent(activeInstance?.agentId)
                        viewModel.agents.refresh()
                    },
                    onLoadTools = { viewModel.settingsConfig.loadTools() },
                    onToggleTool = viewModel.settingsConfig::toggleTool,
                    onToolAsync = viewModel.settingsConfig::setToolAsync,
                    onSaveToolConfig = viewModel.settingsConfig::saveToolConfig,
                    onBulkTools = viewModel.settingsConfig::setAllTools,
                    onLoadEnvs = { viewModel.settingsConfig.loadEnvs() },
                    onSaveEnvs = viewModel.settingsConfig::saveEnvs,
                    onSaveAuthEnabled = viewModel.settingsConfig::saveAuthEnabled,
                    onDeleteEnv = viewModel.settingsConfig::deleteEnv,
                    onResetEnv = viewModel.settingsConfig::resetEnv,
                    onLoadOffload = { viewModel.settingsConfig.loadOffload() },
                    onSetOffload = viewModel.settingsConfig::setOffload,
                    onLoadCron = { viewModel.cron.refresh() },
                    onToggleCron = viewModel.cron::setEnabled,
                    onRunCron = viewModel.cron::runNow,
                    onPromoteCron = viewModel.cron::promote,
                    onDeleteCron = viewModel.cron::delete,
                    onLoadCronHistory = viewModel.cron::loadHistory,
                    dismissCronRowError = viewModel.cron::dismissRowError,
                    dismissCronError = viewModel.cron::dismissError,
                    onSetCronTimezone = viewModel.cron::setServerTimezone,
                    onLoadHeartbeat = viewModel.heartbeat::refresh,
                    onHeartbeatEnabled = viewModel.heartbeat::setEnabled,
                    onHeartbeatEvery = viewModel.heartbeat::setEvery,
                    onHeartbeatTarget = viewModel.heartbeat::setTarget,
                    onHeartbeatActiveHours = viewModel.heartbeat::setActiveHours,
                    onHeartbeatTimeout = viewModel.heartbeat::setTimeout,
                    onRunHeartbeat = viewModel.heartbeat::runNow,
                    onNewCron = {
                        viewModel.cron.edit(null)
                        navigator.open(AppRoutes.CONSOLE_CRON_EDIT)
                    },
                    onNewCronTemplate = { spec ->
                        viewModel.cron.edit(spec)
                        navigator.open(AppRoutes.CONSOLE_CRON_EDIT)
                    },
                    onEditCron = {
                        viewModel.cron.edit(it)
                        navigator.open(AppRoutes.CONSOLE_CRON_EDIT)
                    },
                    onLoadCronTargets = { viewModel.cron.loadTargets() },
                    onSaveCron = { spec, originalId ->
                        viewModel.cron.save(spec, originalId) { ok ->
                            if (ok) navigator.popTo(AppRoutes.CONSOLE_CRON)
                        }
                    },
                ),
            )

            AppPage.HOME_SETTINGS -> HomeSettingsScreen(
                preferences = homePreferences,
                onPreferencesChange = { next ->
                    homePreferences = next
                    homePreferencesStore.save(next)
                },
                onBack = { navigator.back() },
                subtitles = homeSubtitles,
                onSubtitlesChange = { next ->
                    if (next == null) {
                        homeSubtitles = homeSubtitlesStore.defaults()
                        homeSubtitlesStore.reset()
                    } else {
                        homeSubtitles = next
                        homeSubtitlesStore.save(next)
                    }
                },
            )
            AppPage.TABBAR_SETTINGS -> io.qwenpaw.node.ui.shell.TabBarSettingsScreen(
                tabs = appTabs,
                onTabsChange = { next ->
                    appTabs = next
                    appTabPreferences.save(next)
                },
                onBack = { navigator.back() },
                pluginOptions = pluginSnapshot.pages
                    .filter { it.placement == Placement.TAB }
                    .distinctBy { it.pluginId to it.pageId }
                    .map {
                        io.qwenpaw.node.ui.shell.PluginTabOption(
                            pluginId = it.pluginId,
                            pageId = it.pageId,
                            title = it.title.ifBlank { it.pageId },
                        )
                    },
            )
            AppPage.SSH_KEYS -> {
                io.qwenpaw.node.ui.settings.SshKeysScreen(
                    store = io.qwenpaw.node.data.terminal.SshKeyStore(app),
                    onBack = { navigator.back() },
                )
            }
            AppPage.SETTINGS -> settingsContent()
            AppPage.DIAGNOSTICS -> {
                val id = routeArgs?.getString("instance")?.takeIf { it.isNotBlank() }
                val instance = instances.firstOrNull { it.id == id }
                    ?: app.instanceRepository.active()
                io.qwenpaw.node.ui.diagnostics.ConnectionDiagnosticsScreen(
                    instance = instance,
                    repository = app.instanceRepository,
                    network = netSnapshot,
                    online = app.networkMonitor.online.collectAsState().value,
                    onBack = { navigator.back() },
                )
            }
            // 智能体创建独立页在 S4 接入；在此之前路由存在但立即返回，避免不可达的空页。
            AppPage.AGENT_CREATE -> {
                // 从编辑页返回后再进新建，必须清掉编辑态的预填与只读标记。
                LaunchedEffect(Unit) { viewModel.agentCreate.reset() }
                val createState by viewModel.agentCreate.state.collectAsState()
                val harness by viewModel.runtime.harness.collectAsState()
                val bridge = appState.bridgeStatus
                val portabilityReady =
                    bridge is io.qwenpaw.node.data.plugin.BridgeStatus.Ready &&
                        bridge.info.supports("portability")
                io.qwenpaw.node.ui.agents.AgentCreateScreen(
                    state = createState,
                    portabilityReady = portabilityReady,
                    onBack = {
                        viewModel.agentCreate.reset()
                        navigator.back()
                    },
                    onDraftChange = viewModel.agentCreate::updateDraft,
                    onTouch = viewModel.agentCreate::touch,
                    onEnsureOptions = { viewModel.agentCreate.loadOptions(force = true) },
                    onSave = { done ->
                        viewModel.agents.create(
                            draft = createState.draft,
                            allSkills = createState.allSkillNames,
                            builtinSkills = createState.builtinSkillNames,
                        ) { newId, message ->
                            viewModel.agentCreate.setError(message)
                            done(newId)
                        }
                    },
                    onOpenPortability = { newId ->
                        viewModel.agentCreate.reset()
                        navigator.replace(AppRoutes.agentPortability(newId))
                    },
                    harness = harness,
                    onLoadHarness = viewModel.runtime::loadHarness,
                    onProbeHarness = viewModel.runtime::probe,
                    onLoginHarness = viewModel.runtime::login,
                    onDismissHarnessLogin = viewModel.runtime::dismissLogin,
                    onOpenInstall = { url ->
                        if (url.isBlank()) {
                            navigator.open(AppRoutes.CONSOLE_MARKET)
                        } else {
                            viewModel.market.openInstallUrlDialog(url)
                            navigator.open(AppRoutes.CONSOLE_MARKET)
                        }
                    },
                )
            }
            AppPage.RUN_LOG -> {
                io.qwenpaw.node.ui.log.RunLogScreen(
                    entries = viewModel.logEntries,
                    enabled = appState.logEnabled,
                    kinds = appState.logKinds,
                    onToggleEnabled = viewModel::setLogEnabled,
                    onToggleKind = viewModel::toggleLogKind,
                    onClear = viewModel::clearLog,
                    onExport = {
                        shareText(
                            context,
                            context.getString(R.string.main_export_log_file),
                            viewModel.exportLog(),
                        )
                    },
                    onImport = { logImportLauncher.launch(arrayOf("text/plain", "*/*")) },
                    // 日志页从设置进入，返回也回设置，比直接跳聊天页更符合层级。
                    onBack = { navigator.back() },
                )
            }
        }
        }

        if (selectedTab != null && !io.qwenpaw.node.ui.common.WebViewFullscreen.active) {
            AppTabBar(
                tabs = appTabs,
                selected = selectedTab,
                onSelect = { tab ->
                    if ((tab as? TabSlot.Builtin)?.tab == AppTab.INBOX) viewModel.inbox.refresh()
                    navigator.openTab(tab)
                },
                pluginTitleOf = { slot ->
                    pluginSnapshot.pages
                        .firstOrNull { it.pluginId == slot.pluginId && it.pageId == slot.pageId }
                        ?.title
                        ?.takeIf { it.isNotBlank() }
                        ?: slot.pageId
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        // 撤销条浮在所有页面之上，且避开手势条与底栏。
        io.qwenpaw.node.ui.common.UndoBarHost(
            controller = undoController,
            modifier = Modifier
                .align(androidx.compose.ui.Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    bottom = if (selectedTab != null && !io.qwenpaw.node.ui.common.WebViewFullscreen.active) {
                        78.dp
                    } else {
                        12.dp
                    },
                ),
        )
    }
    }

    // 启动时检测到公网地址未设防：弹一次，读过即止。
    //
    // 放在 Nav 层而不是聊天页，是因为它描述的是「这台服务器」而不是「这个对话」，
    // 用户切到列表或设置页时同样应该看到。
    appState.securityNotice?.let { notice ->
        io.qwenpaw.node.ui.settings.SecurityNoticeDialog(
            notice = notice,
            onDismiss = viewModel::dismissSecurityNotice,
        )
    }

    // 令牌模式下拿不到配对码：说明装什么、升级到什么版本，以及另一种取令牌的途径。
    appState.pairingNotice?.let { notice ->
        AlertDialog(
            onDismissRequest = viewModel::dismissPairingNotice,
            title = { Text(stringResource(R.string.pairing_notice_title)) },
            text = {
                Text(
                    when (notice.reason) {
                        io.qwenpaw.node.ui.PairingNotice.Reason.NO_BRIDGE ->
                            stringResource(R.string.pairing_notice_no_bridge)

                        io.qwenpaw.node.ui.PairingNotice.Reason.BRIDGE_TOO_OLD ->
                            stringResource(R.string.pairing_notice_too_old, notice.pluginVersion)
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.dismissPairingNotice()
                        viewModel.market.openInstallUrlDialog(BRIDGE_ZIP_URL)
                        navigator.open(AppRoutes.CONSOLE_MARKET)
                    },
                ) { Text(stringResource(R.string.pairing_notice_update)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPairingNotice) {
                    Text(stringResource(R.string.pairing_notice_dismiss))
                }
            },
        )
    }

    // 未装配套插件时的安装引导。跳市场并预填 URL，用户不必自己找下载地址。
    appState.bridgeGuide?.let { prompt ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissBridgeGuide(mute = false) },
            title = { Text(stringResource(R.string.bridge_guide_title)) },
            text = { Text(stringResource(R.string.bridge_guide_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearBridgeGuide()
                        viewModel.market.openInstallUrlDialog(BRIDGE_ZIP_URL)
                        navigator.open(AppRoutes.CONSOLE_MARKET)
                    },
                ) { Text(stringResource(R.string.bridge_guide_install)) }
            },
            dismissButton = {
                androidx.compose.foundation.layout.Row {
                    if (prompt.askMute) {
                        TextButton(onClick = { viewModel.dismissBridgeGuide(mute = true) }) {
                            Text(stringResource(R.string.bridge_guide_mute))
                        }
                    }
                    TextButton(onClick = { viewModel.dismissBridgeGuide(mute = false) }) {
                        Text(stringResource(R.string.bridge_guide_later))
                    }
                }
            },
        )
    }

    // 发现 APK 新版本。四个动作各自说明后果：稍后只关这一屏，跳过该版本记住版本号，
    // 关闭检查更新跳到关于页再确认一次——一次性关掉自动检查不该由对话框直接决定。
    appState.updatePrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = viewModel::dismissUpdatePrompt,
            title = { Text(stringResource(R.string.update_available_title, prompt.version)) },
            text = {
                androidx.compose.foundation.layout.Column {
                    Text(
                        stringResource(R.string.update_available_message, prompt.currentVersion),
                    )
                    if (prompt.notes.isNotBlank()) {
                        androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
                        Text(
                            text = prompt.notes.take(400),
                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.dismissUpdatePrompt()
                    openExternal(context, prompt.url)
                }) { Text(stringResource(R.string.update_action_download)) }
            },
            dismissButton = {
                androidx.compose.foundation.layout.Row {
                    TextButton(onClick = viewModel::skipUpdateVersion) {
                        Text(stringResource(R.string.update_action_skip_version))
                    }
                    TextButton(onClick = {
                        viewModel.dismissUpdatePrompt()
                        openAboutOnEnter = true
                        pendingDisableUpdateCheck = true
                        navigator.open(AppRoutes.settings(SettingsOpen.ABOUT))
                    }) { Text(stringResource(R.string.update_action_disable_check)) }
                    TextButton(onClick = viewModel::dismissUpdatePrompt) {
                        Text(stringResource(R.string.update_action_later))
                    }
                }
            },
        )
    }

    // 配套插件有新版本。是否提示由插件返回的 notify_client 决定，客户端只负责呈现。
    appState.pluginUpdatePrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = viewModel::dismissPluginUpdatePrompt,
            title = { Text(stringResource(R.string.plugin_update_title, prompt.version)) },
            text = {
                Text(stringResource(R.string.plugin_update_message, prompt.currentVersion))
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.dismissPluginUpdatePrompt()
                    openExternal(context, prompt.url)
                }) { Text(stringResource(R.string.plugin_update_download)) }
            },
            dismissButton = {
                androidx.compose.foundation.layout.Row {
                    TextButton(onClick = viewModel::skipPluginUpdateVersion) {
                        Text(stringResource(R.string.update_action_skip_version))
                    }
                    TextButton(onClick = viewModel::snoozePluginUpdate) {
                        Text(stringResource(R.string.update_action_later))
                    }
                }
            },
        )
    }

    pickingAgent?.let { instance ->
        AgentPickerDialog(
            currentAgentId = instance.agentId,
            // 用实例自带凭据拉列表，不必让用户重新输地址和密码。
            load = { viewModel.loadAgentsFor(instance) },
            onDismiss = { pickingAgent = null },
            onPick = { agentId ->
                viewModel.editInstance(instance.copy(agentId = agentId))
                pickingAgent = null
            },
        )
    }

    if (showVoiceIntro) {
        io.qwenpaw.node.ui.chat.VoiceIntroDialog(
            modelReady = localModel is io.qwenpaw.node.voice.LocalModelState.Ready,
            onDismiss = { showVoiceIntro = false },
            onDownload = {
                showVoiceIntro = false
                viewModel.setVoiceEnabled(true)
                scope.launch { localAsr.download() }
            },
            holdMode = appState.voiceTrigger == io.qwenpaw.node.ui.VoiceTrigger.HOLD,
        )
    }

    // 本地识别未下载模型：说明原因并引导去设置下载。
    if (showVoiceModelRequired) {
        io.qwenpaw.node.ui.chat.VoiceModelRequiredDialog(
            onGoToSettings = {
                showVoiceModelRequired = false
                navigator.open(AppRoutes.settings())
            },
            onDismiss = {
                showVoiceModelRequired = false
                showHideVoiceButton = true
            },
        )
    }

    // 服务端转写不可用：说明原因。配置在服务端那一侧，本机没有可下载的东西。
    voiceUnavailable?.let { status ->
        io.qwenpaw.node.ui.chat.VoiceUnavailableDialog(
            status = status,
            onDismiss = {
                voiceUnavailable = null
                showHideVoiceButton = true
            },
        )
    }

    if (showHideVoiceButton) {
        io.qwenpaw.node.ui.chat.HideVoiceButtonDialog(
            onHide = {
                showHideVoiceButton = false
                viewModel.setVoiceEnabled(false)
            },
            onKeep = { showHideVoiceButton = false },
        )
    }

    PageOverlay(
        targetState = cropSession,
        contentKey = { it.bitmap.hashCode() },
        label = "avatar-crop",
        onActiveChange = { cropOverlayActive = it },
    ) { session ->
        DisposableEffect(session) {
            onDispose { session.bitmap.recycle() }
        }
        io.qwenpaw.node.avatar.AvatarCropScreen(
            bitmap = session.bitmap,
            onCancel = {
                cropping = null
                croppingKind = null
                croppingChatId = null
                croppingInstanceId = null
            },
            onSave = { bitmap ->
                // 两种用途共用同一个裁剪页，落盘目标由进入时选的入口决定。
                val saved = if (session.chatId != null) {
                    app.chatIconStore.saveImage(
                        session.instanceId.orEmpty(),
                        session.chatId,
                        bitmap,
                    )
                } else {
                    app.avatarStore.saveStatic(session.kind.orEmpty(), bitmap)
                }
                cropping = null
                croppingKind = null
                croppingChatId = null
                croppingInstanceId = null
                toast(
                    context,
                    if (!saved) {
                        context.getString(R.string.action_save_failed)
                    } else if (session.chatId != null) {
                        context.getString(R.string.main_icon_saved)
                    } else {
                        context.getString(R.string.main_avatar_saved)
                    },
                )
            },
        )
    }
    }
}

private data class AvatarCropSession(
    val bitmap: android.graphics.Bitmap,
    val kind: String?,
    val chatId: String?,
    val instanceId: String?,
)

/**
 * 把选中的媒体复制到缓存目录并上传到服务端，返回服务端保存的路径。
 *
 * 文件名必须带扩展名。系统相册给出的 uri 末段是 `..._1000000158` 这类纯数字串，
 * 直接拿去上传，服务端也会原样返回一个没有扩展名的路径；而客户端随后要靠
 * `isImageName()` 按扩展名判断该发 `image` 块还是 `file` 块，判否就会把图片
 * 当成普通文件发出去，模型只能看到「一个文件」而看不到图像。
 *
 * 因此这里先向 ContentResolver 要真实显示名，拿不到再按 MIME 补扩展名。
 */
private suspend fun uploadAttachment(
    context: android.content.Context,
    app: QwenPawApp,
    uri: Uri,
): io.qwenpaw.node.data.stream.ChatAttachment? = withContext(Dispatchers.IO) {
    val instance = app.instanceRepository.active() ?: return@withContext null
    val conn = io.qwenpaw.node.data.remote.Connection(
        app.instanceRepository.resolvedBaseUrl(instance),
        instance.token,
        instance.agentId,
        instance.basicAuth,
    )
    val mime = context.contentResolver.getType(uri)
    val name = io.qwenpaw.node.ui.common.uploadFileName(context, uri)
    // 显示名来自外部应用，必须去掉路径段后才能拼进 cacheDir。
    val temp = File(context.cacheDir, io.qwenpaw.node.ui.workspace.sanitizeUploadName(name))
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(temp).use { output -> input.copyTo(output) }
        }
        val uploaded = app.api.upload(conn, temp, mime)
        val fileName = uploaded.fileName.ifBlank { name }
        io.qwenpaw.node.data.stream.ChatAttachment(
            id = java.util.UUID.randomUUID().toString(),
            url = uploaded.url,
            fileName = fileName,
            sizeBytes = uploaded.size.takeIf { it > 0 } ?: temp.length(),
            mimeType = mime,
            isImage = io.qwenpaw.node.data.stream.inferImageAttachment(fileName, mime),
        )
    }.getOrNull().also { temp.delete() }
}

/** 轻量提示，避免为一次性反馈引入 Snackbar 状态机。 */
private fun toast(context: android.content.Context, text: String) {
    android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()
}

/** 已确认过的入口直接打开；地址无效时静默失败，调用方已经关掉了对话框。 */
private fun openExternal(context: android.content.Context, url: String) {
    io.qwenpaw.node.ui.common.openBrowser(context, url)
}

/**
 * 检查点的只读对话页。
 *
 * 单独抽成组件是因为页面里有两段 `LaunchedEffect`：一段拉历史，一段在
 * `viewingSession` 被清空时通知上层退出。放进 `when` 分支内联会与
 * `AnimatedContent` 的作用域纠缠，抽出来后焦点只有一个子节点，进出也更干净。
 */
@Composable
private fun CheckpointChatPane(
    viewing: io.qwenpaw.node.data.model.CheckpointSessionDto,
    checkpointState: io.qwenpaw.node.ui.checkpoint.CheckpointUiState,
    chatState: ChatUiState,
    chatVm: io.qwenpaw.node.ui.chat.ChatViewModel,
    imageLoader: io.qwenpaw.node.ui.chat.ChatImageLoader?,
    connection: io.qwenpaw.node.data.remote.Connection?,
    appearance: io.qwenpaw.node.ui.chat.MessageAppearance,
    assistantCollapse: io.qwenpaw.node.ui.chat.AssistantCollapse,
    renderUserMarkdown: Boolean,
    renderAssistantMarkdown: Boolean,
    showReasoning: Boolean,
    onBack: () -> Unit,
    snapshotName: (String) -> Unit,
    submitSnapshot: () -> Unit,
    dismissSnapshot: () -> Unit,
) {
    val chats = chatState.chats + chatState.archivedChats
    // 检查点的会话标识来自 history.db，对话列表里的 id 是对话 id，两者可能不同。
    // 用会话标识与其 id 双路匹配，找不到时只显示提示，不阻止创建快照。
    val resolvedId = io.qwenpaw.node.ui.chat.resolveChatId(chats, viewing.sessionId)
    val found = chats.any { it.id == resolvedId || it.sessionId == viewing.sessionId }
    LaunchedEffect(resolvedId) {
        if (found) chatVm.openChat(resolvedId)
    }
    var snapshotDialogOpen by remember { mutableStateOf(false) }
    io.qwenpaw.node.ui.checkpoint.CheckpointChatScreen(
        state = chatState,
        sessionTitle = viewing.title.ifBlank { viewing.sessionKey.take(8) },
        chatMissing = !found,
        creating = checkpointState.snapshotPending,
        error = checkpointState.snapshotError,
        imageLoader = imageLoader,
        connection = connection,
        appearance = appearance,
        assistantCollapse = assistantCollapse,
        renderUserMarkdown = renderUserMarkdown,
        renderAssistantMarkdown = renderAssistantMarkdown,
        showReasoning = showReasoning,
        onBack = onBack,
        onSnapshot = { snapshotDialogOpen = true },
        onRefresh = { chatVm.openChat(resolvedId) },
    )
    val snapshotSession = checkpointState.snapshotSession
    if (snapshotDialogOpen && snapshotSession != null) {
        io.qwenpaw.node.ui.checkpoint.CheckpointSnapshotDialog(
            session = snapshotSession,
            name = checkpointState.snapshotName,
            pending = checkpointState.snapshotPending,
            error = checkpointState.snapshotError,
            onNameChange = snapshotName,
            onConfirm = submitSnapshot,
            onDismiss = {
                snapshotDialogOpen = false
                dismissSnapshot()
            },
        )
    }
}

/**
 * 通过系统分享发送纯文本。
 *
 * 分享的是内容而不是文件：不需要 FileProvider，也不会在用户存储里留下副本。
 * `EXTRA_SUBJECT` 给接收方一个可用的标题（如「某某对话.md」），
 * 用户仍能在分享面板里自行选择目标应用。
 */
private fun shareText(context: android.content.Context, subject: String, text: String) {
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_SUBJECT, subject)
        putExtra(android.content.Intent.EXTRA_TEXT, text)
    }
    context.startActivity(
        android.content.Intent.createChooser(send, context.getString(R.string.main_share_chooser)),
    )
}

@Composable
private fun PluginManagePage(
    viewModel: AppViewModel,
    state: io.qwenpaw.node.ui.plugins.PluginManageUiState,
    pluginId: String?,
    onBack: () -> Unit,
    onOpenDependency: (String) -> Unit,
    onOpenConsole: (() -> Unit)?,
) {
    LaunchedEffect(pluginId) { pluginId?.let(viewModel.pluginManage::open) }
    io.qwenpaw.node.ui.plugins.PluginManageScreen(
        state = state,
        onBack = onBack,
        onRefresh = viewModel.pluginManage::refresh,
        onSetEnabled = viewModel.pluginManage::setEnabled,
        onUnload = viewModel.pluginManage::unload,
        onDelete = viewModel.pluginManage::delete,
        onRepairDependencies = viewModel.pluginManage::repairDependencies,
        onBeginConfigEdit = viewModel.pluginManage::beginConfigEdit,
        onUpdateConfigDraft = viewModel.pluginManage::updateConfigDraft,
        onSaveConfig = { viewModel.pluginManage.saveConfig() },
        onCancelConfigEdit = viewModel.pluginManage::cancelConfigEdit,
        onConfirmInterrupt = viewModel.pluginManage::confirmInterrupt,
        onDismissInterrupt = viewModel.pluginManage::dismissInterrupt,
        onConfirmLegacy = viewModel.pluginManage::confirmLegacyHooks,
        onDismissLegacy = viewModel.pluginManage::dismissLegacyHooks,
        onDismissNotice = viewModel.pluginManage::dismissNotice,
        onEnsureLoaded = viewModel.pluginManage::ensureLoaded,
        onOpenDependency = onOpenDependency,
        onConsumeOpenDependency = viewModel.pluginManage::consumeOpenDependency,
        onOpenConsole = onOpenConsole,
    )
}

@Composable
private fun DependencyUpgradePage(
    viewModel: AppViewModel,
    state: io.qwenpaw.node.ui.plugins.DependencyUpgradeUiState,
    onBack: () -> Unit,
    onOpenConsole: (() -> Unit)?,
) {
    io.qwenpaw.node.ui.plugins.DependencyUpgradeScreen(
        state = state,
        onBack = onBack,
        onRefresh = viewModel.dependencyUpgrade::refresh,
        onApply = viewModel.dependencyUpgrade::apply,
        onCancel = viewModel.dependencyUpgrade::cancel,
        onEnsureStarted = viewModel.dependencyUpgrade::ensureStarted,
        onStopPolling = viewModel.dependencyUpgrade::stopPolling,
        onOpenConsole = onOpenConsole,
    )
}

@Composable
private fun McpAdminPage(
    viewModel: AppViewModel,
    state: io.qwenpaw.node.ui.mcp.McpUiState,
    onBack: () -> Unit,
    onOpenConsole: (() -> Unit)?,
) {
    val context = LocalContext.current
    val confirmBrowser = io.qwenpaw.node.ui.common.rememberBrowserConfirm()
    LaunchedEffect(Unit) { viewModel.mcp.refresh() }
    io.qwenpaw.node.ui.mcp.McpScreen(
        state = state,
        actions = io.qwenpaw.node.ui.mcp.McpActions(
            onRefresh = viewModel.mcp::refresh,
            onSelect = viewModel.mcp::select,
            onCloseDetail = viewModel.mcp::closeDetail,
            onToggle = viewModel.mcp::toggle,
            onReconnect = viewModel.mcp::reconnect,
            onToggleTool = viewModel.mcp::toggleTool,
            onSaveTools = viewModel.mcp::saveTools,
            onSetDefaultEffect = viewModel.mcp::setDefaultEffect,
            onSetToolEffect = viewModel.mcp::setToolEffect,
            onSavePolicy = viewModel.mcp::savePolicy,
            onRetryDetail = { state.selectedKey?.let(viewModel.mcp::select) },
            onDismissNotice = viewModel.mcp::dismissNotice,
            onStartCreate = viewModel.mcp::startCreate,
            onStartEdit = viewModel.mcp::startEdit,
            onStartImport = viewModel.mcp::startImport,
            onUpdateImportText = viewModel.mcp::updateImportText,
            onRunImport = viewModel.mcp::runImport,
            onCloseImport = viewModel.mcp::closeImport,
            onUpdateDraft = viewModel.mcp::updateDraft,
            onSaveDraft = viewModel.mcp::saveDraft,
            onCancelEdit = viewModel.mcp::cancelEdit,
            onConfirmDelete = viewModel.mcp::deleteSelected,
            onStartOAuth = viewModel.mcp::startOAuth,
            onRefreshOAuth = viewModel.mcp::refreshOAuth,
            onRevokeOAuth = viewModel.mcp::revokeOAuth,
            onConsumeOAuthUrl = viewModel.mcp::consumeOAuthUrl,
            onActivatePlugin = viewModel.mcp::activatePlugin,
            onUpdatePlugin = viewModel.mcp::updatePlugin,
        ),
        onBack = onBack,
        onOpenConsole = onOpenConsole,
        onOpenUrl = { url -> confirmBrowser(url) },
    )
}

@Composable
private fun ChannelConfigPage(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    retryKey: () -> String?,
    openConsole: (() -> Unit)?,
    onOpenUrl: (String) -> Unit,
) {
    val configState by viewModel.channelConfig.state.collectAsState()
    io.qwenpaw.node.ui.channels.ChannelConfigScreen(
        state = configState,
        onBack = onBack,
        onRetry = { retryKey()?.let { viewModel.channelConfig.open(it) } },
        onSave = viewModel.channelConfig::save,
        onSetText = viewModel.channelConfig::setText,
        onSetSwitch = viewModel.channelConfig::setSwitch,
        onBeginSecret = viewModel.channelConfig::beginSecretReplace,
        onSetSecret = viewModel.channelConfig::setSecretReplacement,
        onClearSecret = viewModel.channelConfig::clearSecret,
        onCancelSecret = viewModel.channelConfig::cancelSecretChange,
        onRefreshHealth = viewModel.channelConfig::refreshHealth,
        onRequestRestart = viewModel.channelConfig::requestRestart,
        onConfirmRestart = viewModel.channelConfig::confirmRestart,
        onDismissRestart = viewModel.channelConfig::dismissRestart,
        onConfirmConflict = viewModel.channelConfig::confirmConflictSave,
        onDismissConflict = viewModel.channelConfig::dismissConflict,
        onDismissNotice = viewModel.channelConfig::dismissNotice,
        onOpenQr = viewModel.channelConfig::openQr,
        onRetryQr = viewModel.channelConfig::retryQr,
        onCloseQr = viewModel.channelConfig::closeQr,
        onRepair = viewModel.channelConfig::repairChannel,
        onUpdatePlugin = viewModel.channelConfig::updatePlugin,
        onOpenConsole = openConsole,
        onOpenUrl = onOpenUrl,
    )
}

@Composable
private fun SkillConfigPage(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    retryKey: () -> String?,
    openConsole: (() -> Unit)?,
) {
    val configState by viewModel.skillConfig.state.collectAsState()
    io.qwenpaw.node.ui.skills.SkillConfigScreen(
        state = configState,
        onBack = onBack,
        onRetry = { retryKey()?.let { viewModel.skillConfig.open(it) } },
        onSave = viewModel.skillConfig::save,
        onConfigChange = viewModel.skillConfig::setConfigText,
        onSetPreload = viewModel.skillConfig::setPreload,
        onTagDraftChange = viewModel.skillConfig::setTagDraft,
        onAddTags = viewModel.skillConfig::commitTags,
        onRemoveTag = viewModel.skillConfig::removeTag,
        onToggleChannel = viewModel.skillConfig::toggleChannel,
        onRequestClear = viewModel.skillConfig::requestClear,
        onConfirmClear = viewModel.skillConfig::confirmClear,
        onDismissClear = viewModel.skillConfig::dismissClear,
        onFilePathChange = viewModel.skillConfig::setFilePath,
        onReadFile = viewModel.skillConfig::readFile,
        onDismissNotice = viewModel.skillConfig::dismissNotice,
        onOpenConsole = openConsole,
    )
}

@Composable
private fun SkillPoolPage(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onOpenEditor: (String?) -> Unit,
    onOpenBuiltin: () -> Unit,
    onOpenImport: () -> Unit,
    openConsole: (() -> Unit)?,
) {
    val poolState by viewModel.skillPool.state.collectAsState()
    io.qwenpaw.node.ui.skills.SkillPoolScreen(
        state = poolState,
        onBack = onBack,
        onRefresh = viewModel.skillPool::refresh,
        onBeginCreate = { onOpenEditor(null) },
        onBeginEdit = { name -> onOpenEditor(name) },
        onDelete = viewModel.skillPool::deletePoolSkill,
        onToggleBatch = viewModel.skillPool::toggleBatchMode,
        onToggleBatchSelected = viewModel.skillPool::toggleBatchSelected,
        onBatchDelete = viewModel.skillPool::batchDelete,
        onOpenBuiltin = onOpenBuiltin,
        onOpenDistribute = viewModel.skillPool::openDistribute,
        onCloseDistribute = viewModel.skillPool::closeDistribute,
        onToggleDistributeTarget = viewModel.skillPool::toggleDistributeTarget,
        onSetDistributeAll = viewModel.skillPool::setDistributeAll,
        onSetDistributeOverwrite = viewModel.skillPool::setDistributeOverwrite,
        onStartDistribute = viewModel.skillPool::startDistribute,
        onBroadcast = viewModel.skillPool::broadcastPoolSkills,
        onDismissBroadcastConflicts = viewModel.skillPool::dismissBroadcastConflicts,
        onCancelDownload = viewModel.skillPool::cancelDownload,
        onDismissMessage = viewModel.skillPool::dismissMessage,
        onUploadOpen = {
            viewModel.skillPool.openUpload()
            onOpenImport()
        },
        onReconcile = viewModel.skillPool::reconcile,
        onSelectAllSkills = viewModel.skillPool::selectAllSkills,
        onInvertSelection = viewModel.skillPool::invertSelection,
        onClearSelection = viewModel.skillPool::clearSelection,
        onImportUrl = viewModel.skillPool::importPoolSkillFromUrl,
        onUploadClose = viewModel.skillPool::closeUpload,
        onUploadWorkspace = viewModel.skillPool::setUploadWorkspace,
        onUploadSkill = viewModel.skillPool::setUploadSkill,
        onUploadOverwrite = viewModel.skillPool::setUploadOverwrite,
        onUploadConfirm = viewModel.skillPool::confirmUpload,
        onImportZip = viewModel.skillPool::importZip,
        onOpenConsole = openConsole,
    )
}

@Composable
private fun SkillPoolImportPage(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onImported: () -> Unit,
) {
    val state by viewModel.skillPool.state.collectAsState()
    io.qwenpaw.node.ui.skills.SkillPoolImportScreen(
        state = state,
        onBack = onBack,
        onWorkspace = viewModel.skillPool::setUploadWorkspace,
        onWorkspaceQuery = viewModel.skillPool::setUploadWorkspaceQuery,
        onSkillQuery = viewModel.skillPool::setUploadSkillQuery,
        onToggleSkill = viewModel.skillPool::toggleUploadSkill,
        onSelectAllSkills = viewModel.skillPool::selectAllUploadSkills,
        onClearSkills = viewModel.skillPool::clearUploadSkills,
        onOverwrite = viewModel.skillPool::setUploadOverwrite,
        onConfirm = {
            viewModel.skillPool.confirmUpload {
                viewModel.skillPool.closeUpload()
                onImported()
            }
        },
        onDismissNotice = viewModel.skillPool::dismissMessage,
    )
}

@Composable
private fun SkillPoolEditorPage(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val state by viewModel.skillPool.state.collectAsState()
    io.qwenpaw.node.ui.skills.SkillPoolEditorScreen(
        editor = state.editor,
        workspaces = state.workspaces,
        onBack = onBack,
        onSave = { overwrite ->
            viewModel.skillPool.saveEditor(overwrite) { ok -> if (ok) onSaved() }
        },
        onName = viewModel.skillPool::setEditorName,
        onContent = viewModel.skillPool::setEditorContent,
        onConfig = viewModel.skillPool::setEditorConfig,
        onTagDraft = viewModel.skillPool::setEditorTagDraft,
        onAddTags = viewModel.skillPool::commitEditorTags,
        onRemoveTag = viewModel.skillPool::removeEditorTag,
        onSetAutoUpdate = viewModel.skillPool::setEditorAutoUpdate,
        onSetAutoSync = viewModel.skillPool::setEditorAutoSync,
        onToggleTarget = viewModel.skillPool::toggleEditorTarget,
    )
}

@Composable
private fun SkillPoolBuiltinPage(
    viewModel: AppViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.skillPool.state.collectAsState()
    io.qwenpaw.node.ui.skills.SkillPoolBuiltinScreen(
        state = state,
        onBack = onBack,
        onToggle = viewModel.skillPool::toggleBuiltinSelection,
        onLanguage = viewModel.skillPool::setBuiltinLanguage,
        onImport = viewModel.skillPool::confirmBuiltinImport,
        onUpdateBuiltin = viewModel.skillPool::updateBuiltin,
        onDismissMessage = viewModel.skillPool::dismissMessage,
    )
}

@Composable
private fun ModelsAdminPage(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    retryKey: () -> String?,
    openConsole: (() -> Unit)?,
    onOpenUrl: (String) -> Unit,
) {
    val state by viewModel.modelsAdmin.state.collectAsState()
    if (state.providerId == "qwenpaw-local") {
        val localState by viewModel.localModels.state.collectAsState()
        io.qwenpaw.node.ui.localmodels.LocalModelsScreen(
            state = localState,
            onBack = onBack,
            onEnsureLoaded = { viewModel.localModels.refresh() },
            onStopPolling = viewModel.localModels::stopPolling,
            onInstallRuntime = viewModel.localModels::installRuntime,
            onDownloadModel = viewModel.localModels::downloadModel,
            onCancel = viewModel.localModels::cancelActive,
            onConsumeMessage = viewModel.localModels::consumeMessage,
            onOpenConsole = openConsole,
            onDeleteModel = viewModel.localModels::deleteModel,
            onStartServer = viewModel.localModels::startServer,
            onStopServer = viewModel.localModels::stopServer,
            onCheckUpdate = viewModel.localModels::checkUpdate,
            onUpdateRuntime = viewModel.localModels::updateRuntime,
            onSaveConfig = viewModel.localModels::saveConfig,
            onConfigDraftChange = viewModel.localModels::updateConfigDraft,
            onReloadConfig = { viewModel.localModels.loadConfig(force = true) },
            onInstallPlugin = viewModel.localModels::installPlugin,
            onRefreshPlugin = viewModel.localModels::refreshPlugin,
        )
        return
    }
    io.qwenpaw.node.ui.settings.ModelsAdminScreen(
        state = state,
        onBack = onBack,
        onRetry = { retryKey()?.let { viewModel.modelsAdmin.open(it) } },
        onSetTab = viewModel.modelsAdmin::setTab,
        onSave = viewModel.modelsAdmin::saveProvider,
        onSetEnabled = viewModel.modelsAdmin::setEnabled,
        onSetName = viewModel.modelsAdmin::setName,
        onSetBaseUrl = viewModel.modelsAdmin::setBaseUrl,
        onSetAuthMode = viewModel.modelsAdmin::setAuthMode,
        onSetChatModel = viewModel.modelsAdmin::setChatModel,
        onSetCustomHeaders = viewModel.modelsAdmin::setCustomHeaders,
        onSetGenerateKwargs = viewModel.modelsAdmin::setGenerateKwargs,
        onBeginSecret = viewModel.modelsAdmin::beginSecretReplace,
        onSetSecret = viewModel.modelsAdmin::setSecretReplacement,
        onClearSecret = viewModel.modelsAdmin::clearSecret,
        onCancelSecret = viewModel.modelsAdmin::cancelSecretChange,
        onTestModel = viewModel.modelsAdmin::testModel,
        onDiscover = viewModel.modelsAdmin::discover,
        onDelete = viewModel.modelsAdmin::deleteProvider,
        onBeginAddModel = viewModel.modelsAdmin::beginAddModel,
        onBeginEditModel = viewModel.modelsAdmin::beginEditModel,
        onCancelEditModel = viewModel.modelsAdmin::cancelEditModel,
        onSaveModel = viewModel.modelsAdmin::saveModel,
        onEditId = viewModel.modelsAdmin::setEditId,
        onEditName = viewModel.modelsAdmin::setEditName,
        onEditFree = viewModel.modelsAdmin::setEditFree,
        onEditImage = viewModel.modelsAdmin::setEditImage,
        onEditVideo = viewModel.modelsAdmin::setEditVideo,
        onEditType = viewModel.modelsAdmin::setEditType,
        onLoadModelInfo = viewModel.modelsAdmin::loadModelInfo,
        onDeleteModel = viewModel.modelsAdmin::deleteModel,
        onToggleVisibility = viewModel.modelsAdmin::toggleModelVisibility,
        onProbe = viewModel.modelsAdmin::probeModel,
        onPoolSearch = viewModel.modelsAdmin::setPoolSearch,
        onPoolFamily = viewModel.modelsAdmin::setPoolFamily,
        onPoolTab = viewModel.modelsAdmin::setPoolTab,
        onPoolLoad = { viewModel.modelsAdmin.loadPoolPage(0) },
        onSelectAllPool = viewModel.modelsAdmin::selectAllPool,
        onSelectPoolModel = viewModel.modelsAdmin::selectPoolModel,
        onStartOAuth = { viewModel.modelsAdmin.startOAuth(onOpenUrl) },
        onDismissOAuth = viewModel.modelsAdmin::dismissOAuth,
        onDismissNotice = viewModel.modelsAdmin::dismissNotice,
        onOpenUrl = onOpenUrl,
        onOpenConsole = openConsole,
        onOpenModelDetail = viewModel.modelsAdmin::openModelDetail,
        onOpenModelDetailById = viewModel.modelsAdmin::openModelDetailById,
        onCloseModelDetail = viewModel.modelsAdmin::closeModelDetail,
        onModelDetailChange = viewModel.modelsAdmin::updateModelDetail,
        onSaveModelDetail = viewModel.modelsAdmin::saveModelDetail,
    )
}

@Composable
private fun ProviderAddPage(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val state by viewModel.providerAdd.state.collectAsState()
    io.qwenpaw.node.ui.settings.ProviderAddScreen(
        state = state,
        onBack = onBack,
        onId = viewModel.providerAdd::setId,
        onName = viewModel.providerAdd::setName,
        onBaseUrl = viewModel.providerAdd::setBaseUrl,
        onApiKey = viewModel.providerAdd::setApiKey,
        onProtocol = viewModel.providerAdd::setProtocol,
        onSave = viewModel.providerAdd::save,
        onSaved = onSaved,
    )
}

@Composable
private fun ModelDefaultsPage(
    viewModel: AppViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.modelDefaults.state.collectAsState()
    LaunchedEffect(Unit) { viewModel.modelDefaults.ensureLoaded() }
    io.qwenpaw.node.ui.settings.ModelDefaultsScreen(
        state = state,
        onBack = onBack,
        onSelectTab = viewModel.modelDefaults::selectTab,
        onRetry = viewModel.modelDefaults::refresh,
        onGlobalChat = viewModel.modelDefaults::setGlobalChat,
        onGlobalDecision = viewModel.modelDefaults::setGlobalDecision,
        onClearGlobalDecision = viewModel.modelDefaults::clearGlobalDecision,
        onLlmEnabled = viewModel.modelDefaults::setLlmEnabled,
        onLlmMode = viewModel.modelDefaults::setLlmMode,
        onAgentPrimary = viewModel.modelDefaults::setAgentPrimary,
        onAgentDecision = viewModel.modelDefaults::setAgentDecision,
        onAgentSubagent = viewModel.modelDefaults::setAgentSubagent,
        onFallbackEnabled = viewModel.modelDefaults::setFallbackEnabled,
        onAddFallback = viewModel.modelDefaults::addFallback,
        onRemoveFallback = viewModel.modelDefaults::removeFallback,
        onThinking = viewModel.modelDefaults::setThinking,
        onSave = viewModel.modelDefaults::saveAgent,
        onDismissNotice = viewModel.modelDefaults::dismissNotice,
    )
}

/** 控制台作用域与入口对应的壳页面。 */
private fun settingsConfigFor(
    viewModel: AppViewModel,
    serverSettings: io.qwenpaw.node.ui.settings.ServerSettingsUiState,
): io.qwenpaw.node.ui.settings.SettingsConfig =
    io.qwenpaw.node.ui.settings.SettingsConfig(
        serverSettings = serverSettings,
        onLoadServerSettings = { viewModel.settingsConfig.loadServerSettings() },
        onSetServerLanguage = viewModel.settingsConfig::setServerLanguage,
    )

private fun consolePageOf(screen: AppPage): ConsolePage? = when (screen) {
    AppPage.CONSOLE -> ConsolePage.HOME
    AppPage.CONSOLE_AGENT -> ConsolePage.AGENT
    AppPage.CONSOLE_GLOBAL -> ConsolePage.GLOBAL
    AppPage.TOOLS -> ConsolePage.TOOLS
    AppPage.ENVIRONMENTS -> ConsolePage.ENVIRONMENTS
    AppPage.OFFLOAD -> ConsolePage.OFFLOAD
    AppPage.CRON -> ConsolePage.CRON
    AppPage.CRON_EDIT -> ConsolePage.CRON_EDIT
    AppPage.CONSOLE_HEARTBEAT -> ConsolePage.HEARTBEAT
    else -> null
}

/** 备份动作集合；列表页与创建页共用，避免导航 lambda 内重复组装。 */
private fun backupActions(viewModel: AppViewModel): io.qwenpaw.node.ui.backup.BackupActions =
    io.qwenpaw.node.ui.backup.BackupActions(
        refresh = viewModel.backup::refresh,
        retryJob = viewModel.backup::refreshJob,
        cancelJob = viewModel.backup::cancelJob,
        setCreateName = viewModel.backup::setCreateName,
        setCreateDescription = viewModel.backup::setCreateDescription,
        toggleCreateAgent = viewModel.backup::toggleCreateAgent,
        setCreateScope = viewModel.backup::setCreateScope,
        startCreate = viewModel.backup::startCreate,
        openDetail = viewModel.backup::openDetail,
        dismissDetail = viewModel.backup::dismissDetail,
        requestDelete = viewModel.backup::requestDelete,
        dismissDelete = viewModel.backup::dismissDelete,
        confirmDelete = viewModel.backup::confirmDelete,
        export = viewModel.backup::export,
        beginImport = viewModel.backup::beginImport,
        reportImportProgress = viewModel.backup::reportImportProgress,
        confirmImportOverwrite = viewModel.backup::confirmImportOverwrite,
        trustImport = viewModel.backup::trustImportAndContinue,
        dismissImport = viewModel.backup::dismissImport,
        prepareRestore = viewModel.backup::prepareRestore,
        updateRestore = viewModel.backup::updateRestore,
        dismissRestore = viewModel.backup::dismissRestore,
        confirmRestore = viewModel.backup::confirmRestore,
        dismissNotice = viewModel.backup::dismissNotice,
        dismissError = viewModel.backup::dismissError,
        dismissExportError = viewModel.backup::dismissExportError,
    )

/** 频道 ACL 动作：显式按聊天渠道路由，不依赖 AclViewModel 当前 tab。 */
private fun channelAclActions(viewModel: AppViewModel): io.qwenpaw.node.ui.channels.ChannelAclActions =
    io.qwenpaw.node.ui.channels.ChannelAclActions(
        refresh = {
            viewModel.acl.setTab(io.qwenpaw.node.ui.acl.AclTab.CHAT)
            viewModel.acl.refresh()
        },
        clearSelection = viewModel.acl::clearSelection,
        toggleSelected = viewModel.acl::toggleSelected,
        act = { action -> viewModel.acl.act(action, mail = false) },
        actSingle = { key, action -> viewModel.acl.actSingle(key, action, mail = false) },
        remark = { key, remark -> viewModel.acl.remark(key, remark, mail = false) },
        addMember = { channel, userId, remark, username, blacklist ->
            viewModel.acl.addMemberFull(
                group = channel,
                userId = userId,
                remark = remark,
                username = username,
                blacklist = blacklist,
                broadcast = false,
                mail = false,
            )
        },
        removeMember = { channel, userId, blacklist ->
            viewModel.acl.removeMember(channel, userId, blacklist, mail = false)
        },
        editEntry = { channel, userId, remark, username, blacklist ->
            viewModel.acl.editEntry(
                group = channel,
                userId = userId,
                remark = remark,
                username = username,
                blacklist = blacklist,
                moveToOther = false,
                mail = false,
            )
        },
        repairChannel = viewModel.channels::repairChannel,
    )

@Composable
private fun ChannelAclPendingRoute(
    viewModel: AppViewModel,
    initialChannel: String?,
    onBack: () -> Unit,
) {
    val state by viewModel.acl.state.collectAsState()
    val channels by viewModel.channels.state.collectAsState()
    io.qwenpaw.node.ui.channels.ChannelAclPendingScreen(
        state = state,
        channels = channels.channels,
        initialChannel = initialChannel,
        actions = channelAclActions(viewModel),
        onBack = onBack,
    )
}

@Composable
private fun ChannelAclAccessRoute(
    viewModel: AppViewModel,
    initialChannel: String?,
    onBack: () -> Unit,
) {
    val state by viewModel.acl.state.collectAsState()
    val channels by viewModel.channels.state.collectAsState()
    io.qwenpaw.node.ui.channels.ChannelAclAccessScreen(
        state = state,
        channels = channels.channels,
        initialChannel = initialChannel,
        actions = channelAclActions(viewModel),
        onBack = onBack,
    )
}

/** 运行配置页。单独成函数，避免导航 lambda 超过 JVM 方法大小上限。 */
@Composable
private fun RunningConfigRoute(
    viewModel: AppViewModel,
    state: io.qwenpaw.node.ui.settings.RunningConfigUiState,
    workspaceState: io.qwenpaw.node.ui.workspace.WorkspaceUiState,
    onBack: () -> Unit,
) {
    var showModels by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (showModels) {
        AgentModelsDialogPage(viewModel = viewModel, onClose = { showModels = false })
    }
    val agentExtras by viewModel.runtime.agentExtras.collectAsState()
    val modelDefaults by viewModel.modelDefaults.state.collectAsState()
    val projectOptions = androidx.compose.runtime.remember(
        workspaceState.projectDirs,
        workspaceState.projects,
    ) {
        buildList {
            val dirs = workspaceState.projectDirs
                ?.get("project_dirs")
                as? kotlinx.serialization.json.JsonArray
            dirs?.forEach { element ->
                val obj = element as? kotlinx.serialization.json.JsonObject
                val path = (obj?.get("path")
                    as? kotlinx.serialization.json.JsonPrimitive)?.content
                val label = (obj?.get("label")
                    as? kotlinx.serialization.json.JsonPrimitive)?.content
                if (!path.isNullOrBlank()) add(path to (label ?: path))
            }
            workspaceState.projects.forEach { element ->
                val obj = element as? kotlinx.serialization.json.JsonObject
                val path = (obj?.get("path")
                    as? kotlinx.serialization.json.JsonPrimitive)?.content
                val name = (obj?.get("name")
                    as? kotlinx.serialization.json.JsonPrimitive)?.content
                if (!path.isNullOrBlank()) add(path to (name ?: path))
            }
            val workspaceDefault = (workspaceState.projectDirs?.get("workspace_dir")
                as? kotlinx.serialization.json.JsonPrimitive)?.content
            if (!workspaceDefault.isNullOrBlank()) {
                add(workspaceDefault to workspaceDefault)
            }
        }.distinctBy { it.first }
    }
    val unset = stringResource(io.qwenpaw.node.R.string.runconfig_model_unset)
    val modelRows = listOf(
        stringResource(io.qwenpaw.node.R.string.runconfig_model_main) to
            (modelDefaults.labelOf(modelDefaults.agentChat) ?: unset),
        stringResource(io.qwenpaw.node.R.string.runconfig_model_thinking) to
            (modelDefaults.thinkingLevel?.takeIf { it.isNotBlank() }
                ?: stringResource(io.qwenpaw.node.R.string.runconfig_model_default)),
        stringResource(io.qwenpaw.node.R.string.runconfig_model_subagent) to
            (modelDefaults.labelOf(modelDefaults.agentSubagent) ?: unset),
        stringResource(io.qwenpaw.node.R.string.runconfig_model_decision) to
            (modelDefaults.labelOf(modelDefaults.agentDecision) ?: unset),
        stringResource(io.qwenpaw.node.R.string.runconfig_model_fallback) to
            if (!modelDefaults.fallbackEnabled) {
                stringResource(io.qwenpaw.node.R.string.runconfig_model_fallback_off)
            } else {
                modelDefaults.fallbacks.mapNotNull { modelDefaults.labelOf(it) }
                    .joinToString("，")
                    .ifBlank { unset }
            },
    )
    io.qwenpaw.node.ui.settings.RunningConfigScreen(
        state = state,
        onBack = onBack,
        onEnsureLoaded = { viewModel.settingsConfig.loadRunningConfig() },
        onSave = { form, result -> viewModel.settingsConfig.saveRunningConfig(form, result) },
        onDismissNotice = viewModel.settingsConfig::dismissRunningNotice,
        agentExtras = agentExtras,
        onLoadAgentExtras = { viewModel.runtime.loadAgentExtras() },
        onLoopCreate = viewModel.runtime::openCreateCustomLoop,
        onLoopEdit = viewModel.runtime::openEditCustomLoop,
        onLoopDuplicate = viewModel.runtime::duplicateCustomLoop,
        onLoopDelete = viewModel.runtime::deleteCustomLoop,
        onLoopDraft = viewModel.runtime::setCustomLoopDraft,
        onLoopSave = viewModel.runtime::saveCustomLoop,
        onLoopClose = viewModel.runtime::closeCustomLoopEditor,
        onSaveLanguage = viewModel.settingsConfig::saveWorkspaceLanguage,
        onSaveTimezone = viewModel.settingsConfig::saveUserTimezone,
        onSaveProjectDir = viewModel.settingsConfig::saveProjectDirectory,
        memoryStatus = workspaceState.memoryStatus,
        memoryRuntime = workspaceState.memoryRuntime,
        memoryBusy = workspaceState.memoryStatusBusy,
        memoryError = workspaceState.memoryStatusError,
        memoryNotice = workspaceState.memoryNotice,
        embeddingTestResult = workspaceState.embeddingTestResult,
        onLoadMemory = viewModel.workspace::loadMemoryStatus,
        onTestEmbedding = viewModel.workspace::testMemoryEmbedding,
        onReindexMemory = { kind -> viewModel.workspace.reindexMemory(kind) },
        onUndoMemoryReindex = viewModel.workspace::undoMemoryReindex,
        onDismissMemory = viewModel.workspace::dismissMemoryStatusMessage,
        onOpenAgentModels = {
            viewModel.modelDefaults.openAsAgent()
            showModels = true
        },
        onSetCodingEnabled = viewModel.runtime::setCodingEnabled,
        modelRows = modelRows,
        fallbackEnabled = modelDefaults.fallbackEnabled,
        onFallbackEnabled = viewModel.modelDefaults::setFallbackEnabled,
        modelDefaults = modelDefaults,
        onEnsureModels = { viewModel.modelDefaults.ensureLoaded() },
        onSetAgentPrimary = viewModel.modelDefaults::setAgentPrimary,
        onClearAgentPrimary = viewModel.modelDefaults::clearAgentPrimary,
        onSetAgentDecision = { provider, model ->
            viewModel.modelDefaults.setAgentDecision(
                if (provider == null || model == null) null else
                    io.qwenpaw.node.data.model.ActiveModelDto(provider, model),
            )
        },
        onSetAgentSubagent = { provider, model ->
            viewModel.modelDefaults.setAgentSubagent(
                if (provider == null || model == null) null else
                    io.qwenpaw.node.data.model.ActiveModelDto(provider, model),
            )
        },
        onSetAgentFallback = { provider, model ->
            val current = viewModel.modelDefaults.state.value
            if (provider == null || model == null) {
                current.fallbacks.indices.forEach { _ ->
                    viewModel.modelDefaults.removeFallback(0)
                }
            } else {
                val others = current.fallbacks.filterNot {
                    it.providerId == provider && it.model == model
                }
                current.fallbacks.indices.forEach { _ ->
                    viewModel.modelDefaults.removeFallback(0)
                }
                viewModel.modelDefaults.addFallback(provider, model)
                others.forEach { slot ->
                    slot.providerId?.let { pid ->
                        slot.model?.let { mid ->
                            viewModel.modelDefaults.addFallback(pid, mid)
                        }
                    }
                }
            }
        },
        onSetThinkingLevel = { level -> viewModel.modelDefaults.setThinking(level, null) },
        onSaveModels = viewModel.modelDefaults::saveAgent,
        advisorEnabled = (agentExtras.advisor?.get("enabled")
            as? kotlinx.serialization.json.JsonPrimitive)?.content == "true",
        onSaveAdvisorEnabled = viewModel.runtime::setAdvisorEnabled,
        projectOptions = projectOptions,
        memoryBackends = state.memoryBackends,
    )
}

@Composable
private fun AgentModelsDialogPage(viewModel: AppViewModel, onClose: () -> Unit) {
    val state by viewModel.modelDefaults.state.collectAsState()
    LaunchedEffect(Unit) { viewModel.modelDefaults.ensureLoaded() }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = androidx.compose.ui.Modifier.fillMaxSize(),
        ) {
            io.qwenpaw.node.ui.settings.ModelDefaultsScreen(
                state = state,
                onBack = onClose,
                onSelectTab = viewModel.modelDefaults::selectTab,
                onRetry = viewModel.modelDefaults::refresh,
                onGlobalChat = viewModel.modelDefaults::setGlobalChat,
                onGlobalDecision = viewModel.modelDefaults::setGlobalDecision,
                onClearGlobalDecision = viewModel.modelDefaults::clearGlobalDecision,
                onLlmEnabled = viewModel.modelDefaults::setLlmEnabled,
                onLlmMode = viewModel.modelDefaults::setLlmMode,
                onAgentPrimary = viewModel.modelDefaults::setAgentPrimary,
                onAgentDecision = viewModel.modelDefaults::setAgentDecision,
                onAgentSubagent = viewModel.modelDefaults::setAgentSubagent,
                onFallbackEnabled = viewModel.modelDefaults::setFallbackEnabled,
                onAddFallback = viewModel.modelDefaults::addFallback,
                onRemoveFallback = viewModel.modelDefaults::removeFallback,
                onThinking = viewModel.modelDefaults::setThinking,
                onSave = viewModel.modelDefaults::saveAgent,
                onDismissNotice = viewModel.modelDefaults::dismissNotice,
            )
        }
    }
}

/** 运行时页签：ACP 与智能体扩展。单独成函数，避免导航 lambda 超过 JVM 方法大小上限。 */
@Composable
private fun RuntimeRoute(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    advanced: Boolean = false,
    onOpenMcp: (() -> Unit)? = null,
) {
    val acp by viewModel.runtime.acp.collectAsState()
    val agentExtras by viewModel.runtime.agentExtras.collectAsState()
    LaunchedEffect(Unit) { viewModel.runtime.loadAcp() }
    io.qwenpaw.node.ui.settings.RuntimeScreen(
        acp = acp,
        onBack = onBack,
        onEnsureLoaded = {},
        onSaveNodePath = viewModel.runtime::saveNodePath,
        onSaveAcpAgent = viewModel.runtime::saveAcpAgent,
        onDismissAcpNotice = viewModel.runtime::dismissAcpNotice,
        agentExtras = agentExtras,
        onLoadAgentExtras = { viewModel.runtime.loadAgentExtras() },
        onPromptFile = viewModel.runtime::setPromptFile,
        onAgentLanguage = viewModel.runtime::setAgentLanguage,
        onCodingEnabled = viewModel.runtime::setCodingEnabled,
        onAdvisorEnabled = viewModel.runtime::setAdvisorEnabled,
        onAdvisorFlag = viewModel.runtime::setAdvisorFlag,
        onAdvisorNumbers = viewModel.runtime::setAdvisorNumbers,
        onLoopCreate = viewModel.runtime::openCreateCustomLoop,
        onLoopEdit = viewModel.runtime::openEditCustomLoop,
        onLoopDelete = viewModel.runtime::deleteCustomLoop,
        onLoopDuplicate = viewModel.runtime::duplicateCustomLoop,
        onLoopDraft = viewModel.runtime::setCustomLoopDraft,
        onLoopSave = viewModel.runtime::saveCustomLoop,
        onLoopClose = viewModel.runtime::closeCustomLoopEditor,
        onDismissAgentExtrasNotice = viewModel.runtime::dismissAgentExtrasNotice,
        advancedMode = advanced,
        onOpenMcp = onOpenMcp,
    )
}

@Composable
private fun AgentsRoute(
    viewModel: AppViewModel,
    state: io.qwenpaw.node.ui.agents.AgentsUiState,
    appState: io.qwenpaw.node.ui.AppState,
    chatState: io.qwenpaw.node.ui.chat.ChatUiState,
    defaultAgentAvatarFile: java.io.File?,
    activeAgentId: String?,
    exportState: io.qwenpaw.node.ui.backup.AgentExportUiState?,
    darkTheme: Boolean,
    presentationStore: io.qwenpaw.node.ui.agents.AgentPresentationStore,
    instanceId: String,
    onBack: (() -> Unit)?,
    onOpenManage: () -> Unit,
    onOpenCreate: () -> Unit,
    onOpenConfig: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenAgentEdit: (String) -> Unit,
    onOpenChat: (String) -> Unit,
    onNewChat: () -> Unit,
    onOpenPortability: (String) -> Unit,
) {
    LaunchedEffect(Unit) {
        activeAgentId?.let(viewModel.agents::setCurrentAgent)
    }
    // 在列表里「设为当前」会切换实例绑定的智能体，AppViewModel 随即清空本 ViewModel；
    // 清空后 loaded=false，这里补一次重拉，列表不会停在 0 个直到重启。
    LaunchedEffect(state.loaded) {
        if (!state.loaded) viewModel.agents.refresh()
    }
    val bridge = appState.bridgeStatus
    val portabilityReady =
        bridge is io.qwenpaw.node.data.plugin.BridgeStatus.Ready &&
            bridge.info.supports("portability")
    io.qwenpaw.node.ui.agents.AgentsScreen(
        state = state,
        exportState = exportState,
        portabilityReady = portabilityReady,
        defaultAgentAvatarFile = defaultAgentAvatarFile,
        onBack = onBack,
        onOpenManage = onOpenManage,
        onEnsureLoaded = {},
        onRefresh = viewModel.agents::refresh,
        onOpenCreate = onOpenCreate,
        onCopy = viewModel.agents::copy,
        onSetEnabled = viewModel.agents::setEnabled,
        onSetPinned = viewModel.agents::setPinned,
        onMove = viewModel.agents::move,
        onDelete = viewModel.agents::delete,
        onUseAsCurrent = viewModel.agents::useAsCurrent,
        onOpenConfig = onOpenConfig,
        onOpenProfile = onOpenProfile,
        onOpenAgentEdit = onOpenAgentEdit,
        chats = chatState.chats,
        onOpenChat = onOpenChat,
        onNewChat = onNewChat,
        presentationStore = presentationStore,
        instanceId = instanceId,
        darkTheme = darkTheme,
        onExport = { agent, sink ->
            viewModel.backup.startAgentExport(agent.id, agent.name, sink)
        },
        onDismissExport = viewModel.backup::dismissAgentExport,
        onOpenPortability = onOpenPortability,
        onDismissNotice = viewModel.agents::dismissNotice,
        onSaveBackend = viewModel.agents::saveBackend,
    )
}

@Composable
private fun AgentProfileRoute(
    agent: io.qwenpaw.node.data.model.AgentDto?,
    chats: List<io.qwenpaw.node.data.model.ChatSpecDto>,
    defaultAgentAvatarFile: java.io.File?,
    viewModel: AppViewModel,
    presentationStore: io.qwenpaw.node.ui.agents.AgentPresentationStore,
    instanceId: String,
    connection: io.qwenpaw.node.data.remote.Connection?,
    agentDataSupported: Boolean,
    instanceName: String = "",
    instanceAddress: String = "",
    instanceAlias: String? = null,
    previewServer: io.qwenpaw.node.ui.home.HomeServerUi? = null,
    previewModelLabel: String? = null,
    previewApprovalLevel: String? = null,
    pluginDataStore: io.qwenpaw.node.localplugin.store.PluginDataStore? = null,
    pluginIds: List<String> = emptyList(),
    onBack: () -> Unit,
) {
    if (agent == null) {
        // 不能在这里自动返回：Activity 重建（切换语言或主题）时智能体列表尚未加载，
        // 自动 pop 会静默吃掉一层，用户再按返回就落到了更上一级。
        androidx.compose.foundation.layout.Column(modifier = Modifier.fillMaxSize()) {
            io.qwenpaw.node.ui.design.QwenTopBar(
                title = stringResource(R.string.agent_profile_title),
                onBack = onBack,
            )
            androidx.compose.foundation.layout.Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(text = stringResource(R.string.agent_profile_missing))
                TextButton(onClick = onBack) {
                    Text(text = stringResource(R.string.agent_profile_go_back))
                }
            }
        }
    } else {
        io.qwenpaw.node.ui.agents.AgentProfileScreen(
            agent = agent,
            presentationStore = presentationStore,
            instanceId = instanceId,
            defaultAgentAvatarFile = defaultAgentAvatarFile,
            chats = chats,
            connection = connection,
            agentDataSupported = agentDataSupported,
            instanceName = instanceName,
            instanceAddress = instanceAddress,
            instanceAlias = instanceAlias,
            previewServer = previewServer,
            previewModelLabel = previewModelLabel,
            previewApprovalLevel = previewApprovalLevel,
            pluginDataStore = pluginDataStore,
            pluginIds = pluginIds,
            onBack = onBack,
        )
    }
}

/** 编辑智能体数据。独立路由 + 内部自取状态，避免导航 lambda 继续膨胀。 */
@Composable
private fun AgentEditRoute(
    viewModel: AppViewModel,
    agentId: String,
    onBack: () -> Unit,
    onOpenMailAcl: () -> Unit,
    onOpenMarket: () -> Unit,
) {
    val state by viewModel.agentCreate.state.collectAsState()
    val harness by viewModel.runtime.harness.collectAsState()
    LaunchedEffect(agentId) { viewModel.agentCreate.loadForEdit(agentId) }

    fun leave() {
        viewModel.agentCreate.reset()
        onBack()
    }

    if (state.editLoading || (state.editingAgentId == null && state.editError == null)) {
        androidx.compose.foundation.layout.Column(modifier = Modifier.fillMaxSize()) {
            io.qwenpaw.node.ui.design.QwenTopBar(
                title = stringResource(R.string.agent_edit_scope_agent),
                onBack = { leave() },
            )
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.CircularProgressIndicator()
            }
        }
    } else if (state.editError != null) {
        androidx.compose.foundation.layout.Column(modifier = Modifier.fillMaxSize()) {
            io.qwenpaw.node.ui.design.QwenTopBar(
                title = stringResource(R.string.agent_edit_scope_agent),
                onBack = { leave() },
            )
            androidx.compose.foundation.layout.Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(text = state.editError.orEmpty())
                TextButton(onClick = { viewModel.agentCreate.loadForEdit(agentId) }) {
                    Text(text = stringResource(R.string.action_retry))
                }
            }
        }
    } else {
        io.qwenpaw.node.ui.agents.AgentCreateScreen(
            state = state,
            portabilityReady = false,
            onBack = { leave() },
            onDraftChange = viewModel.agentCreate::updateDraft,
            onTouch = viewModel.agentCreate::touch,
            onEnsureOptions = { viewModel.agentCreate.loadOptions(force = true) },
            onSave = { done ->
                viewModel.agents.updateAgent(
                    agentId = agentId,
                    draft = state.draft,
                    touched = io.qwenpaw.node.ui.agents.AgentEditTouched(
                        backend = state.backendTouched,
                        mail = state.mailTouched,
                        skills = state.skillsTouched,
                    ),
                ) { message ->
                    viewModel.agentCreate.setError(message)
                    done(if (message == null) agentId else null)
                }
            },
            onOpenPortability = {},
            harness = harness,
            onLoadHarness = viewModel.runtime::loadHarness,
            onProbeHarness = viewModel.runtime::probe,
            onLoginHarness = viewModel.runtime::login,
            onDismissHarnessLogin = viewModel.runtime::dismissLogin,
            onOpenInstall = { url ->
                if (url.isBlank()) {
                    onOpenMarket()
                } else {
                    viewModel.market.openInstallUrlDialog(url)
                    onOpenMarket()
                }
            },
            onOpenMailAcl = onOpenMailAcl,
        )
    }
}

/** 技能页路由。单独成函数，避免导航 lambda 超过 JVM 方法大小上限。 */
@Composable
private fun SkillsRoute(
    viewModel: AppViewModel,
    state: io.qwenpaw.node.ui.skills.SkillsUiState,
    onBack: () -> Unit,
    onOpenConfig: (String) -> Unit,
    onOpenPoolAdmin: () -> Unit,
    onOpenConsole: (() -> Unit)?,
) {
    // 每次进入重拉：技能可能在 Web 控制台改过，缓存的列表会停在旧状态。
    LaunchedEffect(Unit) { viewModel.skills.refresh() }
    io.qwenpaw.node.ui.skills.SkillsScreen(
        state = state,
        onBack = onBack,
        onRefresh = viewModel.skills::refresh,
        onOpenSkill = viewModel.skills::openSkill,
        onOpenPoolSkill = viewModel.skills::openPoolSkill,
        onCloseDetail = viewModel.skills::closeDetail,
        onSetEnabled = viewModel.skills::setEnabled,
        onBeginEdit = viewModel.skills::beginEdit,
        onOptimize = {
            viewModel.skills.beginEdit()
            viewModel.skills.optimizeEdit()
        },
        onUpdateDraft = viewModel.skills::updateDraft,
        onSaveEdit = viewModel.skills::saveEdit,
        onCancelEdit = viewModel.skills::cancelEdit,
        onCreate = viewModel.skills::create,
        onDelete = { name -> viewModel.skills.delete(name) {} },
        onDismissNotice = viewModel.skills::dismissNotice,
        onImportZip = viewModel.skills::importZip,
        onRetryImport = viewModel.skills::retryImport,
        onDismissImportConflicts = viewModel.skills::dismissImportConflicts,
        onOpenBroadcast = viewModel.skills::openBroadcast,
        onToggleBroadcastTarget = viewModel.skills::toggleBroadcastTarget,
        onRunBroadcast = viewModel.skills::runBroadcast,
        onDismissBroadcast = viewModel.skills::dismissBroadcast,
        onBatchEnable = viewModel.skills::batchEnable,
        onBatchDisable = viewModel.skills::batchDisable,
        onBatchDelete = viewModel.skills::batchDelete,
        onQueryChange = viewModel.skills::setQuery,
        onTagFilter = viewModel.skills::setTagFilter,
        onEnabledFilter = viewModel.skills::setEnabledFilter,
        onToggleBatch = viewModel.skills::toggleBatchMode,
        onToggleBatchSelected = viewModel.skills::toggleBatchSelected,
        onSelectAllBatch = viewModel.skills::selectAllBatch,
        onInvertBatch = viewModel.skills::invertBatch,
        onClearBatch = viewModel.skills::clearBatchSelection,
        onBatchSyncToPool = viewModel.skills::batchSyncToPool,
        onOpenConfig = onOpenConfig,
        onOpenPoolAdmin = onOpenPoolAdmin,
        onOpenConsole = onOpenConsole,
    )
}

@Composable
private fun SecurityRoute(
    viewModel: AppViewModel,
    state: io.qwenpaw.node.ui.settings.SecurityUiState,
    noAuthHosts: io.qwenpaw.node.ui.settings.AllowNoAuthHostsUiState,
    remoteStore: io.qwenpaw.node.ui.workspace.RemotePathPickerStore,
    navigator: io.qwenpaw.node.ui.navigation.AppNavigator,
) {
    LaunchedEffect(remoteStore.result) {
        val result = remoteStore.consume() ?: return@LaunchedEffect
        if (result.isDir) viewModel.settingsConfig.addFileGuardPath(result.path)
    }
    io.qwenpaw.node.ui.settings.SecurityScreen(
        state = state,
        onBack = { navigator.back() },
        onEnsureLoaded = { viewModel.settingsConfig.loadSecurity() },
        onToolGuard = viewModel.settingsConfig::saveToolGuardEnabled,
        onFileGuard = viewModel.settingsConfig::saveFileGuardEnabled,
        onSandbox = viewModel.settingsConfig::saveSandboxEnabled,
        onSkillScanner = viewModel.settingsConfig::saveSkillScannerMode,
        onClearBlockedHistory = viewModel.settingsConfig::clearBlockedSkillHistory,
        onRemoveBlockedEntry = viewModel.settingsConfig::removeBlockedSkillEntry,
        onAddWhitelist = viewModel.settingsConfig::addSkillWhitelist,
        onRemoveWhitelist = viewModel.settingsConfig::removeSkillWhitelist,
        onDismissNotice = viewModel.settingsConfig::dismissSecurityNotice,
        onEdit = viewModel.settingsConfig::applySecurityEdit,
        onRemoveFileGuardPath = viewModel.settingsConfig::removeFileGuardPath,
        onRequestPickFileGuardPath = {
            if (!state.saving) {
                remoteStore.launch(
                    io.qwenpaw.node.ui.workspace.RemotePathRequest(
                        initialPath = "~",
                        allowFile = false,
                        allowDir = true,
                        root = "project",
                        rootAbsolutePath = "",
                    ),
                )
                navigator.open(io.qwenpaw.node.ui.navigation.AppRoutes.CONSOLE_WORKSPACE_PATHS)
            }
        },
        noAuthHosts = noAuthHosts,
        onEnsureHostsLoaded = viewModel.allowNoAuthHosts::ensureLoaded,
        onHostDraftChange = viewModel.allowNoAuthHosts::onDraftChange,
        onAddHost = viewModel.allowNoAuthHosts::add,
        onRemoveHost = viewModel.allowNoAuthHosts::remove,
        onRequestSaveHosts = viewModel.allowNoAuthHosts::requestSave,
        onConfirmSaveHosts = viewModel.allowNoAuthHosts::confirmSave,
        onDismissSaveHosts = viewModel.allowNoAuthHosts::dismissSave,
        onDismissHostsNotice = viewModel.allowNoAuthHosts::dismissNotice,
    )
}

@Composable
private fun WorkspacePickerAgentRoute(
    viewModel: AppViewModel,
    state: io.qwenpaw.node.ui.workspace.WorkspaceUiState,
    remoteStore: io.qwenpaw.node.ui.workspace.RemotePathPickerStore,
    navigator: io.qwenpaw.node.ui.navigation.AppNavigator,
) {
    io.qwenpaw.node.ui.workspace.WorkspacePickerAgentScreen(
        state = state,
        remoteStore = remoteStore,
        onBack = { navigator.back() },
        onLoad = viewModel.workspace::loadProjectAdmin,
        onSetDefault = viewModel.workspace::setDefaultProject,
        onReset = viewModel.workspace::resetProjectDirs,
        onCreate = viewModel.workspace::createProject,
        onImport = viewModel.workspace::importLocalProject,
        onUploadZip = viewModel.workspace::uploadProjectZip,
        onClone = viewModel.workspace::cloneProject,
        onDismissMessage = viewModel.workspace::dismissProjectMessage,
        onOpenRemote = {
            remoteStore.launch(
                io.qwenpaw.node.ui.workspace.RemotePathRequest(
                    initialPath = state.scopePath,
                    allowFile = false,
                    allowDir = true,
                    root = "workspace",
                    rootAbsolutePath = state.scopePath,
                ),
            )
            navigator.open(io.qwenpaw.node.ui.navigation.AppRoutes.CONSOLE_WORKSPACE_PATHS)
        },
    )
}

@Composable
private fun WorkspacePickerChatRoute(
    viewModel: AppViewModel,
    state: io.qwenpaw.node.ui.chat.ChatUiState,
    remoteStore: io.qwenpaw.node.ui.workspace.RemotePathPickerStore,
    navigator: io.qwenpaw.node.ui.navigation.AppNavigator,
) {
    val chatVm = viewModel.chat()
    io.qwenpaw.node.ui.workspace.WorkspacePickerChatScreen(
        state = state,
        remoteStore = remoteStore,
        onBack = { navigator.back() },
        onLoad = { chatVm.loadWorkspacePicker() },
        onEnsureDraft = chatVm::ensureWorkspacePickerDraft,
        onDraftDirs = chatVm::setWorkspaceDraftDirs,
        onDraftSync = chatVm::setWorkspaceDraftSync,
        onAddRemoteDir = { path -> chatVm.addWorkspaceDraftDir(path, primary = true) },
        onApply = { dirs, sync ->
            val ok = chatVm.applyWorkspaceSelection(dirs, sync)
            if (ok) {
                val current = chatVm.state.value
                viewModel.workspace.enterChatScope(
                    current.currentChatId,
                    current.pendingProjectDirs.firstOrNull()?.path,
                    force = true,
                )
            }
            ok
        },
        onClear = {
            val ok = chatVm.clearWorkspaceOverride()
            if (ok) {
                val current = chatVm.state.value
                viewModel.workspace.enterChatScope(
                    current.currentChatId,
                    current.pendingProjectDirs.firstOrNull()?.path,
                    force = true,
                )
            }
            ok
        },
        onApplied = { navigator.back() },
        onOpenRemote = {
            val draft = chatVm.state.value.workspacePickerDraft
            remoteStore.launch(
                io.qwenpaw.node.ui.workspace.RemotePathRequest(
                    initialPath = draft.firstOrNull()?.path
                        ?: chatVm.state.value.projectDir?.path,
                    allowFile = false,
                    allowDir = true,
                    root = "project",
                    rootAbsolutePath = draft.firstOrNull()?.path.orEmpty(),
                    scope = io.qwenpaw.node.data.remote.WorkspaceRequestScope(
                        chatId = chatVm.state.value.currentChatId,
                        sessionDir = chatVm.state.value.pendingProjectDirs
                            .firstOrNull()?.path,
                    ),
                ),
            )
            navigator.open(io.qwenpaw.node.ui.navigation.AppRoutes.CONSOLE_WORKSPACE_PATHS)
        },
    )
}

@Composable
private fun RemotePathPickerRoute(
    viewModel: AppViewModel,
    store: io.qwenpaw.node.ui.workspace.RemotePathPickerStore,
    navigator: io.qwenpaw.node.ui.navigation.AppNavigator,
) {
    val chatVm = viewModel.chat()
    io.qwenpaw.node.ui.workspace.RemotePathPickerScreen(
        request = store.request,
        onBack = { navigator.back() },
        onBrowseDir = { path, hidden -> chatVm.browseProjectDirs(path, hidden) },
        onLoadTree = { root, path, scope -> chatVm.browseWorkspaceTree(root, path, scope) },
        onPicked = { result ->
            store.complete(result)
            navigator.back()
        },
    )
}

/** 工作区路由。单独成函数，避免导航 lambda 超过 JVM 方法大小上限。 */
@Composable
private fun WorkspaceRoute(
    viewModel: AppViewModel,
    state: io.qwenpaw.node.ui.workspace.WorkspaceUiState,
    onBack: () -> Unit,
    onOpenGit: () -> Unit,
    onOpenCheckpoint: () -> Unit,
    onOpenAgentSettings: () -> Unit,
    onOpenWorkspacePicker: () -> Unit,
    fromChat: Boolean = false,
    chatState: io.qwenpaw.node.ui.chat.ChatUiState? = null,
) {
    val workspaceVm = viewModel.workspace
    androidx.compose.runtime.LaunchedEffect(
        fromChat,
        chatState?.currentChatId,
        chatState?.pendingProjectDirs,
    ) {
        if (fromChat) {
            workspaceVm.enterChatScope(
                chatState?.currentChatId,
                chatState?.pendingProjectDirs?.firstOrNull()?.path,
            )
        } else {
            workspaceVm.enterAgentScope()
        }
    }
    io.qwenpaw.node.ui.workspace.WorkspaceScreen(
        state = state,
        onBack = onBack,
        onRefresh = viewModel.workspace::refresh,
        onLoadMore = viewModel.workspace::loadMore,
        onOpenRoot = viewModel.workspace::openRoot,
        onOpenGit = onOpenGit,
        onOpenCheckpoint = onOpenCheckpoint,
        onOpenAgentSettings = onOpenAgentSettings,
        onBinaryFile = viewModel.workspace::binaryFile,
        onLoadMemoryStatus = viewModel.workspace::loadMemoryStatus,
        onTestMemoryEmbedding = viewModel.workspace::testMemoryEmbedding,
        onDismissMemoryStatusMessage = viewModel.workspace::dismissMemoryStatusMessage,
        onReindexMemory = { viewModel.workspace.reindexMemory() },
        onUndoMemoryReindex = viewModel.workspace::undoMemoryReindex,
        onLoadMemoryTags = viewModel.workspace::loadMemoryTags,
        onLoadMemoryTagFiles = viewModel.workspace::loadMemoryTagFiles,
        onLoadMemoryGraph = viewModel.workspace::loadMemoryGraph,
        onOpenTag = viewModel.workspace::openTag,
        onTogglePrompt = viewModel.workspace::togglePromptFile,
        onEnter = viewModel.workspace::enter,
        onUp = viewModel.workspace::up,
        onOpenFile = viewModel.workspace::openFile,
        onClosePreview = viewModel.workspace::closePreview,
        onLoadMoreContent = viewModel.workspace::loadMoreContent,
        onRequestDownload = viewModel.workspace::requestDownload,
        onRequestDirectoryDownload = viewModel.workspace::requestDirectoryDownload,
        onPlanCancel = viewModel.workspace::cancelPlan,
        onStartDownload = viewModel.workspace::startDownload,
        onStartDirectoryDownload = viewModel.workspace::startDirectoryDownload,
        onCancelDownload = viewModel.workspace::cancelDownload,
        onDismissDownload = viewModel.workspace::dismissDownload,
        write = io.qwenpaw.node.ui.workspace.WorkspaceWriteActions(
            beginEdit = viewModel.workspace::beginEdit,
            updateDraft = viewModel.workspace::updateDraft,
            saveEdit = viewModel.workspace::saveEdit,
            cancelEdit = viewModel.workspace::cancelEdit,
            reloadConflict = viewModel.workspace::reloadAfterConflict,
            forceOverwrite = viewModel.workspace::forceOverwrite,
            dismissConflict = viewModel.workspace::dismissConflict,
            beginUpload = viewModel.workspace::beginUpload,
            upload = viewModel.workspace::upload,
            resolveUploadConflict = viewModel.workspace::resolveUploadConflict,
            cancelUpload = viewModel.workspace::cancelUpload,
            dismissUpload = viewModel.workspace::dismissUpload,
        ),
        onOpenWorkspacePicker = onOpenWorkspacePicker,
    )
}

@Composable
private fun ExtensionsRoute(
    viewModel: AppViewModel,
    marketState: io.qwenpaw.node.ui.market.MarketUiState,
    appState: io.qwenpaw.node.ui.apps.AppCenterUiState,
    serverVersion: String?,
    initialTab: io.qwenpaw.node.ui.extensions.ExtensionsTab,
    onBack: () -> Unit,
    onOpenPawApp: (String) -> Unit,
    onOpenPluginManage: (String) -> Unit,
    onOpenDependency: (String) -> Unit,
) {
    val installLease by viewModel.extensions.installGate.lease.collectAsState()
    io.qwenpaw.node.ui.extensions.ExtensionsScreen(
        marketState = marketState,
        appState = appState,
        serverVersion = serverVersion,
        initialTab = initialTab,
        onBack = onBack,
        onEnsureMarketLoaded = viewModel.market::ensureLoaded,
        onSetMarketTab = viewModel.market::setTab,
        onQuery = viewModel.market::setQuery,
        onCategory = viewModel.market::setCategory,
        onSearch = { viewModel.market.search() },
        onPluginQuery = viewModel.market::setPluginQuery,
        onSearchPlugins = { viewModel.market.searchPlugins(reset = true) },
        onOpenResult = viewModel.market::openResult,
        onInstallPluginFile = viewModel.market::installPluginFromFile,
        onInstallPluginUrl = viewModel.market::installPluginFromUrl,
        onInstallCatalogPlugin = viewModel.market::installCatalogPlugin,
        onForcePluginInstall = viewModel.market::forcePluginInstall,
        onDismissPluginInstall = viewModel.market::dismissPluginInstall,
        onImportSkill = { viewModel.market.enqueueSkillInstall(it, io.qwenpaw.node.ui.extensions.SkillInstallTarget.AGENT) },
        onCancelHubInstall = viewModel.market::cancelHubInstall,
        onDismissHubInstall = viewModel.market::dismissHubInstall,
        onDismissNotice = viewModel.market::dismissNotice,
        onStopHubPolling = viewModel.market::stopHubPolling,
        onConsumePrefill = viewModel.market::consumePrefill,
        onManagePlugin = onOpenPluginManage,
        onOpenDependency = onOpenDependency,
        onDismissDependency = viewModel.market::dismissDependencyConflict,
        onRefreshPlugins = viewModel.market::refreshPlugins,
        onAppsSetTab = viewModel.appCenter::setTab,
        onAppsQuery = viewModel.appCenter::setQuery,
        onSearchOfficialApps = { viewModel.appCenter.loadOfficial(force = true) },
        onSearchAppMarket = { viewModel.appCenter.searchMarket(reset = true, force = true) },
        onAppsCategory = viewModel.appCenter::setCategory,
        onAppsMarketFilter = viewModel.appCenter::setMarketFilter,
        onAppsMarketSort = viewModel.appCenter::setMarketSort,
        onLoadMoreApps = viewModel.appCenter::loadMoreMarket,
        onOpenPawApp = onOpenPawApp,
        onInstallApp = viewModel.appCenter::installApp,
        onRequestUninstallApp = viewModel.appCenter::requestUninstall,
        onConfirmUninstallApp = viewModel.appCenter::confirmUninstall,
        onDismissUninstallApp = viewModel.appCenter::dismissUninstall,
        onDismissAppNotice = viewModel.appCenter::dismissNotice,
        onPluginsSetTab = viewModel.market::setPluginsTab,
        onPluginsViewMode = viewModel.market::setPluginViewMode,
        onInstalledQuery = viewModel.market::setInstalledQuery,
        onOfficialQuery = viewModel.market::setOfficialQuery,
        onPluginKindFilter = viewModel.market::setPluginKindFilter,
        onPluginMarketCategory = viewModel.market::setPluginMarketCategory,
        onPluginMarketFilter = viewModel.market::setPluginMarketFilter,
        onPluginMarketSort = viewModel.market::setPluginMarketSort,
        onLoadMorePlugins = viewModel.market::loadMorePlugins,
        onUpdateAllPlugins = viewModel.market::updateAllPlugins,
        onSetPluginEnabled = viewModel.market::setPluginEnabled,
        onUninstallPlugin = viewModel.market::uninstallPlugin,
        onRepairPlugin = viewModel.market::repairPlugin,
        onInstallMarketPlugin = viewModel.market::installMarketPlugin,
        onSetSources = viewModel.market::setSelectedSources,
        onLoadMoreSkills = viewModel.market::loadMoreSkills,
        onInstallSkill = viewModel.market::enqueueSkillInstall,
        onCancelSkillTask = viewModel.market::cancelSkillTask,
        onRetrySkillTask = viewModel.market::retrySkillTask,
        onClearFinishedSkillTasks = viewModel.market::clearFinishedSkillTasks,
        onRefreshApps = viewModel.appCenter::refreshCurrent,
        onRefreshPluginsTab = viewModel.market::refreshPlugins,
        onRefreshSkills = viewModel.market::refreshSkills,
        installBusy = installLease != null,
    )
}

@Composable
private fun PawAppHostRoute(
    viewModel: AppViewModel,
    appId: String,
    serverVersion: String?,
    onBack: () -> Unit,
    onOpenBrowser: (String) -> Unit,
) {
    val baseUrl = viewModel.activeBaseUrl().orEmpty()
    val appState by viewModel.appCenter.state.collectAsState()
    val appName = appState.apps.firstOrNull { it.id == appId }?.name ?: appId
    var iframeUrl by remember(appId) { mutableStateOf<String?>(null) }
    var resolutionError by remember(appId) { mutableStateOf<String?>(null) }
    var serverError by remember(appId) { mutableStateOf<String?>(null) }
    var resolved by remember(appId) { mutableStateOf(false) }
    var resolveNonce by remember(appId) { mutableIntStateOf(0) }
    LaunchedEffect(appId, resolveNonce) {
        if (!appState.loaded) viewModel.appCenter.refresh()
        viewModel.appCenter.resolvePawAppUrl(appId) { result ->
            iframeUrl = result.iframeUrl
            resolutionError = result.failure
            serverError = result.serverError
            resolved = true
        }
    }
    if (!resolved) {
        androidx.compose.material3.CircularProgressIndicator(
            modifier = androidx.compose.ui.Modifier.padding(24.dp),
        )
        return
    }
    io.qwenpaw.node.ui.extensions.PawAppHostScreen(
        appId = appId,
        appName = appName,
        baseUrl = baseUrl,
        agentId = viewModel.activeAgentId(),
        token = viewModel.activeToken(),
        basicAuth = viewModel.activeBasicAuth(),
        iframeUrl = iframeUrl,
        serverError = serverError,
        startupFailure = resolutionError,
        onRetryResolve = { resolveNonce += 1 },
        onBack = onBack,
        onOpenBrowser = { url -> onOpenBrowser(url) },
    )
}
