package io.qwenpaw.node.ui.settings

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 规则级编辑只动 `disabled_rules` 与 `custom_rules`，其余键保持原样。 */
class SecurityRuleEditTest {

    private val json = Json { ignoreUnknownKeys = true }
    private fun obj(text: String) = json.parseToJsonElement(text).jsonObject

    @Test
    fun `disable adds rule and enable removes it`() {
        val raw = obj("""{"enabled":true,"disabled_rules":["b"],"future":{"x":1}}""")
        val disabled = applyRuleEnabled(raw, "a", enabled = false)
        assertEquals(listOf("a", "b"), disabled["disabled_rules"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertTrue(disabled.containsKey("future"))

        val enabled = applyRuleEnabled(disabled, "a", enabled = true)
        assertEquals(listOf("b"), enabled["disabled_rules"]!!.jsonArray.map { it.jsonPrimitive.content })
    }

    @Test
    fun `custom rule is appended without dropping existing`() {
        val raw = obj("""{"custom_rules":[{"id":"old","patterns":["x"]}],"enabled":true}""")
        val out = appendCustomRule(raw, "new", listOf("rm\\s+-rf"), "危险删除")
        val rules = out["custom_rules"]!!.jsonArray
        assertEquals(2, rules.size)
        assertEquals("old", rules[0].jsonObject["id"]!!.jsonPrimitive.content)
        assertEquals("new", rules[1].jsonObject["id"]!!.jsonPrimitive.content)
        assertEquals("危险删除", rules[1].jsonObject["description"]!!.jsonPrimitive.content)
        assertTrue(out["enabled"]!!.jsonPrimitive.content == "true")
    }

    @Test
    fun `append creates custom rules when absent`() {
        val out = appendCustomRule(obj("""{"enabled":false}"""), "r", listOf("p"), "d")
        val rules = out["custom_rules"] as JsonArray
        assertEquals(1, rules.size)
    }
}
