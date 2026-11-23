package io.qwenpaw.node.ui.agents

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentPresentationTest {

    @Test
    fun `normalize clamps visual values`() {
        val value = AgentPresentation(brightness = 3f, blurDp = -2f).normalized()
        assertEquals(1.4f, value.brightness, 0.001f)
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
                avatarFile = "default_avatar.jpg",
                lightBackgroundFile = "default_light.jpg",
                brightness = 1.2f,
                enterChatId = "c1",
            ),
            "qa" to AgentPresentation(enterNewChat = true),
        )
        val decoded = AgentPresentationCodec.decode(AgentPresentationCodec.encode(all))
        assertEquals(all.keys, decoded.keys)
        assertEquals("c1", decoded.getValue("default").enterChatId)
        assertTrue(decoded.getValue("qa").enterNewChat)

        assertTrue(AgentPresentationCodec.decode("{broken").isEmpty())
        assertTrue(AgentPresentationCodec.decode(null).isEmpty())
    }
}
