package io.qwenpaw.node.ui.agents

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import io.qwenpaw.node.avatar.AgentBackgroundFrame

class AgentPresentationTest {

    @Test
    fun `normalize clamps visual values`() {
        val value = AgentPresentation(opacity = 3f, blurDp = -2f).normalized()
        assertEquals(1f, value.opacity, 0.001f)
        assertEquals(0f, AgentPresentation(opacity = -1f).normalized().opacity, 0.001f)
        assertEquals(0f, value.blurDp, 0.001f)
    }

    @Test
    fun `enter chat and new chat are mutually exclusive`() {
        val chat = AgentPresentation(enterNewChat = true).chooseEnterChat("chat-1")
        assertEquals("chat-1", chat.enterChatId)
        assertEquals(false, chat.enterNewChat)

        val newChat = AgentPresentation(enterChatId = "chat-1").chooseNewChat()
        assertNull(newChat.enterChatId)
        assertTrue(newChat.enterNewChat)
    }

    @Test
    fun `codec round trip and bad json fallback`() {
        val all = mapOf(
            "default" to AgentPresentation(
                avatarFile = "default_avatar.png",
                lightBackgroundFile = "default_light.jpg",
                lightBackgroundFrame = AgentBackgroundFrame(0.2f, 0.8f, 2.5f),
                opacity = 0.4f,
                enterChatId = "c1",
            ),
            "qa" to AgentPresentation(enterNewChat = true),
        )
        val decoded = AgentPresentationCodec.decode(AgentPresentationCodec.encode(all))
        assertEquals(all.keys, decoded.keys)
        assertEquals("c1", decoded.getValue("default").enterChatId)
        assertEquals(0.4f, decoded.getValue("default").opacity, 1e-6f)
        assertEquals(0.2f, decoded.getValue("default").lightBackgroundFrame!!.focusX, 1e-6f)
        assertEquals(2.5f, decoded.getValue("default").lightBackgroundFrame!!.zoom, 1e-6f)
        assertTrue(decoded.getValue("qa").enterNewChat)

        assertTrue(AgentPresentationCodec.decode("{broken").isEmpty())
        assertTrue(AgentPresentationCodec.decode(null).isEmpty())
    }

    @Test
    fun `legacy scrim field is ignored on decode`() {
        val raw = """{"items":{"default":{"opacity":0.5,"backgroundScrim":true}}}"""
        val decoded = AgentPresentationCodec.decode(raw).getValue("default")
        assertEquals(0.5f, decoded.opacity, 1e-6f)
    }

    @Test
    fun `old json without frame fields decodes with null frames`() {
        val raw = """{"items":{"default":{"avatarFile":"a.png","lightBackgroundFile":"l.jpg"}}}"""
        val decoded = AgentPresentationCodec.decode(raw).getValue("default")
        assertNull(decoded.lightBackgroundFrame)
        assertNull(decoded.darkBackgroundFrame)
    }

    @Test
    fun `normalize clamps background frame`() {
        val value = AgentPresentation(
            lightBackgroundFrame = AgentBackgroundFrame(-1f, 2f, 9f),
        ).normalized()
        assertEquals(0f, value.lightBackgroundFrame!!.focusX, 1e-6f)
        assertEquals(1f, value.lightBackgroundFrame!!.focusY, 1e-6f)
        assertEquals(AgentBackgroundFrame.MAX_ZOOM, value.lightBackgroundFrame!!.zoom, 1e-6f)
    }
}
