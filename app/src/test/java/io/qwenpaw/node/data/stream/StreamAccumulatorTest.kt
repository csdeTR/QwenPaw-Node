package io.qwenpaw.node.data.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 增量折叠测试：单条消息、思考、工具配对、乱序容错。 */
class StreamAccumulatorTest {

    @Test
    fun `merges deltas into one message`() {
        val acc = StreamAccumulator()
        acc.onMessageBlock(ChatEvent.MessageBlock("m1", "message", "in_progress", 1))
        acc.onDelta(ChatEvent.TextDelta("m1", 0, "你好"))
        acc.onDelta(ChatEvent.TextDelta("m1", 0, "，世界"))

        val messages = acc.snapshot()
        assertEquals(1, messages.size)
        assertEquals("你好，世界", messages[0].text)
        assertTrue(messages[0].streaming)
    }

    @Test
    fun `keeps reasoning and answer separate`() {
        val acc = StreamAccumulator()
        acc.onMessageBlock(ChatEvent.MessageBlock("r1", "reasoning", "in_progress", 1))
        acc.onDelta(ChatEvent.TextDelta("r1", 0, "先想一想"))
        acc.onMessageBlock(ChatEvent.MessageBlock("m1", "message", "in_progress", 2))
        acc.onDelta(ChatEvent.TextDelta("m1", 0, "答案"))

        val messages = acc.snapshot()
        assertEquals(2, messages.size)
        assertEquals(ChatMessage.Kind.REASONING, messages[0].kind)
        assertEquals(ChatMessage.Kind.TEXT, messages[1].kind)
    }

    @Test
    fun `delta without preceding block still creates message`() {
        val acc = StreamAccumulator()
        acc.onDelta(ChatEvent.TextDelta("unknown", 0, "孤儿增量"))

        val messages = acc.snapshot()
        assertEquals(1, messages.size)
        assertEquals("孤儿增量", messages[0].text)
    }

    @Test
    fun `pairs tool call with output by call id`() {
        val acc = StreamAccumulator()
        acc.onToolCall(ChatEvent.ToolCall("call_1", "execute_shell_command", "{\"command\":\"ls\"}", 1))
        acc.onToolOutput(ChatEvent.ToolOutput("call_1", "execute_shell_command", "file.txt", 2))

        val messages = acc.snapshot()
        assertEquals(1, messages.size)
        val tool = messages[0].tool!!
        assertEquals("execute_shell_command", tool.name)
        assertEquals("file.txt", tool.output)
        assertTrue(tool.done)
    }

    @Test
    fun `tool output without call creates standalone card`() {
        val acc = StreamAccumulator()
        acc.onToolOutput(ChatEvent.ToolOutput("call_x", "tool", "输出", 1))

        val messages = acc.snapshot()
        assertEquals(1, messages.size)
        assertEquals("输出", messages[0].tool?.output)
    }

    @Test
    fun `view image output keeps a thumbnail and drops the base64`() {
        val acc = StreamAccumulator()
        acc.onToolCall(ChatEvent.ToolCall("call_v", "view_image", """{"image_path":"/tmp/a.png"}""", 1))
        val output = """[{"type":"data","source":{"type":"base64","data":"iVBORw0KGgo=",""" +
            """"media_type":"image/png"}},{"type":"text","text":"Image loaded: a.png"}]"""
        acc.onToolOutput(ChatEvent.ToolOutput("call_v", "view_image", output, 2))

        val tool = acc.snapshot()[0].tool!!
        assertEquals(1, tool.images.size)
        assertEquals("data:image/png;base64,iVBORw0KGgo=", tool.images[0].source)
        assertFalse(tool.output.orEmpty().contains("iVBORw0KGgo"))
        assertTrue(tool.output.orEmpty().contains("Image loaded"))
    }

    @Test
    fun `duplicate tool call does not create extra card`() {
        val acc = StreamAccumulator()
        acc.onToolCall(ChatEvent.ToolCall("c", "t", "a", 1))
        acc.onToolCall(ChatEvent.ToolCall("c", "t", "b", 2))

        assertEquals(1, acc.snapshot().size)
        assertEquals("b", acc.snapshot()[0].tool?.arguments)
    }

    @Test
    fun `finish clears streaming flags`() {
        val acc = StreamAccumulator()
        acc.onMessageBlock(ChatEvent.MessageBlock("m", "message", "in_progress", 1))
        acc.onDelta(ChatEvent.TextDelta("m", 0, "x"))
        acc.finish()

        assertFalse(acc.snapshot()[0].streaming)
    }

    @Test
    fun `user message is appended with unique ids`() {
        val acc = StreamAccumulator()
        val a = acc.appendUser("hi")
        val b = acc.appendUser("hi again")

        assertTrue(a.id != b.id)
        assertEquals(2, acc.snapshot().count { it.role == Role.USER })
    }

    @Test
    fun `error message is rendered as text with error flag`() {
        val acc = StreamAccumulator()
        acc.appendError("网络异常")

        val message = acc.snapshot().single()
        assertEquals("网络异常", message.error)
        assertTrue(message.text.isEmpty())
    }

    @Test
    fun `interleaved messages keep order`() {
        val acc = StreamAccumulator()
        acc.onMessageBlock(ChatEvent.MessageBlock("m1", "message", "in_progress", 1))
        acc.onDelta(ChatEvent.TextDelta("m1", 0, "A"))
        acc.onToolCall(ChatEvent.ToolCall("c1", "t", "", 2))
        acc.onMessageBlock(ChatEvent.MessageBlock("m2", "message", "in_progress", 3))
        acc.onDelta(ChatEvent.TextDelta("m2", 0, "B"))

        val kinds = acc.snapshot().map { it.kind }
        assertEquals(
            listOf(ChatMessage.Kind.TEXT, ChatMessage.Kind.TOOL, ChatMessage.Kind.TEXT),
            kinds,
        )
    }

    @Test
    fun `error keeps original text for retry and can be removed`() {
        val acc = StreamAccumulator()
        acc.appendUser("在吗")
        acc.appendError("网络中断", retryText = "在吗")

        val error = acc.snapshot().last()
        assertEquals("在吗", error.retryText)
        assertNotNull(error.error)

        acc.removeError(error.id)
        assertTrue(acc.snapshot().none { it.id == error.id })
    }

    /** 建会话失败时要把刚回显的用户气泡撤掉，否则重试会画出两条相同的消息。 */
    @Test
    fun `rollback removes echoed user messages`() {
        val acc = StreamAccumulator()
        val first = acc.appendUser("第一条")
        val second = acc.appendUser("第二条")

        acc.rollback(listOf(second.id))

        assertEquals(listOf(first.id), acc.snapshot().map { it.id })
    }

    /** 撤掉不存在的 id 不应改变列表，也不应抛异常。 */
    @Test
    fun `rollback with unknown id is a no-op`() {
        val acc = StreamAccumulator()
        val kept = acc.appendUser("保留")

        acc.rollback(listOf("local-user-999"))

        assertEquals(1, acc.snapshot().size)
        assertEquals(kept.id, acc.snapshot()[0].id)
    }
    @Test
    fun `empty message start and tool data delta leave no ghost rows`() {
        val acc = StreamAccumulator()
        acc.onMessageBlock(ChatEvent.MessageBlock("tool-msg", "plugin_call_output", "in_progress", 1))
        acc.onMessageBlock(ChatEvent.MessageBlock("r1", "reasoning", "in_progress", 2))
        acc.onToolCall(
            ChatEvent.ToolCall("c1", "execute_shell_command", "{}", 3, msgId = "tool-msg"),
        )
        acc.finish()
        val messages = acc.snapshot()
        assertEquals(1, messages.size)
        assertEquals(ChatMessage.Kind.TOOL, messages[0].kind)
        assertEquals("c1", messages[0].tool?.callId)
        assertEquals("tool-msg", messages[0].id)
    }

    @Test
    fun `seed replaces state with replay snapshot`() {
        val acc = StreamAccumulator()
        acc.onDelta(ChatEvent.TextDelta("old", 0, "旧内容"))
        acc.seed(listOf(ChatMessage("m1", Role.ASSISTANT, ChatMessage.Kind.TEXT, "快照")))
        assertEquals(listOf("快照"), acc.snapshot().map { it.text })
    }

    @Test
    fun `appendUserMessage keeps all attachments in one message`() {
        val acc = StreamAccumulator()
        val attachments = listOf(
            ChatAttachment("a1", "/tmp/a.png", "a.png", isImage = true),
            ChatAttachment("a2", "/tmp/b.pdf", "b.pdf", isImage = false),
        )
        val message = acc.appendUserMessage("看看附件", attachments)

        val snapshot = acc.snapshot()
        assertEquals(1, snapshot.size)
        assertEquals(message.id, snapshot.single().id)
        assertEquals("看看附件", snapshot.single().text)
        assertEquals(listOf("a1", "a2"), snapshot.single().attachments.map { it.id })
    }

    @Test
    fun `appendError retains retry attachments`() {
        val acc = StreamAccumulator()
        val attachments = listOf(ChatAttachment("a1", "/tmp/a.png", "a.png", isImage = true))
        acc.appendError("网络异常", retryText = "", retryAttachments = attachments)

        val error = acc.snapshot().single()
        assertTrue(error.hasError)
        assertEquals(attachments, error.retryAttachments)
    }
}
