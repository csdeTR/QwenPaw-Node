package io.qwenpaw.node.ui.console

import androidx.annotation.StringRes
import io.qwenpaw.node.R

/** 控制台入口。只描述入口本身，目标 Screen 由导航层穷举映射。 */
enum class ConsoleEntryId {
    RUNNING_CONFIG,
    TOOLS,
    SKILLS,
    MCP,
    ACP,
    CHANNELS,
    IMPORT,
    WORKSPACE,
    GIT,
    CHECKPOINT,
    CRON,
    HEARTBEAT,
    AGENTS,
    MODELS,
    LOCAL_MODELS,
    SKILL_POOL,
    SECURITY,
    ENVIRONMENTS,
    OFFLOAD,
    TOKEN_USAGE,
    BACKUP,
    DEBUG,
    VOICE,
    TERMINAL,
    BROWSER,
    EXTENSIONS,
    LOCAL_PLUGINS,
    MARKET,
    APP_CENTER,
}

enum class ConsoleScopeId { AGENT, GLOBAL }

data class ConsoleEntry(
    val id: ConsoleEntryId,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
)

data class ConsoleScope(
    val id: ConsoleScopeId,
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    val entries: List<ConsoleEntry>,
)

/**
 * 控制台的固定入口表。
 *
 * 两个作用域与上游控制台一致，首页另有「QwenPaw Node 插件」与本机设置两张直达卡。
 * 没有独立页面的能力（Bridge、服务端语言、语音转写、服务器状态）不放进表里，
 * 避免出现点不开的入口。
 */
object ConsoleCatalog {

    private val runningConfig = ConsoleEntry(
        ConsoleEntryId.RUNNING_CONFIG,
        R.string.console_entry_running,
        R.string.console_entry_running_sub,
    )
    private val tools = ConsoleEntry(
        ConsoleEntryId.TOOLS,
        R.string.console_entry_tools,
        R.string.console_entry_tools_sub,
    )
    private val skills = ConsoleEntry(
        ConsoleEntryId.SKILLS,
        R.string.console_entry_skills,
        R.string.console_entry_skills_sub,
    )
    private val mcp = ConsoleEntry(
        ConsoleEntryId.MCP,
        R.string.console_entry_mcp,
        R.string.console_entry_mcp_sub,
    )
    private val acp = ConsoleEntry(
        ConsoleEntryId.ACP,
        R.string.console_entry_acp,
        R.string.console_entry_acp_sub,
    )
    private val channels = ConsoleEntry(
        ConsoleEntryId.CHANNELS,
        R.string.console_entry_channels,
        R.string.console_entry_channels_sub,
    )
    private val import = ConsoleEntry(
        ConsoleEntryId.IMPORT,
        R.string.console_entry_import,
        R.string.console_entry_import_sub,
    )
    private val workspace = ConsoleEntry(
        ConsoleEntryId.WORKSPACE,
        R.string.console_entry_workspace,
        R.string.console_entry_workspace_sub,
    )
    private val git = ConsoleEntry(
        ConsoleEntryId.GIT,
        R.string.console_entry_git,
        R.string.console_entry_git_sub,
    )
    private val checkpoint = ConsoleEntry(
        ConsoleEntryId.CHECKPOINT,
        R.string.console_entry_checkpoint,
        R.string.console_entry_checkpoint_sub,
    )
    private val cron = ConsoleEntry(
        ConsoleEntryId.CRON,
        R.string.console_entry_cron,
        R.string.console_entry_cron_sub,
    )
    private val heartbeat = ConsoleEntry(
        ConsoleEntryId.HEARTBEAT,
        R.string.console_entry_heartbeat,
        R.string.console_entry_heartbeat_sub,
    )
    private val agents = ConsoleEntry(
        ConsoleEntryId.AGENTS,
        R.string.console_entry_agents,
        R.string.console_entry_agents_sub,
    )
    private val models = ConsoleEntry(
        ConsoleEntryId.MODELS,
        R.string.console_entry_models,
        R.string.console_entry_models_sub,
    )
    private val skillPool = ConsoleEntry(
        ConsoleEntryId.SKILL_POOL,
        R.string.console_entry_skill_pool,
        R.string.console_entry_skill_pool_sub,
    )
    private val security = ConsoleEntry(
        ConsoleEntryId.SECURITY,
        R.string.console_entry_security,
        R.string.console_entry_security_sub,
    )
    private val environments = ConsoleEntry(
        ConsoleEntryId.ENVIRONMENTS,
        R.string.console_entry_envs,
        R.string.console_entry_envs_sub,
    )
    private val offload = ConsoleEntry(
        ConsoleEntryId.OFFLOAD,
        R.string.console_entry_offload,
        R.string.console_entry_offload_sub,
    )
    private val usage = ConsoleEntry(
        ConsoleEntryId.TOKEN_USAGE,
        R.string.console_entry_usage,
        R.string.console_entry_usage_sub,
    )
    private val backup = ConsoleEntry(
        ConsoleEntryId.BACKUP,
        R.string.console_entry_backup,
        R.string.console_entry_backup_sub,
    )
    private val voice = ConsoleEntry(
        ConsoleEntryId.VOICE,
        R.string.console_entry_voice,
        R.string.console_entry_voice_sub,
    )
    private val debug = ConsoleEntry(
        ConsoleEntryId.DEBUG,
        R.string.console_entry_debug,
        R.string.console_entry_debug_sub,
    )
    private val terminal = ConsoleEntry(
        ConsoleEntryId.TERMINAL,
        R.string.console_entry_terminal,
        R.string.console_entry_terminal_sub,
    )
    private val browser = ConsoleEntry(
        ConsoleEntryId.BROWSER,
        R.string.console_entry_browser,
        R.string.console_entry_browser_sub,
    )
    private val extensions = ConsoleEntry(
        ConsoleEntryId.EXTENSIONS,
        R.string.console_entry_extensions,
        R.string.console_entry_extensions_sub,
    )
    private val localPlugins = ConsoleEntry(
        ConsoleEntryId.LOCAL_PLUGINS,
        R.string.console_entry_node_plugins,
        R.string.console_entry_node_plugins_sub,
    )
    private val market = ConsoleEntry(
        ConsoleEntryId.MARKET,
        R.string.console_entry_market,
        R.string.console_entry_market_sub,
    )
    private val appCenter = ConsoleEntry(
        ConsoleEntryId.APP_CENTER,
        R.string.console_entry_app_center,
        R.string.console_entry_app_center_sub,
    )
    val scopes: List<ConsoleScope> = listOf(
        ConsoleScope(
            id = ConsoleScopeId.AGENT,
            titleRes = R.string.console_scope_agent,
            descriptionRes = R.string.console_scope_agent_desc,
            // 顺序与上游控制台「智能体配置」一致；App 独有项放在末尾。
            entries = listOf(
                cron,
                channels,
                heartbeat,
                skills,
                tools,
                mcp,
                acp,
                import,
                runningConfig,
                workspace,
            ),
        ),
        ConsoleScope(
            id = ConsoleScopeId.GLOBAL,
            titleRes = R.string.console_scope_global,
            descriptionRes = R.string.console_scope_global_desc,
            // 顺序与上游控制台「全局设置」一致；扩展在最上，访问控制、终端等 App 独有项靠后。
            entries = listOf(
                extensions,
                agents,
                models,
                skillPool,
                environments,
                security,
                offload,
                usage,
                backup,
                debug,
                voice,
            ),
        ),
    )

    /** 首页直达卡；旧快捷入口仍可按 [allEntries] 解析。 */
    val shortcuts: List<ConsoleEntry> = listOf(localPlugins)

    private val legacyEntries: List<ConsoleEntry> = listOf(market, appCenter)

    val allEntries: List<ConsoleEntry> = scopes.flatMap { it.entries } + shortcuts + legacyEntries

    fun scope(id: ConsoleScopeId): ConsoleScope =
        scopes.first { it.id == id }

    fun entry(id: ConsoleEntryId): ConsoleEntry? = allEntries.firstOrNull { it.id == id }

    val entryIds: List<ConsoleEntryId> = allEntries.map { it.id }
}
