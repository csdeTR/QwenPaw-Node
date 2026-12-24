package io.qwenpaw.node.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalizedTextTest {

    @Test
    fun `exact tag wins`() {
        val values = mapOf("zh-CN" to "中文", "en-US" to "English")
        assertEquals("中文", pickLocalized(values, "zh-CN"))
    }

    @Test
    fun `language prefix matches regional tag`() {
        val values = mapOf("zh" to "中文", "en" to "English")
        assertEquals("中文", pickLocalized(values, "zh-TW"))
    }

    @Test
    fun `missing language falls back to english`() {
        val values = mapOf("en-US" to "English", "ja-JP" to "日本語")
        assertEquals("English", pickLocalized(values, "fr-FR"))
    }

    @Test
    fun `underscore keys are normalized`() {
        assertEquals("中文", pickLocalized(mapOf("zh_CN" to "中文"), "zh-CN"))
    }

    @Test
    fun `blank values do not win`() {
        assertNull(pickLocalized(mapOf("zh-CN" to " ", "en" to ""), "zh-CN"))
    }

    @Test
    fun `paw app falls back to default description`() {
        val app = PawAppDto(description = "default")
        assertEquals("default", app.localizedDescription("zh-CN"))
        assertEquals("英文", app.copy(descriptionI18n = mapOf("en-US" to "英文")).localizedDescription("zh-CN"))
    }

    @Test
    fun `market locale returns localized category and description`() {
        val entry = PluginMarketEntryDto(
            locales = mapOf(
                "zh" to PluginMarketLocaleDto(description = "描述", category = "应用"),
                "en" to PluginMarketLocaleDto(description = "Description", category = "App"),
            ),
        )
        assertEquals("描述", entry.localizedDescription("zh-CN"))
        assertEquals("应用", entry.localizedCategory("zh-CN"))
        assertEquals("Description", entry.localizedDescription("de-DE"))
    }
}
