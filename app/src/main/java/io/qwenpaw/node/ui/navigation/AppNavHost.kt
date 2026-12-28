package io.qwenpaw.node.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import io.qwenpaw.node.ui.common.WebViewFullscreen
import io.qwenpaw.node.ui.shell.AppTab
import io.qwenpaw.node.ui.shell.TabSlot

/**
 * 全屏共享页面的目的地表。
 *
 * 路由模式与 [AppRoutes] 常量一一对应；带参数的页面把展示用的 id 放进路径或查询，
 * 内容仍从 Activity 级 ViewModel 与 holder 读取，避免在导航参数里搬大段正文。
 */
private data class PageDestination(
    val route: String,
    val page: AppPage,
    val arguments: List<String> = emptyList(),
)

private val PAGE_DESTINATIONS = listOf(
    PageDestination(AppRoutes.CHAT, AppPage.CHAT),
    PageDestination(AppRoutes.CHAT_SEARCH, AppPage.SEARCH),
    PageDestination(AppRoutes.GLOBAL_SEARCH, AppPage.GLOBAL_SEARCH),
    PageDestination(AppRoutes.CHAT_ARCHIVED, AppPage.ARCHIVED),
    PageDestination(AppRoutes.CHAT_SOURCE, AppPage.MESSAGE_SOURCE),
    PageDestination(AppRoutes.CHAT_FILES, AppPage.CHAT_FILES),
    PageDestination(AppRoutes.SETTINGS, AppPage.SETTINGS, listOf("open")),
    PageDestination(AppRoutes.DIAGNOSTICS, AppPage.DIAGNOSTICS, listOf("instance")),
    PageDestination(AppRoutes.SSH_KEYS, AppPage.SSH_KEYS),
    PageDestination(AppRoutes.SETTINGS_TABBAR, AppPage.TABBAR_SETTINGS),
    PageDestination(AppRoutes.HOME_SETTINGS, AppPage.HOME_SETTINGS),
    PageDestination(AppRoutes.RUN_LOG, AppPage.RUN_LOG),
    PageDestination(AppRoutes.AGENT_CREATE, AppPage.AGENT_CREATE),
    PageDestination(AppRoutes.AGENT_MANAGE, AppPage.AGENT_MANAGE),
    PageDestination(AppRoutes.AGENT_PORTABILITY, AppPage.PORTABILITY, listOf("agentId")),
    PageDestination(AppRoutes.AGENT_PROFILE_PATTERN, AppPage.AGENT_PROFILE, listOf("agentId")),
    PageDestination(AppRoutes.AGENT_EDIT_PATTERN, AppPage.AGENT_EDIT, listOf("agentId")),
    PageDestination(AppRoutes.CONSOLE_AGENT, AppPage.CONSOLE_AGENT),
    PageDestination(AppRoutes.CONSOLE_GLOBAL, AppPage.CONSOLE_GLOBAL),
    PageDestination(AppRoutes.CONSOLE_EXTENSIONS, AppPage.CONSOLE_EXTENSIONS),
    PageDestination(AppRoutes.CONSOLE_RUNNING, AppPage.RUNNING_CONFIG),
    PageDestination(AppRoutes.CONSOLE_TOOLS, AppPage.TOOLS),
    PageDestination(AppRoutes.CONSOLE_ENVS, AppPage.ENVIRONMENTS),
    PageDestination(AppRoutes.CONSOLE_OFFLOAD, AppPage.OFFLOAD),
    PageDestination(AppRoutes.CONSOLE_CRON, AppPage.CRON),
    PageDestination(AppRoutes.CONSOLE_CRON_EDIT, AppPage.CRON_EDIT),
    PageDestination(AppRoutes.CONSOLE_HEARTBEAT, AppPage.CONSOLE_HEARTBEAT),
    PageDestination(AppRoutes.CONSOLE_DEBUG, AppPage.DEBUG),
    PageDestination(AppRoutes.CONSOLE_VOICE, AppPage.VOICE),
    PageDestination(AppRoutes.CONSOLE_SKILLS, AppPage.SKILLS),
    PageDestination(AppRoutes.CONSOLE_SKILL_CONFIG, AppPage.SKILL_CONFIG, listOf("name")),
    PageDestination(AppRoutes.CONSOLE_SKILL_POOL, AppPage.SKILL_POOL),
    PageDestination(AppRoutes.CONSOLE_SKILL_POOL_EDIT, AppPage.SKILL_POOL_EDIT, listOf("name")),
    PageDestination(AppRoutes.CONSOLE_SKILL_POOL_BUILTIN, AppPage.SKILL_POOL_BUILTIN, listOf("source")),
    PageDestination(AppRoutes.CONSOLE_SKILL_POOL_IMPORT, AppPage.SKILL_POOL_IMPORT),
    PageDestination(AppRoutes.CONSOLE_MCP, AppPage.MCP),
    PageDestination(AppRoutes.CONSOLE_MODELS, AppPage.MODELS),
    PageDestination(AppRoutes.CONSOLE_MODEL_ADMIN, AppPage.MODEL_ADMIN, listOf("id")),
    PageDestination(AppRoutes.CONSOLE_PROVIDER_ADD, AppPage.PROVIDER_ADD),
    PageDestination(AppRoutes.CONSOLE_MODEL_DEFAULTS, AppPage.MODEL_DEFAULTS),
    PageDestination(AppRoutes.CONSOLE_LOCAL_MODELS, AppPage.LOCAL_MODELS),
    PageDestination(AppRoutes.CONSOLE_WORKSPACE, AppPage.WORKSPACE),
    PageDestination(AppRoutes.CONSOLE_WORKSPACE_PICKER, AppPage.WORKSPACE_PICKER_AGENT),
    PageDestination(AppRoutes.CONSOLE_WORKSPACE_PATHS, AppPage.REMOTE_PATH_PICKER),
    PageDestination(AppRoutes.CHAT_WORKSPACE_PICKER, AppPage.WORKSPACE_PICKER_CHAT),
    PageDestination(AppRoutes.CONSOLE_WORKSPACE_GIT, AppPage.GIT),
    PageDestination(AppRoutes.CONSOLE_CHECKPOINT, AppPage.CHECKPOINT),
    PageDestination(AppRoutes.CONSOLE_CHECKPOINT_CHAT, AppPage.CHECKPOINT_CHAT),
    PageDestination(AppRoutes.CONSOLE_CHANNELS, AppPage.CHANNEL),
    PageDestination(AppRoutes.CONSOLE_CHANNEL_CONFIG, AppPage.CHANNEL_CONFIG, listOf("key", "name")),
    PageDestination(AppRoutes.CONSOLE_CHANNEL_DETAIL, AppPage.CHANNEL_DETAIL, listOf("key", "name")),
    PageDestination(AppRoutes.CONSOLE_CHANNEL_ACL_PENDING, AppPage.CHANNEL_ACL_PENDING, listOf("channel")),
    PageDestination(AppRoutes.CONSOLE_CHANNEL_ACL_ACCESS, AppPage.CHANNEL_ACL_ACCESS, listOf("channel")),
    PageDestination(AppRoutes.CONSOLE_SECURITY, AppPage.SECURITY),
    PageDestination(AppRoutes.CONSOLE_ACL, AppPage.ACL),
    PageDestination(AppRoutes.CONSOLE_BACKUP, AppPage.BACKUP),
    PageDestination(AppRoutes.CONSOLE_BACKUP_CREATE, AppPage.BACKUP_CREATE),
    PageDestination(AppRoutes.CONSOLE_PLUGIN, AppPage.PLUGIN_MANAGE, listOf("id")),
    PageDestination(AppRoutes.LOCAL_PLUGIN_MANAGE, AppPage.LOCAL_PLUGIN_MANAGE),
    PageDestination(AppRoutes.LOCAL_PLUGIN_MARKET, AppPage.LOCAL_PLUGIN_MARKET),
    PageDestination(AppRoutes.LOCAL_PLUGIN_PAGE, AppPage.LOCAL_PLUGIN_PAGE, listOf("pluginId", "pageId")),
    PageDestination(AppRoutes.CONSOLE_DEPENDENCY, AppPage.DEPENDENCY_UPGRADE),
    PageDestination(AppRoutes.CONSOLE_MARKET, AppPage.CONSOLE_EXTENSIONS),
    PageDestination(AppRoutes.CONSOLE_APP_CENTER, AppPage.CONSOLE_EXTENSIONS),
    PageDestination(AppRoutes.PAW_APP, AppPage.PAW_APP_HOST, listOf("id")),
    PageDestination(AppRoutes.WEB_PAGE, AppPage.WEB_VIEW, listOf("url")),
    PageDestination(AppRoutes.CONSOLE_RUNTIME, AppPage.RUNTIME),
    PageDestination(AppRoutes.CONSOLE_RUNTIME_ADVANCED, AppPage.RUNTIME_ADVANCED),
    PageDestination(AppRoutes.TOKEN_USAGE, AppPage.TOKEN_USAGE),
    PageDestination(AppRoutes.TERMINAL, AppPage.TERMINAL),
    PageDestination(AppRoutes.INBOX_FULL, AppPage.INBOX),
)

private val OPTIONAL_ARGUMENTS = setOf("open", "name", "source", "agentId", "channel")

object AppPageRoutes {
    private val byPattern: Map<String, AppPage> =
        PAGE_DESTINATIONS.associate { it.route to it.page } +
            AppTab.entries.associate { AppRoutes.tabRoute(it) to pageOfTab(it) }

    val destinationCount: Int get() = PAGE_DESTINATIONS.size + AppTab.entries.size

    fun pageOfPattern(route: String?): AppPage? =
        route?.let { byPattern[it] }

    fun pageOfTab(tab: AppTab): AppPage = when (tab) {
        AppTab.HOME -> AppPage.HOME
        AppTab.AGENTS -> AppPage.AGENTS
        AppTab.CHATS -> AppPage.LIST
        AppTab.CONSOLE -> AppPage.CONSOLE
        AppTab.TERMINAL -> AppPage.TERMINAL
        AppTab.INBOX -> AppPage.INBOX
    }

    fun pageOfSlot(slot: TabSlot): AppPage = when (slot) {
        is TabSlot.Builtin -> pageOfTab(slot.tab)
        is TabSlot.Plugin -> AppPage.LOCAL_PLUGIN_PAGE
    }

    fun isTabRoot(route: String?): Boolean = AppRoutes.isTabRoot(route)

    private val tabPages = setOf(
        AppPage.HOME,
        AppPage.AGENTS,
        AppPage.LIST,
        AppPage.CONSOLE,
        AppPage.TERMINAL,
        AppPage.INBOX,
    )

    fun isTabPage(page: AppPage): Boolean = page in tabPages
    fun tabEntries(): List<AppTab> = AppTab.entries

    /**
     * 无参数页面的具体路由；带参数的页面（技能、频道、模型、插件、资料）
     * 必须走对应的构造器，TERMINAL 与 INBOX 作为二级页使用全屏路由。
     */
    fun routeOf(page: AppPage): String? = when (page) {
        AppPage.HOME -> AppRoutes.TAB_HOME
        AppPage.AGENTS -> AppRoutes.TAB_AGENTS
        AppPage.LIST -> AppRoutes.TAB_CHATS
        AppPage.CONSOLE -> AppRoutes.TAB_CONSOLE
        AppPage.TERMINAL -> AppRoutes.TERMINAL
        AppPage.INBOX -> AppRoutes.INBOX_FULL
        AppPage.CHAT -> AppRoutes.CHAT
        AppPage.SEARCH -> AppRoutes.CHAT_SEARCH
    AppPage.GLOBAL_SEARCH -> AppRoutes.GLOBAL_SEARCH
        AppPage.ARCHIVED -> AppRoutes.CHAT_ARCHIVED
        AppPage.MESSAGE_SOURCE -> AppRoutes.CHAT_SOURCE
        AppPage.CHAT_FILES -> AppRoutes.CHAT_FILES
        AppPage.SETTINGS -> AppRoutes.settings()
        AppPage.DIAGNOSTICS -> null
        AppPage.SSH_KEYS -> AppRoutes.sshKeys()
        AppPage.TABBAR_SETTINGS -> AppRoutes.SETTINGS_TABBAR
        AppPage.HOME_SETTINGS -> AppRoutes.HOME_SETTINGS
        AppPage.RUN_LOG -> AppRoutes.RUN_LOG
        AppPage.AGENT_CREATE -> AppRoutes.AGENT_CREATE
        AppPage.AGENT_MANAGE -> AppRoutes.AGENT_MANAGE
        AppPage.CONSOLE_AGENT -> AppRoutes.CONSOLE_AGENT
        AppPage.CONSOLE_GLOBAL -> AppRoutes.CONSOLE_GLOBAL
        AppPage.CONSOLE_EXTENSIONS -> AppRoutes.CONSOLE_EXTENSIONS
        AppPage.RUNNING_CONFIG -> AppRoutes.CONSOLE_RUNNING
        AppPage.TOOLS -> AppRoutes.CONSOLE_TOOLS
        AppPage.ENVIRONMENTS -> AppRoutes.CONSOLE_ENVS
        AppPage.OFFLOAD -> AppRoutes.CONSOLE_OFFLOAD
        AppPage.CRON -> AppRoutes.CONSOLE_CRON
        AppPage.CRON_EDIT -> AppRoutes.CONSOLE_CRON_EDIT
        AppPage.CONSOLE_HEARTBEAT -> AppRoutes.CONSOLE_HEARTBEAT
        AppPage.DEBUG -> AppRoutes.CONSOLE_DEBUG
        AppPage.VOICE -> AppRoutes.CONSOLE_VOICE
        AppPage.SKILLS -> AppRoutes.CONSOLE_SKILLS
        AppPage.SKILL_POOL -> AppRoutes.CONSOLE_SKILL_POOL
        AppPage.SKILL_POOL_EDIT -> AppRoutes.skillPoolEdit()
        AppPage.SKILL_POOL_BUILTIN -> AppRoutes.skillPoolBuiltin()
        AppPage.SKILL_POOL_IMPORT -> AppRoutes.CONSOLE_SKILL_POOL_IMPORT
        AppPage.MCP -> AppRoutes.CONSOLE_MCP
        AppPage.MODELS -> AppRoutes.CONSOLE_MODELS
        AppPage.PROVIDER_ADD -> AppRoutes.CONSOLE_PROVIDER_ADD
        AppPage.MODEL_DEFAULTS -> AppRoutes.CONSOLE_MODEL_DEFAULTS
        AppPage.LOCAL_MODELS -> AppRoutes.CONSOLE_LOCAL_MODELS
        AppPage.WORKSPACE -> AppRoutes.CONSOLE_WORKSPACE
        AppPage.WORKSPACE_PICKER_AGENT -> AppRoutes.CONSOLE_WORKSPACE_PICKER
        AppPage.WORKSPACE_PICKER_CHAT -> AppRoutes.CHAT_WORKSPACE_PICKER
        AppPage.REMOTE_PATH_PICKER -> AppRoutes.CONSOLE_WORKSPACE_PATHS
        AppPage.GIT -> AppRoutes.CONSOLE_WORKSPACE_GIT
        AppPage.CHECKPOINT -> AppRoutes.CONSOLE_CHECKPOINT
        AppPage.CHECKPOINT_CHAT -> AppRoutes.CONSOLE_CHECKPOINT_CHAT
        AppPage.CHANNEL -> AppRoutes.CONSOLE_CHANNELS
        AppPage.CHANNEL_DETAIL -> AppRoutes.CONSOLE_CHANNEL_DETAIL
        AppPage.SECURITY -> AppRoutes.CONSOLE_SECURITY
        AppPage.ACL -> AppRoutes.CONSOLE_ACL
        AppPage.BACKUP -> AppRoutes.CONSOLE_BACKUP
        AppPage.BACKUP_CREATE -> AppRoutes.CONSOLE_BACKUP_CREATE
        AppPage.LOCAL_PLUGIN_MANAGE -> AppRoutes.LOCAL_PLUGIN_MANAGE
        AppPage.LOCAL_PLUGIN_MARKET -> AppRoutes.LOCAL_PLUGIN_MARKET
        AppPage.LOCAL_PLUGIN_PAGE -> null
        AppPage.DEPENDENCY_UPGRADE -> AppRoutes.CONSOLE_DEPENDENCY
        AppPage.RUNTIME -> AppRoutes.CONSOLE_RUNTIME
        AppPage.RUNTIME_ADVANCED -> AppRoutes.CONSOLE_RUNTIME_ADVANCED
        AppPage.TOKEN_USAGE -> AppRoutes.TOKEN_USAGE
        AppPage.PORTABILITY -> AppRoutes.agentPortability()
        AppPage.AGENT_PROFILE,
        AppPage.AGENT_EDIT,
        AppPage.SKILL_CONFIG,
        AppPage.CHANNEL_CONFIG,
        AppPage.CHANNEL_ACL_PENDING,
        AppPage.CHANNEL_ACL_ACCESS,
        AppPage.MODEL_ADMIN,
        AppPage.PAW_APP_HOST,
        AppPage.WEB_VIEW,
        AppPage.PLUGIN_MANAGE -> null
    }
}

/**
 * 单一 NavHost。一级 tab 根保留各自状态，二级页共用同一个返回栈：
 * 从哪个入口进入就退回哪个入口，不需要为每个 tab 复制一套子页。
 *
 * 底栏是 NavHost 的兄弟节点，固定高度；只有 tab 根自己留出底部空间，
 * 二级页全屏，切换时不会因为 padding 变化而上下跳。
 */
@Composable
fun AppNavHost(
    navController: NavHostController,
    appTabs: List<TabSlot>,
    modifier: Modifier = Modifier,
    tabSwitch: () -> TabSwitch? = { null },
    content: @Composable (AppPage) -> Unit,
) {
    fun direction(initial: NavBackStackEntry, target: NavBackStackEntry): Int =
        tabDirection(appTabs, AppRoutes.tabOfEntry(initial), AppRoutes.tabOfEntry(target))

    fun snapshotDirection(initialRoute: String?, targetRoute: String?): Int? =
        tabSwitchDirection(tabSwitch(), initialRoute, targetRoute, appTabs)

    fun bothTabs(initialRoute: String?, targetRoute: String?): Boolean =
        AppPageRoutes.isTabRoot(initialRoute) && AppPageRoutes.isTabRoot(targetRoute)

    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    // 只在 0/非 0 切换时失效；不要在组合里直接读逐帧动画高度，否则整棵导航树会随输入法重组。
    val imeVisible by remember(imeInsets, density) {
        derivedStateOf { imeInsets.getBottom(density) > 0 }
    }

    NavHost(
        navController = navController,
        startDestination = AppRoutes.TAB_HOME,
        modifier = modifier.fillMaxSize(),
        enterTransition = {
            when {
                bothTabs(initialState.destination.route, targetState.destination.route) ->
                    AppTransitions.tabEnter(direction(initialState, targetState))

                // 从二级页点底栏时两端都不是 tab 根，但方向仍应跟随底栏顺序。
                else -> {
                    val fromSnapshot =
                        snapshotDirection(initialState.destination.route, targetState.destination.route)
                    if (fromSnapshot != null) {
                        AppTransitions.tabEnter(fromSnapshot)
                    } else {
                        AppTransitions.pushEnter()
                    }
                }
            }
        },
        exitTransition = {
            when {
                bothTabs(initialState.destination.route, targetState.destination.route) ->
                    AppTransitions.tabExit(direction(initialState, targetState))

                else -> {
                    val fromSnapshot =
                        snapshotDirection(initialState.destination.route, targetState.destination.route)
                    if (fromSnapshot != null) {
                        AppTransitions.tabExit(fromSnapshot)
                    } else {
                        AppTransitions.pushExit()
                    }
                }
            }
        },
        popEnterTransition = {
            if (bothTabs(initialState.destination.route, targetState.destination.route)) {
                // 回首页是通过 popBackStack 完成的；方向仍按「从哪个 tab 到哪个 tab」，
                // 不能再交换两端的顺序，否则所有回到首页的动作都会被画成前进。
                AppTransitions.tabEnter(direction(initialState, targetState))
            } else {
                AppTransitions.popEnter()
            }
        },
        popExitTransition = {
            if (bothTabs(initialState.destination.route, targetState.destination.route)) {
                AppTransitions.tabExit(direction(initialState, targetState))
            } else {
                AppTransitions.popExit()
            }
        },
        sizeTransform = null,
    ) {
        AppTab.entries.forEach { tab ->
            composable(AppRoutes.tabRoute(tab)) {
                // 底栏始终在 NavHost 外；只有 tab 根需要留出它的高度，
                // 二级页全屏，切换时不会因为 padding 变化而上下跳。
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        // 键盘盖住底栏时不再留它的高度，否则终端键栏会被顶起一条空白。
                        // WebView 全屏时底栏隐藏，同样不能保留占位。
                        .padding(
                            bottom = if (imeVisible || WebViewFullscreen.active) 0.dp
                            else AppTransitions.TAB_BAR_HEIGHT_DP.dp,
                        ),
                ) {
                    content(AppPageRoutes.pageOfTab(tab))
                }
            }
        }
        composable(
            route = AppRoutes.TAB_PLUGIN_PAGE_PATTERN,
            arguments = listOf(
                navArgument("pluginId") { type = NavType.StringType },
                navArgument("pageId") { type = NavType.StringType },
            ),
        ) {
            // 插件 tab 与内建 tab 根一样预留底栏高度。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(
                        bottom = if (imeVisible || WebViewFullscreen.active) 0.dp
                        else AppTransitions.TAB_BAR_HEIGHT_DP.dp,
                    ),
            ) {
                content(AppPage.LOCAL_PLUGIN_PAGE)
            }
        }
        PAGE_DESTINATIONS.forEach { destination ->
            composable(
                route = destination.route,
                arguments = destination.arguments.map { name ->
                    if (name in OPTIONAL_ARGUMENTS) {
                        navArgument(name) {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    } else {
                        navArgument(name) { type = NavType.StringType }
                    }
                },
            ) {
                // 每个目的地自带整屏底色：有的二级页根节点并未铺满，
                // 少了这一层时滑动中的新旧页面会互相透出。
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    content(destination.page)
                }
            }
        }
    }
}