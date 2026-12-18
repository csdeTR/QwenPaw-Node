package io.qwenpaw.node.data.remote

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Bridge 智能体本地数据接口的路径、头与请求体。 */
class BridgeAgentDataApiTest {

    private lateinit var server: MockWebServer
    private lateinit var api: QwenPawApi
    private lateinit var conn: Connection

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = QwenPawApi()
        conn = Connection(
            server.url("/").toString().trimEnd('/'),
            token = "tk",
            agentId = "agent-x",
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `upload sends raw zip with agent header and auth`() {
        server.enqueue(MockResponse().setBody("""{"agent_id":"agent-x","size":4}"""))
        val bytes = byteArrayOf(1, 2, 3, 4)

        api.uploadBridgeAgentData(conn, "agent-x", bytes)

        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals(
            "/api/plugins/qwenpaw-node-bridge/agent-data/agent-x",
            request.path,
        )
        assertEquals("agent-x", request.getHeader("X-Agent-Id"))
        assertEquals("Bearer tk", request.getHeader("Authorization"))
        assertArrayEquals(bytes, request.body.readByteArray())
    }

    @Test
    fun `download request targets agent segment and encodes it`() {
        val request = api.bridgeAgentDataRequest(conn, "a/b")
        assertEquals("GET", request.method)
        assertEquals(
            "/api/plugins/qwenpaw-node-bridge/agent-data/a%2Fb",
            request.url.encodedPath,
        )
        assertEquals("agent-x", request.header("X-Agent-Id"))
        assertTrue(request.header("Authorization") == "Bearer tk")
    }
}
