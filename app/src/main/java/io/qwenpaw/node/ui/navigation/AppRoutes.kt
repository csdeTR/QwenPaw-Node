package io.qwenpaw.node.ui.navigation

import androidx.navigation.NavBackStackEntry
import io.qwenpaw.node.ui.shell.AppTab
import io.qwenpaw.node.ui.shell.TabSlot

/**
 * 1.0 的字符串路由表。
 *
 * 参数一律走路径段并做百分号编码：频道 key、技能名、模型 id 里可能出现
 * `/`、`:`、空格，直接拼进去会被 NavController 截断或匹配失败。
 * 多 KB 的正文（消息原文、cron 草稿）不放进路由，仍由 Activity 级 holder 持有。
 */
object AppRoutes {
    // 一级 tab 根。图固定包含六项，增删与排序只改底栏列表。
    const val TAB_HOME = "tab/home"
    const val TAB_AGENTS = "tab/agents"
    const val TAB_CHATS = "tab/chats"
    const val TAB_CONSOLE = "tab/console"
    const val TAB_TERMINAL = "tab/terminal"
    const val TAB_INBOX = "tab/inbox"
    const val TAB_PLUGIN_PAGE_PATTERN = "tab/plugin/{pluginId}/{pageId}"

    // 聊天与对话。
    const val CHAT = "chat"
    const val CHAT_SEARCH = "chat/search"
    /** 首页全局搜索：功能入口、本机设置、快捷动作与最近对话。 */
    const val GLOBAL_SEARCH = "search/global"
    const val CHAT_ARCHIVED = "chat/archived"
    const val CHAT_SOURCE = "chat/source"
    const val CHAT_FILES = "chat/files"
    const val INBOX_FULL = "inbox"

    // 端内插件：管理页、市场与插件页面。
    const val LOCAL_PLUGIN_MANAGE = "plugins"
    const val LOCAL_PLUGIN_MARKET = "plugins/market"
    const val LOCAL_PLUGIN_PAGE = "plugin/page/{pluginId}/{pageId}"

    // 本机设置。
    const val SETTINGS = "settings?open={open}"
    const val DIAGNOSTICS = "settings/diagnostics?instance={instance}"
    const val SSH_KEYS = "settings/ssh-keys"
    const val SETTINGS_TABBAR = "settings/tabbar"
    const val HOME_SETTINGS = "home/settings"
    const val RUN_LOG = "settings/log"

    // 智能体。
    const val AGENT_CREATE = "agents/create"
    const val AGENT_MANAGE = "agents/manage"
    const val AGENT_PORTABILITY = "agents/portability?agentId={agentId}"
    const val AGENT_PROFILE_PATTERN = "agents/profile/{agentId}"
    const val AGENT_EDIT_PATTERN = "agents/edit/{agentId}"

    // 控制台壳与三个作用域。
    const val CONSOLE_AGENT = "console/agent"
    const val CONSOLE_GLOBAL = "console/global"
    const val CONSOLE_EXTENSIONS = "console/extensions"

    // 控制台入口。
    const val CONSOLE_RUNNING = "console/running"
    const val CONSOLE_TOOLS = "console/tools"
    const val CONSOLE_ENVS = "console/envs"
    const val CONSOLE_OFFLOAD = "console/offload"
    const val CONSOLE_CRON = "console/cron"
    const val CONSOLE_CRON_EDIT = "console/cron/edit"
    const val CONSOLE_HEARTBEAT = "console/heartbeat"
    const val CONSOLE_DEBUG = "console/debug"
    const val CONSOLE_VOICE = "console/voice"
    const val CONSOLE_SKILLS = "console/skills"
    const val CONSOLE_SKILL_CONFIG = "console/skills/config/{name}"
    const val CONSOLE_SKILL_POOL = "console/skills/pool"
    const val CONSOLE_SKILL_POOL_EDIT = "console/skills/pool/edit?name={name}"
    const val CONSOLE_SKILL_POOL_BUILTIN = "console/skills/pool/builtin?source={source}"
    const val CONSOLE_SKILL_POOL_IMPORT = "console/skills/pool/import"
    const val CONSOLE_MCP = "console/mcp"
    const val CONSOLE_MODELS = "console/models"
    const val CONSOLE_MODEL_ADMIN = "console/models/provider/{id}"
    const val CONSOLE_PROVIDER_ADD = "console/models/provider-add"
    const val CONSOLE_MODEL_DEFAULTS = "console/models/defaults"
    const val CONSOLE_LOCAL_MODELS = "console/models/local"
    const val CONSOLE_WORKSPACE = "console/workspace"
    const val CONSOLE_WORKSPACE_PICKER = "console/workspace/picker"
    const val CONSOLE_WORKSPACE_PATHS = "console/workspace/paths"
    const val CHAT_WORKSPACE_PICKER = "chat/workspace"
    const val CONSOLE_WORKSPACE_GIT = "console/workspace/git"
    const val CONSOLE_CHECKPOINT = "console/checkpoint"
    const val CONSOLE_CHECKPOINT_CHAT = "console/checkpoint/chat"
    const val CONSOLE_CHANNELS = "console/channels"
    const val CONSOLE_CHANNEL_CONFIG = "console/channels/{key}?name={name}"
    const val CONSOLE_CHANNEL_DETAIL = "console/channels/{key}/detail?name={name}"
    const val CONSOLE_CHANNEL_ACL_PENDING = "console/channels/acl/pending?channel={channel}"
    const val CONSOLE_CHANNEL_ACL_ACCESS = "console/channels/acl/access?channel={channel}"
    const val CONSOLE_SECURITY = "console/security"
    const val CONSOLE_ACL = "console/acl"
    const val CONSOLE_BACKUP = "console/backup"
    const val CONSOLE_BACKUP_CREATE = "console/backup/create"
    const val CONSOLE_PLUGIN = "console/plugin/{id}"
    const val CONSOLE_DEPENDENCY = "console/plugin-dependency"
    const val CONSOLE_MARKET = "console/market"
    const val CONSOLE_APP_CENTER = "console/apps"
    const val PAW_APP = "pawapp/{id}"
    /** 通用内置网页：URL 走查询参数并做百分号编码。 */
    const val WEB_PAGE = "web?url={url}"
    const val CONSOLE_RUNTIME = "console/runtime"
    const val CONSOLE_RUNTIME_ADVANCED = "console/runtime/advanced"

    const val TOKEN_USAGE = "stats/usage"

    const val TERMINAL = "terminal"

    private val TAB_ROUTES = mapOf(
        AppTab.HOME to TAB_HOME,
        AppTab.AGENTS to TAB_AGENTS,
        AppTab.CHATS to TAB_CHATS,
        AppTab.CONSOLE to TAB_CONSOLE,
        AppTab.TERMINAL to TAB_TERMINAL,
        AppTab.INBOX to TAB_INBOX,
    )

    fun tabRoute(tab: AppTab): String = TAB_ROUTES.getValue(tab)

    fun tabPluginRoute(pluginId: String, pageId: String): String =
        "tab/plugin/${encodeArg(pluginId)}/${encodeArg(pageId)}"

    fun localPluginPage(pluginId: String, pageId: String): String =
        "plugin/page/${encodeArg(pluginId)}/${encodeArg(pageId)}"

    /**
     * 当前路由若是 tab 根，返回对应底栏槽位；查询参数与结尾斜杠不影响判断。
     *
     * 插件 tab 的目的地是参数化模式，必须同时给出导航参数才能解析出具体页面。
     */
    fun tabOfRoute(route: String?, pluginId: String? = null, pageId: String? = null): TabSlot? {
        val root = route?.substringBefore('?')?.substringBefore('#')?.trimEnd('/') ?: return null
        TAB_ROUTES.entries.firstOrNull { it.value == root }?.let { return TabSlot.Builtin(it.key) }
        if (root == TAB_PLUGIN_PAGE_PATTERN && !pluginId.isNullOrBlank() && !pageId.isNullOrBlank()) {
            return TabSlot.Plugin(pluginId, pageId)
        }
        return null
    }

    /** 从导航栈条目解析底栏槽位；插件 tab 的参数从 arguments 读取。 */
    fun tabOfEntry(entry: NavBackStackEntry): TabSlot? = tabOfRoute(
        entry.destination.route,
        entry.arguments?.getString("pluginId"),
        entry.arguments?.getString("pageId"),
    )

    /** 目的地是否是 tab 根模式；插件模式没有参数也算 tab 根。 */
    fun isTabRoot(route: String?): Boolean {
        val root = route?.substringBefore('?')?.substringBefore('#')?.trimEnd('/') ?: return false
        return TAB_ROUTES.containsValue(root) || root == TAB_PLUGIN_PAGE_PATTERN
    }

    /** 具体值版本；模式里的 `{open}` 换成 none 表示直接落在设置一级。 */
    fun settings(open: SettingsOpen? = null): String =
        "settings?open=${open?.wire ?: "none"}"

    fun diagnostics(instanceId: String): String =
        "settings/diagnostics?instance=${encodeArg(instanceId)}"

    fun sshKeys(): String = "settings/ssh-keys"

    fun agentProfile(agentId: String): String =
        "agents/profile/${encodeArg(agentId)}"

    fun agentEdit(agentId: String): String =
        "agents/edit/${encodeArg(agentId)}"

    fun agentPortability(targetAgentId: String? = null): String =
        "agents/portability?agentId=${encodeArg(targetAgentId.orEmpty())}"

    fun skillConfig(name: String): String =
        "console/skills/config/${encodeArg(name)}"

    fun skillPoolEdit(name: String? = null): String =
        "console/skills/pool/edit?name=${encodeArg(name.orEmpty())}"

    fun skillPoolBuiltin(source: String? = null): String =
        "console/skills/pool/builtin?source=${encodeArg(source.orEmpty())}"

    fun channelConfig(key: String, name: String? = null): String =
        "console/channels/${encodeArg(key)}?name=${encodeArg(name.orEmpty())}"

    fun channelDetail(key: String, name: String? = null): String =
        "console/channels/${encodeArg(key)}/detail?name=${encodeArg(name.orEmpty())}"

    fun channelAclPending(channel: String? = null): String =
        "console/channels/acl/pending?channel=${encodeArg(channel.orEmpty())}"

    fun channelAclAccess(channel: String? = null): String =
        "console/channels/acl/access?channel=${encodeArg(channel.orEmpty())}"


    fun modelProvider(id: String): String =
        "console/models/provider/${encodeArg(id)}"

    fun pawApp(id: String): String = "pawapp/${encodeArg(id)}"

    /** 通用内置网页；URL 里可能带 `://`、`?`、`&`，必须整体编码。 */
    fun webPage(url: String): String = "web?url=${encodeArg(url)}"

    fun plugin(id: String): String =
        "console/plugin/${encodeArg(id)}"

    /** 百分号编码：保留 RFC 3986 的非保留字符，其余一律转成 UTF-8 字节。 */
    fun encodeArg(value: String): String {
        val hex = "0123456789ABCDEF"
        val out = StringBuilder(value.length)
        for (byte in value.toByteArray(Charsets.UTF_8)) {
            val code = byte.toInt() and 0xFF
            val ch = code.toChar()
            if (ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' ||
                ch == '-' || ch == '_' || ch == '.' || ch == '~'
            ) {
                out.append(ch)
            } else {
                out.append('%').append(hex[code shr 4]).append(hex[code and 0x0F])
            }
        }
        return out.toString()
    }

    fun decodeArg(value: String): String {
        val out = java.io.ByteArrayOutputStream(value.length)
        var index = 0
        while (index < value.length) {
            val ch = value[index]
            if (ch == '%' && index + 2 < value.length) {
                val code = ((value[index + 1].digitToIntOrNull(16) ?: -1) shl 4) or
                    (value[index + 2].digitToIntOrNull(16) ?: -1)
                if (code >= 0) {
                    out.write(code)
                    index += 3
                    continue
                }
            }
            out.write(ch.toString().toByteArray(Charsets.UTF_8))
            index++
        }
        return out.toByteArray().toString(Charsets.UTF_8)
    }
}

/** 从首页头像、更新对话框等入口打开设置时直接落到哪个分区。 */
enum class SettingsOpen(val wire: String) {
    PROFILE("profile"),
    SERVER("server"),
    ABOUT("about"),
    MESSAGES("messages"),
    APPEARANCE_PREVIEW("appearance_preview"),
    TRUSTED("trusted"),
    APPEARANCE("appearance"),
    VOICE("voice"),
    BEHAVIOR("behavior"),
    LOGS("logs"),
    LANGUAGE("language");

    companion object {
        fun fromWire(value: String?): SettingsOpen? =
            entries.firstOrNull { it.wire == value }
    }
}