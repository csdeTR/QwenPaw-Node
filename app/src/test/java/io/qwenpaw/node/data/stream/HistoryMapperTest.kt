package io.qwenpaw.node.data.stream

import io.qwenpaw.node.data.model.MessageDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import io.qwenpaw.node.ui.i18n.Texts

/** 历史消息映射测试，使用本机真实返回结构。 */
@RunWith(RobolectricTestRunner::class)
class HistoryMapperTest {

    @Before
    fun setUp() {
        Texts.install(RuntimeEnvironment.getApplication())
    }

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    private fun parse(text: String): List<MessageDto> =
        json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(MessageDto.serializer()), text)

    @Test
    fun `maps user and assistant text`() {
        val raw = """
            [
              {"type":"message","role":"user","content":[{"type":"text","delta":false,"text":"你好"}],"status":"completed"},
              {"type":"message","role":"assistant","content":[{"type":"text","delta":false,"text":"你好，有什么可以帮你"}],"status":"completed"}
            ]
        """.trimIndent()
        val messages = HistoryMapper.map(parse(raw))

        assertEquals(2, messages.size)
        assertEquals(Role.USER, messages[0].role)
        assertEquals("你好", messages[0].text)
        assertEquals(Role.ASSISTANT, messages[1].role)
    }

    @Test
    fun `maps reasoning separately`() {
        val raw = """
            [
              {"type":"reasoning","role":"assistant","content":[{"type":"text","text":"思考中"}],"status":"completed"},
              {"type":"message","role":"assistant","content":[{"type":"text","text":"结论"}],"status":"completed"}
            ]
        """.trimIndent()
        val messages = HistoryMapper.map(parse(raw))

        assertEquals(ChatMessage.Kind.REASONING, messages[0].kind)
        assertEquals(ChatMessage.Kind.TEXT, messages[1].kind)
    }

    @Test
    fun `pairs tool call and output from history`() {
        val raw = """
            [
              {"type":"plugin_call","role":"assistant","content":[{"type":"data","data":{"call_id":"call_1","name":"execute_shell_command","arguments":"{\"command\": \"ls -la\"}"}}],"status":"completed"},
              {"type":"plugin_call_output","role":"tool","content":[{"type":"data","data":{"call_id":"call_1","name":"execute_shell_command","output":"总计 328"}}],"status":"completed"}
            ]
        """.trimIndent()
        val messages = HistoryMapper.map(parse(raw))

        assertEquals(1, messages.size)
        val tool = messages[0].tool
        assertNotNull(tool)
        assertEquals("execute_shell_command", tool!!.name)
        assertEquals("总计 328", tool.output)
        assertTrue(tool.done)
    }

    @Test
    fun `skips empty assistant message`() {
        val raw = """[{"type":"message","role":"assistant","content":[],"status":"completed"}]"""
        assertTrue(HistoryMapper.map(parse(raw)).isEmpty())
    }

    @Test
    fun `tolerates unknown message type`() {
        val raw = """[{"type":"future_type","role":"assistant","content":[{"type":"text","text":"兼容"}],"status":"completed"}]"""
        val messages = HistoryMapper.map(parse(raw))
        assertEquals("兼容", messages.single().text)
    }

    // 回归：服务端同一个 msg_id 会在历史中重复出现，重复的 LazyColumn key 会直接崩溃。
    @Test
    fun `deduplicates repeated msg id in history`() {
        val raw = """
            [
              {"id":"msg_dup","type":"reasoning","role":"assistant","content":[{"type":"text","text":"想一想"}],"status":"completed"},
              {"id":"msg_dup","type":"message","role":"assistant","content":[{"type":"text","text":"结论"}],"status":"completed"}
            ]
        """.trimIndent()
        val messages = HistoryMapper.map(parse(raw))

        assertEquals(2, messages.size)
        assertEquals(2, messages.map { it.id }.toSet().size)
        assertEquals("想一想", messages[0].text)
        assertEquals("结论", messages[1].text)
    }

    // 图片附件历史上会被内联成 data URI，映射后应成为 IMAGE 单元。
    @Test
    fun `maps inline base64 image block`() {
        val raw = """
            [
              {"id":"m1","type":"message","role":"user","content":[
                {"type":"text","text":"这张图什么颜色"},
                {"type":"image","image_url":"data:image/png;base64,iVBORw0KGgo="}
              ],"status":"completed"}
            ]
        """.trimIndent()
        val messages = HistoryMapper.map(parse(raw))

        assertEquals(1, messages.size)
        val message = messages.single()
        assertEquals(ChatMessage.Kind.TEXT, message.kind)
        assertEquals(Role.USER, message.role)
        assertEquals("这张图什么颜色", message.text)
        val attachment = message.attachments.single()
        assertEquals("data:image/png;base64,iVBORw0KGgo=", attachment.url)
        assertTrue(attachment.isImage)
    }

    // 老协议把本地路径放在 source.url，也要能取到。
    @Test
    fun `maps image url from legacy source field`() {
        val raw = """
            [{"id":"m2","type":"message","role":"assistant","content":[
              {"type":"image","source":{"type":"url","url":"http://host/a.png"}}
            ],"status":"completed"}]
        """.trimIndent()
        val messages = HistoryMapper.map(parse(raw))

        assertEquals(1, messages.size)
        assertEquals(ChatMessage.Kind.IMAGE, messages[0].kind)
        assertEquals("http://host/a.png", messages[0].imageUrl)
    }

    // view_image 的输出是「图片块 + 说明」，映射后应留下缩略图，不再带整段 base64。
    @Test
    fun `view image output keeps a thumbnail and drops the base64`() {
        val raw = """
            [
              {"type":"plugin_call","role":"assistant","content":[{"type":"data","data":{"call_id":"v1","name":"view_image","arguments":"{\"image_path\":\"/tmp/a.png\"}"}}],"status":"completed"},
              {"type":"plugin_call_output","role":"tool","content":[{"type":"data","data":{"call_id":"v1","name":"view_image","output":"[{\"type\":\"data\",\"source\":{\"type\":\"base64\",\"data\":\"iVBORw0KGgo=\",\"media_type\":\"image/png\"}},{\"type\":\"text\",\"text\":\"Image loaded: a.png\"}]"}}],"status":"completed"}
            ]
        """.trimIndent()
        val tool = HistoryMapper.map(parse(raw)).single().tool!!

        assertEquals(1, tool.images.size)
        assertEquals("data:image/png;base64,iVBORw0KGgo=", tool.images[0].source)
        assertFalse(tool.output.orEmpty().contains("iVBORw0KGgo"))
        assertTrue(tool.output.orEmpty().contains("Image loaded"))
    }

    @Test
    fun `shell tool title is kept on the tool card`() {
        val raw = """
            [{"type":"plugin_call","role":"assistant","content":[{"type":"data","data":{"call_id":"c1","name":"execute_shell_command","arguments":"{\"command\": \"git status\", \"title\": \"检查工作区状态\"}"}}],"status":"completed"}]
        """.trimIndent()
        val tool = HistoryMapper.map(parse(raw)).single().tool!!
        assertEquals("检查工作区状态", tool.title)
    }

    @Test
    fun `orders by transcript ordinal and keeps position metadata`() {
        val raw = """
            [
              {"id":"m2","type":"message","role":"assistant","content":[{"type":"text","text":"后"}],"status":"completed",
               "metadata":{"qwenpaw_transcript_position":{"turn_id":"turn-1","turn_seq":2,"ordinal":5},
                 "client_message_id":"cid-2","input_kind":"steer","after_user_message_id":"user-1"}},
              {"id":"m1","type":"message","role":"assistant","content":[{"type":"text","text":"前"}],"status":"completed",
               "metadata":{"qwenpaw_transcript_position":{"turn_id":"turn-1","turn_seq":1,"ordinal":4}}}
            ]
        """.trimIndent()
        val messages = HistoryMapper.map(parse(raw))
        assertEquals(listOf("前", "后"), messages.map { it.text })
        assertEquals("turn-1", messages[1].turnId)
        assertEquals("cid-2", messages[1].clientMessageId)
        assertEquals("steer", messages[1].inputKind)
        assertEquals("user-1", messages[1].afterUserMessageId)
        assertEquals(5, messages[1].ordinal)
    }

    // 文件附件降级成一行文字，避免正文被整块吞掉。
    @Test
    fun `renders file attachment as text hint`() {
        val raw = """
            [{"id":"m3","type":"message","role":"user","content":[
              {"type":"file","file_url":"http://host/report.pdf","filename":"report.pdf"}
            ],"status":"completed"}]
        """.trimIndent()
        val messages = HistoryMapper.map(parse(raw))

        assertEquals(1, messages.size)
        val message = messages.single()
        assertEquals(ChatMessage.Kind.TEXT, message.kind)
        assertEquals("", message.text)
        val attachment = message.attachments.single()
        assertEquals("report.pdf", attachment.fileName)
        assertEquals("http://host/report.pdf", attachment.url)
        assertFalse(attachment.isImage)
    }

    @Test
    fun `merges multiple user attachments into one message in original order`() {
        val raw = """
            [{"id":"m4","type":"message","role":"user","content":[
              {"type":"text","text":"请看这些附件"},
              {"type":"image","image_url":"http://host/a.png","filename":"a.png"},
              {"type":"image","image_url":"http://host/b.jpg"},
              {"type":"file","file_url":"http://host/report.pdf","filename":"report.pdf"}
            ],"status":"completed"}]
        """.trimIndent()
        val messages = HistoryMapper.map(parse(raw))

        assertEquals(1, messages.size)
        val message = messages.single()
        assertEquals("请看这些附件", message.text)
        assertEquals(listOf("a.png", "b.jpg", "report.pdf"), message.attachments.map { it.fileName })
        assertEquals(listOf(true, true, false), message.attachments.map { it.isImage })
    }

    @Test
    fun `reads original file name and size from server file blocks`() {
        val raw = """
            [{"id":"m5","type":"message","role":"user","content":[
              {"type":"text","text":""},
              {"type":"file","file_url":"http://host/media/c31dce403b4d46db882e1d83f49c6711_tinymr-v1.0.0.zip",
               "filename":null,"file_name":"tinymr-v1.0.0.zip","file_size":13259},
              {"type":"image","image_url":"http://host/media/26e3f4737b4941e084033df5249613e4_1010.png"}
            ],"status":"completed"}]
        """.trimIndent()
        val message = HistoryMapper.map(parse(raw)).single()
        val file = message.attachments[0]
        assertEquals("tinymr-v1.0.0.zip", file.fileName)
        assertEquals("tinymr-v1.0.0.zip", file.displayName)
        assertEquals(13259L, file.sizeBytes)
        assertFalse(file.isImage)
        val image = message.attachments[1]
        assertEquals("1010.png", image.fileName)
        assertEquals("1010.png", image.displayName)
        assertTrue(image.isImage)
    }

    @Test
    fun `falls back to url basename without storage prefix only when no explicit name exists`() {
        val raw = """
            [{"id":"m6","type":"message","role":"user","content":[
              {"type":"file","file_url":"http://host/media/2d929fe22fd6484ea8164d979d3df321_QQMusic_YQQWinPCDL.exe"},
              {"type":"file","file_url":"http://host/media/c31dce403b4d46db882e1d83f49c6711_tinymr-v1.0.0.zip",
               "file_name":"c31dce403b4d46db882e1d83f49c6711_keep-me.zip"}
            ],"status":"completed"}]
        """.trimIndent()
        val attachments = HistoryMapper.map(parse(raw)).single().attachments
        assertEquals("QQMusic_YQQWinPCDL.exe", attachments[0].fileName)
        assertEquals("QQMusic_YQQWinPCDL.exe", attachments[0].displayName)
        assertEquals("c31dce403b4d46db882e1d83f49c6711_keep-me.zip", attachments[1].fileName)
        assertEquals("c31dce403b4d46db882e1d83f49c6711_keep-me.zip", attachments[1].displayName)
    }

    @Test
    fun `multi turn ordinal resets do not reorder turns`() {
        val raw = """
            [
              {"id":"u1","type":"message","role":"user","content":[{"type":"text","text":"第一问"}],"status":"completed",
               "metadata":{"qwenpaw_transcript_position":{"turn_id":"t1","turn_seq":1,"ordinal":0}}},
              {"id":"a1","type":"message","role":"assistant","content":[{"type":"text","text":"第一答"}],"status":"completed",
               "metadata":{"qwenpaw_transcript_position":{"turn_id":"t1","turn_seq":1,"ordinal":1}}},
              {"id":"u2","type":"message","role":"user","content":[{"type":"text","text":"第二问"}],"status":"completed",
               "metadata":{"qwenpaw_transcript_position":{"turn_id":"t2","turn_seq":2,"ordinal":0}}},
              {"id":"a2","type":"message","role":"assistant","content":[{"type":"text","text":"第二答"}],"status":"completed",
               "metadata":{"qwenpaw_transcript_position":{"turn_id":"t2","turn_seq":2,"ordinal":1}}}
            ]
        """.trimIndent()
        val messages = HistoryMapper.map(parse(raw))
        assertEquals(listOf("第一问", "第一答", "第二问", "第二答"), messages.map { it.text })
        assertEquals(listOf(1, 1, 2, 2), messages.map { it.turnSeq })
    }

    @Test
    fun `failed steer receipt is restored with reason`() {
        val raw = """
            {
              "status":"idle",
              "messages":[
                {"id":"u1","type":"message","role":"user","content":[{"type":"text","text":"第一问"}],"status":"completed",
                 "metadata":{"qwenpaw_transcript_position":{"turn_id":"t1","turn_seq":1,"ordinal":0}}},
                {"id":"a1","type":"message","role":"assistant","content":[{"type":"text","text":"第一答"}],"status":"completed",
                 "metadata":{"qwenpaw_transcript_position":{"turn_id":"t1","turn_seq":1,"ordinal":1}}}
              ],
              "steer":{"active_turn_id":null,"needs_sync":false,"receipts_by_turn":{
                "t1":[{"turn_id":"t1","client_message_id":"cid-1","user_message_id":"su1",
                       "content":[{"type":"text","text":"补充一句"}],"append_seq":2,
                       "status":"failed","reason":"cancelled"}]}}
            }
        """.trimIndent()
        val history = json.decodeFromString(
            io.qwenpaw.node.data.model.ChatHistoryDto.serializer(),
            raw,
        )
        val messages = HistoryMapper.map(history)
        val steer = messages.single { it.inputKind == "steer" }
        assertEquals("补充一句", steer.text)
        assertEquals(Role.USER, steer.role)
        assertEquals("failed", steer.steerStatus)
        assertEquals("cancelled", steer.steerReason)
        assertEquals("t1", steer.turnId)
        // 同一轮内不拆回合，失败修正作为行内用户消息补在轮末。
        assertEquals(3, messages.size)
    }

    @Test
    fun `failed turn without assistant output synthesizes error from top-level turn state`() {
        val raw = """
            [
              {"id":"u1","type":"message","role":"user","content":[{"type":"text","text":"你好"}],"status":"completed",
               "metadata":{"qwenpaw_transcript_position":{"turn_id":"t1","turn_seq":1,"ordinal":0},
                 "qwenpaw_turn_state":{"status":"failed","finished_at":"2026-12-21T01:00:00Z",
                   "error":{"code":"MODEL_EXECUTION_ERROR","message":""}}}},
              {"id":"a1","type":"message","role":"assistant","content":[],"status":"completed",
               "metadata":{"qwenpaw_transcript_position":{"turn_id":"t1","turn_seq":1,"ordinal":1},
                 "qwenpaw_turn_state":{"status":"failed","finished_at":"2026-12-21T01:00:00Z",
                   "error":{"code":"MODEL_EXECUTION_ERROR","message":""}}}}
            ]
        """.trimIndent()
        val messages = HistoryMapper.map(parse(raw))
        assertEquals(2, messages.size)
        assertEquals(Role.USER, messages[0].role)
        assertEquals(Role.ASSISTANT, messages[1].role)
        assertTrue(messages[1].hasError)
        assertEquals("MODEL_EXECUTION_ERROR", messages[1].errorCode)
        assertEquals(null, messages[1].error)
        assertEquals("2026-12-21T01:00:00Z", messages[1].finishedAt)
    }

    @Test
    fun `failed turn reads nested metadata turn state and message`() {
        val raw = """
            [{"id":"u1","type":"message","role":"user","content":[{"type":"text","text":"问题"}],"status":"completed",
              "metadata":{"qwenpaw_transcript_position":{"turn_id":"t2","turn_seq":1,"ordinal":0},
                "metadata":{"qwenpaw_turn_state":{"status":"failed","error":{"code":"RATE_LIMITED","message":"配额不足"}}}}}]
        """.trimIndent()
        val messages = HistoryMapper.map(parse(raw))
        assertEquals(2, messages.size)
        assertEquals("RATE_LIMITED", messages[1].errorCode)
        assertEquals("配额不足", messages[1].error)
    }

    @Test
    fun `failed partial assistant keeps one error on final assistant text`() {
        val raw = """
            [
              {"id":"u1","type":"message","role":"user","content":[{"type":"text","text":"问题"}],"status":"completed",
               "metadata":{"qwenpaw_transcript_position":{"turn_id":"t3","turn_seq":1,"ordinal":0},
                 "qwenpaw_turn_state":{"status":"failed","error":{"code":"MODEL_EXECUTION_ERROR"}}}},
              {"id":"a1","type":"message","role":"assistant","content":[{"type":"text","text":"半截回答"}],"status":"completed",
               "metadata":{"qwenpaw_transcript_position":{"turn_id":"t3","turn_seq":1,"ordinal":1},
                 "qwenpaw_turn_state":{"status":"failed","error":{"code":"MODEL_EXECUTION_ERROR"}}}}
            ]
        """.trimIndent()
        val messages = HistoryMapper.map(parse(raw))
        assertEquals(2, messages.size)
        assertTrue(messages[1].hasError)
        assertEquals("MODEL_EXECUTION_ERROR", messages[1].errorCode)
        assertEquals("半截回答", messages[1].text)
    }

    @Test
    fun `failed turn without code or message still marks error fallback`() {
        val raw = """
            [{"id":"u1","type":"message","role":"user","content":[{"type":"text","text":"问题"}],"status":"completed",
              "metadata":{"qwenpaw_turn_state":{"status":"failed","error":{}}}}]
        """.trimIndent()
        val messages = HistoryMapper.map(parse(raw))
        assertEquals(2, messages.size)
        assertTrue(messages[1].hasError)
        assertEquals("", messages[1].errorCode)
        assertEquals(null, messages[1].error)
    }
}
