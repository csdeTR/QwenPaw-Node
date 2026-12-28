package io.qwenpaw.node.ui.navigation

import io.qwenpaw.node.ui.console.ConsoleCatalog
import io.qwenpaw.node.ui.console.ConsoleEntryId
import io.qwenpaw.node.ui.shell.AppTab
import io.qwenpaw.node.ui.shell.TabSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页面覆盖：每个 AppPage 要么有固定路由，要么有明确的参数化构造器，
 * 不允许出现「枚举里有、导航里到不了」的页面。
 */
class AppPageRouteCoverageTest {

    private val parameterised = setOf(
        AppPage.AGENT_PROFILE,
        AppPage.AGENT_EDIT,
        AppPage.DIAGNOSTICS,
        AppPage.SKILL_CONFIG,
        AppPage.CHANNEL_CONFIG,
        AppPage.CHANNEL_ACL_PENDING,
        AppPage.CHANNEL_ACL_ACCESS,
        AppPage.MODEL_ADMIN,
        AppPage.PLUGIN_MANAGE,
        AppPage.LOCAL_PLUGIN_PAGE,
        AppPage.PAW_APP_HOST,
        AppPage.WEB_VIEW,
    )

    @Test
    fun everyPageIsReachable() {
        val missing = AppPage.entries.filter { page ->
            AppPageRoutes.routeOf(page) == null && page !in parameterised
        }
        assertEquals(emptyList<AppPage>(), missing)
    }

    @Test
    fun parameterisedPagesUseDedicatedBuilders() {
        assertTrue(AppRoutes.agentProfile("x").startsWith("agents/profile/"))
        assertTrue(AppRoutes.agentEdit("x").startsWith("agents/edit/"))
        assertTrue(AppRoutes.diagnostics("x").startsWith("settings/diagnostics?instance="))
        assertTrue(AppRoutes.skillConfig("x").startsWith("console/skills/config/"))
        assertTrue(AppRoutes.channelConfig("x").startsWith("console/channels/"))
        assertTrue(
            AppRoutes.channelAclPending("x").startsWith("console/channels/acl/pending?channel="),
        )
        assertTrue(
            AppRoutes.channelAclAccess("x").startsWith("console/channels/acl/access?channel="),
        )
        assertTrue(AppRoutes.modelProvider("x").startsWith("console/models/provider/"))
        assertTrue(AppRoutes.plugin("x").startsWith("console/plugin/"))
        assertTrue(AppRoutes.localPluginPage("x", "y").startsWith("plugin/page/"))
        assertTrue(AppRoutes.webPage("https://a.example/b?x=1&y=2").startsWith("web?url=https%3A%2F%2Fa.example"))
    }

    /**
     * 控制台之外的上下文入口。这些页面刻意不放进控制台目录：
     * 入口挂在工作区、首页或模型页里，放两处会让同一页面出现两个入口。
     */
    private val contextualEntryEntrances = mapOf(
        ConsoleEntryId.GIT to "工作区页面的 Git 入口",
        ConsoleEntryId.CHECKPOINT to "工作区页面的检查点入口",
        ConsoleEntryId.LOCAL_MODELS to "模型页选择本机供应商后进入",
        ConsoleEntryId.TERMINAL to "首页与聊天页的终端入口",
    )

    /**
     * 入口可达性：每个 ConsoleEntryId 要么出现在 ConsoleCatalog 的目录里，
     * 要么在上下文入口表中有明确归属。新增枚举后两处都不加，这条会直接失败，
     * 避免再次出现「页面存在但入口不可达」。
     */
    @Test
    fun everyConsoleEntryIdHasAnEntrance() {
        val catalogued = ConsoleCatalog.entryIds.toSet()
        val missing = ConsoleEntryId.entries.filter {
            it !in catalogued && it !in contextualEntryEntrances
        }
        assertEquals(emptyList<ConsoleEntryId>(), missing)
        // 目录项不得重复，否则同一入口会在多个作用域出现两次。
        assertEquals(catalogued.size, ConsoleCatalog.entryIds.size)
    }

    @Test
    fun tabPagesMapToTabRoots() {
        AppTab.entries.forEach { tab ->
            val route = AppRoutes.tabRoute(tab)
            assertEquals(TabSlot.Builtin(tab), AppRoutes.tabOfRoute(route))
            assertTrue(AppPageRoutes.isTabPage(AppPageRoutes.pageOfTab(tab)))
            assertEquals(AppPageRoutes.pageOfTab(tab), AppPageRoutes.pageOfPattern(route))
        }
        assertEquals(6, AppTab.entries.size)
    }

    @Test
    fun nonTabPagesAreNotTabRoots() {
        AppPage.entries.filterNot { AppPageRoutes.isTabPage(it) }.forEach { page ->
            val route = AppPageRoutes.routeOf(page)
            if (route != null) {
                assertNull(AppRoutes.tabOfRoute(route))
            }
        }
    }

    @Test
    fun terminalAndInboxAreBothTabRootsAndFullscreenPages() {
        assertNotNull(AppRoutes.tabOfRoute(AppRoutes.TAB_TERMINAL))
        assertEquals(AppRoutes.TERMINAL, AppPageRoutes.routeOf(AppPage.TERMINAL))
        assertNull(AppRoutes.tabOfRoute(AppRoutes.TERMINAL))

        assertNotNull(AppRoutes.tabOfRoute(AppRoutes.TAB_INBOX))
        assertEquals(AppRoutes.INBOX_FULL, AppPageRoutes.routeOf(AppPage.INBOX))
        assertNull(AppRoutes.tabOfRoute(AppRoutes.INBOX_FULL))
    }

    @Test
    fun tabOfPageMatchesBottomBarEntry() {
        assertEquals(TabSlot.Builtin(AppTab.HOME), AppRoutes.tabOfRoute(AppPageRoutes.routeOf(AppPage.HOME)))
        assertEquals(TabSlot.Builtin(AppTab.AGENTS), AppRoutes.tabOfRoute(AppPageRoutes.routeOf(AppPage.AGENTS)))
        assertEquals(TabSlot.Builtin(AppTab.CHATS), AppRoutes.tabOfRoute(AppPageRoutes.routeOf(AppPage.LIST)))
        assertEquals(TabSlot.Builtin(AppTab.CONSOLE), AppRoutes.tabOfRoute(AppPageRoutes.routeOf(AppPage.CONSOLE)))
    }

    @Test
    fun pageOfSlotMapsBuiltinAndPluginPages() {
        assertEquals(AppPage.HOME, AppPageRoutes.pageOfSlot(TabSlot.Builtin(AppTab.HOME)))
        assertEquals(
            AppPage.LOCAL_PLUGIN_PAGE,
            AppPageRoutes.pageOfSlot(TabSlot.Plugin("io.example.plantuml", "main")),
        )
    }
}
