package io.qwenpaw.node.data.remote

import io.qwenpaw.node.TestTexts
import io.qwenpaw.node.data.model.McpOAuthStartDto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** 2.3.1 新增/变更协议的报文与错误解析。 */
class Protocol231ApiTest {

    private lateinit var server: MockWebServer
    private lateinit var api: QwenPawApi
    private lateinit var conn: Connection

    @Before
    fun setUp() {
        TestTexts.install()
        server = MockWebServer()
        server.start()
        api = QwenPawApi()
        conn = Connection(server.url("/").toString().trimEnd('/'), "tk")
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun bodyOf(text: String) = Json.parseToJsonElement(text).jsonObject

    @Test
    fun `chat list and detail exclude app owned chats`() {
        server.enqueue(MockResponse().setBody("[]"))
        server.enqueue(MockResponse().setBody("{}"))
        api.chats(conn)
        val listReq = server.takeRequest()
        assertEquals("/api/chats", listReq.requestUrl!!.encodedPath)
        assertEquals("false", listReq.requestUrl!!.queryParameter("include_app_owned"))
        assertEquals("false", listReq.requestUrl!!.queryParameter("archived"))

        api.chat(conn, "chat-1")
        val detailReq = server.takeRequest()
        assertEquals("/api/chats/chat-1", detailReq.requestUrl!!.encodedPath)
        assertEquals("false", detailReq.requestUrl!!.queryParameter("include_app_owned"))
    }

    @Test
    fun `chat history parses context state steer and fork capabilities`() {
        server.enqueue(
            MockResponse().setBody(
                """
                {"messages":[],"steer_scope":"turn",
                 "steer":{"active_turn_id":"turn-1","needs_sync":false,
                   "receipts_by_turn":{"turn-1":[{"turn_id":"turn-1","client_message_id":"cid","user_message_id":"u1",
                     "content":[],"append_seq":2,"revision":1,"status":"accepted"}]}},
                 "turn_fork_capabilities":{"turn-1":true},
                 "history":{"has_more":true,"next_before":"c1","snapshot":"s","migration_pending":false},
                 "context_state":{"generation":3,"usage":{"context_usage":{"estimated_tokens":1000,"max_input_length":10000,"context_usage_ratio":10.0}}}}
                """.trimIndent(),
            ),
        )
        val history = api.chat(conn, "chat-1")
        server.takeRequest()
        assertEquals("turn", history.steerScope)
        assertEquals("turn-1", history.steer?.activeTurnId)
        assertEquals("accepted", history.steer?.receiptsByTurn?.get("turn-1")?.single()?.status)
        assertEquals(true, history.turnForkCapabilities["turn-1"])
        assertEquals(true, history.history?.hasMore)
        assertEquals("c1", history.history?.nextBefore)
        assertEquals(3, history.contextState?.generation)
        assertEquals(10.0, history.contextState?.usage?.contextUsage?.contextUsageRatio ?: 0.0, 0.001)
    }

    @Test
    fun `steer status and submit use the turn endpoints`() {
        server.enqueue(
            MockResponse().setBody(
                """{"scope":"turn","turn_id":"turn-1","can_steer":true,"needs_sync":false,"receipts":[]}""",
            ),
        )
        val status = api.chatSteerStatus(conn, "chat-1")
        assertEquals("turn-1", status.turnId)
        assertTrue(status.canSteer)
        val statusReq = server.takeRequest()
        assertEquals("/api/chats/chat-1/steer", statusReq.requestUrl!!.encodedPath)
        assertEquals(null, statusReq.requestUrl!!.queryParameter("turn_id"))

        server.enqueue(
            MockResponse().setBody("""{"scope":"turn","turn_id":"legacy:2","can_steer":true}"""),
        )
        api.chatSteerStatus(conn, "chat-1", "legacy:2")
        val turnReq = server.takeRequest()
        assertEquals("legacy:2", turnReq.requestUrl!!.queryParameter("turn_id"))
        assertEquals("turn_id=legacy%3A2", turnReq.requestUrl!!.encodedQuery)

        server.enqueue(
            MockResponse().setBody(
                """{"turn_id":"turn-1","client_message_id":"cid","user_message_id":"u1","content":[],"append_seq":1,"revision":1,"status":"accepted"}""",
            ),
        )
        val receipt = api.sendChatSteer(
            conn,
            "chat-1",
            "turn-1",
            "cid",
            Json.parseToJsonElement("""[{"type":"text","text":"补充"}]""").jsonArray,
        )
        assertEquals("accepted", receipt.status)
        val postReq = server.takeRequest()
        assertEquals("POST", postReq.method)
        assertEquals("/api/chats/chat-1/steer", postReq.requestUrl!!.encodedPath)
        val body = bodyOf(postReq.body.readUtf8())
        assertEquals("turn-1", body["turn_id"]!!.jsonPrimitive.content)
        assertEquals("cid", body["client_message_id"]!!.jsonPrimitive.content)
        assertEquals(1, body["content"]!!.jsonArray.size)
    }

    @Test
    fun `fork capability and fork use the turn endpoints`() {
        server.enqueue(MockResponse().setBody("""{"can_fork":false,"reason":"no boundary"}"""))
        val capability = api.chatForkCapability(conn, "chat-1", "legacy:2")
        assertFalse(capability.canFork)
        assertEquals("no boundary", capability.reason)
        val capReq = server.takeRequest()
        assertEquals("/api/chats/chat-1/fork-capability", capReq.requestUrl!!.encodedPath)
        assertEquals("legacy:2", capReq.requestUrl!!.queryParameter("turn_id"))
        assertEquals("turn_id=legacy%3A2", capReq.requestUrl!!.encodedQuery)

        server.enqueue(
            MockResponse().setBody("""{"id":"chat-2","name":"分支","parent_chat_id":"chat-1","fork_turn_id":"legacy:2"}"""),
        )
        val created = api.forkChat(conn, "chat-1", "legacy:2")
        assertEquals("chat-2", created.id)
        assertEquals("chat-1", created.parentChatId)
        val forkReq = server.takeRequest()
        assertEquals("POST", forkReq.method)
        assertEquals("/api/chats/chat-1/fork", forkReq.requestUrl!!.encodedPath)
        assertEquals("legacy:2", bodyOf(forkReq.body.readUtf8())["turn_id"]!!.jsonPrimitive.content)
    }

    @Test
    fun `nested detail code is carried onto the exception`() {
        server.enqueue(
            MockResponse().setResponseCode(503).setBody(
                """{"detail":{"code":"mcp_plugin_unavailable","message":"MCP plugin is unavailable"}}""",
            ),
        )
        try {
            api.mcpClients(conn)
            fail("应抛出 ApiException")
        } catch (e: ApiException) {
            assertEquals(503, e.code)
            assertEquals("mcp_plugin_unavailable", e.errorCode)
            assertTrue(e.detail.orEmpty().contains("mcp_plugin_unavailable"))
            assertEquals("MCP plugin is unavailable", e.message)
            assertTrue(isMcpPluginUnavailable(e))
        }
    }

    @Test
    fun `mcp plugin state and local whisper install parse 2_3_1 fields`() {
        server.enqueue(
            MockResponse().setBody(
                """{"id":"qwenpaw-mcp","installed":true,"enabled":true,"status":"inactive","available":false,
                    "update":{"installed_version":"1.0.0","version":"1.1.0","source":"bundled:qwenpaw-mcp"},
                    "workspace":{"id":"default","status":"needs_review","eligible":false,"diagnostics":["x"]}}""",
            ),
        )
        val state = api.mcpPluginState(conn)
        assertEquals("inactive", state.status)
        assertEquals("bundled:qwenpaw-mcp", state.update?.source)
        assertEquals("needs_review", state.workspace?.status)
        assertEquals("/api/mcp-plugin", server.takeRequest().requestUrl!!.encodedPath)

        server.enqueue(MockResponse().setResponseCode(202).setBody("""{"state":"installing","plugin_installed":true}"""))
        val whisper = api.installLocalWhisper(conn)
        assertEquals("installing", whisper.state)
        assertTrue(whisper.pluginInstalled)
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/api/workspace/local-whisper-install", req.requestUrl!!.encodedPath)
    }

    @Test
    fun `mcp oauth status carries session id and attempt status`() {
        server.enqueue(
            MockResponse().setBody(
                """{"authorized":false,"can_revoke":false,"attempt_status":"expired"}""",
            ),
        )
        val status = api.mcpOAuthStatus(conn, "web", "s/1")
        assertEquals("expired", status.attemptStatus)
        assertEquals(false, status.canRevoke)
        val req = server.takeRequest()
        assertEquals("/api/mcp/oauth/status/web", req.requestUrl!!.encodedPath)
        assertEquals("s/1", req.requestUrl!!.queryParameter("session_id"))
        assertEquals("session_id=s%2F1", req.requestUrl!!.encodedQuery)

        server.enqueue(MockResponse().setBody("""{"auth_url":"https://a","session_id":"s-2"}"""))
        api.mcpOAuthStart(conn, "web", McpOAuthStartDto(url = "https://example.com/mcp"))
        server.takeRequest()
    }

    @Test
    fun `plugin install sends source and force flag`() {
        server.enqueue(MockResponse().setBody("""{"id":"local-llamacpp","loaded":true,"enabled":true}"""))
        api.installPlugin(conn, "bundled:local-llamacpp", force = true)
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/api/plugins/install", req.requestUrl!!.encodedPath)
        val body = bodyOf(req.body.readUtf8())
        assertEquals("bundled:local-llamacpp", body["source"]!!.jsonPrimitive.content)
        assertEquals("true", body["force"]!!.jsonPrimitive.content)
    }
}
