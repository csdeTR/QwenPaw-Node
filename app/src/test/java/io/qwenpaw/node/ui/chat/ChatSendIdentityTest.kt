package io.qwenpaw.node.ui.chat

import io.qwenpaw.node.data.model.ChatSpecDto
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 发消息时服务端按 `session_id + user_id + channel` 认会话。
 *
 * console 建立的会话记录的是 console 侧的 `user_id`；若这里回退成实例用户名，
 * 服务端找不到会话就会新建一个，表现为“消息发进了新对话”。
 */
class ChatSendIdentityTest {

    @Test
    fun `console chat keeps its own user id`() {
        val identity = chatSendIdentity(
            chats = listOf(
                ChatSpecDto(
                    id = "chat-console",
                    sessionId = "1793496108871-ciozfnb",
                    userId = "default",
                    channel = "console",
                ),
            ),
            chatId = "chat-console",
            fallbackUserId = "admin",
        )
        assertEquals("1793496108871-ciozfnb", identity.sessionId)
        assertEquals("default", identity.userId)
        assertEquals("console", identity.channel)
    }

    @Test
    fun `node chat keeps its own user id`() {
        val identity = chatSendIdentity(
            chats = listOf(
                ChatSpecDto(
                    id = "chat-node",
                    sessionId = "mobile-a67d7cb5",
                    userId = "admin",
                    channel = "console",
                ),
            ),
            chatId = "chat-node",
            fallbackUserId = "admin",
        )
        assertEquals("mobile-a67d7cb5", identity.sessionId)
        assertEquals("admin", identity.userId)
    }

    @Test
    fun `missing chat falls back to chat id and instance user`() {
        val identity = chatSendIdentity(emptyList(), "chat-unknown", "admin")
        assertEquals("chat-unknown", identity.sessionId)
        assertEquals("admin", identity.userId)
        assertEquals("console", identity.channel)
    }

    @Test
    fun `blank session id falls back to chat id`() {
        val identity = chatSendIdentity(
            chats = listOf(ChatSpecDto(id = "chat-1", sessionId = "", userId = "default")),
            chatId = "chat-1",
            fallbackUserId = "admin",
        )
        assertEquals("chat-1", identity.sessionId)
        assertEquals("default", identity.userId)
    }

    @Test
    fun `blank user id falls back to instance user`() {
        val identity = chatSendIdentity(
            chats = listOf(ChatSpecDto(id = "chat-1", sessionId = "s-1", userId = null)),
            chatId = "chat-1",
            fallbackUserId = "admin",
        )
        assertEquals("admin", identity.userId)
    }

    @Test
    fun `archived chat remains usable`() {
        val identity = chatSendIdentity(
            chats = listOf(
                ChatSpecDto(
                    id = "chat-archived",
                    sessionId = "s-archived",
                    userId = "tester",
                    archived = true,
                ),
            ),
            chatId = "chat-archived",
            fallbackUserId = "admin",
        )
        assertEquals("s-archived", identity.sessionId)
        assertEquals("tester", identity.userId)
        assertEquals("console", identity.channel)
    }
}