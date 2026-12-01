package io.qwenpaw.node.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LanguageCatalogTest {

    @Test
    fun `首屏预选英文系统选 English`() {
        assertEquals("en", LanguageCatalog.preselectTag("en", setOf("zh-CN", "en")))
        assertEquals("en", LanguageCatalog.preselectTag("EN", setOf("en")))
    }

    @Test
    fun `其余系统语言预选简体中文`() {
        assertEquals("zh-CN", LanguageCatalog.preselectTag("fr", setOf("zh-CN", "en")))
        assertEquals("zh-CN", LanguageCatalog.preselectTag("zh", setOf("zh-CN")))
        assertEquals("zh-CN", LanguageCatalog.preselectTag("en", setOf("zh-CN")))
        assertEquals("zh-CN", LanguageCatalog.preselectTag(null, setOf("zh-CN")))
    }

    @Test
    fun `覆盖率按内置英语键集计算`() {
        assertEquals(66, LanguageCatalog.coverageOf(setOf("a", "b"), setOf("a", "b", "c")))
        assertEquals(100, LanguageCatalog.coverageOf(setOf("a", "b", "c"), setOf("a", "b", "c")))
        assertEquals(0, LanguageCatalog.coverageOf(setOf("x"), setOf("a", "b")))
        assertNull(LanguageCatalog.coverageOf(setOf("a"), null))
    }

    @Test
    fun `内置标签判断`() {
        assertEquals(true, LanguageCatalog.isBuiltInTag("zh-CN"))
        assertEquals(true, LanguageCatalog.isBuiltInTag(null))
        assertEquals(false, LanguageCatalog.isBuiltInTag("en"))
        assertEquals(false, LanguageCatalog.isBuiltInTag("ja"))
    }
}
