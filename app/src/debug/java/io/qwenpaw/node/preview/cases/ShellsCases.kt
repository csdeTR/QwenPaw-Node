package io.qwenpaw.node.preview.cases

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.qwenpaw.node.data.VerifyResult
import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.InstanceConfig
import io.qwenpaw.node.data.terminal.SshProfileStore
import io.qwenpaw.node.preview.PreviewCase
import io.qwenpaw.node.preview.PreviewLog
import io.qwenpaw.node.ui.console.CronEditScreen
import io.qwenpaw.node.ui.console.CronScreen
import io.qwenpaw.node.ui.console.EnvironmentsScreen
import io.qwenpaw.node.ui.console.HeartbeatScreen
import io.qwenpaw.node.ui.console.OffloadScreen
import io.qwenpaw.node.ui.settings.AddMode
import io.qwenpaw.node.ui.settings.CronUiState
import io.qwenpaw.node.ui.settings.EnvsUiState
import io.qwenpaw.node.ui.settings.HeartbeatUiState
import io.qwenpaw.node.ui.settings.OffloadUiState
import io.qwenpaw.node.ui.settings.ProxyAuthScreen
import io.qwenpaw.node.ui.settings.SettingsPage
import io.qwenpaw.node.ui.settings.SettingsScreen
import io.qwenpaw.node.ui.settings.SshProfileScreen
import io.qwenpaw.node.ui.theme.ThemeMode

private val previewEditInstance = InstanceConfig(
    id = "preview-instance",
    name = "本地测试",
    agentId = "default",
    addresses = listOf(AddressEntry(url = "https://10.10.0.211:8088", alias = "本地")),
)

@Composable
private fun SettingsCase(
    page: SettingsPage,
    log: PreviewLog,
    initialAdding: Boolean = false,
    initialAddMode: AddMode? = null,
    initialEditing: InstanceConfig? = null,
) {
    SettingsScreen(
        instances = listOfNotNull(initialEditing),
        activeId = initialEditing?.id,
        themeMode = ThemeMode.LIGHT,
        uiScale = 1f,
        chatScale = 1f,
        useMiSans = false,
        compactList = false,
        keepScreenOn = false,
        appVersion = "1.0.2",
        onBack = { log.event("返回") },
        onSwitch = { log.event("切换实例 $it") },
        onRemove = { log.event("移除实例 $it") },
        onPickAgent = { log.event("选择智能体 $it") },
        onAdd = { _, _ -> log.event("添加实例") },
        onVerifyHosts = { _, _, _, _, _ ->
            VerifyResult(baseUrl = "", version = "2.3.0", needsLogin = false)
        },
        onThemeMode = { log.event("主题 $it") },
        onUiScale = { log.event("界面字号 $it") },
        onChatScale = { log.event("聊天字号 $it") },
        onPagePadding = { log.event("页面边距 $it") },
        cardRadius = io.qwenpaw.node.ui.theme.CardRadius.DEFAULT_DP,
        onCardRadius = { log.event("卡片圆角 $it") },
        onUseMiSans = { log.event("MiSans $it") },
        onCompactList = { log.event("紧凑列表 $it") },
        onKeepScreenOn = { log.event("常亮 $it") },
        initialPage = page,
        initialAdding = initialAdding,
        initialAddMode = initialAddMode,
        initialEditing = initialEditing,
    )
}

val environmentCase = PreviewCase(
    id = "console/environments",
    group = "控制台",
    title = "环境变量",
) { log ->
    EnvironmentsScreen(
        state = EnvsUiState(),
        onBack = { log.event("返回") },
        onEnsureLoaded = {},
        onSaveEnvs = { log.event("保存环境变量") },
        onSaveAuthEnabled = { log.event("保存登录开关") },
        onDeleteEnv = { log.event("删除 $it") },
        onResetEnv = { log.event("重置 $it") },
    )
}

val offloadCase = PreviewCase(
    id = "console/offload",
    group = "控制台",
    title = "任务分流",
) { log ->
    OffloadScreen(
        state = OffloadUiState(),
        onBack = { log.event("返回") },
        onEnsureLoaded = {},
        onSetOffload = { log.event("分流 $it") },
    )
}

val heartbeatCase = PreviewCase(
    id = "console/heartbeat",
    group = "控制台",
    title = "心跳",
) { log ->
    HeartbeatScreen(
        state = HeartbeatUiState(),
        onBack = { log.event("返回") },
        onEnsureLoaded = {},
        onEnabled = { log.event("启用 $it") },
        onEvery = { log.event("间隔 $it") },
        onTarget = { log.event("目标 $it") },
        onActiveHours = { log.event("活跃时段") },
        onTimeout = { log.event("超时 $it") },
        onRun = { log.event("立即运行") },
    )
}

val cronCase = PreviewCase(
    id = "console/cron",
    group = "控制台",
    title = "定时任务",
) { log ->
    CronScreen(
        state = CronUiState(),
        onBack = { log.event("返回") },
        onEnsureLoaded = {},
        onToggle = { id, on -> log.event("切换 $id=$on") },
        onRun = { log.event("运行 $it") },
        onPromote = { log.event("提升 $it") },
        onDelete = { log.event("删除 $it") },
        onLoadHistory = { log.event("历史 $it") },
        dismissRowError = { log.event("关闭行错误 $it") },
        dismissError = { log.event("关闭错误") },
        onSetTimezone = { log.event("时区 $it") },
        onNew = { log.event("新建任务") },
        onEdit = { log.event("编辑 $it") },
    )
}

val cronEditCase = PreviewCase(
    id = "console/cron-edit",
    group = "控制台",
    title = "编辑定时任务",
) { log ->
    CronEditScreen(
        initial = null,
        targets = emptyList(),
        targetChannels = emptyList(),
        chatNames = emptyMap(),
        serverTimezone = "Asia/Shanghai",
        saving = false,
        error = null,
        onBack = { log.event("返回") },
        onLoadTargets = {},
        onSave = { _, _ -> log.event("保存任务") },
    )
}

val proxyAuthCase = PreviewCase(
    id = "instance/proxy-auth",
    group = "实例",
    title = "反向代理认证",
) { log ->
    ProxyAuthScreen(
        initialUser = "proxy-user",
        onBack = { log.event("返回") },
        applyWindowInsets = false,
        onSave = { _, _ -> log.event("保存反代凭据") },
    )
}

val sshProfileCase = PreviewCase(
    id = "instance/ssh-profile",
    group = "实例",
    title = "SSH 直连",
) { log ->
    val context = LocalContext.current
    val store = remember(context) { SshProfileStore(context) }
    SshProfileScreen(
        store = store,
        keyStore = remember(context) { io.qwenpaw.node.data.terminal.SshKeyStore(context) },
        instanceId = "preview-ssh",
        onBack = { log.event("返回") },
    )
}

private data class SettingsPageCase(
    val page: SettingsPage,
    val title: String,
)

private val settingsPages = listOf(
    SettingsPageCase(SettingsPage.MAIN, "设置首页"),
    SettingsPageCase(SettingsPage.SERVER, "服务器"),
    SettingsPageCase(SettingsPage.TRUSTED, "受信任连接"),
    SettingsPageCase(SettingsPage.LANGUAGE, "语言"),
    SettingsPageCase(SettingsPage.PROFILE, "个人资料"),
    SettingsPageCase(SettingsPage.APPEARANCE, "外观"),
    SettingsPageCase(SettingsPage.APPEARANCE_PREVIEW, "字号预览"),
    SettingsPageCase(SettingsPage.MESSAGES, "消息"),
    SettingsPageCase(SettingsPage.BEHAVIOR, "行为"),
    SettingsPageCase(SettingsPage.VOICE, "语音"),
    SettingsPageCase(SettingsPage.LOGS, "日志"),
    SettingsPageCase(SettingsPage.ABOUT, "关于"),
)

val settingsCases: List<PreviewCase> = settingsPages.map { item ->
    PreviewCase(
        id = "settings/${item.page.name.lowercase()}",
        group = "设置",
        title = item.title,
    ) { log ->
        SettingsCase(page = item.page, log = log)
    }
} + listOf(
    PreviewCase(
        id = "settings/add-mode",
        group = "设置",
        title = "添加实例：选择方式",
    ) { log ->
        SettingsCase(page = SettingsPage.MAIN, log = log, initialAdding = true)
    },
    PreviewCase(
        id = "settings/add-form",
        group = "设置",
        title = "添加实例：填表",
    ) { log ->
        SettingsCase(
            page = SettingsPage.MAIN,
            log = log,
            initialAdding = true,
            initialAddMode = AddMode.FORM,
        )
    },
    PreviewCase(
        id = "settings/add-wizard",
        group = "设置",
        title = "添加实例：引导",
    ) { log ->
        SettingsCase(
            page = SettingsPage.MAIN,
            log = log,
            initialAdding = true,
            initialAddMode = AddMode.WIZARD,
        )
    },
    PreviewCase(
        id = "settings/edit",
        group = "设置",
        title = "编辑实例",
    ) { log ->
        SettingsCase(page = SettingsPage.MAIN, log = log, initialEditing = previewEditInstance)
    },
)
