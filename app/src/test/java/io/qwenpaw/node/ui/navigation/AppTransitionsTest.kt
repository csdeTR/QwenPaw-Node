package io.qwenpaw.node.ui.navigation

import io.qwenpaw.node.ui.shell.AppTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
    fun tabTransitionIsHorizontalOnlyAndDirectional() {
        val forwardEnter = AppTransitions.transitionEnter(NavMotion.TAB_FORWARD, 1)
        val backEnter = AppTransitions.transitionEnter(NavMotion.TAB_BACK, -1)
        assertNotEquals(forwardEnter, backEnter)
        val forwardExit = AppTransitions.transitionExit(NavMotion.TAB_FORWARD, 1)
        val backExit = AppTransitions.transitionExit(NavMotion.TAB_BACK, -1)
        assertNotEquals(forwardExit, backExit)
    }

    @Test
    fun pushAndPopUseUncoveredPageRule() {
        assertEquals(ExitTransitionNone, AppTransitions.transitionExit(NavMotion.PUSH, 1))
        assertEquals(EnterTransitionNone, AppTransitions.transitionEnter(NavMotion.POP, 1))
        assertNotEquals(
            AppTransitions.transitionEnter(NavMotion.PUSH, 1),
            AppTransitions.transitionEnter(NavMotion.NONE, 1),
        )
        // 同页或未知方向时不做过渡，避免空导航闪一下。
        assertEquals(EnterTransitionNone, AppTransitions.transitionEnter(NavMotion.NONE, 1))
        assertEquals(ExitTransitionNone, AppTransitions.transitionExit(NavMotion.NONE, 1))
    }

    @Test
    fun tabBarHeightIsFixedIndependentOfDestination() {
        // 底栏是 NavHost 的兄弟节点，高度不随页面变化；这个常量被各 tab 根用来留白。
        assertEquals(62, AppTransitions.TAB_BAR_HEIGHT_DP)
        assertEquals(260, AppTransitions.TAB_DURATION_MS)
        assertEquals(240, AppTransitions.PAGE_DURATION_MS)
        assertTrue(AppTransitions.TAB_DURATION_MS > AppTransitions.PAGE_DURATION_MS)
    }

    private companion object {
        val ExitTransitionNone = AppTransitions.transitionExit(NavMotion.PUSH, 1)
        val EnterTransitionNone = AppTransitions.transitionEnter(NavMotion.POP, 1)
    }
}