package io.qwenpaw.node.ui.console

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 控制台入口表：唯一覆盖、作用域归属固定。 */
class ConsoleCatalogTest {

    @Test
    fun `every entry appears exactly once`() {
        val ids = ConsoleCatalog.entryIds
        assertEquals(ids.size, ids.toSet().size)
        // 本地模型已在模型与提供商页实现，不再单列控制台入口。
        // Git/检查点已移到工作区，浏览器诊断移到本机设置，终端只保留底栏自选入口。
        assertEquals(
            ConsoleEntryId.entries.toSet() -
                setOf(
                    ConsoleEntryId.LOCAL_MODELS,
                    ConsoleEntryId.GIT,
                    ConsoleEntryId.CHECKPOINT,
                    ConsoleEntryId.BROWSER,
                    ConsoleEntryId.TERMINAL,
                ),
            ids.toSet(),
        )
    }

    @Test
    fun `all scopes have entries`() {
        ConsoleScopeId.entries.forEach { id ->
            assertTrue(ConsoleCatalog.scope(id).entries.isNotEmpty())
        }
    }

    @Test
    fun `agent scope follows console order`() {
        assertEquals(
            listOf(
                ConsoleEntryId.CRON,
                ConsoleEntryId.CHANNELS,
                ConsoleEntryId.HEARTBEAT,
                ConsoleEntryId.SKILLS,
                ConsoleEntryId.TOOLS,
                ConsoleEntryId.MCP,
                ConsoleEntryId.ACP,
                ConsoleEntryId.IMPORT,
                ConsoleEntryId.RUNNING_CONFIG,
                // App 独有项置末；Git 与检查点已移到工作区页。
                ConsoleEntryId.WORKSPACE,
            ),
            ConsoleCatalog.scope(ConsoleScopeId.AGENT).entries.map { it.id },
        )
    }

    @Test
    fun `global scope follows console order`() {
        assertEquals(
            listOf(
                ConsoleEntryId.AGENTS,
                ConsoleEntryId.MODELS,
                ConsoleEntryId.SKILL_POOL,
                ConsoleEntryId.ENVIRONMENTS,
                ConsoleEntryId.SECURITY,
                ConsoleEntryId.ACL,
                ConsoleEntryId.OFFLOAD,
                ConsoleEntryId.TOKEN_USAGE,
                ConsoleEntryId.BACKUP,
                ConsoleEntryId.DEBUG,
                ConsoleEntryId.VOICE,
                // 浏览器诊断移到本机设置，终端只保留底栏自选入口。
            ),
            ConsoleCatalog.scope(ConsoleScopeId.GLOBAL).entries.map { it.id },
        )
    }

    @Test
    fun `extensions keep market and app center`() {
        val extensions = ConsoleCatalog.scope(ConsoleScopeId.EXTENSIONS).entries.map { it.id }
        assertEquals(
            listOf(
                ConsoleEntryId.MARKET,
                ConsoleEntryId.APP_CENTER,
                ConsoleEntryId.EXTERNAL_RUNTIME,
            ),
            extensions,
        )
        assertTrue(ConsoleEntryId.HEARTBEAT in ConsoleCatalog.entryIds)
    }
}
