package io.qwenpaw.node.ui.chat

import io.qwenpaw.node.data.model.ChatContextStateDto
import io.qwenpaw.node.data.model.ChatHistoryDto
import io.qwenpaw.node.data.model.ContextUsageDto
import io.qwenpaw.node.data.model.MessageDto
import io.qwenpaw.node.data.model.MessageMetadataDto
import io.qwenpaw.node.data.model.TurnUsageMetaDto
import io.qwenpaw.node.data.model.TurnUsageWrapperDto
import io.qwenpaw.node.data.stream.ChatMessage
import io.qwenpaw.node.data.stream.Role
import io.qwenpaw.node.data.stream.StreamAccumulator
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 上下文用量恢复与运行中消息（steer）的累积状态。 */
class ChatContextAndStreamTest {

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    @Test
    fun `context usage prefers context state over message snapshot`() {
        val history = json.decodeFromString(
            ChatHistoryDto.serializer(),
            """
            {"messages":[{"id":"m1","type":"message","role":"assistant","metadata":{"metadata":{"qwenpaw_turn_usage":{"context_usage":{"estimated_tokens":10,"max_input_length":100,"context_usage_ratio":10.0}}}}}],
             "context_state":{"generation":2,"usage":{"context_usage":{"estimated_tokens":500,"max_input_length":1000,"context_usage_ratio":50.0}}}}
            """.trimIndent(),
        )
        val ctx = contextUsageOf(history)
        assertEquals(500L, ctx?.estimatedTokens)
        assertEquals(0.5, contextRatioOf(ctx!!), 0.0001)
    }

    @Test
    fun `context usage falls back to last message and percent ratio`() {
        val history = ChatHistoryDto(
            messages = listOf(
                MessageDto(
                    id = "m1",
                    metadata = MessageMetadataDto(
                        metadata = TurnUsageMetaDto(
                            turnUsage = TurnUsageWrapperDto(
                                contextUsage = ContextUsageDto(
                                    estimatedTokens = 0,
                                    maxInputLength = 0,
                                    contextUsageRatio = 42.0,
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
        val ctx = contextUsageOf(history)
        assertEquals(0.42, contextRatioOf(ctx!!), 0.0001)
    }

    @Test
    fun `context usage is null when history has no usage`() {
        assertNull(contextUsageOf(ChatHistoryDto()))
    }

    @Test
    fun `steer message is appended with status and updated by client id`() {
        val acc = StreamAccumulator()
        val msg = acc.appendSteer("补充一句", "cid-1", "submitting")
        assertEquals(Role.USER, msg.role)
        assertEquals("cid-1", msg.clientMessageId)
        assertEquals("steer", msg.inputKind)
        assertEquals("submitting", msg.steerStatus)

        acc.updateSteerStatus("cid-1", "applied")
        val snapshot = acc.snapshot().single { it.clientMessageId == "cid-1" }
        assertEquals("applied", snapshot.steerStatus)
        assertTrue(snapshot is ChatMessage)
    }

    @Test
    fun `fork entry only needs completed assistant message with turn id`() {
        val completed = ChatMessage(
            id = "m1",
            role = Role.ASSISTANT,
            kind = ChatMessage.Kind.TEXT,
            text = "done",
            turnId = "client:1",
        )
        assertTrue(canForkFromMessage(completed, isUser = false, hasForkAction = true))
        assertTrue(!canForkFromMessage(completed.copy(streaming = true), isUser = false, hasForkAction = true))
        assertTrue(!canForkFromMessage(completed.copy(turnId = null), isUser = false, hasForkAction = true))
        assertTrue(!canForkFromMessage(completed, isUser = true, hasForkAction = true))
        assertTrue(!canForkFromMessage(completed, isUser = false, hasForkAction = false))
    }

    @Test
    fun `send button steers while running with text`() {
        assertEquals(SendButtonMode.STEER, sendButtonMode(running = true, steerable = true))
        assertEquals(SendButtonMode.STOP, sendButtonMode(running = true, steerable = false))
        assertEquals(SendButtonMode.SEND, sendButtonMode(running = false, steerable = false))
        assertEquals(SendButtonMode.SEND, sendButtonMode(running = false, steerable = true))
    }

    @Test
    fun `steer append does not disturb existing assistant text`() {
        val acc = StreamAccumulator()
        acc.onDelta(io.qwenpaw.node.data.stream.ChatEvent.TextDelta("m1", 0, "正在处理"))
        acc.appendSteer("补充", "cid-2", "submitting")
        assertEquals(2, acc.snapshot().size)
        assertEquals("正在处理", acc.snapshot().first().text)
    }
}
