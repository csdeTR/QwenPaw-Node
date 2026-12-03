package io.qwenpaw.node.ui.agents

import io.qwenpaw.node.data.model.AgentBackendDto
import io.qwenpaw.node.data.model.HarnessProviderDto
import io.qwenpaw.node.data.model.PluginCatalogEntryDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 第三方后端按 plugin_id 对齐 Harness provider 与待安装插件。 */
class HarnessBackendMatchTest {

    @Test
    fun `plugin id wins over backend id`() {
        assertEquals(
            "claude-code-plugin",
            harnessBackendKey(AgentBackendDto(id = "claude-code", pluginId = "claude-code-plugin")),
        )
        assertEquals("codex", harnessBackendKey(AgentBackendDto(id = "codex", pluginId = null)))
        assertEquals("codex", harnessBackendKey(AgentBackendDto(id = "codex", pluginId = " ")))
    }

    @Test
    fun `provider matches by id or plugin id`() {
        val byPlugin = HarnessProviderDto(id = "p1", pluginId = "claude-code-plugin")
        val byId = HarnessProviderDto(id = "codex", pluginId = "")
        val backend = AgentBackendDto(id = "claude-code", pluginId = "claude-code-plugin")
        assertEquals(byPlugin, harnessProviderFor(backend, listOf(byPlugin)))
        assertEquals(
            byId,
            harnessProviderFor(AgentBackendDto(id = "codex"), listOf(byId)),
        )
        assertNull(harnessProviderFor(AgentBackendDto(id = "other"), listOf(byPlugin, byId)))
    }

    @Test
    fun `probe result without plugin id still matches by backend id`() {
        val probed = HarnessProviderDto(
            id = "qoder",
            name = "Qoder",
            installed = true,
            available = true,
        )
        val backend = AgentBackendDto(id = "qoder", pluginId = "qwenpaw-harness-qoder")
        assertEquals(probed, harnessProviderFor(backend, listOf(probed)))
    }

    @Test
    fun `installable matches plugin id or catalog id`() {
        val entry = PluginCatalogEntryDto(id = "catalog-1", pluginId = "claude-code-plugin")
        assertEquals(
            entry,
            harnessInstallableFor(
                AgentBackendDto(id = "claude-code", pluginId = "claude-code-plugin"),
                listOf(entry),
            ),
        )
        assertNull(
            harnessInstallableFor(AgentBackendDto(id = "missing"), listOf(entry)),
        )
    }
}
