package io.qwenpaw.node

import android.app.Application
import android.content.Context
import io.qwenpaw.node.data.InstanceRepository
import io.qwenpaw.node.data.NetworkMonitor
import io.qwenpaw.node.data.local.AppDatabase
import io.qwenpaw.node.data.local.InstanceStore
import io.qwenpaw.node.data.remote.ChatStreamClient
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.font.FontManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** 简单的手工依赖装配（项目规模不需要 DI 框架）。 */
class QwenPawApp : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(io.qwenpaw.node.ui.i18n.AppLocale.wrap(base))
    }

    lateinit var api: QwenPawApi
        private set
    lateinit var streamClient: ChatStreamClient
        private set
    lateinit var toolStreamClient: io.qwenpaw.node.data.stream.ToolStreamClient
        private set
    lateinit var database: AppDatabase
        private set
    lateinit var instanceRepository: InstanceRepository
        private set
    lateinit var fontManager: FontManager
        private set
    lateinit var networkMonitor: NetworkMonitor
        private set
    lateinit var avatarStore: io.qwenpaw.node.avatar.AvatarStore
        private set
    lateinit var serverAvatar: io.qwenpaw.node.data.remote.ServerAvatarClient
        private set
    lateinit var chatIconStore: io.qwenpaw.node.avatar.ChatIconStore
        private set
    lateinit var pluginProbe: io.qwenpaw.node.data.plugin.PluginProbe
        private set
    lateinit var transcriptionProbe: io.qwenpaw.node.data.transcription.TranscriptionProbe
        private set
    lateinit var downloadClient: io.qwenpaw.node.data.remote.DownloadClient
        private set
    /** 聊天 Mermaid 渲染器；构造不创建 WebView，首次渲染才初始化。 */
    lateinit var mermaidRenderer: io.qwenpaw.node.ui.chat.MermaidRenderer
        private set

    /** 端内插件：安装清单、页面注册表、本地数据与市场来源。 */
    lateinit var pluginStore: io.qwenpaw.node.localplugin.store.PluginStore
        private set
    lateinit var pluginRegistry: io.qwenpaw.node.localplugin.registry.PluginRegistry
        private set
    lateinit var pluginDataStore: io.qwenpaw.node.localplugin.store.PluginDataStore
        private set
    lateinit var pluginSourceStore: io.qwenpaw.node.localplugin.index.PluginSourceStore
        private set
    lateinit var pluginInstaller: io.qwenpaw.node.localplugin.install.PluginInstaller
        private set
    lateinit var pluginIndexClient: io.qwenpaw.node.localplugin.index.PluginIndexClient
        private set
    lateinit var pluginPayloadHolder: io.qwenpaw.node.localplugin.runtime.PluginPayloadHolder
        private set

    /** 端上识别能力。`full` 变体有声，`_no-sherpa` 恒为不可用。 */
    lateinit var localAsr: io.qwenpaw.node.voice.LocalAsr
        private set

    /**
     * 终端会话。挂在应用级而不是 Activity 的 ViewModel 上：
     * Activity 被系统回收时，前台服务仍在，终端轮询与标签不能跟着断。
     */
    lateinit var terminal: io.qwenpaw.node.ui.terminal.TerminalViewModel
        private set
    /** 地址级 SSH 隧道；一条服务器地址条目对应一条隧道。 */
    lateinit var tunnelGateway: io.qwenpaw.node.data.terminal.AddressTunnelGateway
        private set
    /** 已进入过的运行中对话监控。 */
    lateinit var chatOutputMonitor: io.qwenpaw.node.notify.ChatOutputMonitor
        private set
    /** SSH 隧道后台闲置提醒。 */
    private lateinit var tunnelIdleReminder: io.qwenpaw.node.notify.TunnelIdleReminder

    private val terminalScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        // 后台任务与通知取文案走 Texts，必须在任何业务代码之前安装。
        io.qwenpaw.node.ui.i18n.Texts.install(this)
        api = QwenPawApi(
            languageTag = {
                io.qwenpaw.node.ui.i18n.AppLocale.currentTag(this)
            },
        )
        // 由变体源码决定：full 是 sherpa，_no-sherpa 是不可用桩。
        localAsr = io.qwenpaw.node.voice.LocalAsrProvider.create(this)
        pluginProbe = io.qwenpaw.node.data.plugin.PluginProbe(api)
        transcriptionProbe = io.qwenpaw.node.data.transcription.TranscriptionProbe(api)
        streamClient = ChatStreamClient(api, QwenPawApi.defaultClient())
        toolStreamClient = io.qwenpaw.node.data.stream.ToolStreamClient(
            api,
            QwenPawApi.defaultClient(),
        )
        database = AppDatabase.build(this)
        // 下载走独立的流式通道：与聊天、工具流互不影响，也不受 JSON 解码路径限制。
        downloadClient = io.qwenpaw.node.data.remote.DownloadClient(QwenPawApi.defaultClient())
        networkMonitor = NetworkMonitor(this)
        chatIconStore = io.qwenpaw.node.avatar.ChatIconStore(
            this,
            getSharedPreferences("qwenpaw_chat_icons", MODE_PRIVATE),
        )
        avatarStore = io.qwenpaw.node.avatar.AvatarStore(this)
        serverAvatar = io.qwenpaw.node.data.remote.ServerAvatarClient(
            api,
            java.io.File(filesDir, "server-avatar"),
        )
        instanceRepository = InstanceRepository(InstanceStore(this), api, networkMonitor)
        tunnelGateway = io.qwenpaw.node.data.terminal.AddressTunnelGateway(this, terminalScope)
        instanceRepository.tunnelGateway = tunnelGateway
        chatOutputMonitor = io.qwenpaw.node.notify.ChatOutputMonitor(this, api, terminalScope)
        tunnelIdleReminder = io.qwenpaw.node.notify.TunnelIdleReminder(
            context = this,
            scope = terminalScope,
            tunnelState = tunnelGateway.state,
            chatMonitoring = chatOutputMonitor.monitoring,
            inForeground = io.qwenpaw.node.ui.AppVisibility.inForeground,
        ).also { it.start() }
        if (!instanceRepository.secureCredentialStorage) {
            android.widget.Toast.makeText(
                this,
                io.qwenpaw.node.ui.i18n.Texts.get(R.string.credential_storage_insecure),
                android.widget.Toast.LENGTH_LONG,
            ).show()
        }
        fontManager = FontManager(this)
        mermaidRenderer = io.qwenpaw.node.ui.chat.MermaidRenderer(this)
        pluginStore = io.qwenpaw.node.localplugin.store.PluginStore(this)
        pluginRegistry = io.qwenpaw.node.localplugin.registry.PluginRegistry(pluginStore)
        pluginDataStore = io.qwenpaw.node.localplugin.store.PluginDataStore(this)
        pluginSourceStore = io.qwenpaw.node.localplugin.index.PluginSourceStore(
            getSharedPreferences("qwenpaw_plugin_sources", MODE_PRIVATE),
        )
        pluginInstaller = io.qwenpaw.node.localplugin.install.PluginInstaller(
            this,
            pluginStore,
            BuildConfig.VERSION_NAME,
        )
        pluginIndexClient = io.qwenpaw.node.localplugin.index.PluginIndexClient()
        pluginPayloadHolder = io.qwenpaw.node.localplugin.runtime.PluginPayloadHolder()
        // 进程级监听：地址选择与断网恢复都依赖它，生命周期跟应用一致。
        networkMonitor.start()
        terminal = io.qwenpaw.node.ui.terminal.TerminalViewModel(
            api = api,
            connection = { null },
            appState = { io.qwenpaw.node.ui.AppState() },
            instanceId = { null },
            store = io.qwenpaw.node.data.terminal.TerminalStore(this),
            hostKeys = io.qwenpaw.node.data.terminal.SshHostKeys(this),
            profileStore = io.qwenpaw.node.data.terminal.SshProfileStore(this),
            keyStore = io.qwenpaw.node.data.terminal.SshKeyStore(this),
            vpnActive = {
                networkMonitor.current.value.kind ==
                    io.qwenpaw.node.data.NetworkMonitor.Snapshot.KIND_VPN
            },
            scope = terminalScope,
            onSessionCountChanged = { count ->
                io.qwenpaw.node.notify.TerminalSessionNotifier.update(this, count)
            },
        )
        io.qwenpaw.node.notify.TerminalSessionNotifier.stopAll = { terminal.shutdown() }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::mermaidRenderer.isInitialized) mermaidRenderer.onTrimMemory(level)
    }

    override fun onTerminate() {
        // 应用进程销毁时结束应用级协程与终端会话。
        if (::mermaidRenderer.isInitialized) mermaidRenderer.dispose()
        if (::terminal.isInitialized) runCatching { terminal.close() }
        io.qwenpaw.node.notify.TerminalSessionNotifier.stopAll = null
        terminalScope.cancel()
        super.onTerminate()
    }
}
