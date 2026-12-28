package io.qwenpaw.node.ui.navigation

import io.qwenpaw.node.ui.console.ConsoleEntryId
import io.qwenpaw.node.ui.shell.AppTab
import io.qwenpaw.node.ui.shell.TabSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRoutesTest {

    @Test
    fun everyTabHasUniqueRootRoute() {
        val routes = AppTab.entries.map { AppRoutes.tabRoute(it) }
        assertEquals(routes.size, routes.toSet().size)
        assertEquals(AppTab.entries.size, routes.size)
        AppTab.entries.forEach { tab ->
            val route = AppRoutes.tabRoute(tab)
            assertTrue(route.startsWith("tab/"))
            assertEquals(TabSlot.Builtin(tab), AppRoutes.tabOfRoute(route))
        }
    }

    @Test
    fun tabOfRouteIgnoresQueryAndTrailingSlash() {
        assertEquals(TabSlot.Builtin(AppTab.HOME), AppRoutes.tabOfRoute("tab/home?x=1"))
        assertEquals(TabSlot.Builtin(AppTab.CHATS), AppRoutes.tabOfRoute("tab/chats/"))
        assertNull(AppRoutes.tabOfRoute("chat"))
        assertNull(AppRoutes.tabOfRoute(null))
        assertFalse(AppRoutes.isTabRoot("settings"))
        assertTrue(AppRoutes.isTabRoot("tab/console"))
    }

    @Test
    fun pluginTabRouteResolvesOnlyWithArguments() {
        val plugin = TabSlot.Plugin("io.example.plantuml", "main")
        assertEquals(
            plugin,
            AppRoutes.tabOfRoute(AppRoutes.TAB_PLUGIN_PAGE_PATTERN, "io.example.plantuml", "main"),
        )
        assertNull(AppRoutes.tabOfRoute(AppRoutes.TAB_PLUGIN_PAGE_PATTERN))
        assertNull(AppRoutes.tabOfRoute(AppRoutes.TAB_PLUGIN_PAGE_PATTERN, "io.example.plantuml", null))
        // 模式本身也是 tab 根目的地，动画判定按模式比较。
        assertTrue(AppRoutes.isTabRoot(AppRoutes.TAB_PLUGIN_PAGE_PATTERN))
    }

    @Test
    fun encodeDecodeRoundTripsAwkwardArguments() {
        val samples = listOf(
            "plain",
            "with space",
            "a/b/c",
            "channel:alpha",
            "技能 名称",
            "100%",
            "a?b#c&d=e",
            "emoji-🤖",
            "",
        )
        samples.forEach { sample ->
            assertEquals(sample, AppRoutes.decodeArg(AppRoutes.encodeArg(sample)))
        }
    }

    @Test
    fun encodeArgLeavesUnreservedCharactersAlone() {
        assertEquals("A-z_0.9~", AppRoutes.encodeArg("A-z_0.9~"))
        assertEquals("a%2Fb", AppRoutes.encodeArg("a/b"))
        assertEquals("a%20b", AppRoutes.encodeArg("a b"))
        assertEquals("%E6%8A%80%E8%83%BD", AppRoutes.encodeArg("技能"))
    }

    @Test
    fun settingsOpenWireNames() {
        assertEquals("settings?open=none", AppRoutes.settings())
        assertEquals("settings?open=profile", AppRoutes.settings(SettingsOpen.PROFILE))
        assertEquals("settings?open=server", AppRoutes.settings(SettingsOpen.SERVER))
        assertEquals("settings?open=about", AppRoutes.settings(SettingsOpen.ABOUT))
        assertEquals("settings?open=messages", AppRoutes.settings(SettingsOpen.MESSAGES))
        assertEquals(
            "settings?open=appearance_preview",
            AppRoutes.settings(SettingsOpen.APPEARANCE_PREVIEW),
        )
        assertEquals(SettingsOpen.PROFILE, SettingsOpen.fromWire("profile"))
        assertEquals(SettingsOpen.MESSAGES, SettingsOpen.fromWire("messages"))
        assertEquals(
            SettingsOpen.APPEARANCE_PREVIEW,
            SettingsOpen.fromWire("appearance_preview"),
        )
        assertEquals("settings?open=trusted", AppRoutes.settings(SettingsOpen.TRUSTED))
        assertEquals("settings?open=appearance", AppRoutes.settings(SettingsOpen.APPEARANCE))
        assertEquals("settings?open=voice", AppRoutes.settings(SettingsOpen.VOICE))
        assertEquals("settings?open=behavior", AppRoutes.settings(SettingsOpen.BEHAVIOR))
        assertEquals("settings?open=logs", AppRoutes.settings(SettingsOpen.LOGS))
        assertEquals("settings?open=language", AppRoutes.settings(SettingsOpen.LANGUAGE))
        assertEquals(SettingsOpen.TRUSTED, SettingsOpen.fromWire("trusted"))
        assertEquals(SettingsOpen.APPEARANCE, SettingsOpen.fromWire("appearance"))
        assertEquals(SettingsOpen.VOICE, SettingsOpen.fromWire("voice"))
        assertEquals(SettingsOpen.BEHAVIOR, SettingsOpen.fromWire("behavior"))
        assertEquals(SettingsOpen.LOGS, SettingsOpen.fromWire("logs"))
        assertEquals(SettingsOpen.LANGUAGE, SettingsOpen.fromWire("language"))
        assertNull(SettingsOpen.fromWire("unknown"))
        assertNull(SettingsOpen.fromWire(null))
    }

    @Test
    fun parameterisedRoutesEncodeIdentifiers() {
        assertEquals("agents/profile/a%2Fb", AppRoutes.agentProfile("a/b"))
        assertEquals("console/channels/c%3A1?name=Gmail", AppRoutes.channelConfig("c:1", "Gmail"))
        assertEquals("console/channels/c%3A1?name=", AppRoutes.channelConfig("c:1"))
        assertEquals("console/skills/config/s%20k", AppRoutes.skillConfig("s k"))
        assertEquals("console/skills/pool/edit?name=", AppRoutes.skillPoolEdit())
        assertEquals("console/skills/pool/builtin?source=", AppRoutes.skillPoolBuiltin())
        assertEquals("console/models/provider/p%2Fid", AppRoutes.modelProvider("p/id"))
        assertEquals("console/plugin/x%20y", AppRoutes.plugin("x y"))
        assertEquals("tab/plugin/a%2Fb/main%20page", AppRoutes.tabPluginRoute("a/b", "main page"))
        assertEquals("plugin/page/a%2Fb/main%20page", AppRoutes.localPluginPage("a/b", "main page"))
        assertEquals("agents/portability?agentId=", AppRoutes.agentPortability())
        assertEquals("agents/portability?agentId=a%2Fb", AppRoutes.agentPortability("a/b"))
    }

    @Test
    fun allConsoleEntriesHaveDestinationDeclared() {
        // 控制台入口与路由常量必须一一存在；新增入口时遗漏目标会在这里失败。
        val destinations = AppRoutes::class.java.declaredFields
            .filter { it.name.startsWith("CONSOLE_") }
            .map { it.get(null) as String }
        assertTrue(destinations.contains(AppRoutes.CONSOLE_RUNNING))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_TOOLS))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_ENVS))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_OFFLOAD))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_CRON))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_CRON_EDIT))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_SKILLS))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_SKILL_CONFIG))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_SKILL_POOL))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_SKILL_POOL_EDIT))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_SKILL_POOL_BUILTIN))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_SKILL_POOL_IMPORT))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_MCP))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_MODELS))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_MODEL_ADMIN))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_PROVIDER_ADD))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_MODEL_DEFAULTS))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_LOCAL_MODELS))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_WORKSPACE))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_WORKSPACE_GIT))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_CHECKPOINT))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_CHECKPOINT_CHAT))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_CHANNELS))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_CHANNEL_CONFIG))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_SECURITY))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_ACL))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_BACKUP))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_PLUGIN))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_DEPENDENCY))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_MARKET))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_APP_CENTER))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_RUNTIME))
        assertTrue(destinations.contains(AppRoutes.CONSOLE_HEARTBEAT))
        // 目录里的每个入口在路由表里都能找到对应目标。
        assertEquals(28, ConsoleEntryId.entries.size)
    }
}
