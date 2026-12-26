package io.qwenpaw.node.ui.plugins

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginConfigTextTest {
    @Test
    fun `空对象保持为可解析的配置`() {
        val text = formatServerConfig(JsonObject(emptyMap()))
        assertEquals("{}", text)
        assertTrue(isConfigDraftValid(text))
    }

    @Test
    fun `嵌套对象按两空格缩进`() {
        val config = buildJsonObject {
            put("enabled", true)
            put("nested", buildJsonObject { put("limit", 3) })
        }
        val text = formatServerConfig(config)
        assertTrue(text.contains("\n"))
        assertTrue(text.contains("  \"enabled\": true"))
        assertTrue(isConfigDraftValid(text))
        assertEquals(config, configObjectOf(text))
    }

    @Test
    fun `格式化结果可往返解析`() {
        val text = formatServerConfig(
            Json.parseToJsonElement("""{"a":[1,2],"b":"中文"}"""),
        )
        assertEquals("""{"a":[1,2],"b":"中文"}""", configObjectOf(text).toString())
    }

    @Test
    fun `非对象文本不通过校验`() {
        assertFalse(isConfigDraftValid("[1,2]"))
        assertFalse(isConfigDraftValid(""))
        assertFalse(isConfigDraftValid("{"))
    }
}
