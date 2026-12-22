package io.qwenpaw.node.notify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationIdsTest {

    @Test
    fun `static ids are unique and below monitor range`() {
        assertEquals(NotificationIds.staticIds.size, NotificationIds.staticIds.toSet().size)
        NotificationIds.staticIds.forEach { id ->
            assertTrue("$id 应低于对话监控起始值", id < NotificationIds.CHAT_MONITOR_BASE)
        }
    }

    @Test
    fun `chat monitor ids stay in their own range`() {
        val samples = listOf("chat-1", "对话 /?#%", "", "a".repeat(200))
        samples.forEach { chatId ->
            val running = ChatOutputNotifier.notificationId(chatId)
            assertTrue(running in NotificationIds.CHAT_MONITOR_BASE..NotificationIds.CHAT_MONITOR_END)

            val done = running + NotificationIds.CHAT_MONITOR_DONE_OFFSET
            assertTrue(
                done in NotificationIds.CHAT_MONITOR_BASE + NotificationIds.CHAT_MONITOR_DONE_OFFSET..
                    NotificationIds.CHAT_MONITOR_END + NotificationIds.CHAT_MONITOR_DONE_OFFSET,
            )
        }
    }

    @Test
    fun `done range does not overflow`() {
        assertTrue(
            NotificationIds.CHAT_MONITOR_END + NotificationIds.CHAT_MONITOR_DONE_OFFSET > 0,
        )
    }
}
