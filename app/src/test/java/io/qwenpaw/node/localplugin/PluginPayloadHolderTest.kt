package io.qwenpaw.node.localplugin

import io.qwenpaw.node.localplugin.runtime.PluginPayload
import io.qwenpaw.node.localplugin.runtime.PluginPayloadHolder
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginPayloadHolderTest {

    @Test
    fun `consume returns payload once then clears`() {
        val holder = PluginPayloadHolder()
        holder.post(PluginPayload.Code(text = "digraph {}", language = "puml", messageId = "m1"))
        assertNotNull(holder.peek())
        assertNotNull(holder.consume())
        assertNull(holder.consume())
    }

    @Test
    fun `code payload serializes camelCase fields`() {
        val holder = PluginPayloadHolder()
        holder.post(PluginPayload.Code(text = "x", language = "puml", messageId = "m1"))
        val json = holder.toJson()
        assertNotNull(json)
        assertTrue(json!!.contains("\"type\":\"code\""))
        assertTrue(json.contains("\"messageId\":\"m1\""))
        assertNotNull(holder.toJson(holder.consume()))
        assertNull(holder.toJson())
    }
}
