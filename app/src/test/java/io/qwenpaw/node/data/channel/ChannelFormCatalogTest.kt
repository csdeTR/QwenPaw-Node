package io.qwenpaw.node.data.channel

import io.qwenpaw.node.R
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
}
