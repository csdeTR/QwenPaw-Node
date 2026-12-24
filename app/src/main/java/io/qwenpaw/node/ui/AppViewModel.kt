package io.qwenpaw.node.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.qwenpaw.node.R
import io.qwenpaw.node.data.CredentialMode
import io.qwenpaw.node.data.CredentialPlan
import io.qwenpaw.node.data.InstanceRepository
import io.qwenpaw.node.data.StoredCredentials
import io.qwenpaw.node.data.local.InstanceConfig
import io.qwenpaw.node.data.local.InstanceDraft
import io.qwenpaw.node.data.model.AgentDto
import io.qwenpaw.node.data.planCredentials
import io.qwenpaw.node.data.plugin.bridgeEventStream
import io.qwenpaw.node.data.remote.BasicAuth
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.ErrorText
import io.qwenpaw.node.ui.chat.ChatViewModel
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.theme.FontScaling
import io.qwenpaw.node.ui.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.cancel

/** 语音输入的触发方式。 */
enum class VoiceTrigger {
    /** 点一下开始，再点「说完了」结束。默认方式。 */
    TAP,

    /** 按住说话，松手结束。 */
    HOLD,
}

/**
 * 语音转写的来源。
 *
 * 两个变体各有不同：[io.qwenpaw.node.voice.LocalAsr] 的 `available` 为 false 时
 * （`_no-sherpa` 包）只能选 [SERVER]，界面不会给出选项。
 */
enum class VoiceSource {
    /** 端上 sherpa-onnx 流式识别。边说话边出字，音频不出手机。 */
    LOCAL,

    /** 上传整段录音由服务端转写。需要联网且服务端配好转写服务。 */
    SERVER,
}

/** 用户昵称的默认值。设置里清空输入框时回落到它。 */
val DEFAULT_USER_NAME: String get() = Texts.get(R.string.user_default_name)

/** 是否展示配套插件的安装引导。 */
data class BridgeGuidePrompt(
    val instanceId: String,
    val instanceName: String,
    /** 第二次取消时同时提供「不再提示」。 */
    val askMute: Boolean,
)

/** 首页服务器卡片的真实可达性；`connected` 只表示已经选定了实例。 */
enum class ServerLinkState { UNKNOWN, CHECKING, ONLINE, OFFLINE }

/** 应用级状态：连接、实例切换、外观偏好。 */
data class AppState(
    val connecting: Boolean = false,
    val connectError: String? = null,
    val connected: Boolean = false,
    /** 本机加密实例存储读写失败，原文件保留，需用户显式重置后再添加实例。 */
    val storageDegraded: Boolean = false,
    val serverLink: ServerLinkState = ServerLinkState.UNKNOWN,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** 应用界面语言标签（`zh-CN` 或语言包 tag）；null 表示用户尚未选择（仅全新安装）。 */
    val appLanguage: String? = null,
    /** 首次外观引导是否已完成。全新安装首次连接成功后进入；老用户默认已完成。 */
    val appearanceOnboarded: Boolean = true,
    /** 首次添加实例成功后是否还需询问「现在配置 / 稍后」。 */
    val appearancePromptPending: Boolean = false,
    /** 整体界面缩放。 */
    val uiScale: Float = io.qwenpaw.node.ui.theme.FontScaling.DEFAULT,
    /** 聊天正文的额外缩放。 */
    val chatScale: Float = io.qwenpaw.node.ui.theme.FontScaling.DEFAULT,
    /** 页面内容水平边距；0 表示水平铺满。 */
    val pagePadding: Int = io.qwenpaw.node.ui.theme.PagePadding.DEFAULT_DP,
    /** 页面级卡片圆角；0 表示直角。 */
    val cardRadius: Int = io.qwenpaw.node.ui.theme.CardRadius.DEFAULT_DP,
    /**
     * 是否启用 MiSans。字体不再随 APK 打包，需先下载；
     * 这里只记录用户意愿，实际可用的字体族由 AppViewModel 的 miSansFamily 决定。
     */
    val useMiSans: Boolean = false,
    /** MiSans 来源：已下载字体包或系统自带。 */
    val miSansSource: io.qwenpaw.node.font.MiSansSource =
        io.qwenpaw.node.font.MiSansSource.DOWNLOADED,
    /** 会话列表是否用紧凑排版。 */
    val compactList: Boolean = false,
    /** 生成回复时保持屏幕常亮。 */
    val keepScreenOn: Boolean = false,
    /** 是否把界面固定在竖屏；默认跟随系统方向。 */
    val lockPortrait: Boolean = false,
    /**
     * 聊天页是否允许按需创建 WebView（Mermaid 等）。
     *
     * 只影响聊天内容的自动渲染；插件页面是用户主动打开的独立页面，不受此开关影响。
     */
    val useWebViewForChat: Boolean = true,
    /** 输入框是否显示语音按钮。默认开启；服务端转写不可用时点击会给说明。 */
    val voiceEnabled: Boolean = true,
    /** 语音触发方式，默认点一下。 */
    val voiceTrigger: VoiceTrigger = VoiceTrigger.TAP,
    /**
     * 转写来源，默认本地识别。
     *
     * `_no-sherpa` 包没有端上引擎，读取时会被强制回落到 [VoiceSource.SERVER]
     * （见 `AppViewModel.init`），界面因此不必各自判断变体。
     */
    val voiceSource: VoiceSource = VoiceSource.LOCAL,
    /**
     * 点一下触发时，识别到停顿是否自动结束。
     *
     * 只对本地识别有效：服务端转写是整段上传，断句没有意义，界面在该来源下不显示此项。
     */
    val voiceAutoStop: Boolean = true,
    /** 智能体输出的折叠方式，默认与官方一致：折叠结果。 */
    val assistantCollapse: io.qwenpaw.node.ui.chat.AssistantCollapse =
        io.qwenpaw.node.ui.chat.AssistantCollapse.RESULT_COLLAPSED,
    /**
     * 是否记录本次运行的日志。默认关闭。
     *
     * 关着的时候日志调用是空操作，不留任何内存占用；打开后才开始收集。
     */
    val logEnabled: Boolean = false,
    /** 记录哪些类别的日志。默认全部。 */
    val logKinds: Set<io.qwenpaw.node.log.LogKind> = io.qwenpaw.node.log.LogKind.entries.toSet(),
    /**
     * 是否在回复末尾显示本轮用量。
     *
     * 默认关闭：这是诊断性信息，多数用户不需要一直看到。
     */
    val showMessageStats: Boolean = false,
    /** 工具卡片按卡片视图还是原始参数展示。 */
    val toolDisplay: io.qwenpaw.node.ui.chat.ToolDisplay =
        io.qwenpaw.node.ui.chat.ToolDisplay.CARD,
    /** 是否在对话中展示模型思考过程。 */
    val showReasoning: Boolean = true,
    /** 需要授权时提醒。 */
    val notifyApproval: Boolean = true,
    /** 回复完成时提醒。 */
    val notifyReplyDone: Boolean = true,
    /** 后台消息（未读数增加）提醒。默认关闭，避免对存量用户新增打扰。 */
    val notifyInbox: Boolean = false,
    /**
     * 用户自己的昵称，显示在自己发出的消息头部。
     *
     * 默认「我」：不改也能用，改过之后按 `KEY_USER_NAME` 记住。
     */
    val userName: String = DEFAULT_USER_NAME,
    /**
     * 是否使用 QwenPaw 服务端（网页端）设置的头像。
     *
     * 默认开启：用户在网页端设过头像后，手机上应该直接看到同一张图。
     * 本机头像优先于它，关掉这个开关不会影响本机头像。
     */
    val useServerAvatar: Boolean = true,
    /** 消息下方操作行的呈现方式，默认使用图标。 */
    val actionStyle: io.qwenpaw.node.ui.chat.ActionStyle =
        io.qwenpaw.node.ui.chat.ActionStyle.ICON,
    /**
     * 用户消息是否按 Markdown / LaTeX 渲染。
     *
     * 与智能体消息分开：有时自己发的是一段原始文本或公式源码，需要看原文，
     * 而回复仍然想要排版后的样子。关闭后按纯文本显示。
     */
    val renderUserMarkdown: Boolean = true,
    /** 智能体消息是否按 Markdown / LaTeX 渲染。 */
    val renderAssistantMarkdown: Boolean = true,
    /**
     * 会话列表的分组方式。
     *
     * 默认按时间，与 QwenPaw 网页版一致；选择会记住，下次进入沿用。
     */
    val groupMode: io.qwenpaw.node.ui.chat.GroupMode = io.qwenpaw.node.ui.chat.GroupMode.TIME,
    /**
     * 已折叠的分区 key。
     *
     * 持久化保存：折叠是用户偏好，冷启动就恢复是他期待的。
     * 与分组方式一样放在 `qwenpaw_ui` 里，不放进实例配置（不属于某台服务器）。
     */
    val collapsedGroups: Set<String> = emptySet(),
    /**
     * 是否启用安全提示。
     *
     * 默认开启：公网地址没有登录或没有 HTTPS 时，等于把整台机器交出去，
     * 这个提醒值得每次启动出现一次。关闭是用户的显式选择，会二次确认。
     */
    val securityHintsEnabled: Boolean = true,
    /**
     * 本次运行检测到的安全风险；null 表示无需提示或已被用户关掉。
     *
     * 只在进程启动时填一次：把它做成持续状态会让用户每切一次页面就被弹一次。
     */
    val securityNotice: io.qwenpaw.node.data.SecurityNotice? = null,
    /** 未安装配套插件时的安装引导；null 表示不显示。 */
    val bridgeGuide: BridgeGuidePrompt? = null,
    /**
     * 受信任的主机名集合，命中后视同私有网络。
     *
     * 存归一化后的 host（无协议、无端口、无方括号），与
     * [io.qwenpaw.node.data.normalizeTrustedHost] 的输出同构。
     * 0.7.5 起不再分「只豁免提示」与「允许 SSH 凭据」两层：读取时两个偏好键取并集，
     * 提示与敏感闸门共用同一集合。
     */
    val trustedHosts: Set<String> = emptySet(),
    /**
     * 旧版本的第二套受信任集合，仅用于读取迁移。
     *
     * 0.7.5 起与 [trustedHosts] 同义；写入时两个键一起写，界面不再区分两层。
     */
    val sshTrustedHosts: Set<String> = emptySet(),
    /**
     * 配套插件（QwenPaw Node Bridge）的探测结论。
     *
     * 设置页的插件行直接读它；后续依赖插件的功能只按 `capabilities` 开关，
     * 不比对版本号。
     */
    val bridgeStatus: io.qwenpaw.node.data.plugin.BridgeStatus =
        io.qwenpaw.node.data.plugin.BridgeStatus.Unknown,
    /** 是否每天首次启动时静默检查 APK 新版本。默认开启。 */
    val autoUpdateCheck: Boolean = true,
    /** 已跳过的 APK 版本；与最新版相同时静默检查不再提示。 */
    val skippedUpdateVersion: String? = null,
    /** 最近一次检查更新的日期（`yyyy-MM-dd`），每日判定的比较值。 */
    val lastUpdateCheckDate: String? = null,
    /** 发现有新版本时的对话框；null 表示不显示。 */
    val updatePrompt: UpdatePrompt? = null,
    /** 手动检查的一次性结论（已是最新 / 失败原因）；Toast 显示后清空。 */
    val updateNotice: String? = null,
    /** 配套插件有新版本时的对话框；null 表示不显示。 */
    val pluginUpdatePrompt: PluginUpdatePrompt? = null,
    /**
     * 服务端语音转写的可用性。
     *
     * 语音入口据此决定能不能开录：只有 `Ready` 直接录，`Unknown` 先重探，
     * 其余不可用态弹说明。判定与缓存都在 [io.qwenpaw.node.data.transcription.TranscriptionProbe]。
     */
    val transcribeStatus: io.qwenpaw.node.data.transcription.TranscriptionStatus =
        io.qwenpaw.node.data.transcription.TranscriptionStatus.Unknown,
    /**
     * 本次运行手动指定的地址：实例 id → 地址。
     *
     * 放进 state 而不是让界面直接读仓库里的内存 map：后者不是可观察对象，
     * 用户点了「本次使用」之后 Compose 不会重组，界面会停在「自动选择」。
     */
    val sessionPicks: Map<String, String> = emptyMap(),
    /**
     * 有终端会话时用户请求切换服务器实例。
     *
     * 非空即弹确认窗；确认或取消后清空。只拦服务器实例，智能体切换不受影响。
     */
    val pendingInstanceSwitch: InstanceConfig? = null,
    /** 扫码得到的配对码；表单消费后清空。null 表示没有待处理的扫码结果。 */
    val scannedPair: io.qwenpaw.node.data.qr.TokenPair? = null,
    /**
     * 令牌模式下检测到配套插件不可用时的提示；null 表示不显示。
     *
     * 不阻断保存：令牌也可能来自其它途径，只是拿不到网页端的设备配对。
     */
    val pairingNotice: PairingNotice? = null,
)

/** APK 新版本对话框的数据。 */
data class UpdatePrompt(
    /** 新版本号，已去掉 `v` 前缀。 */
    val version: String,
    /** 「去下载」的目标地址。 */
    val url: String,
    /** 发布说明原文；可能为空。 */
    val notes: String,
    /** 当前版本，用于说明从哪一版升到哪一版。 */
    val currentVersion: String,
)

/** 配套插件新版本对话框的数据。 */
data class PluginUpdatePrompt(
    val version: String,
    val url: String,
    /** 当前插件版本，用于对比。 */
    val currentVersion: String,
)

/**
 * 「拿不到配对码」的说明。
 *
 * [NO_BRIDGE] 与 [BRIDGE_TOO_OLD] 给用户的下一步不同：前者要装插件，
 * 后者要升级插件，但两者都还可以从别的途径取令牌。
 */
data class PairingNotice(
    val reason: Reason,
    /** 旧插件时探测到的版本号，用于说明「差在哪」。 */
    val pluginVersion: String = "",
) {
    enum class Reason { NO_BRIDGE, BRIDGE_TOO_OLD }
}

class AppViewModel(
    private val repository: InstanceRepository,
    private val chatViewModel: ChatViewModel,
    private val prefs: android.content.SharedPreferences,
    private val api: io.qwenpaw.node.data.remote.QwenPawApi,
    private val fontManager: io.qwenpaw.node.font.FontManager,
    private val network: io.qwenpaw.node.data.NetworkMonitor? = null,
    /** 服务端头像缓存。为 null 时（测试、预览）不显示服务端头像。 */
    private val serverAvatarClient: io.qwenpaw.node.data.remote.ServerAvatarClient? = null,
    /** 配套插件探测。为 null 时（测试、预览）插件行固定显示「尚未检测」。 */
    private val pluginProbe: io.qwenpaw.node.data.plugin.PluginProbe? = null,
    /** 语音转写探测。为 null 时（测试、预览）语音入口按「尚未检测」处理。 */
    private val transcriptionProbe: io.qwenpaw.node.data.transcription.TranscriptionProbe? = null,
    /**
     * 端上识别能力。两个变体各注入一份实现：
     * `full` 是真正的 sherpa 引擎，`_no-sherpa` 是 `available = false` 的桩。
     *
     * 默认给桩，这样测试与预览不需要 AAR 也能构造。
     */
    private val localAsr: io.qwenpaw.node.voice.LocalAsr = io.qwenpaw.node.voice.LocalAsr.Disabled,
    /** 大文件下载通道。为 null 时（测试、预览）工作区页面不创建。 */
    private val downloadClient: io.qwenpaw.node.data.remote.DownloadClient? = null,
    /**
     * 应用上下文。终端组、SSH 主机密钥与 Git 首次说明要落 SharedPreferences。
     * 测试与预览可以为 null；此时不要访问 [terminal] / [git]。
     */
    private val appContext: android.content.Context? = null,
    /** GitHub 更新检查。测试与预览可以注入桩。 */
    private val updateChecker: io.qwenpaw.node.data.update.UpdateChecker =
        io.qwenpaw.node.data.update.UpdateChecker(),
    /** 应用级终端会话；生产环境由 QwenPawApp 持有，测试可为 null。 */
    private val terminalHost: io.qwenpaw.node.ui.terminal.TerminalViewModel? = null,
    /** 应用级对话输出监控；生产环境由 QwenPawApp 持有，测试可为 null。 */
    private val chatOutputMonitor: io.qwenpaw.node.notify.ChatOutputMonitor? = null,
) : ViewModel() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** 本 ViewModel 创建的页面级组件；销毁时集中关闭，避免遗漏。 */
    private val scopedChildren = mutableListOf<io.qwenpaw.node.ui.common.ScopedComponent>(chatViewModel)

    private fun <T : io.qwenpaw.node.ui.common.ScopedComponent> own(child: T): T {
        scopedChildren += child
        return child
    }

    private val bridgeGuideStore =
        appContext?.let { io.qwenpaw.node.data.plugin.BridgeGuideStore(it) }

    /** 冷启动的 30% 提醒每个进程只掷一次。 */
    private var bridgeGuideLaunched = false

    /** 刚刚添加成功的实例；下一次插件探测为未安装时提示安装。 */
    private var firstConnectInstanceId: String? = null

    /** 插件事件流的长连接。切实例、关开关或重探时取消，避免旧连接继续推数。 */
    private var eventsJob: kotlinx.coroutines.Job? = null
    /** 上一次的未读数；首次事件只建立基线，不提醒。 */
    private var lastUnreadCount: Int? = null

    /** 正在进行的一次 APK 更新检查；手动连点与启动检查撞上时只留一个。 */
    private var updateJob: kotlinx.coroutines.Job? = null
    private val _state = MutableStateFlow(
        AppState(
            connected = repository.active() != null,
            storageDegraded = repository.storageDegraded.value,
            // 已有实例的老用户静默迁移为简体中文；全新安装保持 null，由首屏要求选择。
            // 偏好指向的语言包已不存在（被删除或文件损坏）时同样回退简体中文并回写修复。
            appLanguage = run {
                val stored = io.qwenpaw.node.ui.i18n.AppLocale.readTag(prefs)
                val zh = io.qwenpaw.node.ui.i18n.AppLocale.DEFAULT_TAG
                when {
                    stored == null -> if (
                        io.qwenpaw.node.ui.i18n.AppLocale.shouldMigrateToChinese(
                            languageTag = null,
                            hasSavedInstances = repository.instances.value.isNotEmpty(),
                        )
                    ) {
                        io.qwenpaw.node.ui.i18n.AppLocale.write(prefs, zh)
                        zh
                    } else {
                        null
                    }
                    io.qwenpaw.node.ui.i18n.LanguageCatalog.isBuiltInTag(stored) -> stored
                    appContext?.let {
                        io.qwenpaw.node.data.languagepack.LanguagePackStore.of(it).has(stored)
                    } == true -> stored
                    else -> {
                        io.qwenpaw.node.ui.i18n.AppLocale.write(prefs, zh)
                        zh
                    }
                }
            },
            // 首次外观引导只在全新安装出现：键从未写过时按「当前是否已有实例」定性，
            // 与语言迁移同一判据。有实例的老用户直接写 true，避免升级后多走一步。
            appearanceOnboarded = run {
                if (prefs.contains(KEY_APPEARANCE_ONBOARDED)) {
                    prefs.getBoolean(KEY_APPEARANCE_ONBOARDED, true)
                } else {
                    val done = repository.instances.value.isNotEmpty()
                    prefs.edit().putBoolean(KEY_APPEARANCE_ONBOARDED, done).apply()
                    done
                }
            },
            themeMode = ThemeMode.valueOf(prefs.getString(KEY_THEME, ThemeMode.SYSTEM.name)!!),
            uiScale = prefs.getFloat(KEY_UI_SCALE, io.qwenpaw.node.ui.theme.FontScaling.DEFAULT),
            chatScale = prefs.getFloat(KEY_CHAT_SCALE, io.qwenpaw.node.ui.theme.FontScaling.DEFAULT),
            pagePadding = io.qwenpaw.node.ui.theme.PagePadding.clamp(
                prefs.getInt(KEY_PAGE_PADDING, io.qwenpaw.node.ui.theme.PagePadding.DEFAULT_DP),
            ),
            cardRadius = io.qwenpaw.node.ui.theme.CardRadius.clamp(
                prefs.getInt(KEY_CARD_RADIUS, io.qwenpaw.node.ui.theme.CardRadius.DEFAULT_DP),
            ),
            // 默认关闭：老用户升级后也不会突然多占 15MB，需要自己开启。
            useMiSans = prefs.getBoolean(KEY_MISANS, false),
            miSansSource = io.qwenpaw.node.font.MiSansSource.fromStored(
                prefs.getString(KEY_MISANS_SOURCE, null),
            ),
            compactList = prefs.getBoolean(KEY_COMPACT, false),
            keepScreenOn = prefs.getBoolean(KEY_KEEP_ON, false),
            lockPortrait = prefs.getBoolean(KEY_LOCK_PORTRAIT, false),
            useWebViewForChat = prefs.getBoolean(KEY_CHAT_WEBVIEW, true),
            // 语音按钮默认开启。老用户若已显式关闭过，保存的 false 会继续生效。
            voiceEnabled = prefs.getBoolean(KEY_VOICE, true),
            voiceTrigger = runCatching {
                VoiceTrigger.valueOf(prefs.getString(KEY_VOICE_TRIGGER, VoiceTrigger.TAP.name)!!)
            }.getOrDefault(VoiceTrigger.TAP),
            // 默认本地识别，与 0.3.2 一致。没有端上引擎的包（_no-sherpa）
            // 无论存过什么都只能是服务端：否则界面会显示一个用不了的选项。
            voiceSource = if (!localAsr.available) {
                VoiceSource.SERVER
            } else {
                runCatching {
                    VoiceSource.valueOf(
                        prefs.getString(KEY_VOICE_SOURCE, VoiceSource.LOCAL.name)!!,
                    )
                }.getOrDefault(VoiceSource.LOCAL)
            },
            voiceAutoStop = prefs.getBoolean(KEY_VOICE_AUTO_STOP, true),
            assistantCollapse = runCatching {
                io.qwenpaw.node.ui.chat.AssistantCollapse.valueOf(
                    prefs.getString(
                        KEY_ASSISTANT_COLLAPSE,
                        io.qwenpaw.node.ui.chat.AssistantCollapse.RESULT_COLLAPSED.name,
                    )!!,
                )
            }.getOrDefault(io.qwenpaw.node.ui.chat.AssistantCollapse.RESULT_COLLAPSED),
            // 日志默认关闭：关着时所有日志调用都是空操作，不占内存也不影响性能。
            logEnabled = prefs.getBoolean(KEY_LOG_ENABLED, false),
            logKinds = readLogKinds(),
            showMessageStats = prefs.getBoolean(KEY_SHOW_STATS, false),
            toolDisplay = runCatching {
                io.qwenpaw.node.ui.chat.ToolDisplay.valueOf(
                    prefs.getString(
                        KEY_TOOL_DISPLAY,
                        io.qwenpaw.node.ui.chat.ToolDisplay.CARD.name,
                    )!!,
                )
            }.getOrDefault(io.qwenpaw.node.ui.chat.ToolDisplay.CARD),
            showReasoning = prefs.getBoolean(KEY_SHOW_REASONING, true),
            notifyApproval = prefs.getBoolean(KEY_NOTIFY_APPROVAL, true),
            notifyReplyDone = prefs.getBoolean(KEY_NOTIFY_REPLY_DONE, true),
            notifyInbox = prefs.getBoolean(KEY_NOTIFY_INBOX, false),
            userName = prefs.getString(KEY_USER_NAME, DEFAULT_USER_NAME)?.takeIf { it.isNotBlank() }
                ?: DEFAULT_USER_NAME,
            // 默认关闭：只有本机换过头像时才出现开关，开启后才改用服务端头像。
            useServerAvatar = prefs.getBoolean(KEY_SERVER_AVATAR, false),
            actionStyle = runCatching {
                io.qwenpaw.node.ui.chat.ActionStyle.valueOf(
                    prefs.getString(
                        KEY_ACTION_STYLE,
                        io.qwenpaw.node.ui.chat.ActionStyle.ICON.name,
                    )!!,
                )
            }.getOrDefault(io.qwenpaw.node.ui.chat.ActionStyle.ICON),
            groupMode = runCatching {
                io.qwenpaw.node.ui.chat.GroupMode.valueOf(
                    prefs.getString(KEY_GROUP_MODE, io.qwenpaw.node.ui.chat.GroupMode.TIME.name)!!,
                )
            }.getOrDefault(io.qwenpaw.node.ui.chat.GroupMode.TIME),
            collapsedGroups = readCollapsedGroups(),
            // 两个渲染开关默认都开：关掉是用户为了看原文的显式选择。
            renderUserMarkdown = prefs.getBoolean(KEY_RENDER_USER_MD, true),
            renderAssistantMarkdown = prefs.getBoolean(KEY_RENDER_ASSISTANT_MD, true),
            securityHintsEnabled = prefs.getBoolean(KEY_SECURITY_HINTS, true),
            trustedHosts = readTrustedHosts(),
            sshTrustedHosts = readSshTrustedHosts(),
            autoUpdateCheck = prefs.getBoolean(KEY_AUTO_UPDATE_CHECK, true),
            skippedUpdateVersion = prefs.getString(KEY_SKIPPED_UPDATE_VERSION, null),
            lastUpdateCheckDate = prefs.getString(KEY_LAST_UPDATE_CHECK_DATE, null),
        ),
    )
    val state: StateFlow<AppState> = _state.asStateFlow()

    /** 运行日志的订阅源。日志页直接消费它。 */
    val logEntries: StateFlow<List<io.qwenpaw.node.log.LogEntry>> =
        io.qwenpaw.node.log.RunLog.entries

    init {
        scope.launch {
            repository.storageDegraded.collect { degraded ->
                _state.update { it.copy(storageDegraded = degraded) }
            }
        }
        // 冷启动时恢复上次的日志开关；进程重启后缓冲自然是空的，
        // 因此这里不需要 clear，打开即等于「从这次运行开始记录」。
        if (prefs.getBoolean(KEY_LOG_ENABLED, false)) {
            io.qwenpaw.node.log.RunLog.setKinds(readLogKinds())
            io.qwenpaw.node.log.RunLog.enable(clear = true)
        }
    }

    /** MiSans 字体的下载状态与可用字体族。 */
    val fontState: StateFlow<io.qwenpaw.node.font.FontState> = fontManager.state

    /**
     * 真正用于渲染的字体族。
     *
     * 只有「用户开启」且「字体已下载」时才返回 MiSans，否则 null 走系统字体。
     * 字体族里绑的是下载到本地的文件，下载完成后引用变化即触发主题重组。
     */
    val miSansFamily: StateFlow<androidx.compose.ui.text.font.FontFamily?> =
        fontManager.state
            .map { state ->
                if (state is io.qwenpaw.node.font.FontState.Ready) fontManager.family() else null
            }
            .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, fontManager.family())

    /** 系统 MiSans 的字体族；没有文件或解析失败时为 null。 */
    private val _systemMiSansFamily =
        MutableStateFlow<androidx.compose.ui.text.font.FontFamily?>(null)
    val systemMiSansFamily: StateFlow<androidx.compose.ui.text.font.FontFamily?> =
        _systemMiSansFamily

    private var systemMiSansLoadStarted = false

    private fun ensureSystemMiSansLoaded() {
        if (systemMiSansLoadStarted) return
        systemMiSansLoadStarted = true
        scope.launch {
            val family = withContext(Dispatchers.IO) {
                io.qwenpaw.node.font.SystemMiSans.family()
            }
            _systemMiSansFamily.value = family
        }
    }

    init {
        if (_state.value.miSansSource == io.qwenpaw.node.font.MiSansSource.SYSTEM) {
            ensureSystemMiSansLoaded()
        }
    }

    fun downloadFont() {
        scope.launch { fontManager.download() }
    }

    fun removeFont() {
        fontManager.remove()
        setUseMiSans(false)
    }

    val instances: StateFlow<List<InstanceConfig>> = repository.instances
    val activeId: StateFlow<String?> = repository.activeId

    /** 仅在用户确认后清空损坏的本机实例存储，随后进入添加实例流程。 */
    fun resetDegradedStorage() {
        repository.resetStorage()
        _state.update { it.copy(connected = false, storageDegraded = repository.storageDegraded.value) }
    }

    /**
     * 上次打开的会话 id。
     *
     * 主页面是聊天页，冷启动时直接恢复到上次的会话，而不是先停在会话列表。
     * 会话列表降级为「附加页面」，从聊天页的返回或菜单进入。
     */
    private val _lastChatId = MutableStateFlow(
        repository.active()?.id?.let { prefs.getString(lastChatKey(it), null) },
    )
    val lastChatId: StateFlow<String?> = _lastChatId.asStateFlow()

    private fun lastChatKey(instanceId: String): String = "${KEY_LAST_CHAT}_$instanceId"

    /** 旧版只有一个全局 `last_chat_id`，升级后归给当时的活跃实例一次。 */
    private fun migrateLegacyLastChat(instanceId: String) {
        if (!prefs.contains(KEY_LAST_CHAT)) return
        val legacy = prefs.getString(KEY_LAST_CHAT, null)
        prefs.edit().apply {
            if (!legacy.isNullOrBlank() && !prefs.contains(lastChatKey(instanceId))) {
                putString(lastChatKey(instanceId), legacy)
            }
            remove(KEY_LAST_CHAT)
        }.apply()
    }

    private val _serverAvatarFile =
        MutableStateFlow(runCatching { serverAvatarClient?.cached() }.getOrNull())

    /**
     * 服务端头像的本地缓存文件。
     *
     * 初值是磁盘上的缓存，因此冷启动与断网时都能显示上一次的头像；
     * [refreshServerAvatar] 联网核对后再更新。为 null 表示服务端没有设置头像。
     */
    val serverAvatarFile: kotlinx.coroutines.flow.StateFlow<java.io.File?> =
        _serverAvatarFile.asStateFlow()

    private val _serverAvatarHistory =
        MutableStateFlow<List<io.qwenpaw.node.data.remote.AvatarHistoryEntry>>(emptyList())

    /** 服务端历史头像与本地缩略图，供设置页选择。 */
    val serverAvatarHistory:
        kotlinx.coroutines.flow.StateFlow<List<io.qwenpaw.node.data.remote.AvatarHistoryEntry>> =
        _serverAvatarHistory.asStateFlow()

    /**
     * 联网核对服务端头像。
     *
     * 资料页会无条件展示服务端头像（预览行与历史列表），因此不能以
     * [AppState.useServerAvatar] 开关为前提——开关只决定聊天气泡用哪一张。
     *
     * 失败时保留现有文件而不清空：网络抖动不该让头像忽然消失。
     * 只有服务端明确返回「没有头像」时才清空。
     */
    fun refreshServerAvatar() {
        val client = serverAvatarClient ?: return
        val instance = repository.active() ?: return
        val conn = io.qwenpaw.node.data.remote.Connection(
            repository.resolvedBaseUrl(instance),
            instance.token,
            instance.agentId,
            instance.basicAuth,
        )
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                runCatching { client.refresh(conn) }.getOrNull()
            }
            // 请求失败与「服务端确实没设头像」在这里都是 null，无法区分；
            // 因此仅在磁盘缓存也消失（refresh 内部已 clear）时才把界面置空。
            _serverAvatarFile.value = file ?: runCatching { client.cached() }.getOrNull()
            _serverAvatarHistory.value = withContext(Dispatchers.IO) {
                runCatching { client.history(conn) }.getOrDefault(emptyList())
            }
        }
    }

    /** 上传一张服务端头像；服务端上传后自动选中。 */
    fun uploadServerAvatar(bytes: ByteArray, mime: String) {
        val client = serverAvatarClient ?: return
        val instance = repository.active() ?: return
        val conn = io.qwenpaw.node.data.remote.Connection(
            repository.resolvedBaseUrl(instance),
            instance.token,
            instance.agentId,
            instance.basicAuth,
        )
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { client.upload(conn, bytes, mime) }
            }.onSuccess { file ->
                _serverAvatarFile.value = file
                _serverAvatarHistory.value = withContext(Dispatchers.IO) {
                    runCatching { client.history(conn) }.getOrDefault(emptyList())
                }
                chatViewModel.notify(Texts.get(R.string.app_server_avatar_updated))
            }.onFailure { e ->
                chatViewModel.notify(io.qwenpaw.node.data.remote.ErrorText.of(e))
            }
        }
    }

    /** 在服务端历史头像中切换；传 null 清除选择。 */
    fun selectServerAvatar(id: String?) {
        val client = serverAvatarClient ?: return
        val instance = repository.active() ?: return
        val conn = io.qwenpaw.node.data.remote.Connection(
            repository.resolvedBaseUrl(instance),
            instance.token,
            instance.agentId,
            instance.basicAuth,
        )
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { client.select(conn, id) }
            }.onSuccess { file ->
                _serverAvatarFile.value = file
                _serverAvatarHistory.value = withContext(Dispatchers.IO) {
                    runCatching { client.history(conn) }.getOrDefault(emptyList())
                }
            }.onFailure { e ->
                chatViewModel.notify(io.qwenpaw.node.data.remote.ErrorText.of(e))
            }
        }
    }

    /**
     * 记录某个实例上次打开的会话。
     *
     * 会话 id 只在所属实例内有意义；写入按实例分键，只有目标仍是当前活跃实例时
     * 才同步界面状态，避免旧页面的回调覆盖新实例的显示。
     */
    fun rememberLastChat(instanceId: String?, chatId: String?) {
        if (instanceId.isNullOrBlank()) return
        prefs.edit().apply {
            if (chatId.isNullOrBlank()) {
                remove(lastChatKey(instanceId))
            } else {
                putString(lastChatKey(instanceId), chatId)
            }
        }.apply()
        if (repository.active()?.id == instanceId) {
            _lastChatId.value = chatId
        }
    }

    init {
        // 冷启动时如果已有实例，直接绑定并拉取会话。
        // 主页面是聊天页，这里顺带把上次用的会话恢复出来。
        repository.active()?.let { instance ->
            val hasDirect = instance.addresses.any {
                it.type == io.qwenpaw.node.data.local.AddressType.DIRECT && it.url.isNotBlank()
            }
            if (hasDirect) {
                val boundUrl = repository.resolvedBaseUrl(instance)
                bind(instance)
                chatViewModel.refreshChats(restoreChatId = _lastChatId.value)
                // 运行期缓存是空的，此时绑的地址只是「排序后第一个」，不一定可达。
                // 后台探一次：若备用地址才是通的，换过去再重载，用户不必手动刷新。
                probeAndRebind(boundUrl)
                // 安全提示每次进程启动检查一次：公网地址不设防，等于把整台机器交出去。
                checkSecurityNoticeOnce(instance, boundUrl)
            } else {
                // 只有 SSH 隧道时同步拿不到地址，必须先把隧道拉起再绑定；
                // 否则 Connection 会带着空 URL 发一轮请求，界面先闪一次失败。
                scope.launch {
                    val hit = withContext(Dispatchers.IO) { probeActive() }
                    bind(instance)
                    chatViewModel.refreshChats(restoreChatId = _lastChatId.value)
                    if (hit != null) checkSecurityNoticeOnce(instance, hit)
                }
            }
            // 插件探测由 bind() 末尾统一触发：插件路由不在鉴权公开路径里，
            // 没有 token 的时候探只会拿到 401。这里再调一次会让每次冷启动多发一遍请求。
        }
    }

    /** 探测当前实例的地址，返回第一个可达的。全部失败返回 null。 */
    private suspend fun probeActive(): String? {
        val instance = repository.active() ?: return null
        return repository.probeReachable(instance)
    }

    private var serverLinkJob: kotlinx.coroutines.Job? = null

    /**
     * 首页服务器卡片的连通状态。
     *
     * 不能用 `connected` 代替：它只表示「选过实例」，请求失败也不会清零。
     * 这里按 `/api/version` 的真实探测结果更新，首页停留期间由页面定时调用。
     */
    fun refreshServerLink() {
        if (repository.active() == null) {
            _state.update { it.copy(serverLink = ServerLinkState.UNKNOWN) }
            return
        }
        if (network?.online?.value == false) {
            _state.update { it.copy(serverLink = ServerLinkState.OFFLINE) }
            return
        }
        if (serverLinkJob?.isActive == true) return
        _state.update { it.copy(serverLink = ServerLinkState.CHECKING) }
        serverLinkJob = scope.launch {
            val hit = withContext(Dispatchers.IO) {
                runCatching { probeActive() }.getOrNull()
            }
            _state.update {
                it.copy(
                    serverLink = if (hit != null) {
                        ServerLinkState.ONLINE
                    } else {
                        ServerLinkState.OFFLINE
                    },
                )
            }
        }
    }

    /**
     * 后台探测地址，命中的地址与 [boundUrl] 不同时重绑并重载。
     *
     * 只比「与当前绑定地址是否相同」而不是「与排序第一位是否相同」：
     * 探测成功会把命中写进运行期缓存，之后 `resolvedBaseUrl` 就已经是命中值，
     * 用它比较会把「需要换地址」误判成「无需变化」。
     */
    private fun probeAndRebind(boundUrl: String) {
        scope.launch {
            val hit = withContext(Dispatchers.IO) { probeActive() } ?: return@launch
            if (hit == boundUrl) return@launch
            val instance = repository.active() ?: return@launch
            io.qwenpaw.node.log.RunLog.d(
                io.qwenpaw.node.log.LogKind.NETWORK,
                "AppVM",
                Texts.get(R.string.app_log_address_switch, boundUrl, hit),
            )
            bind(instance)
            chatViewModel.refreshCurrent()
        }
    }

    init {
        // 断网恢复后自动重载。
        //
        // 用户的原话是「1 分钟前没有网络，1 分钟后恢复，现在必须重启应用才能恢复连接」。
        // 只加手动刷新不够：用户不会盯着顶栏去点那一行。这里订阅联通状态，
        // 只在 false → true 的跳变时动作（关闭网络时不要触发，否则连串失败还会多打一轮请求）。
        network?.let { monitor ->
            // 冷启动就可能处于无网状态：drop(1) 会把当前值丢掉，
            // 这里先按当前值同步一次，否则顶栏会一直停在「正在连接…」或旧的「已连接」。
            chatViewModel.setNetworkState(monitor.online.value)
            if (!monitor.online.value) {
                _state.update { it.copy(serverLink = ServerLinkState.OFFLINE) }
            }
            scope.launch {
                // drop(1) 丢掉订阅瞬间的当前值：冷启动本来就绑过一次、拉过一次，
                // 不丢会立刻重复拉一轮会话列表。
                monitor.online.drop(1).collect { online ->
                    // 断网时也要通知聊天页：那一行状态若继续显示「已连接」，
                    // 与用户眼前的事实相反，正是这一轮报上来的问题。
                    chatViewModel.setNetworkState(online)
                    if (!online) {
                        _state.update { it.copy(serverLink = ServerLinkState.OFFLINE) }
                        return@collect
                    }
                    refreshServerLink()
                    // 网络变了，地址解析结果也跟着变：先重绑，再重载。
                    refreshAll()
                }
            }
        }
        // 回到在线前台时，提示当前对话里等待网络的待发文本。
        scope.launch {
            AppVisibility.inForeground.drop(1).collect { foreground ->
                if (foreground) chatViewModel.onAppForeground()
            }
        }
    }

    /**
     * 重新绑定当前实例的连接并重载会话。
     *
     * 抽出来给三个入口共用：顶栏点「连接中断」、网络恢复、设置里改地址。
     * 地址解析依赖当前网络，所以每次都重新 bind 一次不重复。
     */
    fun refreshAll() {
        val instance = repository.active() ?: return
        scope.launch {
            // 地址链里可能有未启动的 SSH 隧道：先探测并拉起，再按实际命中的地址绑定。
            withContext(Dispatchers.IO) { probeActive() }
            bind(instance)
            chatViewModel.refreshCurrent()
        }
    }

    fun connect(
        draft: InstanceDraft,
        /** 连接结束后的回调，参数是是否成功。添加实例时用来关闭临时页面。 */
        onResult: (Boolean) -> Unit = {},
    ) {
        connect(
            addresses = draft.addresses,
            instanceName = draft.instanceName,
            username = draft.username,
            password = draft.password,
            agentId = draft.agentId,
            basicUser = draft.basicUser,
            basicPassword = draft.basicPassword,
            onResult = onResult,
            mode = draft.mode,
            token = draft.token,
            existingId = draft.instanceId.takeIf { it.isNotBlank() },
        )
    }

    fun connect(
        addresses: List<io.qwenpaw.node.data.local.AddressEntry>,
        username: String,
        password: String,
        agentId: String,
        /** 连接结束后的回调，参数是是否成功。添加实例时用来关闭临时页面。 */
        onResult: (Boolean) -> Unit = {},
        /**
         * 实例显示名。
         *
         * 与以前的关键差别：不再从第一个地址的别名推导。此前那套推导让实例卡片
         * 的标题与副标题显示同一个字符串，看起来像「给实例设置别名」。
         * 传空串时由 [InstanceDraft.resolvedName] 的同一规则回落到地址。
         */
        instanceName: String = "",
        /** 反向代理的 HTTP Basic 凭据；两个都非空才生效。 */
        basicUser: String = "",
        basicPassword: String = "",
        /** 连接方式。TOKEN 时 [password] 位置放的是令牌，[token] 与之等价。 */
        mode: io.qwenpaw.node.data.CredentialMode = io.qwenpaw.node.data.CredentialMode.PASSWORD,
        token: String = "",
        /** 新增流程在表单里已确定的实例 id；null 表示由仓库生成。 */
        existingId: String? = null,
    ) {
        if (_state.value.connecting) return
        _state.update { it.copy(connecting = true, connectError = null) }
        val basicAuth = io.qwenpaw.node.data.remote.BasicAuth(
            basicUser.trim(),
            basicPassword,
        ).takeIf { basicUser.isNotBlank() && basicPassword.isNotBlank() }
        val resolvedName = InstanceDraft(
            addresses = addresses,
            instanceName = instanceName,
        ).resolvedName()
        val useToken = mode == io.qwenpaw.node.data.CredentialMode.TOKEN
        // connect 成功后会立刻写入实例列表，首次判断必须在这之前取值。
        val firstInstance = repository.instances.value.isEmpty()
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    if (useToken) {
                        repository.connectWithToken(
                            name = resolvedName,
                            addresses = addresses,
                            token = token.trim(),
                            agentId = agentId.ifBlank { "default" },
                            existingId = existingId,
                            basicAuth = basicAuth,
                        ).instance
                    } else {
                        repository.connect(
                            name = resolvedName,
                            addresses = addresses,
                            username = username.takeIf { it.isNotBlank() },
                            password = password.takeIf { it.isNotBlank() },
                            agentId = agentId.ifBlank { "default" },
                            existingId = existingId,
                            basicAuth = basicAuth,
                        )
                    }
                }
            }.onSuccess { config ->
                firstConnectInstanceId = config.id
                bind(config)
                _state.update {
                    it.copy(
                        connecting = false,
                        connected = true,
                        connectError = null,
                        serverLink = ServerLinkState.UNKNOWN,
                        appearancePromptPending = firstInstance && !it.appearanceOnboarded,
                    )
                }
                chatViewModel.refreshChats()
                refreshServerLink()
                onResult(true)
            }.onFailure { e ->
                val hint = io.qwenpaw.node.data.remote.ErrorText.ofWithHint(
                    e,
                    io.qwenpaw.node.data.InstanceRepository.usesHttps(
                        addresses.firstOrNull()?.url.orEmpty(),
                    ),
                )
                // 401 且成因是「token 失效」时补一句去处：光说「登录已失效」，
                // 用户在连接页上找不到任何可以「重新登录」的入口。
                // 令牌模式下那个入口根本不存在，文案要指向网页控制台。
                //
                // 失败原因不是 401（例如半开连接、DNS 抖动）时再向 `/auth/verify`
                // 问一次：token 真的被吊销了要引导重新登录，网络问题只需重试，
                // 两种情况混成同一句话，用户会反复重试一个永远不会成功的动作。
                val expired = e is io.qwenpaw.node.data.remote.ApiException &&
                    e.code == 401 &&
                    io.qwenpaw.node.data.remote.ErrorText.classify401(
                        e.detail ?: e.message,
                        e.wwwAuthenticate,
                        e.tokenSent,
                    ) == io.qwenpaw.node.data.remote.ErrorText.AuthFailure.TOKEN_EXPIRED
                val revoked = !expired && tokenStillValid() == false
                _state.update {
                    it.copy(
                        connecting = false,
                        connectError = when {
                            expired || revoked -> if (useToken) {
                                Texts.get(R.string.app_connect_error_token_hint, hint)
                            } else {
                                Texts.get(R.string.app_connect_error_logout_hint, hint)
                            }

                            else -> hint
                        },
                    )
                }
                onResult(false)
            }
        }
    }

    /**
     * 令牌模式下检测配套插件能否生成配对码。
     *
     * 判据是能力名 `pairing` 而不是版本号：客户端只认 `capabilities`，
     * 版本号只给界面显示。`Ready` 但缺这个能力即插件低于 0.4.3。
     * [BridgeStatus.Unknown]（401、连不上）不提示——那说明问不出来，
     * 说成「没有插件」会把用户引去装一个已经装好的东西。
     */
    fun notePairingCapability(status: io.qwenpaw.node.data.plugin.BridgeStatus) {
        val notice = when (status) {
            is io.qwenpaw.node.data.plugin.BridgeStatus.Absent ->
                PairingNotice(PairingNotice.Reason.NO_BRIDGE)

            is io.qwenpaw.node.data.plugin.BridgeStatus.Ready ->
                if (status.info.supports(io.qwenpaw.node.data.qr.PairQr.CAPABILITY)) {
                    null
                } else {
                    PairingNotice(
                        PairingNotice.Reason.BRIDGE_TOO_OLD,
                        status.info.pluginVersion,
                    )
                }

            io.qwenpaw.node.data.plugin.BridgeStatus.Unknown -> null
        }
        if (notice != null) _state.update { it.copy(pairingNotice = notice) }
    }

    fun dismissPairingNotice() {
        _state.update { it.copy(pairingNotice = null) }
    }

    /** 扫码/相册识别得到配对码后交给表单。 */
    fun applyScannedPair(pair: io.qwenpaw.node.data.qr.TokenPair) {
        _state.update { it.copy(scannedPair = pair) }
    }

    /** 表单已消费扫码结果。 */
    fun consumeScannedPair() {
        _state.update { it.copy(scannedPair = null) }
    }

    fun useSaved(instance: InstanceConfig) {
        if (blockInstanceSwitch(instance)) return
        _state.update {
            it.copy(
                connected = true,
                connectError = null,
                serverLink = ServerLinkState.UNKNOWN,
            )
        }
        val hasDirect = instance.addresses.any {
            it.type == io.qwenpaw.node.data.local.AddressType.DIRECT && it.url.isNotBlank()
        }
        if (hasDirect) {
            val boundUrl = repository.resolvedBaseUrl(instance)
            bind(instance)
            chatViewModel.refreshChats(restoreChatId = _lastChatId.value)
            probeAndRebind(boundUrl)
            refreshServerLink()
        } else {
            // 只含 SSH 条目的实例：先拉起隧道拿到本地 URL，再绑定连接。
            // 同步 bind 会拿到空地址，随后每条消息都失败。
            scope.launch {
                withContext(Dispatchers.IO) { probeActive() }
                bind(instance)
                chatViewModel.refreshChats(restoreChatId = _lastChatId.value)
                refreshServerLink()
            }
        }
    }

    fun switchTo(id: String) {
        val instance = instances.value.firstOrNull { it.id == id } ?: return
        if (blockInstanceSwitch(instance)) return
        repository.setActive(id)
        useSaved(instance)
    }

    /** 终端会话存在时切换服务器实例要用户先决定：去终端处理，或停掉全部会话。 */
    private fun blockInstanceSwitch(instance: InstanceConfig): Boolean {
        val active = repository.active() ?: return false
        if (active.id == instance.id) return false
        val terminal = terminalHolder ?: return false
        if (!terminal.hasSessions) return false
        _state.update { it.copy(pendingInstanceSwitch = instance) }
        return true
    }

    fun cancelInstanceSwitch() {
        _state.update { it.copy(pendingInstanceSwitch = null) }
    }

    fun confirmInstanceSwitch() {
        val target = _state.value.pendingInstanceSwitch ?: return
        _state.update { it.copy(pendingInstanceSwitch = null) }
        shutdownTerminalSessions()
        repository.setActive(target.id)
        useSaved(target)
    }

    fun remove(id: String) {
        repository.remove(id)
        chatViewModel.purgeLocalData(id)
        prefs.edit().remove(lastChatKey(id)).apply()
        val remainingActive = repository.active()?.id
        _lastChatId.value = remainingActive?.let { prefs.getString(lastChatKey(it), null) }
        appContext?.let { io.qwenpaw.node.ui.agents.AgentPresentationStore(it).removeInstance(id) }
        // 仓库已清掉这次的临时选择，界面这份镜像也要一起清，
        // 否则重新添加同 id 的实例时会显示一条早已不存在的「本次使用」。
        _state.update { it.copy(sessionPicks = it.sessionPicks - id) }
        if (repository.active() == null) {
            chatOutputMonitor?.clear()
            _state.update {
                it.copy(connected = false, serverLink = ServerLinkState.UNKNOWN)
            }
        }
    }

    /** 修改实例的地址或智能体，保存后如果改的是当前实例就重新绑定。 */
    fun editInstance(instance: InstanceConfig) {
        repository.update(instance)
        if (repository.activeId.value == instance.id) {
            bind(instance)
            chatViewModel.refreshChats()
            // bind 会停掉流与轮询；同一对话不会重新 openChat，必须主动重载一次当前对话。
            chatViewModel.refreshCurrent()
        }
    }

    /**
     * 编辑实例并更新登录凭据。
     *
     * 返回 null 表示已保存；非 null 是给界面显示的错误原因。
     * 需要重新登录时先验证成功再落盘，失败时本地配置保持不变。
     */
    suspend fun editInstanceWithCredentials(
        instance: InstanceConfig,
        draft: InstanceDraft,
    ): String? {
        val stored = StoredCredentials(
            username = instance.username,
            basicUser = instance.basicUser,
            basicPassword = instance.basicPassword,
            token = instance.token,
        )
        val storedMode = if (instance.usesTokenCredential) {
            CredentialMode.TOKEN
        } else {
            CredentialMode.PASSWORD
        }
        fun plan(authRequired: Boolean = true) = planCredentials(
            typedUsername = draft.username,
            typedPassword = draft.password,
            typedBasicUser = draft.basicUser,
            typedBasicPassword = draft.basicPassword,
            stored = stored,
            mode = draft.mode,
            storedToken = instance.token,
            typedToken = draft.token,
            storedMode = storedMode,
            authRequired = authRequired,
        )

        val base = instance.copy(
            name = draft.resolvedName(),
            addresses = draft.addresses,
            agentId = draft.agentId,
        )
        var credentialPlan = plan()
        if (credentialPlan is CredentialPlan.Invalid &&
            credentialPlan.messageRes in setOf(
                R.string.connect_cred_token_required,
                R.string.connect_cred_username_password_required,
            )
        ) {
            // 只有服务端明确未启用登录认证才放宽必填校验；探测失败仍按原规则提示。
            val typedBasicUser = draft.basicUser.trim()
            val basicAuth = typedBasicUser.takeIf { it.isNotBlank() }?.let { user ->
                draft.basicPassword.ifBlank { instance.basicPassword.orEmpty() }
                    .takeIf { it.isNotBlank() }
                    ?.let { password -> BasicAuth(user, password) }
            }
            val authRequired = withContext(Dispatchers.IO) {
                runCatching { repository.authRequiredOrNull(base, basicAuth) }.getOrNull()
            }
            if (authRequired == false) {
                credentialPlan = plan(authRequired = false)
            }
        }
        return when (credentialPlan) {
            is CredentialPlan.Invalid -> Texts.get(credentialPlan.messageRes)

            is CredentialPlan.UseExisting -> {
                editInstance(
                    base.copy(
                        basicUser = credentialPlan.basicUser,
                        basicPassword = credentialPlan.basicPassword,
                    ),
                )
                null
            }

            is CredentialPlan.Login -> {
                val basic = credentialPlan.basicUser?.let { BasicAuth(it, credentialPlan.basicPassword.orEmpty()) }
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        repository.loginAndUpdate(base, credentialPlan.username, credentialPlan.password, basic)
                    }
                }
                result.fold(
                    onSuccess = { login ->
                        editInstance(
                            login.instance.copy(
                                name = base.name,
                                addresses = base.addresses,
                                agentId = base.agentId,
                                basicUser = credentialPlan.basicUser,
                                basicPassword = credentialPlan.basicPassword,
                            ),
                        )
                        if (!login.authRequired) {
                            chatViewModel.notify(Texts.get(R.string.connect_cred_auth_not_required))
                        }
                        null
                    },
                    onFailure = { ErrorText.of(it) },
                )
            }

            is CredentialPlan.UseToken -> {
                val basic = credentialPlan.basicUser?.let { BasicAuth(it, credentialPlan.basicPassword.orEmpty()) }
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        repository.connectWithToken(
                            name = base.name,
                            addresses = base.addresses,
                            token = credentialPlan.token,
                            agentId = base.agentId,
                            existingId = base.id,
                            basicAuth = basic,
                        )
                    }
                }
                result.fold(
                    onSuccess = { connected ->
                        editInstance(
                            connected.instance.copy(
                                basicUser = credentialPlan.basicUser,
                                basicPassword = credentialPlan.basicPassword,
                            ),
                        )
                        if (connected.authDisabled) {
                            chatViewModel.notify(Texts.get(R.string.connect_token_auth_disabled))
                        }
                        null
                    },
                    onFailure = { ErrorText.of(it) },
                )
            }
        }
    }

    /**
     * 退出登录：吊销当前 token 并清掉本地凭据。
     *
     * 顺序是「先吊销再清本地」：反过来的话本地没有 token 就发不出吊销请求，
     * 服务端那份凭据会一直留着，等于「在手机上登出了，但这张票还能用」。
     *
     * 服务端未启用登录时吊销接口返回 403，按成功处理并给一句说明——本来就没有
     * 可吊销的东西，报错只会让用户以为操作失败。
     */
    fun logout(instanceId: String) {
        val instance = instances.value.firstOrNull { it.id == instanceId } ?: return
        val conn = repository.connection(instance)
        scope.launch {
            var note: String? = null
            if (conn != null && !instance.token.isNullOrBlank()) {
                val result = withContext(Dispatchers.IO) {
                    runCatching { api.revokeToken(conn, null) }
                }
                result.exceptionOrNull()?.let { e ->
                    note = if (e is io.qwenpaw.node.data.remote.ApiException && e.code == 403) {
                        Texts.get(R.string.app_auth_disabled_local_cleared)
                    } else {
                        // 网络失败不阻塞登出：本地凭据必须清掉，否则用户「退不出去」。
                        Texts.get(
                            R.string.app_revoke_failed,
                            io.qwenpaw.node.data.remote.ErrorText.of(e),
                        )
                    }
                }
            }
            repository.logout(instanceId)
            if (repository.activeId.value == instanceId) {
                chatOutputMonitor?.clear()
            }
            val updated = instances.value.firstOrNull { it.id == instanceId }
            if (updated != null && repository.activeId.value == instanceId) {
                bind(updated)
                _state.update { it.copy(connected = true, connectError = note) }
                chatViewModel.refreshChats()
            } else {
                _state.update { it.copy(connectError = note) }
            }
            // 登出是一项用户主动发起的状态变更，无论成败都要说一声，
            // 否则点完没有任何反应。通知通道沿用 ChatViewModel 的轻提示，
            // Nav 层已经在订阅它并转成 Toast。
            chatViewModel.notify(note ?: Texts.get(R.string.app_logged_out))
        }
    }

    /**
     * 修改账号用户名/密码。
     *
     * 服务端返回新 token，旧 token 立即失效。必须先落盘再提示成功：
     * 内存里继续用旧值、或写盘失败后进程被杀，都会把用户锁在实例外。
     */
    fun updateProfile(
        instanceId: String,
        currentPassword: String,
        newUsername: String?,
        newPassword: String?,
    ) {
        val instance = instances.value.firstOrNull { it.id == instanceId } ?: return
        val conn = repository.connection(instance) ?: return
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.updateProfile(conn, currentPassword, newUsername, newPassword)
                }
            }.onSuccess { issued ->
                repository.update(
                    instance.copy(
                        token = issued.token,
                        username = issued.username ?: instance.username,
                    ),
                )
                val updated = instances.value.firstOrNull { it.id == instanceId }
                if (updated != null && repository.activeId.value == instanceId) bind(updated)
                chatViewModel.notify(Texts.get(R.string.app_profile_updated))
            }.onFailure { e ->
                chatViewModel.notify(
                    if (e is io.qwenpaw.node.data.remote.ApiException && e.code == 403) {
                        Texts.get(R.string.app_profile_auth_disabled)
                    } else {
                        io.qwenpaw.node.data.remote.ErrorText.of(e)
                    },
                )
            }
        }
    }

    /**
     * 手动指定实例优先使用的地址，传 null 恢复自动。**写入配置并落盘**，长期有效。
     *
     * 无论指定哪条都要重新绑定：绑定时的连接地址取自 resolvedBaseUrl，
     * 不重绑会让图片加载、导出这些旁路继续用旧地址。
     */
    fun chooseAddress(instanceId: String, url: String?) {
        repository.chooseAddress(instanceId, url)
        val updated = instances.value.firstOrNull { it.id == instanceId } ?: return
        if (repository.activeId.value == instanceId) {
            bind(updated)
        }
    }

    /**
     * 指定**本次运行**使用的地址，不落盘，重启后回到自动。
     *
     * 与 [chooseAddress] 的区别只在这一句：那个写进配置，这个只写内存。
     * 用户需要一个「我现在就想走这条路，但别记住」的开关——比如临时接了另一条
     * 隧道，试完还要回去。
     */
    fun chooseSessionAddress(instanceId: String, url: String?) {
        repository.chooseSessionAddress(instanceId, url)
        // 同步进 state：仓库里的是普通 map，Compose 观察不到它的增删。
        // 只用 repository.sessionAddress() 读的话，用户点完「本次使用」界面不会变，
        // 看起来像没生效。
        val picked = repository.sessionAddress(instanceId)
        _state.update { s ->
            s.copy(
                sessionPicks = if (picked == null) {
                    s.sessionPicks - instanceId
                } else {
                    s.sessionPicks + (instanceId to picked)
                },
            )
        }
        val updated = instances.value.firstOrNull { it.id == instanceId } ?: return
        if (repository.activeId.value == instanceId) {
            bind(updated)
        }
    }

    /** 本次运行指定的地址；未指定为 null。 */
    fun sessionAddress(instanceId: String): String? = _state.value.sessionPicks[instanceId]

    /** 探测地址并列出可用智能体，不写入任何配置。按地址列表顺序回退。 */
    suspend fun loadAgents(
        hosts: List<String>,
        username: String,
        password: String,
        basicAuth: io.qwenpaw.node.data.remote.BasicAuth? = null,
    ): List<AgentDto> = withContext(Dispatchers.IO) {
        repository.probeAgents(
            hosts,
            username.ifBlank { null },
            password.ifBlank { null },
            basicAuth,
        ).filter { it.availableInChat }
    }

    /**
     * 轻量验证地址：只查版本，返回命中的地址与版本描述。
     *
     * [instanceId] 非空时会把命中的地址写进运行期缓存，避免「验证里看到回退成功、
     * 真正连接时又从头试一遍」。
     */
    suspend fun verifyHosts(
        hosts: List<String>,
        onAttempt: (io.qwenpaw.node.ui.settings.VerifyAttempt) -> Unit = {},
        instanceId: String? = null,
        /** 反向代理凭据；非空时验证的是「反代之后」的真实状态。 */
        basicAuth: io.qwenpaw.node.data.remote.BasicAuth? = null,
        /** 已保存实例的 token；带它才能读到配套插件版本。 */
        token: String? = null,
    ): io.qwenpaw.node.data.VerifyResult = withContext(Dispatchers.IO) {
        val result = repository.verify(hosts, { index, total, url ->
            onAttempt(io.qwenpaw.node.ui.settings.VerifyAttempt(index, total, url))
        }, instanceId, basicAuth, token)
        // 令牌模式点「验证连接」时顺带给出插件结论：真的能拿到令牌却拿不到配对码，
        // 用户才知道是插件问题，而不是自己令牌填错了。判据走 capabilities。
        if (!token.isNullOrBlank()) notePairingCapability(result.bridge)
        result
    }

    /** 用访问令牌读智能体列表（扫码登录的下一步）。 */
    suspend fun loadAgentsWithToken(
        hosts: List<String>,
        token: String,
        basicAuth: io.qwenpaw.node.data.remote.BasicAuth? = null,
    ): List<io.qwenpaw.node.data.model.AgentDto> = withContext(Dispatchers.IO) {
        repository.probeAgentsWithToken(hosts, token, basicAuth).filter { it.availableInChat }
    }

    /** 服务端是否要求登录。用于引导页第 2 步判断要不要填账号。 */
    suspend fun authRequired(address: String): Boolean = withContext(Dispatchers.IO) {
        repository.authRequired(address)
    }

    /** 试登录一次。返回 null 表示账号密码可用，否则是给界面显示的原因。 */
    suspend fun checkLogin(
        address: String,
        username: String,
        password: String,
        basicAuth: io.qwenpaw.node.data.remote.BasicAuth? = null,
    ): String? = withContext(Dispatchers.IO) {
        repository.checkLogin(address, username, password, basicAuth)
    }

    /** 试探一枚尚未保存的令牌；不写盘，供引导第 2 步即时校验。 */
    suspend fun checkToken(
        hosts: List<String>,
        token: String,
        basicAuth: io.qwenpaw.node.data.remote.BasicAuth? = null,
    ): io.qwenpaw.node.data.TokenCheck = withContext(Dispatchers.IO) {
        repository.checkToken(hosts, token, basicAuth)
    }

    /**
     * 当前实例的 token 是否仍有效。
     *
     * 用于区分「token 失效」与「网络不通」：连接失败时先调它，前者要重新输入密码，
     * 后者只需重试。返回 null 表示问不出来（没有实例、没有 token、或连不上）。
     */
    suspend fun tokenStillValid(): Boolean? {
        val instance = repository.active() ?: return null
        if (instance.token.isNullOrBlank()) return null
        val conn = repository.connection(instance) ?: return null
        return withContext(Dispatchers.IO) {
            runCatching { api.verifyToken(conn) }.getOrNull()
        }
    }

    /** 当前网络类型与 WiFi 名称，供地址编辑区提示。 */
    fun networkKind(): String = repository.networkKind()

    fun networkSsid(): String? = repository.networkSsid()

    /**
     * 用已保存实例的凭据重新拉取智能体列表。
     *
     * 实例编辑页切换智能体时用：实例可能带 token，直接复用比让用户重新输入密码方便。
     */
    suspend fun loadAgentsFor(instance: InstanceConfig): List<AgentDto> = withContext(Dispatchers.IO) {
        repository.agentsFor(instance).filter { it.availableInChat }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _state.update { it.copy(themeMode = mode) }
    }

    fun setAppLanguage(tag: String) {
        io.qwenpaw.node.ui.i18n.AppLocale.write(prefs, tag)
        _state.update { it.copy(appLanguage = tag) }
    }

    fun setUiScale(scale: Float) {
        val clamped = io.qwenpaw.node.ui.theme.FontScaling.ui(scale)
        prefs.edit().putFloat(KEY_UI_SCALE, clamped).apply()
        _state.update { it.copy(uiScale = clamped) }
    }

    fun setChatScale(scale: Float) {
        val clamped = io.qwenpaw.node.ui.theme.FontScaling.chat(scale)
        prefs.edit().putFloat(KEY_CHAT_SCALE, clamped).apply()
        _state.update { it.copy(chatScale = clamped) }
    }

    fun setPagePadding(dp: Int) {
        val clamped = io.qwenpaw.node.ui.theme.PagePadding.clamp(dp)
        prefs.edit().putInt(KEY_PAGE_PADDING, clamped).apply()
        _state.update { it.copy(pagePadding = clamped) }
    }

    fun setCardRadius(dp: Int) {
        val clamped = io.qwenpaw.node.ui.theme.CardRadius.clamp(dp)
        prefs.edit().putInt(KEY_CARD_RADIUS, clamped).apply()
        _state.update { it.copy(cardRadius = clamped) }
    }

    fun setAppearanceOnboarded(done: Boolean) {
        prefs.edit().putBoolean(KEY_APPEARANCE_ONBOARDED, done).apply()
        _state.update { it.copy(appearanceOnboarded = done, appearancePromptPending = false) }
    }

    fun setAppearancePromptPending(pending: Boolean) {
        _state.update { it.copy(appearancePromptPending = pending) }
    }

    fun setUseMiSans(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MISANS, enabled).apply()
        _state.update { it.copy(useMiSans = enabled) }
        if (enabled && _state.value.miSansSource == io.qwenpaw.node.font.MiSansSource.SYSTEM) {
            ensureSystemMiSansLoaded()
        }
    }

    fun setMiSansSource(source: io.qwenpaw.node.font.MiSansSource) {
        prefs.edit().putString(KEY_MISANS_SOURCE, source.name).apply()
        _state.update { it.copy(miSansSource = source) }
        if (source == io.qwenpaw.node.font.MiSansSource.SYSTEM) {
            ensureSystemMiSansLoaded()
        }
    }

    fun setCompactList(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_COMPACT, enabled).apply()
        _state.update { it.copy(compactList = enabled) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEEP_ON, enabled).apply()
        _state.update { it.copy(keepScreenOn = enabled) }
    }

    /** 锁定/解锁竖屏；Activity 的方向由 MainActivity 读取该状态后设置。 */
    fun setLockPortrait(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCK_PORTRAIT, enabled).apply()
        _state.update { it.copy(lockPortrait = enabled) }
    }

    /** 聊天页按需 WebView 开关；关闭后 Mermaid 显示源码并释放渲染器。 */
    fun setUseWebViewForChat(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CHAT_WEBVIEW, enabled).apply()
        _state.update { it.copy(useWebViewForChat = enabled) }
    }

    // ---------------- 更新检查 ----------------

    /**
     * 查一次 APK 新版本。
     *
     * [silent] 为 true 时只在「有新版本且该版本没被跳过」时弹窗，失败与「已是最新」
     * 都不出声；手动检查一定给出结论，用 [AppState.updateNotice] 交给界面以 Toast 呈现。
     *
     * 日期在请求之前落盘：请求失败也算「今天查过」，否则每次启动都会重试一遍，
     * 断网的用户会看到反复的请求。静默检查是否该跑由调用方按
     * [io.qwenpaw.node.data.update.shouldCheckDaily] 判断。
     */
    fun checkForUpdates(silent: Boolean) {
        if (updateJob?.isActive == true) return
        val today = io.qwenpaw.node.data.update.todayStamp(java.time.ZoneId.systemDefault())
        prefs.edit().putString(KEY_LAST_UPDATE_CHECK_DATE, today).apply()
        _state.update { it.copy(lastUpdateCheckDate = today) }
        updateJob = scope.launch {
            val current = io.qwenpaw.node.BuildConfig.VERSION_NAME
            val result = withContext(Dispatchers.IO) { updateChecker.check(current) }
            when (result) {
                io.qwenpaw.node.data.update.UpdateResult.UpToDate -> if (!silent) {
                    _state.update {
                        it.copy(updateNotice = Texts.get(R.string.update_notice_up_to_date))
                    }
                }

                is io.qwenpaw.node.data.update.UpdateResult.Available -> {
                    if (result.version == _state.value.skippedUpdateVersion) {
                        // 用户已明确跳过这一版：静默检查保持安静，手动检查说明跳过状态，
                        // 否则「检查更新」会看起来毫无反应。
                        if (!silent) {
                            _state.update {
                                it.copy(
                                    updateNotice = Texts.get(
                                        R.string.update_notice_skipped,
                                        result.version,
                                    ),
                                )
                            }
                        }
                        return@launch
                    }
                    _state.update {
                        it.copy(
                            updatePrompt = UpdatePrompt(
                                version = result.version,
                                url = result.url,
                                notes = result.notes,
                                currentVersion = current,
                            ),
                            updateNotice = null,
                        )
                    }
                }

                is io.qwenpaw.node.data.update.UpdateResult.Failed -> if (!silent) {
                    _state.update { it.copy(updateNotice = result.message) }
                }
            }
        }
    }

    /** 关掉更新对话框（稍后 / 返回键）。 */
    fun dismissUpdatePrompt() {
        _state.update { it.copy(updatePrompt = null) }
    }

    /** 跳过当前提示的版本：同一版本不再提示，出现更新的一版再提示。 */
    fun skipUpdateVersion() {
        val prompt = _state.value.updatePrompt ?: return
        prefs.edit().putString(KEY_SKIPPED_UPDATE_VERSION, prompt.version).apply()
        _state.update { it.copy(skippedUpdateVersion = prompt.version, updatePrompt = null) }
    }

    /** 手动检查的结论已经显示过。 */
    fun consumeUpdateNotice() {
        _state.update { it.copy(updateNotice = null) }
    }

    /** 开关每日自动检查；关闭的二次确认由设置页负责。 */
    fun setAutoUpdateCheck(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_UPDATE_CHECK, enabled).apply()
        _state.update { it.copy(autoUpdateCheck = enabled) }
    }

    /**
     * 最多每 6 小时问一次配套插件有没有新版本。
     *
     * 由进入对话列表或聊天页触发。冷却在请求之前落盘：网络不通时也不该每次切页都重试。
     * 是否提示以插件返回的 `notify_client` 与 `update_available` 为准——插件可能选择
     * 只在服务端提示，客户端不越过它的判断。
     */
    fun checkPluginUpdateIfDue() {
        val ready = _state.value.bridgeStatus as? io.qwenpaw.node.data.plugin.BridgeStatus.Ready
            ?: return
        if (!ready.info.supports(BRIDGE_UPDATE_CAPABILITY)) return
        if (_state.value.pluginUpdatePrompt != null) return
        val now = System.currentTimeMillis()
        if (!io.qwenpaw.node.data.update.isPluginUpdateCheckDue(
                prefs.getLong(KEY_PLUGIN_UPDATE_CHECK_AT, 0L),
                now,
            )
        ) {
            return
        }
        val instance = repository.active() ?: return
        val conn = repository.connection(instance) ?: return
        prefs.edit().putLong(KEY_PLUGIN_UPDATE_CHECK_AT, now).apply()
        scope.launch {
            val status = withContext(Dispatchers.IO) {
                // 404 表示插件没有这条端点，属正常情况；其余失败也不打扰用户。
                runCatching { api.bridgeUpdateStatus(conn) }.getOrNull()
            } ?: return@launch
            if (!status.updateAvailable || !status.notifyClient) return@launch
            val latest = status.latestVersion.trim()
            if (latest.isEmpty()) return@launch
            // 插件自己的判定优先，但仍要挡一次「与当前版本相同」的过期缓存。
            val newer = io.qwenpaw.node.data.update.UpdateChecker
                .compareVersions(ready.info.pluginVersion, latest) < 0
            if (!newer) return@launch
            if (latest == prefs.getString(KEY_PLUGIN_UPDATE_SKIPPED_VERSION, null)) return@launch
            val url = status.latestUrl.trim()
                .ifBlank { io.qwenpaw.node.BuildConfig.BRIDGE_REPO_URL + "/releases/latest" }
            _state.update {
                it.copy(
                    pluginUpdatePrompt = PluginUpdatePrompt(
                        version = latest,
                        url = url,
                        currentVersion = ready.info.pluginVersion,
                    ),
                )
            }
        }
    }

    /** 关掉插件更新对话框（已打开更新地址）。 */
    fun dismissPluginUpdatePrompt() {
        _state.update { it.copy(pluginUpdatePrompt = null) }
    }

    /** 稍后：重置冷却，不记住版本。 */
    fun snoozePluginUpdate() {
        prefs.edit().putLong(KEY_PLUGIN_UPDATE_CHECK_AT, System.currentTimeMillis()).apply()
        _state.update { it.copy(pluginUpdatePrompt = null) }
    }

    /** 跳过这个插件版本：同一版本不再提示。 */
    fun skipPluginUpdateVersion() {
        val prompt = _state.value.pluginUpdatePrompt ?: return
        prefs.edit()
            .putString(KEY_PLUGIN_UPDATE_SKIPPED_VERSION, prompt.version)
            .putLong(KEY_PLUGIN_UPDATE_CHECK_AT, System.currentTimeMillis())
            .apply()
        _state.update { it.copy(pluginUpdatePrompt = null) }
    }

    /**
     * 开关安全提示。
     *
     * 关闭后不再在启动时检查风险。二次确认由设置页负责——这里只管落盘，
     * 避免同一条确认逻辑在 ViewModel 与界面里各写一份。
     */
    fun setSecurityHintsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SECURITY_HINTS, enabled).apply()
        _state.update {
            it.copy(
                securityHintsEnabled = enabled,
                // 关掉的当下就把已弹出的提示收起来，否则它会悬在屏幕上
                // 与「已关闭提示」这个选择互相矛盾。
                securityNotice = if (enabled) it.securityNotice else null,
            )
        }
    }

    /** 用户读完启动时的安全提示。 */
    fun dismissSecurityNotice() {
        _state.update { it.copy(securityNotice = null) }
    }

    /**
     * 添加一条受信任的连接。返回是否添加成功。
     *
     * 输入按 [io.qwenpaw.node.data.normalizeTrustedHost] 归一化后入库，
     * 因此「粘贴整条地址」与「只填主机名」得到同一条记录；无法识别时返回 false，
     * 由界面给出提示，不写入任何配置。
     *
     * 当前弹窗若正是这个地址触发的，顺手关掉：用户刚表达「这台机器是我的」，
     * 再把同一条提示留在屏幕上只会显得设置没有生效。
     */
    fun addTrustedHost(raw: String): Boolean {
        val host = io.qwenpaw.node.data.normalizeTrustedHost(raw) ?: return false
        val next = _state.value.trustedHosts + host
        prefs.edit()
            .putStringSet(KEY_TRUSTED_HOSTS, next)
            .putStringSet(KEY_SSH_TRUSTED_HOSTS, next)
            .apply()
        _state.update { s ->
            s.copy(
                trustedHosts = next,
                sshTrustedHosts = next,
                securityNotice = s.securityNotice?.takeUnless {
                    io.qwenpaw.node.data.isTrustedHost(it.host, next)
                },
            )
        }
        return true
    }

    /** 移除一条受信任的连接。输入会先归一化，与添加时的存储形态一致。 */
    fun removeTrustedHost(host: String) {
        val target = io.qwenpaw.node.data.normalizeTrustedHost(host) ?: return
        val noticeNext = _state.value.trustedHosts - target
        val sshNext = _state.value.sshTrustedHosts - target
        prefs.edit()
            .putStringSet(KEY_TRUSTED_HOSTS, noticeNext)
            .putStringSet(KEY_SSH_TRUSTED_HOSTS, sshNext)
            .apply()
        _state.update { it.copy(trustedHosts = noticeNext, sshTrustedHosts = sshNext) }
    }

    /**
     * 新增一个受信任地址：同时豁免提示并允许下发 SSH 凭据。
     *
     * 只由受信任页的「确认该地址仅你可访问」流程调用；确认弹窗必须先把两个后果写清楚。
     */
    fun addTrustedHostForSsh(raw: String): Boolean {
        val host = io.qwenpaw.node.data.normalizeTrustedHost(raw) ?: return false
        val noticeNext = _state.value.trustedHosts + host
        val sshNext = _state.value.sshTrustedHosts + host
        prefs.edit()
            .putStringSet(KEY_TRUSTED_HOSTS, noticeNext)
            .putStringSet(KEY_SSH_TRUSTED_HOSTS, sshNext)
            .apply()
        _state.update { s ->
            s.copy(
                trustedHosts = noticeNext,
                sshTrustedHosts = sshNext,
                securityNotice = s.securityNotice?.takeUnless {
                    io.qwenpaw.node.data.isTrustedHost(it.host, noticeNext)
                },
            )
        }
        return true
    }

    /**
     * 把地址加入受信任集合。
     *
     * 0.7.5 起受信任地址视同私网：提示豁免与 SSH 凭据豁免共用同一个集合。
     * 旧版本的 `ssh_trusted_hosts` 仍在读取时并入，不做自动删除。
     */
    fun confirmSshTrust(raw: String): Boolean {
        val host = io.qwenpaw.node.data.normalizeTrustedHost(raw) ?: return false
        val next = _state.value.trustedHosts + host
        prefs.edit()
            .putStringSet(KEY_TRUSTED_HOSTS, next)
            .putStringSet(KEY_SSH_TRUSTED_HOSTS, next)
            .apply()
        _state.update { s ->
            s.copy(
                trustedHosts = next,
                sshTrustedHosts = next,
                securityNotice = s.securityNotice?.takeUnless {
                    io.qwenpaw.node.data.isTrustedHost(it.host, next)
                },
            )
        }
        return true
    }

    /** 该主机是否已确认允许经插件下发 SSH 凭据。 */
    fun isSshTrustedHost(host: String): Boolean =
        io.qwenpaw.node.data.isTrustedHost(host, _state.value.sshTrustedHosts)

    /** 该主机是否在受信任集合里。界面用它过滤地址安全提示。 */
    fun isTrustedHost(host: String): Boolean =
        io.qwenpaw.node.data.isTrustedHost(host, _state.value.trustedHosts)

    /**
     * 启动时检查一次当前地址的安全风险。
     *
     * 只查 `GET /api/auth/status`（公开路径，带反代凭据即可），不拉业务数据：
     * 这个检查不该因为某个业务接口失败而漏掉。
     *
     * 结果只在「开关开着 + 确有风险」时写入 state，且进程内只写一次——
     * 之后的重连、网络恢复都不再重复弹。
     */
    private fun checkSecurityNoticeOnce(instance: InstanceConfig, url: String) {
        if (!_state.value.securityHintsEnabled) return
        if (_state.value.securityNotice != null) return
        scope.launch {
            val needsLogin = withContext(Dispatchers.IO) {
                runCatching {
                    io.qwenpaw.node.data.InstanceRepository.loginRequired(
                        api.authStatus(url, instance.basicAuth),
                    )
                }.getOrNull()
            }
            // 查不到就当「不需要登录」，与其它四处的判定口径一致；
            // 但这里会因此倾向于提示，属于可接受的保守方向。
            val notice = io.qwenpaw.node.data.assessSecurity(
                url = url,
                loginRequired = needsLogin ?: false,
            )
            if (!notice.any) return@launch
            // 受信任的主机不再提示：用户已经确认过这台服务器属于自己。
            if (io.qwenpaw.node.data.isTrustedHost(notice.host, _state.value.trustedHosts)) {
                return@launch
            }
            if (!_state.value.securityHintsEnabled) return@launch
            _state.update { it.copy(securityNotice = notice) }
        }
    }

    /**
     * 探测配套插件。
     *
     * 时机：绑定连接后、以及用户回到前台时。前者覆盖「刚登录拿到 token」，
     * 后者覆盖「服务端热加载插件」——服务端不必重启，用户切出去再回来就能看到。
     *
     * 401 记为「待重探」而不是「未安装」，见 [io.qwenpaw.node.data.plugin.PluginProbe]。
     */
    private var bridgeProbeJob: kotlinx.coroutines.Job? = null

    fun refreshBridgeStatus() {
        val probe = pluginProbe ?: return
        val instance = repository.active() ?: return
        val conn = repository.connection(instance) ?: return
        if (bridgeProbeJob?.isActive == true) return
        bridgeProbeJob = scope.launch {
            val status = withContext(Dispatchers.IO) {
                probe.probe(instance.id, conn).also { result ->
                    if (result is io.qwenpaw.node.data.plugin.BridgeStatus.Ready) {
                        repository.updateServerVersion(instance.id, result.info.serverVersion)
                    }
                }
            }
            _state.update { it.copy(bridgeStatus = status) }
            restartBridgeEvents(status, conn)
            maybePromptBridgeGuide(instance)
        }
    }

    /**
     * 未装配套插件时的安装引导。
     *
     * 首次添加实例一定提示；之后冷启动只有 30% 概率，且每进程只掷一次。
     * 只对当前实例提示，多实例之间互不打扰。
     */
    private fun maybePromptBridgeGuide(instance: InstanceConfig) {
        val store = bridgeGuideStore ?: return
        if (instance.id != repository.activeId.value) return
        val first = firstConnectInstanceId == instance.id
        if (first) firstConnectInstanceId = null
        val trigger = when {
            first -> io.qwenpaw.node.data.plugin.BridgeGuideTrigger.FIRST_CONNECT
            !bridgeGuideLaunched -> io.qwenpaw.node.data.plugin.BridgeGuideTrigger.LAUNCH
            else -> return
        }
        if (trigger == io.qwenpaw.node.data.plugin.BridgeGuideTrigger.LAUNCH) {
            bridgeGuideLaunched = true
        }
        val decision = io.qwenpaw.node.data.plugin.bridgeGuideDecision(
            trigger = trigger,
            status = _state.value.bridgeStatus,
            cancelledCount = store.cancelledCount(instance.id),
            muted = store.muted(instance.id),
            random = kotlin.random.Random.nextDouble(),
        )
        if (decision is io.qwenpaw.node.data.plugin.BridgeGuideDecision.Show) {
            _state.update {
                it.copy(
                    bridgeGuide = BridgeGuidePrompt(
                        instanceId = instance.id,
                        instanceName = instance.serverDisplayName.ifBlank { instance.name },
                        askMute = decision.askMute,
                    ),
                )
            }
        }
    }

    /** 关闭安装引导；[mute] 为 true 时按实例永久不再提示。 */
    fun dismissBridgeGuide(mute: Boolean) {
        val prompt = _state.value.bridgeGuide ?: return
        if (mute) {
            bridgeGuideStore?.mute(prompt.instanceId)
        } else {
            bridgeGuideStore?.markCancelled(prompt.instanceId)
        }
        _state.update { it.copy(bridgeGuide = null) }
    }

    /** 用户选择去安装：不计入取消次数。 */
    fun clearBridgeGuide() {
        _state.update { it.copy(bridgeGuide = null) }
    }

    /**
     * 探测服务端语音转写是否可用。
     *
     * 时机与插件探测一致：绑定连接后、以及用户点麦克风时（`Unknown` 的情形）。
     * 只在绑定与手动重探时发请求，不做定时轮询——转写配置由服务端管理员改，
     * 不会在两次操作之间频繁变化。
     */
    fun refreshTranscribeStatus(onResult: ((io.qwenpaw.node.data.transcription.TranscriptionStatus) -> Unit)? = null) {
        val probe = transcriptionProbe ?: return
        val instance = repository.active() ?: return
        val conn = repository.connection(instance) ?: return
        scope.launch {
            val status = withContext(Dispatchers.IO) {
                probe.probe(instance.id, conn)
            }
            _state.update { it.copy(transcribeStatus = status) }
            onResult?.invoke(status)
        }
    }

    /**
     * 服务端插件可用且声明 `sse` 时建立事件流。
     *
     * 每次重探都先取消旧连接：插件版本可能变了（比如从 0.1.1 升到 0.1.2 才有
     * `sse`），旧连接的语义不一定还成立。
     */
    private fun restartBridgeEvents(
        status: io.qwenpaw.node.data.plugin.BridgeStatus,
        conn: Connection,
    ) {
        eventsJob?.cancel()
        eventsJob = null
        val info = (status as? io.qwenpaw.node.data.plugin.BridgeStatus.Ready)?.info ?: return
        if (!info.supports("sse")) return
        eventsJob = scope.launch {
            runCatching {
                api.bridgeEventStream(conn).collect { event ->
                    when (event) {
                        io.qwenpaw.node.data.plugin.BridgeEvent.Ready -> Unit
                        is io.qwenpaw.node.data.plugin.BridgeEvent.Unread -> {
                            val previous = lastUnreadCount
                            lastUnreadCount = event.unreadCount
                            inbox.applyUnreadCount(event.unreadCount)
                            // 只在未读增加、App 不在前台、且用户开启提醒时发通知。
                            // 首次事件只建立基线，避免一启动就弹一条旧未读。
                            if (previous != null && event.unreadCount > previous &&
                                io.qwenpaw.node.ui.AppVisibility.visibleCount == 0 &&
                                prefs.getBoolean(KEY_NOTIFY_INBOX, false)
                            ) {
                                appContext?.let {
                                    io.qwenpaw.node.notify.ChatNotifier.notifyInbox(
                                        it,
                                        event.unreadCount,
                                    )
                                }
                            }
                        }
                        // 待审批数由对话页的 `push-messages` 轮询负责，那里还要拿
                        // 审批内容本身；这里只更新角标没有意义。
                        is io.qwenpaw.node.data.plugin.BridgeEvent.PendingApproval -> Unit
                    }
                }
            }.onFailure { failure ->
                // 主动取消（切实例、关开关）不是故障，不写日志。
                if (failure is kotlinx.coroutines.CancellationException) return@onFailure
                // 长连接断了就回到「进入页面时刷新」，不自动重连：反复重连只会在
                // 服务端不可用时刷满日志，而用户能感知的差异只有角标延迟。
                io.qwenpaw.node.log.RunLog.e(
                    io.qwenpaw.node.log.LogKind.NETWORK,
                    "BridgeEvents",
                    failure,
                    Texts.get(R.string.app_log_events_fallback),
                )
            }
        }
    }

    fun setVoiceEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VOICE, enabled).apply()
        _state.update { it.copy(voiceEnabled = enabled) }
    }

    /**
     * 今天是否还需要弹归档确认框。
     *
     * 按自然日判断：用户勾「今日不再提示」后当天不再弹，跨天自动恢复。
     * 存日期字符串而不是布尔值，避免需要额外的定时重置。
     */
    fun shouldShowArchiveTip(): Boolean =
        ArchiveTip.shouldShow(prefs.getString(KEY_ARCHIVE_TIP_DATE, null))

    /** 勾选「今日不再提示」后调用。 */
    fun suppressArchiveTipToday() {
        prefs.edit().putString(KEY_ARCHIVE_TIP_DATE, java.time.LocalDate.now().toString()).apply()
    }

    fun setVoiceTrigger(trigger: VoiceTrigger) {
        prefs.edit().putString(KEY_VOICE_TRIGGER, trigger.name).apply()
        _state.update { it.copy(voiceTrigger = trigger) }
    }

    /**
     * 切换转写来源。
     *
     * 没有端上引擎的包忽略 [VoiceSource.LOCAL]：界面本就不该给出这个选项，
     * 这里再挡一次，防止旧偏好或误操作把状态改成用不了的来源。
     */
    fun setVoiceSource(source: VoiceSource) {
        if (source == VoiceSource.LOCAL && !localAsr.available) return
        prefs.edit().putString(KEY_VOICE_SOURCE, source.name).apply()
        _state.update { it.copy(voiceSource = source) }
    }

    fun setVoiceAutoStop(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VOICE_AUTO_STOP, enabled).apply()
        _state.update { it.copy(voiceAutoStop = enabled) }
    }

    fun setAssistantCollapse(mode: io.qwenpaw.node.ui.chat.AssistantCollapse) {
        prefs.edit().putString(KEY_ASSISTANT_COLLAPSE, mode.name).apply()
        _state.update { it.copy(assistantCollapse = mode) }
    }

    // ---------------- 运行日志 ----------------

    /**
     * 开关运行日志。
     *
     * 打开时清空缓冲：让每次开启都从干净状态开始，避免把上一次的残留
     * 当成这次问题的现场。关闭只停止写入，已有条目保留以便导出。
     */
    fun setLogEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOG_ENABLED, enabled).apply()
        if (enabled) {
            io.qwenpaw.node.log.RunLog.setKinds(_state.value.logKinds)
            io.qwenpaw.node.log.RunLog.enable(clear = true)
        } else {
            io.qwenpaw.node.log.RunLog.disable()
        }
        _state.update { it.copy(logEnabled = enabled) }
    }

    /** 切换某个类别的开关。至少保留一个类别，全关等于变相关闭日志。 */
    fun toggleLogKind(kind: io.qwenpaw.node.log.LogKind) {
        val current = _state.value.logKinds
        val next = if (kind in current) current - kind else current + kind
        prefs.edit()
            .putStringSet(KEY_LOG_KINDS, next.map { it.name }.toSet())
            .apply()
        io.qwenpaw.node.log.RunLog.setKinds(next)
        _state.update { it.copy(logKinds = next) }
    }

    fun clearLog() {
        io.qwenpaw.node.log.RunLog.clear()
    }

    fun exportLog(): String = io.qwenpaw.node.log.RunLog.export()

    /** 把外部日志文本载入日志页查看。只读展示，不并入本次缓冲。 */
    fun importLog(text: String) {
        val entries = io.qwenpaw.node.log.LogImporter.parse(text)
        io.qwenpaw.node.log.RunLog.replaceWith(entries)
    }

    fun setShowMessageStats(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_STATS, enabled).apply()
        _state.update { it.copy(showMessageStats = enabled) }
    }

    fun setToolDisplay(display: io.qwenpaw.node.ui.chat.ToolDisplay) {
        prefs.edit().putString(KEY_TOOL_DISPLAY, display.name).apply()
        _state.update { it.copy(toolDisplay = display) }
    }

    fun setShowReasoning(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_REASONING, enabled).apply()
        _state.update { it.copy(showReasoning = enabled) }
    }

    fun setNotifyApproval(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_APPROVAL, enabled).apply()
        _state.update { it.copy(notifyApproval = enabled) }
    }

    fun setNotifyReplyDone(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_REPLY_DONE, enabled).apply()
        _state.update { it.copy(notifyReplyDone = enabled) }
    }

    fun setNotifyInbox(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_INBOX, enabled).apply()
        _state.update { it.copy(notifyInbox = enabled) }
    }

    /** 改显示名。空白输入回落到默认值，避免消息头部出现空行。 */
    fun setUserName(name: String) {
        val trimmed = name.trim()
        val value = trimmed.ifBlank { DEFAULT_USER_NAME }
        prefs.edit().putString(KEY_USER_NAME, value).apply()
        _state.update { it.copy(userName = value) }
    }

    /** 开关服务端头像。关掉只是不显示，不删本地缓存——再打开时不必重新下载。 */
    fun setUseServerAvatar(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SERVER_AVATAR, enabled).apply()
        _state.update { it.copy(useServerAvatar = enabled) }
        // 之前关着时跳过了下载，打开后要补一次；没有缓存的话界面会一直是首字。
        if (enabled) refreshServerAvatar()
    }

    /** 切换消息底部操作行样式。 */
    fun setActionStyle(style: io.qwenpaw.node.ui.chat.ActionStyle) {
        prefs.edit().putString(KEY_ACTION_STYLE, style.name).apply()
        _state.update { it.copy(actionStyle = style) }
    }

    /** 开关用户消息的 Markdown / LaTeX 渲染。 */
    fun setRenderUserMarkdown(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_RENDER_USER_MD, enabled).apply()
        _state.update { it.copy(renderUserMarkdown = enabled) }
    }

    /** 开关智能体消息的 Markdown / LaTeX 渲染。 */
    fun setRenderAssistantMarkdown(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_RENDER_ASSISTANT_MD, enabled).apply()
        _state.update { it.copy(renderAssistantMarkdown = enabled) }
    }

    /** 切换会话列表分组方式。单击循环切换，与网页版一致。 */
    fun setGroupMode(mode: io.qwenpaw.node.ui.chat.GroupMode) {
        prefs.edit().putString(KEY_GROUP_MODE, mode.name).apply()
        _state.update { it.copy(groupMode = mode) }
    }

    /**
     * 折叠或展开一个分区。
     *
     * 折叠状态按分区 key 存盘：key 由分组方式决定（`today`、`g:abc`、`ungrouped`…），
     * 因此切换分组方式不会互相覆盖，切回来时之前的折叠状态还在。
     */
    fun setGroupCollapsed(key: String, collapsed: Boolean) {
        val current = _state.value.collapsedGroups
        val next = if (collapsed) current + key else current - key
        prefs.edit().putStringSet(KEY_COLLAPSED_GROUPS, next).apply()
        _state.update { it.copy(collapsedGroups = next) }
    }

    /** 读折叠集合。首次启动没有记录，返回空集即全部展开。 */
    private fun readCollapsedGroups(): Set<String> =
        prefs.getStringSet(KEY_COLLAPSED_GROUPS, null)?.toSet().orEmpty()

    /**
     * 读受信任的主机集合。
     *
     * 逐项归一化并丢弃无法识别的项：旧版本或手工改过的配置里可能残留整条地址，
     * 留着不归一化的值会让匹配时好时坏。首次启动没有记录，返回空集，
     * 提示行为与未引入该功能时完全一致。
     */
    /**
     * 读取受信任集合。两个历史键取并集：0.7.5 起「受信任地址」视同私网，
     * 提示豁免与 SSH 凭据豁免不再分级。
     */
    private fun readTrustedHosts(): Set<String> =
        (prefs.getStringSet(KEY_TRUSTED_HOSTS, null).orEmpty() +
            prefs.getStringSet(KEY_SSH_TRUSTED_HOSTS, null).orEmpty())
            .mapNotNull { io.qwenpaw.node.data.normalizeTrustedHost(it) }
            .toSet()

    private fun readSshTrustedHosts(): Set<String> = readTrustedHosts()

    /** 从 prefs 读类别集合。缺失或全部无效时回退为全部类别。 */
    private fun readLogKinds(): Set<io.qwenpaw.node.log.LogKind> {
        val raw = prefs.getStringSet(KEY_LOG_KINDS, null) ?: return io.qwenpaw.node.log.LogKind.entries.toSet()
        val parsed = raw.mapNotNull { name ->
            runCatching { io.qwenpaw.node.log.LogKind.valueOf(name) }.getOrNull()
        }.toSet()
        return parsed.ifEmpty { io.qwenpaw.node.log.LogKind.entries.toSet() }
    }

    fun chat(): ChatViewModel = chatViewModel

    // ---------------- 收件箱 ----------------

    // 用显式可空字段而不是 `by lazy`/普通 val：`init` 里就会调 `bind`，
    // 那时这些属性（以及 lazy 的委托字段）都还没完成初始化。
    private var inboxHolder: io.qwenpaw.node.ui.inbox.InboxViewModel? = null

    /** 收件箱。连接在调用时现取，可能在切换实例之后才第一次被访问。 */
    val inbox: io.qwenpaw.node.ui.inbox.InboxViewModel
        get() = inboxHolder ?: io.qwenpaw.node.ui.inbox.InboxViewModel(
            api = api,
            connection = ::activeConnection,
            // 智能体筛选的选项。失败时 InboxViewModel 会静默退化为「全部智能体」，不阻塞列表。
            loadAgents = {
                repository.active()?.let { repository.agentsFor(it) } ?: emptyList()
            },
        ).also { inboxHolder = it; own(it) }

    /** 工具、环境变量与后台策略共用同一个连接来源。 */
    private var configHolder: io.qwenpaw.node.ui.settings.SettingsConfigViewModel? = null

    val settingsConfig: io.qwenpaw.node.ui.settings.SettingsConfigViewModel
        get() = configHolder ?: io.qwenpaw.node.ui.settings.SettingsConfigViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { configHolder = it; own(it) }

    /** 智能体管理。列表属于整个服务端，不随当前智能体变化。 */
    private var agentsHolder: io.qwenpaw.node.ui.agents.AgentsViewModel? = null

    val agents: io.qwenpaw.node.ui.agents.AgentsViewModel
        get() = agentsHolder ?: io.qwenpaw.node.ui.agents.AgentsViewModel(
            api = api,
            connection = ::activeConnection,
            onAgentDeleted = ::handleAgentDeleted,
            onUseAgent = ::useAgentForActiveInstance,
        ).also { agentsHolder = it; own(it) }

    /**
     * 删除智能体后的本地回退。
     *
     * 被删的智能体可能正被某个实例使用；不回退的话实例会一直指向一个不存在的 id，
     * 重连时才以「智能体不存在」的形式暴露，排查成本很高。
     */
    private fun handleAgentDeleted(deletedId: String) {
        instances.value.forEach { instance ->
            val fallback = io.qwenpaw.node.ui.agents.fallbackAgentId(instance.agentId, deletedId)
            if (fallback != instance.agentId) {
                editInstance(instance.copy(agentId = fallback))
            }
        }
        agentsHolder?.setCurrentAgent(instances.value.firstOrNull {
            it.id == repository.activeId.value
        }?.agentId)
    }

    /** 把当前实例切换到指定智能体。 */
    private fun useAgentForActiveInstance(agentId: String) {
        val active = repository.active() ?: return
        editInstance(active.copy(agentId = agentId))
        agentsHolder?.setCurrentAgent(agentId)
    }

    /** ACP 与 Harness 运行时配置。 */
    private var runtimeHolder: io.qwenpaw.node.ui.settings.RuntimeConfigViewModel? = null

    val runtime: io.qwenpaw.node.ui.settings.RuntimeConfigViewModel
        get() = runtimeHolder ?: io.qwenpaw.node.ui.settings.RuntimeConfigViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { runtimeHolder = it; own(it) }

    /** 扩展页唯一实例：服务端应用、插件与技能共用。 */
    private var extensionsHolder: io.qwenpaw.node.ui.extensions.ExtensionsViewModel? = null

    val extensions: io.qwenpaw.node.ui.extensions.ExtensionsViewModel
        get() = extensionsHolder ?: io.qwenpaw.node.ui.extensions.ExtensionsViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { extensionsHolder = it; own(it) }

    val appCenter: io.qwenpaw.node.ui.apps.AppCenterViewModel
        get() = extensions.apps

    /** 当前实例的根地址，用于打开 Web 控制台或 PawApp 页面。 */
    fun activeBaseUrl(): String? =
        repository.active()?.let { repository.resolvedBaseUrl(it) }

    fun activeToken(): String? = repository.active()?.token

    fun activeAgentId(): String =
        repository.active()?.agentId?.takeIf { it.isNotBlank() } ?: "default"

    fun activeBasicAuth(): io.qwenpaw.node.data.remote.BasicAuth? = repository.active()?.basicAuth

    /** 当前实际使用的地址条目；首页据此显示别名与类型标签。 */
    fun activeAddressEntry(): io.qwenpaw.node.data.local.AddressEntry? =
        repository.activeEntry()

    /** 频道列表与扫码授权。 */
    private var channelHolder: io.qwenpaw.node.ui.channels.ChannelViewModel? = null

    val channels: io.qwenpaw.node.ui.channels.ChannelViewModel
        get() = channelHolder ?: io.qwenpaw.node.ui.channels.ChannelViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { channelHolder = it; own(it) }

    /** 单频道配置。按频道键区分，换绑时清空。 */
    private var channelConfigHolder: io.qwenpaw.node.ui.channels.ChannelConfigViewModel? = null

    val channelConfig: io.qwenpaw.node.ui.channels.ChannelConfigViewModel
        get() = channelConfigHolder ?: io.qwenpaw.node.ui.channels.ChannelConfigViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { channelConfigHolder = it; own(it) }

    /** 本地模型：运行时状态、清单与下载进度。 */
    private var localModelsHolder: io.qwenpaw.node.ui.localmodels.LocalModelsViewModel? = null

    val localModels: io.qwenpaw.node.ui.localmodels.LocalModelsViewModel
        get() = localModelsHolder ?: io.qwenpaw.node.ui.localmodels.LocalModelsViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { localModelsHolder = it; own(it) }

    /** 浏览器控制链路诊断。 */
    private var browserDiagnosticsHolder: io.qwenpaw.node.ui.browser.BrowserDiagnosticsViewModel? = null

    val browserDiagnostics: io.qwenpaw.node.ui.browser.BrowserDiagnosticsViewModel
        get() = browserDiagnosticsHolder ?: io.qwenpaw.node.ui.browser.BrowserDiagnosticsViewModel(
            api = api,
            connection = ::activeConnection,
            trustedHosts = { _state.value.trustedHosts },
        ).also { browserDiagnosticsHolder = it; own(it) }

    /** 单个插件的配置、启停与卸载。 */
    private var pluginManageHolder: io.qwenpaw.node.ui.plugins.PluginManageViewModel? = null

    val pluginManage: io.qwenpaw.node.ui.plugins.PluginManageViewModel
        get() = pluginManageHolder ?: io.qwenpaw.node.ui.plugins.PluginManageViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { pluginManageHolder = it; own(it) }

    /** 插件依赖升级。 */
    private var dependencyUpgradeHolder: io.qwenpaw.node.ui.plugins.DependencyUpgradeViewModel? = null

    val dependencyUpgrade: io.qwenpaw.node.ui.plugins.DependencyUpgradeViewModel
        get() = dependencyUpgradeHolder ?: io.qwenpaw.node.ui.plugins.DependencyUpgradeViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { dependencyUpgradeHolder = it; own(it) }

    /** 免鉴权地址名单。 */
    private var allowNoAuthHostsHolder: io.qwenpaw.node.ui.settings.AllowNoAuthHostsViewModel? = null

    val allowNoAuthHosts: io.qwenpaw.node.ui.settings.AllowNoAuthHostsViewModel
        get() = allowNoAuthHostsHolder ?: io.qwenpaw.node.ui.settings.AllowNoAuthHostsViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { allowNoAuthHostsHolder = it; own(it) }

    /** 从其他客户端导入。 */
    /** 新建智能体页的草稿与技能池；Activity 重建后仍保留。 */
    private var agentCreateHolder: io.qwenpaw.node.ui.agents.AgentCreateViewModel? = null

    val agentCreate: io.qwenpaw.node.ui.agents.AgentCreateViewModel
        get() = agentCreateHolder ?: io.qwenpaw.node.ui.agents.AgentCreateViewModel(
            openSkills = {
                val conn = activeConnection() ?: error("Agent create: not connected")
                api.poolSkills(conn)
            },
            openBackends = {
                val conn = activeConnection() ?: error("Agent create: not connected")
                api.agentsBackends(conn)
            },
            openAgentRaw = { agentId ->
                val conn = activeConnection() ?: error("Agent edit: not connected")
                api.agentRaw(conn, agentId)
            },
        ).also { agentCreateHolder = it; own(it) }

    private var portabilityHolder: io.qwenpaw.node.ui.agents.PortabilityViewModel? = null

    val portability: io.qwenpaw.node.ui.agents.PortabilityViewModel
        get() = portabilityHolder ?: io.qwenpaw.node.ui.agents.PortabilityViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { portabilityHolder = it; own(it) }

    /** 定时任务。任务归属当前智能体，切换实例或智能体时一并清空。 */
    private var cronHolder: io.qwenpaw.node.ui.settings.CronViewModel? = null

    val cron: io.qwenpaw.node.ui.settings.CronViewModel
        get() = cronHolder ?: io.qwenpaw.node.ui.settings.CronViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { cronHolder = it; own(it) }

    /** 调试：服务端后端日志查看器。 */
    private var debugHolder: io.qwenpaw.node.ui.console.DebugViewModel? = null

    val debug: io.qwenpaw.node.ui.console.DebugViewModel
        get() = debugHolder ?: io.qwenpaw.node.ui.console.DebugViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { debugHolder = it; own(it) }

    /** 心跳同样归属当前智能体，独立页面维护自己的加载与保存状态。 */
    private var heartbeatHolder: io.qwenpaw.node.ui.settings.HeartbeatViewModel? = null

    val heartbeat: io.qwenpaw.node.ui.settings.HeartbeatViewModel
        get() = heartbeatHolder ?: io.qwenpaw.node.ui.settings.HeartbeatViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { heartbeatHolder = it; own(it) }

    /** 工作区文件浏览与下载。连接在调用时现取，切换实例后重新绑定。 */
    private var workspaceHolder: io.qwenpaw.node.ui.workspace.WorkspaceViewModel? = null

    val workspace: io.qwenpaw.node.ui.workspace.WorkspaceViewModel
        get() = workspaceHolder ?: io.qwenpaw.node.ui.workspace.WorkspaceViewModel(
            api = api,
            connection = ::activeConnection,
            downloadClient = downloadClient
                ?: io.qwenpaw.node.data.remote.DownloadClient(
                    io.qwenpaw.node.data.remote.QwenPawApi.defaultClient(),
                ),
            network = network,
        ).also { workspaceHolder = it; own(it) }

    /** 终端。分组按实例 + 智能体持久化；页面离开停轮询，不删服务端终端。 */
    private var terminalHolder: io.qwenpaw.node.ui.terminal.TerminalViewModel? = null

    val terminal: io.qwenpaw.node.ui.terminal.TerminalViewModel
        get() = terminalHost?.also {
            it.bind(
                connection = ::activeConnection,
                appState = { _state.value },
                instanceId = { repository.active()?.id },
            )
        } ?: terminalHolder ?: io.qwenpaw.node.ui.terminal.TerminalViewModel(
            api = api,
            connection = ::activeConnection,
            appState = { _state.value },
            instanceId = { repository.active()?.id },
            store = io.qwenpaw.node.data.terminal.TerminalStore(
                requireNotNull(appContext) { "terminal requires appContext" },
            ),
            hostKeys = io.qwenpaw.node.data.terminal.SshHostKeys(
                requireNotNull(appContext) { "terminal requires appContext" },
            ),
            profileStore = io.qwenpaw.node.data.terminal.SshProfileStore(
                requireNotNull(appContext) { "terminal requires appContext" },
            ),
            keyStore = io.qwenpaw.node.data.terminal.SshKeyStore(
                requireNotNull(appContext) { "terminal requires appContext" },
            ),
            vpnActive = {
                network?.current?.value?.kind ==
                    io.qwenpaw.node.data.NetworkMonitor.Snapshot.KIND_VPN
            },
            scope = scope,
            onSessionCountChanged = { count ->
                appContext?.let {
                    io.qwenpaw.node.notify.TerminalSessionNotifier.update(it, count)
                }
            },
        ).also {
            terminalHolder = it
            own(it)
            io.qwenpaw.node.notify.TerminalSessionNotifier.stopAll = { it.shutdown() }
        }

    /** Git 提交链路。首次说明的确认状态与终端共用 TerminalStore。 */
    private var gitHolder: io.qwenpaw.node.ui.git.GitViewModel? = null

    val git: io.qwenpaw.node.ui.git.GitViewModel
        get() = gitHolder ?: io.qwenpaw.node.ui.git.GitViewModel(
            api = api,
            connection = ::activeConnection,
            instanceId = { repository.active()?.id },
            store = io.qwenpaw.node.data.terminal.TerminalStore(
                requireNotNull(appContext) { "git requires appContext" },
            ),
        ).also { gitHolder = it; own(it) }

    /** 备份归档。按实例区分，与当前智能体无关。 */
    private var backupHolder: io.qwenpaw.node.ui.backup.BackupViewModel? = null

    val backup: io.qwenpaw.node.ui.backup.BackupViewModel
        get() = backupHolder ?: io.qwenpaw.node.ui.backup.BackupViewModel(
            api = api,
            connection = ::activeConnection,
            downloadClient = downloadClient
                ?: io.qwenpaw.node.data.remote.DownloadClient(
                    io.qwenpaw.node.data.remote.QwenPawApi.defaultClient(),
                ),
        ).also { backupHolder = it; own(it) }

    /** 工作区检查点。端点按智能体隔离，切换实例或智能体时必须清空。 */
    private var checkpointHolder: io.qwenpaw.node.ui.checkpoint.CheckpointViewModel? = null

    val checkpoint: io.qwenpaw.node.ui.checkpoint.CheckpointViewModel
        get() = checkpointHolder ?: io.qwenpaw.node.ui.checkpoint.CheckpointViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { checkpointHolder = it; own(it) }

    private fun activeConnection(): io.qwenpaw.node.data.remote.Connection? =
        repository.active()?.let { instance ->
            io.qwenpaw.node.data.remote.Connection(
                repository.resolvedBaseUrl(instance),
                instance.token,
                instance.agentId,
                instance.basicAuth,
            )
        }

    // ---------------- 用量统计 ----------------

    /** 用量统计。统计口径按实例与智能体区分，换绑时清空。 */
    private var usageHolder: io.qwenpaw.node.ui.stats.UsageViewModel? = null

    val usage: io.qwenpaw.node.ui.stats.UsageViewModel
        get() = usageHolder ?: io.qwenpaw.node.ui.stats.UsageViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { usageHolder = it; own(it) }

    /** 模型与提供商。默认模型按智能体区分，换绑时清空。 */
    private var modelsHolder: io.qwenpaw.node.ui.settings.ModelsViewModel? = null

    val models: io.qwenpaw.node.ui.settings.ModelsViewModel
        get() = modelsHolder ?: io.qwenpaw.node.ui.settings.ModelsViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { modelsHolder = it; own(it) }

    /** 供应商详情与模型/模型池/OAuth 管理。 */
    private var modelsAdminHolder: io.qwenpaw.node.ui.settings.ModelsAdminViewModel? = null

    val modelsAdmin: io.qwenpaw.node.ui.settings.ModelsAdminViewModel
        get() = modelsAdminHolder ?: io.qwenpaw.node.ui.settings.ModelsAdminViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { modelsAdminHolder = it; own(it) }

    /** 添加自定义提供商。 */
    private var providerAddHolder: io.qwenpaw.node.ui.settings.ProviderAddViewModel? = null

    val providerAdd: io.qwenpaw.node.ui.settings.ProviderAddViewModel
        get() = providerAddHolder ?: io.qwenpaw.node.ui.settings.ProviderAddViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { providerAddHolder = it; own(it) }

    /** 全局与当前智能体的默认模型。 */
    private var modelDefaultsHolder: io.qwenpaw.node.ui.settings.ModelDefaultsViewModel? = null

    val modelDefaults: io.qwenpaw.node.ui.settings.ModelDefaultsViewModel
        get() = modelDefaultsHolder ?: io.qwenpaw.node.ui.settings.ModelDefaultsViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { modelDefaultsHolder = it; own(it) }

    /** 技能。技能归属当前智能体，切换实例或智能体时清空。 */
    private var skillsHolder: io.qwenpaw.node.ui.skills.SkillsViewModel? = null

    val skills: io.qwenpaw.node.ui.skills.SkillsViewModel
        get() = skillsHolder ?: io.qwenpaw.node.ui.skills.SkillsViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { skillsHolder = it; own(it) }

    /** 工作区技能的配置表单。 */
    private var skillConfigHolder: io.qwenpaw.node.ui.skills.SkillConfigViewModel? = null

    val skillConfig: io.qwenpaw.node.ui.skills.SkillConfigViewModel
        get() = skillConfigHolder ?: io.qwenpaw.node.ui.skills.SkillConfigViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { skillConfigHolder = it; own(it) }

    /** 技能池管理与自动化。 */
    private var skillPoolHolder: io.qwenpaw.node.ui.skills.SkillPoolViewModel? = null

    val skillPool: io.qwenpaw.node.ui.skills.SkillPoolViewModel
        get() = skillPoolHolder ?: io.qwenpaw.node.ui.skills.SkillPoolViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { skillPoolHolder = it; own(it) }

    /** MCP。客户端卡片按智能体区分，切换时清空。 */
    private var mcpHolder: io.qwenpaw.node.ui.mcp.McpViewModel? = null

    val mcp: io.qwenpaw.node.ui.mcp.McpViewModel
        get() = mcpHolder ?: io.qwenpaw.node.ui.mcp.McpViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { mcpHolder = it; own(it) }

    /** 访问控制。聊天渠道按智能体隔离，邮件跨智能体聚合，仍随绑定清空。 */
    private var aclHolder: io.qwenpaw.node.ui.acl.AclViewModel? = null

    val acl: io.qwenpaw.node.ui.acl.AclViewModel
        get() = aclHolder ?: io.qwenpaw.node.ui.acl.AclViewModel(
            api = api,
            connection = ::activeConnection,
        ).also { aclHolder = it; own(it) }

    /** 扩展市场。市场数据与智能体无关，但换实例后来源配置可能不同，仍然清空。 */
    val market: io.qwenpaw.node.ui.market.MarketViewModel
        get() = extensions.market

    private fun bind(instance: InstanceConfig) {
        migrateLegacyLastChat(instance.id)
        _lastChatId.value = prefs.getString(lastChatKey(instance.id), null)
        // 用仓库解析出的地址：本次运行已探明能连通的优先，否则用列表第一个。
        val url = repository.resolvedBaseUrl(instance)
        repository.reconcileTunnel(instance.id, url)
        val conn = Connection(url, instance.token, instance.agentId, instance.basicAuth)
        chatOutputMonitor?.setConnection(instance.id, instance.agentId, conn)
        // 顶栏要显示「已通过「EasyTier」连接至 QwenPaw」：优先用该地址的别名，
        // 没有别名时退回地址本身。不再用实例名——那样反而看不出连的是哪条路。
        // 实例名单独传给末尾的归属名。用 serverDisplayName 而不是 name：
        // 名称是表单留空时回落出来的地址，那种情况下顶栏不该把地址再说一遍。
        chatViewModel.bind(
            instanceId = instance.id,
            conn = conn,
            userId = instance.username ?: "mobile-user",
            instanceLabel = instance.labelOf(url),
            instanceName = instance.serverDisplayName,
        )
        // 换实例或换智能体时收件箱里的事件归属已经变了，必须清空。
        // `bind` 每次重绑都会走一遍，因此只在标识真的变化时清。
        val key = "${instance.id}|${instance.agentId}"
        val previous = inboxKey
        inboxKey = key
        // 只在「真的换过」时清：首次绑定没有旧数据可清，也不必为此提前创建两个 ViewModel。
        if (previous != null && previous != key) {
            inboxHolder?.clear()
            configHolder?.clear()
            cronHolder?.clear()
            workspaceHolder?.clear()
            backupHolder?.clear()
            checkpointHolder?.clear()
            usageHolder?.clear()
            modelsHolder?.clear()
            modelsAdminHolder?.clear()
            providerAddHolder?.clear()
            modelDefaultsHolder?.clear()
            skillsHolder?.clear()
            skillConfigHolder?.clear()
            skillPoolHolder?.clear()
            mcpHolder?.clear()
            extensionsHolder?.clear()
            aclHolder?.clear()
            agentsHolder?.clear()
            runtimeHolder?.clear()
            portabilityHolder?.clear()
            channelHolder?.clear()
            channelConfigHolder?.clear()
            localModelsHolder?.clear()
            browserDiagnosticsHolder?.clear()
            pluginManageHolder?.clear()
            dependencyUpgradeHolder?.clear()
            allowNoAuthHostsHolder?.clear()
            // 同一实例换智能体是允许的：终端会话保留，收尾仍按各标签自己的分组。
            val sameInstance = previous.substringBefore('|') == instance.id
            if (!sameInstance) {
                shutdownTerminalSessions()
            }
            gitHolder?.clear()
            gitHolder = null
        }
        agentsHolder?.setCurrentAgent(instance.agentId)
        // 每次重绑都核对一次服务端头像：绑定本身已经发生过一次网络请求，
        // 这一次开销很小；换实例后旧头像属于别的服务器，必须换掉。
        refreshServerAvatar()
        // 插件结论同样按实例区分，换实例后要重探；同一实例的重绑也会重探，
        // 这样服务端热加载插件后，用户切一次页面就能看到。
        refreshBridgeStatus()
        // 转写结论同样按实例区分；换实例后必须重探，否则上一个实例的
        // 「已就绪」会让新实例的麦克风误开放。
        refreshTranscribeStatus()
        _state.update { it.copy(serverLink = ServerLinkState.UNKNOWN) }
        refreshServerLink()
    }

    private var inboxKey: String? = null

    private fun shutdownTerminalSessions() {
        (terminalHost ?: terminalHolder)?.shutdown()
        terminalHolder = null
        if (terminalHost == null) {
            io.qwenpaw.node.notify.TerminalSessionNotifier.stopAll = null
        }
    }

    override fun onCleared() {
        // 先关子组件取消页面任务，再取消自身作用域；应用级终端由 QwenPawApp 持有，
        // Activity 被回收时不能连带关掉前台终端。
        scopedChildren.toList().forEach { runCatching { it.close() } }
        scopedChildren.clear()
        if (terminalHost == null) shutdownTerminalSessions()
        scope.cancel()
    }

    companion object {
        private const val KEY_THEME = "theme_mode"
        private const val KEY_APPEARANCE_ONBOARDED = "appearance_onboarded"
        private const val KEY_UI_SCALE = "ui_scale"
        private const val KEY_CHAT_SCALE = "chat_scale"
        private const val KEY_PAGE_PADDING = "page_padding_dp"
        private const val KEY_CARD_RADIUS = "card_radius_dp"
        private const val KEY_MISANS = "use_misans"
        private const val KEY_MISANS_SOURCE = "mi_sans_source"
        private const val KEY_COMPACT = "compact_list"
        private const val KEY_KEEP_ON = "keep_screen_on"
        private const val KEY_LOCK_PORTRAIT = "lock_portrait"
        private const val KEY_CHAT_WEBVIEW = "chat_webview_enabled"
        private const val KEY_VOICE = "voice_enabled"
        private const val KEY_VOICE_TRIGGER = "voice_trigger"
        private const val KEY_VOICE_SOURCE = "voice_source"
        private const val KEY_VOICE_AUTO_STOP = "voice_auto_stop"
        /** 归档提示被抑制到的日期（yyyy-MM-dd）。当天再次归档不再弹确认框。 */
        private const val KEY_ARCHIVE_TIP_DATE = "archive_tip_hidden_date"
        /** 是否启用公网地址的安全提示。默认开启。 */
        private const val KEY_SECURITY_HINTS = "security_hints_enabled"
        /** 受信任的主机名集合，命中后不再提示地址风险。 */
        private const val KEY_TRUSTED_HOSTS = "trusted_hosts"
        private const val KEY_SSH_TRUSTED_HOSTS = "ssh_trusted_hosts"
        /** 插件更新检查所需的能力名。 */
        private const val BRIDGE_UPDATE_CAPABILITY = "update"
        /** 是否每天首次启动检查 APK 新版本。默认开启。 */
        private const val KEY_AUTO_UPDATE_CHECK = "auto_update_check"
        /** 已跳过的 APK 版本号。 */
        private const val KEY_SKIPPED_UPDATE_VERSION = "skipped_update_version"
        /** 最近一次检查更新的日期（`yyyy-MM-dd`）。 */
        private const val KEY_LAST_UPDATE_CHECK_DATE = "last_update_check_date"
        /** 上次问插件有没有新版本的时间戳（毫秒）；冷却用。 */
        private const val KEY_PLUGIN_UPDATE_CHECK_AT = "plugin_update_check_at"
        /** 已跳过的插件版本号。 */
        private const val KEY_PLUGIN_UPDATE_SKIPPED_VERSION = "plugin_update_skipped_version"
        private const val KEY_ASSISTANT_COLLAPSE = "assistant_collapse"
        private const val KEY_LAST_CHAT = "last_chat_id"
        /** 是否记录本次运行日志。默认关闭。 */
        private const val KEY_LOG_ENABLED = "log_enabled"
        /** 记录哪些类别，存 LogKind 名称集合。 */
        private const val KEY_LOG_KINDS = "log_kinds"
        /** 是否在回复末尾显示本轮用量。 */
        private const val KEY_SHOW_STATS = "show_message_stats"
        private const val KEY_TOOL_DISPLAY = "tool_display"
        private const val KEY_SHOW_REASONING = "show_reasoning"
        private const val KEY_NOTIFY_APPROVAL = "notify_approval"
        private const val KEY_NOTIFY_REPLY_DONE = "notify_reply_done"
        private const val KEY_NOTIFY_INBOX = "notify_inbox"
        /** 用户昵称。 */
        private const val KEY_USER_NAME = "user_name"
        /** 是否使用服务端（网页端）头像。 */
        // 1.0 改了开关语义：旧键的 true 来自旧默认值，不再沿用。
        private const val KEY_SERVER_AVATAR = "use_server_avatar_v2"
        /** 消息底部操作行样式。 */
        private const val KEY_ACTION_STYLE = "message_action_style"
        /** 用户消息是否渲染 Markdown / LaTeX。 */
        private const val KEY_RENDER_USER_MD = "render_user_markdown"
        /** 智能体消息是否渲染 Markdown / LaTeX。 */
        private const val KEY_RENDER_ASSISTANT_MD = "render_assistant_markdown"
        /** 会话列表分组方式。 */
        private const val KEY_GROUP_MODE = "group_mode"
        /** 已折叠的分区 key 集合。 */
        private const val KEY_COLLAPSED_GROUPS = "collapsed_groups"

        /** MainActivity 在 setContent 之前预读；键与 [AppViewModel] 共用一处。 */
        fun readLockPortrait(context: Context): Boolean =
            context.getSharedPreferences("qwenpaw_ui", Context.MODE_PRIVATE)
                .getBoolean(KEY_LOCK_PORTRAIT, false)

        fun factory(context: Context, app: io.qwenpaw.node.QwenPawApp): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val appContext = context.applicationContext
                    val chatVm = ChatViewModel(
                        api = app.api,
                        streamClient = app.streamClient,
                        toolStreamClient = app.toolStreamClient,
                        db = app.database,
                        appContext = appContext,
                        isAppVisible = { AppVisibility.visibleCount > 0 },
                        chatIconStore = app.chatIconStore,
                        outputMonitor = app.chatOutputMonitor,
                    )
                    return AppViewModel(
                        repository = app.instanceRepository,
                        chatViewModel = chatVm,
                        prefs = context.getSharedPreferences("qwenpaw_ui", Context.MODE_PRIVATE),
                        api = app.api,
                        fontManager = app.fontManager,
                        network = app.networkMonitor,
                        serverAvatarClient = app.serverAvatar,
                        pluginProbe = app.pluginProbe,
                        transcriptionProbe = app.transcriptionProbe,
                        // 忘了传就会退到 LocalAsr.Disabled，full 包里「本地识别」
                        // 会被静默降级成服务端转写，界面上看不出原因。
                        localAsr = app.localAsr,
                        downloadClient = app.downloadClient,
                        appContext = appContext,
                        terminalHost = app.terminal,
                        chatOutputMonitor = app.chatOutputMonitor,
                    ) as T
                }
            }
    }
}
