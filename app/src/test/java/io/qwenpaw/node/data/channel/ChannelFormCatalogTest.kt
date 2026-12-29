package io.qwenpaw.node.data.channel

import io.qwenpaw.node.R
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelFormCatalogTest {

    @Test
    fun `dingtalk exposes credentials and delivery groups`() {
        val spec = ChannelFormCatalog.forChannel("dingtalk")
        assertNotNull(spec)
        assertEquals(listOf("credentials", "delivery"), spec!!.groups.map { it.key })
        assertTrue(spec.alerts.any { it.textRes == R.string.channels_alert_dingtalk_setup })

        val delivery = spec.groups.first { it.key == "delivery" }
        val messageType = delivery.fields.first { it.name == "message_type" }
        assertEquals(ChannelFormControl.SELECT, messageType.control)
        assertEquals(listOf("markdown", "card"), messageType.options)

        val cardField = delivery.fields.first { it.name == "card_template_id" }
        assertFalse(cardField.visibleWhen!!.invoke(ChannelFormValues(text = mapOf("message_type" to "markdown"))))
        assertTrue(
            cardField.visibleWhen.invoke(
                ChannelFormValues(text = mapOf("message_type" to "markdown", "cron_message_type" to "card")),
            ),
        )
    }

    @Test
    fun `wechat keeps two alerts and hides merge delay until enabled`() {
        val spec = ChannelFormCatalog.forChannel("wechat")!!
        assertEquals(2, spec.alerts.size)
        assertEquals(
            ChannelFormAlertLevel.WARNING,
            spec.alerts[1].level,
        )
        val delay = spec.fields.first { it.name == "message_merge_delay_ms" }
        assertFalse(delay.visibleWhen!!.invoke(ChannelFormValues(switches = mapOf("message_merge_enabled" to false))))
        assertTrue(delay.visibleWhen.invoke(ChannelFormValues(switches = mapOf("message_merge_enabled" to true))))
        assertEquals(ChannelFormControl.TEXT, spec.fields.first { it.name == "bot_token_file" }.control)
    }

    @Test
    fun `voice uses textarea greeting and no bot prefix in presentation`() {
        val spec = ChannelFormCatalog.forChannel("voice")!!
        assertEquals(
            ChannelFormControl.TEXTAREA,
            spec.fields.first { it.name == "welcome_greeting" }.control,
        )
        val presentation = ChannelFormCatalog.presentationGroup("voice")
        assertFalse(presentation.fields.any { it.name == "bot_prefix" })
    }

    @Test
    fun `presentation follows the console whitelist`() {
        val dingtalk = ChannelFormCatalog.presentationGroup("dingtalk")
        val streaming = dingtalk.fields.first { it.name == "streaming_enabled" }
        assertEquals(R.string.channels_streaming_dingtalk_hint, streaming.helpRes)

        val wechat = ChannelFormCatalog.presentationGroup("wechat")
        assertFalse(wechat.fields.any { it.name == "streaming_enabled" })
        assertTrue(ChannelFormCatalog.presentationGroup("console").defaultExpanded)
    }

    @Test
    fun `advanced groups carry the three access control switches`() {
        val advanced = ChannelFormCatalog.advancedGroup("dingtalk")!!
        val names = advanced.fields.map { it.name }
        assertTrue(names.containsAll(listOf("access_control_dm", "access_control_group", "require_mention")))
        assertTrue(names.contains("no_text_debounce"))
        assertNull(ChannelFormCatalog.advancedGroup("console"))
    }

    @Test
    fun `document links match the console language maps`() {
        assertTrue(ChannelFormCatalog.docUrl("dingtalk", zh = true)!!.contains("lang=zh"))
        assertTrue(ChannelFormCatalog.docUrl("dingtalk", zh = false)!!.contains("lang=en"))
        assertTrue(ChannelFormCatalog.docUrl("xiaoyi", zh = false)!!.contains("developer.huawei.com"))
        assertNull(ChannelFormCatalog.docUrl("console", zh = true))
        assertNull(ChannelFormCatalog.docUrl("voice", zh = false))
    }

    @Test
    fun `all console channels have a catalog`() {
        listOf(
            "console", "feishu", "qq", "wecom", "matrix", "sip", "mqtt", "onebot",
            "telegram", "discord", "slack", "mattermost", "imessage", "xiaoyi", "yuanbao",
        ).forEach { assertNotNull(it, ChannelFormCatalog.forChannel(it)) }
        assertNull(ChannelFormCatalog.forChannel("azure_bot"))
        assertNull(ChannelFormCatalog.forChannel("qwenpaw_node_push"))
    }

    @Test
    fun `unknown plugin channels keep both common groups`() {
        val schema = Json.parseToJsonElement(
            """
            {"config_fields":[
              {"name":"app_id","type":"text"},
              {"name":"bot_prefix","type":"text"},
              {"name":"show_tool_calls","type":"switch"},
              {"name":"tool_call_max_length","type":"number"},
              {"name":"show_tool_results","type":"switch"},
              {"name":"tool_result_max_length","type":"number"},
              {"name":"show_thinking","type":"switch"},
              {"name":"no_text_debounce","type":"switch"}
            ]}
            """.trimIndent(),
        ).jsonObject
        val names = parseChannelFields(schema).map { it.name }.toSet()

        assertNull(ChannelFormCatalog.forChannel("azure_bot"))
        listOf(
            ChannelFormCatalog.presentationGroup("azure_bot"),
            ChannelFormCatalog.advancedGroup("azure_bot")!!,
        ).forEach { group ->
            assertTrue(group.fields.isNotEmpty())
            group.fields.forEach { spec ->
                assertTrue("${group.key}.${spec.name} 缺少服务端字段", spec.name in names)
            }
        }
    }

    @Test
    fun `onebot requires token outside loopback and validates port`() {
        val missingToken = ChannelFormCatalog.validate(
            "onebot",
            ChannelFormValues(text = mapOf("ws_host" to "0.0.0.0", "ws_port" to "6199")),
        )
        assertEquals(ChannelFieldError.REQUIRED, missingToken["access_token"])

        val loopback = ChannelFormCatalog.validate(
            "onebot",
            ChannelFormValues(text = mapOf("ws_host" to "127.0.0.1", "ws_port" to "6199")),
        )
        assertTrue(loopback.isEmpty())

        val badPort = ChannelFormCatalog.validate(
            "onebot",
            ChannelFormValues(text = mapOf("ws_host" to "127.0.0.1", "ws_port" to "70000")),
        )
        assertEquals(ChannelFieldError.RANGE, badPort["ws_port"])
    }

    @Test
    fun `wechat merge delay must be a non-negative integer`() {
        val errors = ChannelFormCatalog.validate(
            "wechat",
            ChannelFormValues(
                switches = mapOf("message_merge_enabled" to true),
                text = mapOf("message_merge_delay_ms" to "-1"),
            ),
        )
        assertEquals(ChannelFieldError.NON_NEGATIVE, errors["message_merge_delay_ms"])
    }

    @Test
    fun `matrix token mode clears password and encryption`() {
        val fields = listOf(
            ChannelField("access_token", "Access Token", type = ChannelFieldType.PASSWORD),
            ChannelField("password", "Password", type = ChannelFieldType.PASSWORD),
            ChannelField("encryption", "Encryption", type = ChannelFieldType.SWITCH),
        )
        val original = JsonObject(
            mapOf(
                "access_token" to JsonPrimitive("token"),
                "password" to JsonPrimitive(""),
                "encryption" to JsonPrimitive(true),
            ),
        )
        val values = initialChannelValues(fields, original, JsonObject(emptyMap()))
        val body = (buildChannelPayload(original, fields, values, "matrix") as ChannelPayloadResult.Ok).body

        assertEquals("token", body["access_token"]!!.jsonPrimitive.content)
        assertEquals("", body["password"]!!.jsonPrimitive.content)
        assertEquals(false, body["encryption"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun `sip dev mode drops livekit fields`() {
        val fields = listOf(
            ChannelField("sip_mode", "SIP Mode", type = ChannelFieldType.TEXT),
            ChannelField("livekit_url", "LiveKit URL", type = ChannelFieldType.TEXT),
        )
        val original = JsonObject(
            mapOf(
                "sip_mode" to JsonPrimitive("dev"),
                "livekit_url" to JsonPrimitive("ws://localhost:7880"),
            ),
        )
        val values = initialChannelValues(fields, original, JsonObject(emptyMap()))
        val body = (buildChannelPayload(original, fields, values, "sip") as ChannelPayloadResult.Ok).body

        assertEquals("dev", body["sip_mode"]!!.jsonPrimitive.content)
        assertFalse(body.containsKey("livekit_url"))
    }
}
