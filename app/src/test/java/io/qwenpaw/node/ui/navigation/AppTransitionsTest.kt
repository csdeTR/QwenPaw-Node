package io.qwenpaw.node.ui.navigation

import io.qwenpaw.node.ui.shell.AppTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppTransitionsTest {

    private val defaultTabs = listOf(AppTab.HOME, AppTab.AGENTS, AppTab.CHATS, AppTab.CONSOLE)

    @Test
    fun forwardDirectionFollowsBottomBarOrder() {
        assertEquals(1, tabDirection(defaultTabs, AppTab.HOME, AppTab.AGENTS))
        assertEquals(1, tabDirection(defaultTabs, AppTab.CHATS, AppTab.CONSOLE))
        assertEquals(-1, tabDirection(defaultTabs, AppTab.CONSOLE, AppTab.CHATS))
        assertEquals(-1, tabDirection(defaultTabs, AppTab.AGENTS, AppTab.HOME))
    }

    @Test
    fun unknownOrSameTabFallsBackToForward() {
        assertEquals(1, tabDirection(defaultTabs, AppTab.HOME, AppTab.HOME))
        assertEquals(1, tabDirection(defaultTabs, null, AppTab.AGENTS))
        assertEquals(1, tabDirection(defaultTabs, AppTab.HOME, AppTab.INBOX))
        assertEquals(1, tabDirection(emptyList(), AppTab.HOME, AppTab.AGENTS))
    }

    @Test
    fun directionFollowsConfiguredOrderNotEnumOrder() {
        val custom = listOf(AppTab.CONSOLE, AppTab.HOME, AppTab.AGENTS, AppTab.CHATS)
        assertEquals(1, tabDirection(custom, AppTab.CONSOLE, AppTab.HOME))
        assertEquals(-1, tabDirection(custom, AppTab.HOME, AppTab.CONSOLE))
    }

    @Test
    fun tabSwitchFromSecondaryPageUsesBottomBarOrder() {
        val snapshot = TabSwitch(
            fromRoute = "settings?open={open}",
            from = AppTab.CONSOLE,
            to = AppTab.HOME,
            targetRoute = "tab/home",
        )
        assertEquals(
            -1,
            tabSwitchDirection(snapshot, "settings?open={open}", "tab/home", defaultTabs),
        )
        val forward = TabSwitch(
            fromRoute = "tab/home",
            from = AppTab.HOME,
            to = AppTab.CONSOLE,
            targetRoute = "tab/console",
        )
        assertEquals(
            1,
            tabSwitchDirection(forward, "tab/home", "tab/console", defaultTabs),
        )
    }

    @Test
    fun tabSwitchOnlyAppliesToMatchingRoutes() {
        val snapshot = TabSwitch("settings", AppTab.CONSOLE, AppTab.HOME, "tab/home")
        // 路由或目标对不上时不能套用，否则其它跳转会被误画成底栏滑动。
        assertEquals(null, tabSwitchDirection(snapshot, "chat/1", "tab/home", defaultTabs))
        assertEquals(null, tabSwitchDirection(snapshot, "settings", "tab/console", defaultTabs))
        assertEquals(null, tabSwitchDirection(null, "settings", "tab/home", defaultTabs))
        // 起点未知或 tab 已被移除时退回默认 push。
        assertEquals(null, tabSwitchDirection(snapshot.copy(from = null), "settings", "tab/home", defaultTabs))
        assertEquals(null, tabSwitchDirection(snapshot, "settings", "tab/home", emptyList()))
    }

    @Test
    fun tabBarHeightIsFixedIndependentOfDestination() {
        // 底栏是 NavHost 的兄弟节点，高度不随页面变化；这个常量被各 tab 根用来留白。
        assertEquals(62, AppTransitions.TAB_BAR_HEIGHT_DP)
        assertEquals(260, AppTransitions.TAB_DURATION_MS)
        assertEquals(240, AppTransitions.PAGE_DURATION_MS)
        assertTrue(AppTransitions.TAB_DURATION_MS > AppTransitions.PAGE_DURATION_MS)
    }

    @Test
    fun overlayCounterReportsOnlyFirstEnterAndLastExit() {
        val events = mutableListOf<Boolean>()
        val counter = OverlayActiveCounter { events += it }

        counter.enter()
        counter.enter()
        counter.exit()
        assertEquals(listOf(true), events)

        counter.exit()
        assertEquals(listOf(true, false), events)

        // 已经归零时重复退出不能再次回调。
        counter.exit()
        assertEquals(listOf(true, false), events)
    }

    @Test
    fun interruptedOverlayTransitionKeepsHostActiveUntilOldContentLeaves() {
        val events = mutableListOf<Boolean>()
        val counter = OverlayActiveCounter { events += it }

        // 旧内容退出、新内容进入：计数短暂为 2，旧内容离屏后仍保持 active。
        counter.enter()
        counter.enter()
        counter.exit()
        assertTrue(events.last())
        counter.exit()
        assertEquals(listOf(true, false), events)
    }
}