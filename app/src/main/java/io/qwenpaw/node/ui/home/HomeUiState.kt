package io.qwenpaw.node.ui.home

import androidx.compose.ui.graphics.vector.ImageVector
import io.qwenpaw.node.avatar.AgentBackgroundFrame
import io.qwenpaw.node.data.local.AddressType
import io.qwenpaw.node.ui.ServerLinkState
import io.qwenpaw.node.ui.console.ConsoleAgentOption
import java.io.File

data class HomeServerUi(
    val name: String,
    val address: String,
    /** 当前生效地址的别名；为空时地址行显示 [address]。 */
    val addressAlias: String? = null,
    /** 当前生效地址的类型；为空时不显示类型标签。 */
    val addressType: AddressType? = null,
    val version: String?,
    val pluginVersion: String?,
    val connected: Boolean,
    val link: ServerLinkState,
)

data class HomeAgentUi(
    val id: String,
    val name: String,
    val role: String,
    val model: String,
    val approvalLabel: String,
    val thinkingLabel: String,
    val avatarFile: File?,
    val backgroundFile: File?,
    val backgroundFrame: AgentBackgroundFrame = AgentBackgroundFrame.DEFAULT,
    val opacity: Float,
    val blurDp: Float,
)

enum class HomePendingKind { APPROVALS, INBOX }

data class HomePendingUi(
    val kind: HomePendingKind,
    val title: String,
    val subtitle: String,
    val count: Int,
)

data class HomeChatUi(
    val id: String,
    val title: String,
    val preview: String,
    val time: String,
)

data class HomeQuickUi(
    val id: String,
    val label: String,
    val icon: ImageVector,
)

data class HomeQuickGroupUi(
    val id: String,
    val name: String,
    val entries: List<HomeQuickUi>,
)

data class HomeUiState(
    val preferences: HomePreferences,
    val server: HomeServerUi,
    val agent: HomeAgentUi,
    val agents: List<ConsoleAgentOption> = emptyList(),
    val pending: List<HomePendingUi> = emptyList(),
    val recentChats: List<HomeChatUi> = emptyList(),
    /** 继续对话弹窗的候选项：全局最近、Node 最近与全部对话。 */
    val continueGlobal: HomeChatUi? = null,
    val continueLocal: HomeChatUi? = null,
    val continueChoices: List<HomeChatUi> = emptyList(),
    val quickGroups: List<HomeQuickGroupUi> = emptyList(),
    val userAvatarFile: File? = null,
    /** 服务端头像缓存；本机没设头像或开关打开时优先显示。 */
    val serverUserAvatar: File? = null,
    val useServerAvatar: Boolean = false,
    val userName: String = "",
    val hitokoto: String? = null,
    val subtitlePresets: List<String> = emptyList(),
)

data class HomeActions(
    val onProfile: () -> Unit = {},
    /** 顶栏搜索：打开全局搜索页。 */
    val onSearch: () -> Unit = {},
    val onSwitchServer: () -> Unit = {},
    /** 单击刷新连接状态；与首页停留期间的定时探测同一入口。 */
    val onRefreshLink: () -> Unit = {},
    /** 长按连接失败状态打开按实例的连接诊断。 */
    val onOpenDiagnostics: () -> Unit = {},
    val onOpenPending: (HomePendingKind) -> Unit = {},
    val onOpenChat: (String) -> Unit = {},
    val onOpenChats: () -> Unit = {},
    val onNewChat: () -> Unit = {},
    val onContinueChat: () -> Unit = {},
    val onOpenAgentConfig: () -> Unit = {},
    val onSwitchAgent: (String) -> Unit = {},
    val onQuickEntry: (String) -> Unit = {},
    val onManageQuick: (() -> Unit)? = null,
)
