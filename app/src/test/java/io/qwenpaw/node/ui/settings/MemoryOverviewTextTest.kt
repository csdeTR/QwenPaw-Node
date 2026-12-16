package io.qwenpaw.node.ui.settings

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MemoryOverviewTextTest {

    @Test
    fun `json null and blank values are treated as absent`() {
        val obj = Json.parseToJsonElement(
            """{"last_error":null,"status":"idle","blank":"  ","count":0}""",
        ).jsonObject

        assertNull(obj.jsonTextOrNull("last_error"))
        assertNull(obj.jsonTextOrNull("blank"))
        assertNull(obj.jsonTextOrNull("missing"))
        assertEquals("idle", obj.jsonTextOrNull("status"))
        assertEquals("0", obj.jsonTextOrNull("count"))
    }

    @Test
    fun `null receiver has no values`() {
        val obj: JsonObject? = null

        assertNull(obj.jsonTextOrNull("last_error"))
    }
}
