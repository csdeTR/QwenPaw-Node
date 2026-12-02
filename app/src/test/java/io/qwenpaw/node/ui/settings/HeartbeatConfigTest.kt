package io.qwenpaw.node.ui.settings

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeartbeatConfigTest {

    @Test
    fun `parses camelCase aliases from current server`() {
        val raw = buildJsonObject {
            put("enabled", true)
            put("every", "3h")
            put("target", "inbox")
            put("timeoutSeconds", 900)
            put("activeHours", buildJsonObject {
                put("start", "08:00")
                put("end", "22:30")
            })
        }
        val config = HeartbeatCodec.parse(raw)!!
        assertTrue(config.enabled)
        assertEquals("3h", config.every)
        assertEquals("inbox", config.target)
        assertEquals(900, config.timeoutSeconds)
        assertEquals(HeartbeatActiveHours("08:00", "22:30"), config.activeHours)
    }

    @Test
    fun `still reads snake_case from older servers`() {
        val raw = buildJsonObject {
            put("enabled", false)
            put("timeout_seconds", 120)
            put("active_hours", buildJsonObject {
                put("start", "23:00")
                put("end", "06:00")
            })
        }
        val config = HeartbeatCodec.parse(raw)!!
        assertEquals(120, config.timeoutSeconds)
        assertEquals(HeartbeatActiveHours("23:00", "06:00"), config.activeHours)
        assertEquals("6h", config.every)
        assertEquals("main", config.target)
    }

    @Test
    fun `missing active hours stays null`() {
        val config = HeartbeatCodec.parse(buildJsonObject { put("enabled", true) })!!
        assertNull(config.activeHours)
    }

    @Test
    fun `patch keeps unknown keys`() {
        val raw = buildJsonObject {
            put("enabled", false)
            put("futureFlag", "keep-me")
        }
        val patched = HeartbeatCodec.patch(
            raw,
            "enabled",
            HeartbeatCodec.enabledValue(true),
        )
        assertEquals("keep-me", patched["futureFlag"]!!.jsonPrimitive.content)
        assertEquals(true, patched["enabled"]!!.jsonPrimitive.content.toBoolean())
    }

    @Test
    fun `active hours null writes json null`() {
        assertEquals(JsonNull, HeartbeatCodec.activeHoursValue(null))
    }

    @Test
    fun `timeout is clamped to server range`() {
        assertEquals(1, HeartbeatCodec.clampTimeout(0))
        assertEquals(3600, HeartbeatCodec.clampTimeout(99999))
        assertEquals(300, HeartbeatCodec.clampTimeout(300))
        val raw = buildJsonObject { }
        val written = HeartbeatCodec.patch(raw, "timeoutSeconds", HeartbeatCodec.timeoutValue(99999))
        assertEquals(3600, written["timeoutSeconds"]!!.jsonPrimitive.intOrNull)
    }
}
