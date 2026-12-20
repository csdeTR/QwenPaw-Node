package io.qwenpaw.node.ui.chat

import io.qwenpaw.node.data.stream.ChatMessage
import io.qwenpaw.node.data.stream.DeliveredFile
import io.qwenpaw.node.data.stream.Role
import io.qwenpaw.node.data.stream.ToolCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 对话列表分组与长消息折叠的测试。
 *
 * 这两块是纯函数，不需要 Compose 运行时，直接断言输入输出。
 */
class ChatTimelineTest {

    private fun textMessage(id: String, role: Role, text: String) = ChatMessage(
        id = id,
        role = role,
        kind = ChatMessage.Kind.TEXT,
        text = text,
    )

    private fun reasoning(id: String, text: String = "想一想") = ChatMessage(
        id = id,
        role = Role.ASSISTANT,
        kind = ChatMessage.Kind.REASONING,
        text = text,
    )

    private fun tool(id: String, callId: String, name: String, done: Boolean = true) = ChatMessage(
        id = id,
        role = Role.ASSISTANT,
        kind = ChatMessage.Kind.TOOL,
        tool = ToolCard(callId = callId, name = name, arguments = "{}", output = "ok", done = done),
    )

    @Test
    fun `默认折叠结果时一个回合只留最后一条正文`() {
        val messages = listOf(
            textMessage("u1", Role.USER, "帮我看看"),
            reasoning("r1"),
            tool("t1", "c1", "shell"),
            textMessage("a1", Role.ASSISTANT, "先说明一下"),
            reasoning("r2"),
            tool("t2", "c2", "read_file"),
            textMessage("a2", Role.ASSISTANT, "看完了"),
        )
        val items = buildItems(messages, AssistantCollapse.RESULT_COLLAPSED)

        // 用户消息 + 一组步骤 + 最后一条正文。
        assertEquals(3, items.size)
        assertEquals("u1", (items[0] as ChatItem.Single).message.id)
        val steps = items[1] as ChatItem.Steps
        // 中间正文也折进组里，最近的正文留在外面。
        assertEquals(listOf("r1", "t1", "a1", "r2", "t2"), steps.steps.map { it.id })
        assertEquals("a2", (items[2] as ChatItem.Single).message.id)
        // 计数只算思考与工具，不含中间正文。
        assertEquals(4, countSteps(steps.steps))
        // 标题按组内条目数计，不含组外那条最终正文。
        assertEquals(5, steps.titleCount)
    }

    @Test
    fun `折叠过程时正文全部留在外面`() {
        val messages = listOf(
            textMessage("u1", Role.USER, "帮我看看"),
            reasoning("r1"),
            tool("t1", "c1", "shell"),
            textMessage("a1", Role.ASSISTANT, "第一段"),
            reasoning("r2"),
        )
        val items = buildItems(messages, AssistantCollapse.PROCESS_COLLAPSED)

        assertEquals(4, items.size)
        assertEquals("u1", (items[0] as ChatItem.Single).message.id)
        assertEquals(listOf("r1", "t1"), (items[1] as ChatItem.Steps).steps.map { it.id })
        assertEquals("a1", (items[2] as ChatItem.Single).message.id)
        assertEquals(listOf("r2"), (items[3] as ChatItem.Steps).steps.map { it.id })
    }

    @Test
    fun `全部展开只把过程收进默认摊开的组`() {
        val messages = listOf(
            reasoning("r1"),
            tool("t1", "c1", "shell"),
            textMessage("a1", Role.ASSISTANT, "结论"),
        )
        val items = buildItems(messages, AssistantCollapse.EXPANDED)

        assertEquals(2, items.size)
        val steps = items[0] as ChatItem.Steps
        assertEquals(listOf("r1", "t1"), steps.steps.map { it.id })
        assertEquals(2, steps.titleCount)
        assertTrue(steps.defaultExpanded)
        assertEquals("a1", (items[1] as ChatItem.Single).message.id)
    }

    @Test
    fun `纯正文回合在全部展开下不套步骤组`() {
        val items = buildItems(
            listOf(textMessage("a1", Role.ASSISTANT, "一句答复")),
            AssistantCollapse.EXPANDED,
        )
        assertEquals(1, items.size)
        assertTrue(items[0] is ChatItem.Single)
    }

    @Test
    fun `用户消息间隔会切成不同回合`() {
        val messages = listOf(
            textMessage("u1", Role.USER, "第一问"),
            textMessage("a1", Role.ASSISTANT, "第一答"),
            textMessage("u2", Role.USER, "第二问"),
            textMessage("a2", Role.ASSISTANT, "第二答"),
        )
        val items = buildItems(messages, AssistantCollapse.RESULT_COLLAPSED)

        // 每个回合各留一条正文，不该把两个回合的最后一条合成一条。
        assertEquals(listOf("u1", "a1", "u2", "a2"), items.map { it.key })
    }

    @Test
    fun `没有正文的回合整段折进步骤组`() {
        val messages = listOf(
            textMessage("u1", Role.USER, "跑一下"),
            reasoning("r1"),
            tool("t1", "c1", "shell"),
        )
        val items = buildItems(messages, AssistantCollapse.RESULT_COLLAPSED)

        assertEquals(2, items.size)
        assertEquals("u1", (items[0] as ChatItem.Single).message.id)
        assertEquals(2, (items[1] as ChatItem.Steps).steps.size)
    }

    @Test
    fun `出错的消息不会被折进步骤组`() {
        val failure = ChatMessage(
            id = "e1",
            role = Role.ASSISTANT,
            kind = ChatMessage.Kind.TEXT,
            error = "连接失败",
            retryText = "重试内容",
        )
        val messages = listOf(
            textMessage("u1", Role.USER, "跑一下"),
            reasoning("r1"),
            failure,
        )
        val items = buildItems(messages, AssistantCollapse.RESULT_COLLAPSED)

        // 否则用户看不到失败原因，也点不到「重试」。
        assertEquals(3, items.size)
        assertEquals("e1", (items[2] as ChatItem.Single).message.id)
    }

    @Test
    fun `全部展开时含错误的回合不建组`() {
        val failure = ChatMessage(
            id = "e1",
            role = Role.ASSISTANT,
            kind = ChatMessage.Kind.TEXT,
            error = "连接失败",
        )
        val items = buildItems(
            listOf(textMessage("u1", Role.USER, "跑一下"), reasoning("r1"), failure),
            AssistantCollapse.EXPANDED,
        )

        assertEquals(listOf("u1", "r1", "e1"), items.map { it.key })
        assertTrue(items[1] is ChatItem.Single)
    }

    @Test
    fun `步骤组的 key 用首条 id 且保持稳定`() {
        val first = buildItems(listOf(reasoning("r1"), tool("t1", "c1", "shell")), AssistantCollapse.PROCESS_COLLAPSED)
        val grown = buildItems(
            listOf(reasoning("r1"), tool("t1", "c1", "shell"), tool("t2", "c2", "read")),
            AssistantCollapse.PROCESS_COLLAPSED,
        )
        // 步骤变多后 key 不变，LazyColumn 不会重建整个分组。
        assertEquals(first[0].key, grown[0].key)
    }

    @Test
    fun `空列表产出空结果`() {
        AssistantCollapse.entries.forEach { mode ->
            assertTrue(buildItems(emptyList(), mode).isEmpty())
        }
    }

    @Test
    fun `窗口只渲染指定下标之后的条目`() {
        val items = buildItems((1..20).map { textMessage("m$it", Role.USER, "第 $it 条") }, AssistantCollapse.EXPANDED)
        val tail = buildTimeline(items, 12)
        assertEquals(8, tail.size)
        assertEquals("m13", (tail[0] as ChatItem.Single).message.id)

        // start 越界时按边界收敛，不抛异常。
        assertEquals(20, buildTimeline(items, -5).size)
        assertTrue(buildTimeline(items, 999).isEmpty())
    }

    @Test
    fun `窗口按条目而非原始消息分页`() {
        // 一条用户消息后面跟 30 条工具步骤，折叠后只算 2 个条目。
        val messages = listOf(textMessage("u1", Role.USER, "跑一下")) +
            (1..30).map { tool("t$it", "c$it", "shell") }
        val items = buildItems(messages, AssistantCollapse.PROCESS_COLLAPSED)
        assertEquals(2, items.size)
        // 窗口也应按条目下标切分，而不是被 30 条原始消息挤成一页一条。
        assertEquals(2, buildTimeline(items, 0).size)
    }

    @Test
    fun `短消息不折叠`() {
        assertFalse(isLongUserMessage("就一句话"))
        assertFalse(isLongUserMessage((1..6).joinToString("\n") { "第 $it 行" }))
    }

    @Test
    fun `行数超限的长消息要折叠`() {
        val text = (1..9).joinToString("\n") { "第 $it 行" }
        assertTrue(isLongUserMessage(text))
        val preview = collapsedUserPreview(text)
        assertTrue(preview.endsWith("…"))
        assertTrue(preview.lines().size <= 7)
    }

    @Test
    fun `单行但超长的消息也要折叠`() {
        val text = "x".repeat(600)
        assertTrue(isLongUserMessage(text))
        assertTrue(collapsedUserPreview(text).endsWith("…"))
    }

    @Test
    fun `折叠预览保留开头内容`() {
        val text = (1..9).joinToString("\n") { "第 $it 行" }
        val preview = collapsedUserPreview(text)
        assertTrue(preview.startsWith("第 1 行"))
        assertTrue(preview.contains("第 6 行"))
    }

    /**
     * 交付的文件必须留在折叠之外，并排在该回合末尾。
     *
     * 折叠结果模式下过程会收成「处理完成 · N 步」，而交付文件是用户要拿去用的结果，
     * 被折进去等于看不见——官方 Console 也是把它们单独摊开。
     */
    @Test
    fun `交付的文件单独成条并排在回合末尾`() {
        val tool = ChatMessage(
            id = "t1",
            role = Role.ASSISTANT,
            kind = ChatMessage.Kind.TOOL,
            tool = ToolCard(
                callId = "c1",
                name = "send_file_to_user",
                arguments = "{}",
                delivered = listOf(
                    DeliveredFile("a.png", "/tmp/a.png", "data:image/png;base64,AA"),
                ),
            ),
        )
        val items = buildItems(
            listOf(
                textMessage("u1", Role.USER, "发我"),
                tool,
                textMessage("a1", Role.ASSISTANT, "给你"),
            ),
            AssistantCollapse.RESULT_COLLAPSED,
        )

        assertTrue(items.last() is ChatItem.Files)
        assertEquals("files:t1", items.last().key)
        assertEquals("给你", (items[items.size - 2] as ChatItem.Single).message.text)
        assertEquals(1, (items.last() as ChatItem.Files).files.size)
    }

    /** 同一张图交付两次时只留一条，避免卡片重复。 */
    @Test
    fun `重复交付的同一路径只保留一条`() {
        fun tool(id: String) = ChatMessage(
            id = id,
            role = Role.ASSISTANT,
            kind = ChatMessage.Kind.TOOL,
            tool = ToolCard(
                callId = id,
                name = "send_file_to_user",
                arguments = "{}",
                delivered = listOf(DeliveredFile("a.png", "/tmp/a.png", null)),
            ),
        )
        val items = buildItems(
            listOf(textMessage("u1", Role.USER, "发我"), tool("t1"), tool("t2")),
            AssistantCollapse.RESULT_COLLAPSED,
        )

        assertEquals(1, (items.last() as ChatItem.Files).files.size)
    }

    // ---------------- 首屏窗口起点 ----------------

    /**
     * 已有一个很长的回合时，窗口必须把最后一条用户消息包进来。
     *
     * 这是「生成中退出再回来，滑到顶看不到自己发的消息」的直接判据：
     * 一页只有 8 个条目，而「思考 + 工具 + 多段正文」很容易超过 8。
     */
    @Test
    fun `window start keeps the last user message visible`() {
        val messages = buildList {
            add(textMessage("u0", Role.USER, "上一轮"))
            add(textMessage("a0", Role.ASSISTANT, "好"))
            add(textMessage("u1", Role.USER, "帮我查一下"))
            // 本回合的过程消息足以把 u1 挤出「末尾一页」。
            repeat(9) { add(reasoning("r$it")) }
            add(textMessage("a1", Role.ASSISTANT, "正在处理"))
        }
        val items = buildItems(messages, AssistantCollapse.EXPANDED)

        val start = timelineStartFor(items, pageSize = 8)
        val window = buildTimeline(items, start)

        assertTrue("窗口里必须包含用户消息 u1", window.any {
            it is ChatItem.Single && it.message.id == "u1"
        })
    }

    /** 条目不足一页时从 0 开始，不裁掉任何内容。 */
    @Test
    fun `short list starts at zero`() {
        val items = buildItems(
            listOf(
                textMessage("u1", Role.USER, "你好"),
                textMessage("a1", Role.ASSISTANT, "你好"),
            ),
            AssistantCollapse.EXPANDED,
        )
        assertEquals(0, timelineStartFor(items, pageSize = 8))
    }

    /** 没有用户消息（纯系统消息）时退回「末尾一页」。 */
    @Test
    fun `no user message falls back to the tail page`() {
        val items = buildItems(
            (0 until 12).map { textMessage("a$it", Role.ASSISTANT, "第 $it 条") },
            AssistantCollapse.EXPANDED,
        )
        assertEquals(4, timelineStartFor(items, pageSize = 8))
    }

    /** 最后一条用户消息就在末尾一页里时，起点仍是「末尾一页」而不是更早。 */
    @Test
    fun `tail page wins when the user message is already inside`() {
        val messages = buildList {
            repeat(10) { add(reasoning("r$it")) }
            add(textMessage("u1", Role.USER, "最近一句"))
            add(textMessage("a1", Role.ASSISTANT, "好"))
        }
        val items = buildItems(messages, AssistantCollapse.EXPANDED)
        val tail = (items.size - 8).coerceAtLeast(0)

        assertEquals(tail, timelineStartFor(items, pageSize = 8))
    }

    /** 用户给出的完整回合：b 思考、c 正文、d 工具、e 思考、f 最终正文。 */
    private fun sampleTurn() = listOf(
        textMessage("u1", Role.USER, "查一下"),
        reasoning("b"),
        textMessage("c", Role.ASSISTANT, "我查一下"),
        tool("d", "c1", "web_search"),
        reasoning("e"),
        textMessage("f", Role.ASSISTANT, "结论"),
    )

    @Test
    fun `折叠过程按正文切开步骤组`() {
        val items = buildItems(sampleTurn(), AssistantCollapse.PROCESS_COLLAPSED)

        assertEquals(listOf("u1", "steps:b", "c", "steps:d", "f"), items.map { it.key })
        assertEquals(1, (items[1] as ChatItem.Steps).titleCount)
        assertEquals(2, (items[3] as ChatItem.Steps).titleCount)
    }

    @Test
    fun `折叠结果只留最终正文且标题按组内计数`() {
        val items = buildItems(sampleTurn(), AssistantCollapse.RESULT_COLLAPSED)

        assertEquals(3, items.size)
        val steps = items[1] as ChatItem.Steps
        assertEquals(listOf("b", "c", "d", "e"), steps.steps.map { it.id })
        assertEquals(4, steps.titleCount)
        assertEquals("f", (items[2] as ChatItem.Single).message.id)
    }

    @Test
    fun `全部展开的组不含最终正文`() {
        val items = buildItems(sampleTurn(), AssistantCollapse.EXPANDED)

        assertEquals(3, items.size)
        val steps = items[1] as ChatItem.Steps
        assertEquals(listOf("b", "c", "d", "e"), steps.steps.map { it.id })
        assertEquals(4, steps.titleCount)
        assertTrue(steps.defaultExpanded)
        assertEquals("f", (items[2] as ChatItem.Single).message.id)
    }

    @Test
    fun `关闭思考后组标题按可见条目计`() {
        val items = buildItems(
            sampleTurn(),
            AssistantCollapse.EXPANDED,
            showReasoning = false,
        )

        assertEquals(listOf("u1", "steps:c", "f"), items.map { it.key })
        assertEquals(2, (items[1] as ChatItem.Steps).titleCount)
    }

    @Test
    fun `hiding reasoning removes it but keeps tools`() {
        val items = buildItems(
            listOf(
                textMessage("u1", Role.USER, "看一下"),
                reasoning("r1"),
                tool("t1", "c1", "shell"),
                textMessage("a1", Role.ASSISTANT, "好了"),
            ),
            AssistantCollapse.PROCESS_COLLAPSED,
            showReasoning = false,
        )
        assertEquals(listOf("u1", "steps:t1", "a1"), items.map { it.key })
    }

    @Test
    fun `工具调用始终展示`() {
        val items = buildItems(
            listOf(
                textMessage("u1", Role.USER, "看一下"),
                reasoning("r1"),
                tool("t1", "c1", "shell"),
                textMessage("a1", Role.ASSISTANT, "好了"),
            ),
            AssistantCollapse.PROCESS_COLLAPSED,
        )
        val ids = items.flatMap {
            when (it) {
                is ChatItem.Single -> listOf(it.message.id)
                is ChatItem.Steps -> it.steps.map { step -> step.id }
                is ChatItem.Files -> emptyList()
            }
        }
        assertEquals(listOf("u1", "r1", "t1", "a1"), ids)
    }

    @Test
    fun `卡片视图只取工具结果里的文本条目`() {
        val raw = """[{"type":"text","text":"第一段\n第二行"},{"type":"text","text":"第二段"}]"""
        assertEquals("第一段\n第二行\n\n第二段", toolOutputForCards(raw))
    }

    @Test
    fun `非结构化工具输出原样显示`() {
        assertEquals("hello", toolOutputForCards("hello"))
        assertEquals(null, toolOutputForCards(null))
    }

    @Test
    fun `failed tool stays visible`() {
        // 失败信息不能被折进组里而无声消失。
        val failed = ChatMessage(
            id = "t-fail",
            role = Role.ASSISTANT,
            kind = ChatMessage.Kind.TOOL,
            tool = ToolCard(callId = "c1", name = "shell", arguments = "{}", output = "", done = true),
            error = "连接失败",
        )
        val items = buildItems(
            listOf(textMessage("u1", Role.USER, "跑一下"), failed),
            AssistantCollapse.EXPANDED,
            showReasoning = false,
        )
        assertTrue(items.any { it is ChatItem.Single && it.message.id == "t-fail" })
    }

    @Test
    fun `blank reasoning and toolless tool rows do not count or render`() {
        val messages = listOf(
            textMessage("u1", Role.USER, "问"),
            ChatMessage("r", Role.ASSISTANT, ChatMessage.Kind.REASONING, text = ""),
            ChatMessage("t", Role.ASSISTANT, ChatMessage.Kind.TOOL, tool = null),
            textMessage("a1", Role.ASSISTANT, "答"),
        )
        val items = buildItems(messages, AssistantCollapse.RESULT_COLLAPSED)
        assertEquals(2, items.size)
        assertEquals("a1", (items[1] as ChatItem.Single).message.id)
        assertEquals(0, countSteps(messages))
    }


    @Test
    fun `只有错误码的历史失败消息仍然可见`() {
        val failure = ChatMessage(
            id = "e-code",
            role = Role.ASSISTANT,
            kind = ChatMessage.Kind.TEXT,
            errorCode = "MODEL_EXECUTION_ERROR",
        )
        val items = buildItems(
            listOf(textMessage("u1", Role.USER, "你好"), failure),
            AssistantCollapse.RESULT_COLLAPSED,
        )
        assertEquals(listOf("u1", "e-code"), items.map { it.key })
    }
}
