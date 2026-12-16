package io.qwenpaw.node.notify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatOutputTrackerTest {

    private fun started(delta: ChatOutputDelta) = delta.started.map { it.chatId }
    private fun completed(delta: ChatOutputDelta) = delta.completed.map { it.chatId }

    @Test
    fun `only entered chat can be monitored by status polling`() {
        val tracker = ChatOutputTracker()
        tracker.bind("i1|a1")

        val ignored = tracker.markRunning("chat-1", "标题", explicit = false)
        assertTrue(ignored.isEmpty)
        assertFalse(tracker.hasActive)
    }

    @Test
    fun `explicit running starts monitoring after entering`() {
        val tracker = ChatOutputTracker()
        tracker.bind("i1|a1")
        tracker.enter("chat-1", "标题")

        val delta = tracker.markRunning("chat-1", "标题", explicit = true)
        assertEquals(listOf("chat-1"), started(delta))
        assertTrue(tracker.hasActive)
        assertEquals("标题", tracker.activeEntries.single().name)
    }

    @Test
    fun `status list starts monitor for entered running chat`() {
        val tracker = ChatOutputTracker()
        tracker.bind("i1|a1")
        tracker.enter("chat-1", "标题")

        val delta = tracker.observeStatus("chat-1", running = true, name = "新标题")
        assertEquals(listOf("chat-1"), started(delta))
        assertEquals("新标题", tracker.activeEntries.single().name)
    }

    @Test
    fun `completed chat emits completion and clears active`() {
        val tracker = ChatOutputTracker()
        tracker.bind("i1|a1")
        tracker.enter("chat-1", "标题")
        tracker.markRunning("chat-1", "标题", explicit = true)

        val delta = tracker.observeStatus("chat-1", running = false)
        assertEquals(listOf("chat-1"), completed(delta))
        assertFalse(tracker.hasActive)
    }

    @Test
    fun `polled idle requires confirmation before completing`() {
        val tracker = ChatOutputTracker()
        tracker.bind("i1|a1")
        tracker.enter("chat-1", "标题")
        tracker.markRunning("chat-1", "标题", explicit = true)

        val firstIdle = tracker.observeStatus("chat-1", running = false, confirmIdle = true)
        assertTrue(firstIdle.isEmpty)
        assertTrue(tracker.hasActive)

        val stillRunning = tracker.observeStatus("chat-1", running = true, confirmIdle = true)
        assertTrue(stillRunning.isEmpty)
        assertTrue(tracker.hasActive)

        tracker.observeStatus("chat-1", running = false, confirmIdle = true)
        val confirmed = tracker.observeStatus("chat-1", running = false, confirmIdle = true)
        assertEquals(listOf("chat-1"), completed(confirmed))
        assertFalse(tracker.hasActive)
    }

    @Test
    fun `stopped listening cancels and suppresses completion until idle`() {
        val tracker = ChatOutputTracker()
        tracker.bind("i1|a1")
        tracker.enter("chat-1", "标题")
        tracker.markRunning("chat-1", "标题", explicit = true)

        val stop = tracker.stopListening("chat-1")
        assertEquals(listOf("chat-1"), stop.cancelled)
        assertFalse(tracker.hasActive)
        assertTrue(tracker.isSuppressed("chat-1"))

        val stillRunning = tracker.observeStatus("chat-1", running = true)
        assertTrue(stillRunning.isEmpty)

        val idle = tracker.observeStatus("chat-1", running = false)
        assertTrue(idle.isEmpty)
        assertFalse(tracker.isSuppressed("chat-1"))

        val nextRun = tracker.observeStatus("chat-1", running = true)
        assertEquals(listOf("chat-1"), started(nextRun))
    }

    @Test
    fun `local user stop cancels and does not notify completion`() {
        val tracker = ChatOutputTracker()
        tracker.bind("i1|a1")
        tracker.enter("chat-1", "标题")
        tracker.markRunning("chat-1", "标题", explicit = true)

        val stop = tracker.stopLocal("chat-1")
        assertEquals(listOf("chat-1"), stop.cancelled)
        assertTrue(tracker.markCompleted("chat-1").isEmpty)
    }

    @Test
    fun `switching instance cancels old active chats and forgets entries`() {
        val tracker = ChatOutputTracker()
        tracker.bind("i1|a1")
        tracker.enter("chat-1", "标题")
        tracker.markRunning("chat-1", "标题", explicit = true)

        val delta = tracker.bind("i2|a2")
        assertEquals(listOf("chat-1"), delta.cancelled)
        assertFalse(tracker.hasActive)
        assertFalse(tracker.hasEntered("chat-1"))
    }

    @Test
    fun `rebinding same instance keeps active chats`() {
        val tracker = ChatOutputTracker()
        tracker.bind("i1|a1")
        tracker.enter("chat-1", "标题")
        tracker.markRunning("chat-1", "标题", explicit = true)

        val delta = tracker.bind("i1|a1")
        assertTrue(delta.isEmpty)
        assertTrue(tracker.hasActive)
    }

    @Test
    fun `multiple chats monitor and complete independently`() {
        val tracker = ChatOutputTracker()
        tracker.bind("i1|a1")
        tracker.enter("chat-1", "甲")
        tracker.enter("chat-2", "乙")
        tracker.markRunning("chat-1", "甲", explicit = true)
        tracker.markRunning("chat-2", "乙", explicit = true)
        assertEquals(2, tracker.activeEntries.size)

        val done = tracker.observeStatus("chat-1", running = false)
        assertEquals(listOf("chat-1"), completed(done))
        assertEquals(listOf("chat-2"), tracker.activeEntries.map { it.chatId })
    }

    @Test
    fun `removing active chat cancels notification`() {
        val tracker = ChatOutputTracker()
        tracker.bind("i1|a1")
        tracker.enter("chat-1", "标题")
        tracker.markRunning("chat-1", "标题", explicit = true)

        val delta = tracker.removeChat("chat-1")
        assertEquals(listOf("chat-1"), delta.cancelled)
        assertFalse(tracker.hasEntered("chat-1"))
        assertFalse(tracker.hasActive)
    }
}
