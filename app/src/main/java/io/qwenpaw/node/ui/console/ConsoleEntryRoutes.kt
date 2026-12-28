package io.qwenpaw.node.ui.console

import io.qwenpaw.node.ui.navigation.AppRoutes

/**
 * 控制台入口到导航路由的唯一映射。
 *
 * 首页快捷入口、控制台列表与全局搜索都走这里，避免三处各写一份 `when`
 * 后新增入口时漏改某一处。两处副作用（用量页预载、终端会话建立）留在
 * 调用方，映射只回答「去哪个路由」。
 */
object ConsoleEntryRoutes {

    fun routeOf(entry: ConsoleEntryId): String = when (entry) {
        ConsoleEntryId.RUNNING_CONFIG -> AppRoutes.CONSOLE_RUNNING
        ConsoleEntryId.TOOLS -> AppRoutes.CONSOLE_TOOLS
        ConsoleEntryId.SKILLS -> AppRoutes.CONSOLE_SKILLS
        ConsoleEntryId.MCP -> AppRoutes.CONSOLE_MCP
        ConsoleEntryId.ACP -> AppRoutes.CONSOLE_RUNTIME
        ConsoleEntryId.CHANNELS -> AppRoutes.CONSOLE_CHANNELS
        ConsoleEntryId.IMPORT -> AppRoutes.agentPortability()
        ConsoleEntryId.WORKSPACE -> AppRoutes.CONSOLE_WORKSPACE
        ConsoleEntryId.GIT -> AppRoutes.CONSOLE_WORKSPACE_GIT
        ConsoleEntryId.CHECKPOINT -> AppRoutes.CONSOLE_CHECKPOINT
        ConsoleEntryId.CRON -> AppRoutes.CONSOLE_CRON
        ConsoleEntryId.HEARTBEAT -> AppRoutes.CONSOLE_HEARTBEAT
        ConsoleEntryId.AGENTS -> AppRoutes.AGENT_MANAGE
        ConsoleEntryId.MODELS -> AppRoutes.CONSOLE_MODELS
        ConsoleEntryId.LOCAL_MODELS -> AppRoutes.CONSOLE_LOCAL_MODELS
        ConsoleEntryId.SKILL_POOL -> AppRoutes.CONSOLE_SKILL_POOL
        ConsoleEntryId.SECURITY -> AppRoutes.CONSOLE_SECURITY
        ConsoleEntryId.ENVIRONMENTS -> AppRoutes.CONSOLE_ENVS
        ConsoleEntryId.OFFLOAD -> AppRoutes.CONSOLE_OFFLOAD
        ConsoleEntryId.TOKEN_USAGE -> AppRoutes.TOKEN_USAGE
        ConsoleEntryId.BACKUP -> AppRoutes.CONSOLE_BACKUP
        ConsoleEntryId.DEBUG -> AppRoutes.CONSOLE_DEBUG
        ConsoleEntryId.VOICE -> AppRoutes.CONSOLE_VOICE
        ConsoleEntryId.TERMINAL -> AppRoutes.TERMINAL
        ConsoleEntryId.EXTENSIONS -> AppRoutes.CONSOLE_EXTENSIONS
        ConsoleEntryId.LOCAL_PLUGINS -> AppRoutes.LOCAL_PLUGIN_MANAGE
        ConsoleEntryId.MARKET -> AppRoutes.CONSOLE_MARKET
        ConsoleEntryId.APP_CENTER -> AppRoutes.CONSOLE_APP_CENTER
    }
}
