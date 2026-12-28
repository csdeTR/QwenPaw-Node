package io.qwenpaw.node.ui.search

import androidx.annotation.StringRes
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.console.ConsoleCatalog
import io.qwenpaw.node.ui.console.ConsoleEntryId
import io.qwenpaw.node.ui.navigation.AppRoutes

/** 搜索结果的类别，决定分组顺序与标题。 */
enum class GlobalSearchKind { ENTRY, SETTING, ACTION, CHAT }

/** 一条可搜索项。路由为空表示该项在当前状态下不可达，界面置灰。 */
data class GlobalSearchItem(
    val kind: GlobalSearchKind,
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int = 0,
    val titleOverride: String? = null,
    val subtitleOverride: String? = null,
    val route: String? = null,
)

/** 设置页里用户能直接到达的子页。标题复用设置主页的条目文案。 */
enum class GlobalSettingsTarget(val route: String) {
    SERVER(AppRoutes.settings(io.qwenpaw.node.ui.navigation.SettingsOpen.SERVER)),
    TRUSTED(AppRoutes.settings(io.qwenpaw.node.ui.navigation.SettingsOpen.TRUSTED)),
    PROFILE(AppRoutes.settings(io.qwenpaw.node.ui.navigation.SettingsOpen.PROFILE)),
    APPEARANCE(AppRoutes.settings(io.qwenpaw.node.ui.navigation.SettingsOpen.APPEARANCE)),
    MESSAGES(AppRoutes.settings(io.qwenpaw.node.ui.navigation.SettingsOpen.MESSAGES)),
    VOICE(AppRoutes.settings(io.qwenpaw.node.ui.navigation.SettingsOpen.VOICE)),
    BEHAVIOR(AppRoutes.settings(io.qwenpaw.node.ui.navigation.SettingsOpen.BEHAVIOR)),
    LOGS(AppRoutes.settings(io.qwenpaw.node.ui.navigation.SettingsOpen.LOGS)),
    LANGUAGE(AppRoutes.settings(io.qwenpaw.node.ui.navigation.SettingsOpen.LANGUAGE)),
    ABOUT(AppRoutes.settings(io.qwenpaw.node.ui.navigation.SettingsOpen.ABOUT)),
}

/**
 * 全局搜索的可搜索项集合。
 *
 * 功能入口直接取 `ConsoleCatalog.allEntries`，保证与控制台列表同一来源；
 * 设置项只列设置主页真实存在的子页；快捷动作是固定顺序。
 */
object GlobalSearchCatalog {

    val entries: List<GlobalSearchItem> = ConsoleCatalog.allEntries.map { entry ->
        GlobalSearchItem(
            kind = GlobalSearchKind.ENTRY,
            id = "entry:${entry.id.name}",
            titleRes = entry.titleRes,
            subtitleRes = entry.subtitleRes,
            route = io.qwenpaw.node.ui.console.ConsoleEntryRoutes.routeOf(entry.id),
        )
    }

    val settings: List<GlobalSearchItem> = listOf(
        GlobalSearchItem(
            GlobalSearchKind.SETTING, "setting:server", R.string.settings_nav_server,
            route = GlobalSettingsTarget.SERVER.route,
        ),
        GlobalSearchItem(
            GlobalSearchKind.SETTING, "setting:trusted", R.string.settings_nav_trusted,
            route = GlobalSettingsTarget.TRUSTED.route,
        ),
        GlobalSearchItem(
            GlobalSearchKind.SETTING, "setting:profile", R.string.settings_nav_profile,
            R.string.settings_nav_profile_subtitle, route = GlobalSettingsTarget.PROFILE.route,
        ),
        GlobalSearchItem(
            GlobalSearchKind.SETTING, "setting:appearance", R.string.settings_nav_appearance,
            R.string.settings_nav_appearance_subtitle, route = GlobalSettingsTarget.APPEARANCE.route,
        ),
        GlobalSearchItem(
            GlobalSearchKind.SETTING, "setting:messages", R.string.settings_nav_messages,
            R.string.settings_nav_messages_subtitle, route = GlobalSettingsTarget.MESSAGES.route,
        ),
        GlobalSearchItem(
            GlobalSearchKind.SETTING, "setting:voice", R.string.settings_nav_voice,
            R.string.settings_nav_voice_subtitle, route = GlobalSettingsTarget.VOICE.route,
        ),
        GlobalSearchItem(
            GlobalSearchKind.SETTING, "setting:behavior", R.string.settings_nav_behavior,
            R.string.settings_nav_behavior_subtitle, route = GlobalSettingsTarget.BEHAVIOR.route,
        ),
        GlobalSearchItem(
            GlobalSearchKind.SETTING, "setting:logs", R.string.settings_nav_logs,
            R.string.settings_nav_logs_subtitle, route = GlobalSettingsTarget.LOGS.route,
        ),
        GlobalSearchItem(
            GlobalSearchKind.SETTING, "setting:language", R.string.settings_nav_language,
            route = GlobalSettingsTarget.LANGUAGE.route,
        ),
        GlobalSearchItem(
            GlobalSearchKind.SETTING, "setting:about", R.string.settings_nav_about,
            route = GlobalSettingsTarget.ABOUT.route,
        ),
    )

    /** 快捷动作：固定顺序，不走搜索匹配排序。 */
    val actions: List<GlobalSearchItem> = listOf(
        GlobalSearchItem(
            GlobalSearchKind.ACTION, "action:new_chat", R.string.search_action_new_chat,
            R.string.search_action_new_chat_sub, route = "action:new_chat",
        ),
        GlobalSearchItem(
            GlobalSearchKind.ACTION, "action:chat_search", R.string.search_action_chat_search,
            R.string.search_action_chat_search_sub, route = AppRoutes.CHAT_SEARCH,
        ),
        GlobalSearchItem(
            GlobalSearchKind.ACTION, "action:terminal", R.string.search_action_terminal,
            R.string.search_action_terminal_sub, route = AppRoutes.TERMINAL,
        ),
        GlobalSearchItem(
            GlobalSearchKind.ACTION, "action:inbox", R.string.search_action_inbox,
            R.string.search_action_inbox_sub, route = AppRoutes.INBOX_FULL,
        ),
        GlobalSearchItem(
            GlobalSearchKind.ACTION, "action:workspace", R.string.search_action_workspace,
            R.string.search_action_workspace_sub, route = AppRoutes.CONSOLE_WORKSPACE,
        ),
        GlobalSearchItem(
            GlobalSearchKind.ACTION, "action:voice", R.string.search_action_voice,
            R.string.search_action_voice_sub, route = AppRoutes.CONSOLE_VOICE,
        ),
    )

    val all: List<GlobalSearchItem> = entries + settings + actions
}
