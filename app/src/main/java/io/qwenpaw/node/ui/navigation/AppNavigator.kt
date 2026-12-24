package io.qwenpaw.node.ui.navigation

import androidx.compose.runtime.Stable
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import io.qwenpaw.node.ui.shell.AppTab
import io.qwenpaw.node.ui.shell.TabSlot

/**
 * 导航动作的唯一入口。页面只调用这里，不直接改状态、不自己维护 parentOf。
 *
 * 一级 tab 用 Navigation 的 saveState/restoreState 保存各自的页面状态；
 * 二级页一律 push 到当前栈顶，返回交给 NavController。tab 根处的返回
 * 由 [back] 按 [TabHistory] 回到上一个看过的 tab。
 */
@Stable
class AppNavigator(
    private val navController: NavHostController,
    private val tabs: () -> List<TabSlot>,
    private val history: () -> TabHistory,
    private val onHistoryChange: (TabHistory) -> Unit,
) {
    private var pendingTabSwitch: TabSwitch? = null

    val currentRoute: String?
        get() = navController.currentDestination?.route

    val currentTab: TabSlot?
        get() = navController.currentBackStackEntry?.let { AppRoutes.tabOfEntry(it) }

    /** 最近一次底栏点击的起止快照；NavHost 用它给“二级页 → tab 根”取方向。 */
    fun tabSwitchSnapshot(): TabSwitch? = pendingTabSwitch

    /** 底栏点击。当前就在该 tab 根时不重复入栈。 */
    fun openTab(slot: TabSlot) {
        // 从二级页点底栏时 currentTab 为空；方向上仍应把被盖住的 tab 当作起点，
        // 否则去首页永远按“向右”画。返回栈里最近的一级页就是那个起点。
        val from = currentTab ?: navController.currentBackStack.value
            .asReversed()
            .firstNotNullOfOrNull { AppRoutes.tabOfEntry(it) }
        if (from == slot) {
            pendingTabSwitch = null
            return
        }
        history().retain(tabs()).let { kept ->
            onHistoryChange(kept.fallback(slot).visit(slot))
        }
        val fromRoute = currentRoute
        navigateTab(slot)
        pendingTabSwitch = TabSwitch(fromRoute, from, slot, destinationPatternOf(slot))
    }

    /** 进入二级页。 */
    fun open(route: String) {
        navController.navigate(route) {
            launchSingleTop = true
        }
    }

    /**
     * 把当前二级页替换成另一个路由（如检查点里由状态驱动的只读对话页）。
     * 仍按 push 处理，避免用户看到页面先退再进。
     */
    fun replace(route: String) {
        navController.navigate(route) {
            popUpTo(currentRoute ?: return@navigate) { inclusive = true }
            launchSingleTop = true
        }
    }

    /** @return true 表示在返回栈中找到了目标路由并弹回。 */
    fun popTo(route: String, inclusive: Boolean = false): Boolean =
        navController.popBackStack(route, inclusive)

    /**
     * 系统返回或页面顶栏返回。
     *
     * @return true 表示已消费；false 表示已在最底层，可交给系统退出。
     */
    fun back(): Boolean {
        val tab = currentTab
        if (tab != null) {
            val retained = history().retain(tabs())
            val (next, previous) = retained.back()
            if (previous != null && previous != tab) {
                onHistoryChange(next)
                pendingTabSwitch = null
                navigateTab(previous)
                return true
            }
            if (tab != TabSlot.Builtin(AppTab.HOME)) {
                onHistoryChange(retained.visit(TabSlot.Builtin(AppTab.HOME)))
                pendingTabSwitch = null
                navigateTab(TabSlot.Builtin(AppTab.HOME))
                return true
            }
            return false
        }
        return navController.popBackStack()
    }

    /** 当前 tab 被底栏配置移除：清掉这一支页面，回首页。 */
    fun ensureTabAvailable(tabs: List<TabSlot>) {
        val tab = currentTab
        if (tab != null && tab !in tabs) {
            val home = TabSlot.Builtin(AppTab.HOME)
            onHistoryChange(history().retain(tabs).fallback(home).visit(home))
            pendingTabSwitch = null
            navigateTab(home)
        }
    }

    fun syncTabHistory() {
        currentTab?.let { tab ->
            val next = history().retain(tabs()).fallback(tab).visit(tab)
            if (next != history()) onHistoryChange(next)
        }
    }

    private fun navigateTab(tab: TabSlot) {
        navController.navigate(routeOf(tab)) {
            // 首页始终是图起点；切 tab 只在起点之上保留当前根，
            // 其余 tab 根用 saveState 记住滚动位置与页内状态。
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    private fun routeOf(tab: TabSlot): String = when (tab) {
        is TabSlot.Builtin -> AppRoutes.tabRoute(tab.tab)
        is TabSlot.Plugin -> AppRoutes.tabPluginRoute(tab.pluginId, tab.pageId)
    }

    /** 转场快照比较的是目的地模式；插件 tab 的具体参数不进模式。 */
    private fun destinationPatternOf(tab: TabSlot): String = when (tab) {
        is TabSlot.Builtin -> AppRoutes.tabRoute(tab.tab)
        is TabSlot.Plugin -> AppRoutes.TAB_PLUGIN_PAGE_PATTERN
    }
}