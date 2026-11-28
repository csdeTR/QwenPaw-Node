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
        assertEquals(ConsoleEntryId.entries.toSet() - ConsoleEntryId.LOCAL_MODELS, ids.toSet())
    }

    @Test
    fun `all scopes have entries`() {
        ConsoleScopeId.entries.forEach { id ->
            assertTrue(ConsoleCatalog.scope(id).entries.isNotEmpty())
        }
    }

    @Test
    fun `agent and global entries stay in their scopes`() {
        val agent = ConsoleCatalog.scope(ConsoleScopeId.AGENT).entries.map { it.id }.toSet()
        val global = ConsoleCatalog.scope(ConsoleScopeId.GLOBAL).entries.map { it.id }.toSet()
        val extensions = ConsoleCatalog.scope(ConsoleScopeId.EXTENSIONS).entries.map { it.id }.toSet()

        assertTrue(ConsoleEntryId.RUNNING_CONFIG in agent)
        assertTrue(ConsoleEntryId.SKILLS in agent)
        assertTrue(ConsoleEntryId.CRON in agent)
        assertTrue(ConsoleEntryId.SKILL_POOL in global)
        assertTrue(ConsoleEntryId.MODELS in global)
        assertTrue(ConsoleEntryId.ENVIRONMENTS in global)
        assertTrue(ConsoleEntryId.MARKET in extensions)
        assertTrue(ConsoleEntryId.APP_CENTER in extensions)
    }
}
