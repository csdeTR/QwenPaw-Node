package io.qwenpaw.node.data.remote

import kotlinx.serialization.json.buildJsonObject
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 动态路径段与查询参数只编码一次。
 *
 * 历史缺陷：`encodeSegment` 先 URLEncoder，`resolve()` 再用 `addPathSegments` /
 * `query` 二次编码，含冒号、空格、中文、斜杠的 id 会变成 `%253A` 之类的 `%25…`。
 */
class ApiUrlEncodingTest {

    private lateinit var server: MockWebServer
    private lateinit var api: QwenPawApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = QwenPawApi()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun conn(prefix: String = "", basic: Boolean = false): Connection {
        val base = server.url(prefix).toString().trimEnd('/')
        return if (basic) {
            Connection(base, token = "tk", basicAuth = BasicAuth("u", "p"))
        } else {
            Connection(base, token = "tk")
        }
    }

    private fun jsonOk(body: String = "{}") {
        server.enqueue(MockResponse().setResponseCode(200).setBody(body))
    }

    @Test
    fun `skill and agent ids encode colons and slashes exactly once`() {
        jsonOk("")
        api.enableSkill(conn(), "技能 a:b/c")
        val skillReq = server.takeRequest()
        assertEquals("/api/skills/%E6%8A%80%E8%83%BD%20a%3Ab%2Fc/enable", skillReq.requestUrl!!.encodedPath)
        assertEquals(listOf("api", "skills", "技能 a:b/c", "enable"), skillReq.requestUrl!!.pathSegments)
        assertFalse(skillReq.requestUrl!!.encodedPath.contains("%25"))

        jsonOk("{}")
        api.agentRaw(conn(), "agent /?#%")
        val agentReq = server.takeRequest()
        assertEquals(listOf("api", "agents", "agent /?#%"), agentReq.requestUrl!!.pathSegments)
        assertFalse(agentReq.requestUrl!!.encodedPath.contains("%252F"))
        assertEquals("/api/agents/agent%20%2F%3F%23%25", agentReq.requestUrl!!.encodedPath)
    }

    @Test
    fun `channel colon names are not double encoded`() {
        jsonOk()
        api.channelHealth(conn(), "plugin:demo")
        val health = server.takeRequest()
        assertEquals(listOf("api", "config", "channels", "plugin:demo", "health"),
            health.requestUrl!!.pathSegments)
        assertFalse(health.requestUrl!!.encodedPath.contains("%25"))

        jsonOk()
        api.restartChannel(conn(), "plugin:demo")
        val restart = server.takeRequest()
        assertEquals(listOf("api", "config", "channels", "plugin:demo", "restart"),
            restart.requestUrl!!.pathSegments)
        assertFalse(restart.requestUrl!!.encodedPath.contains("%25"))

        jsonOk()
        api.channelConflictCheck(conn(), "plugin:demo", buildJsonObject {})
        val conflict = server.takeRequest()
        assertEquals(listOf("api", "config", "channels", "plugin:demo", "conflict-check"),
            conflict.requestUrl!!.pathSegments)
        assertFalse(conflict.requestUrl!!.encodedPath.contains("%25"))
    }

    @Test
    fun `provider encoded while model id keeps path slashes`() {
        jsonOk("")
        api.configureModel(
            conn(),
            "prov 1/2",
            "deepseek-ai/DeepSeek V3:free",
            buildJsonObject {},
        )
        val request = server.takeRequest()
        assertEquals(
            "/api/models/prov%201%2F2/models/deepseek-ai/DeepSeek%20V3:free/config",
            request.requestUrl!!.encodedPath,
        )
        assertFalse(request.requestUrl!!.encodedPath.contains("%25"))
    }

    @Test
    fun `backup job and portability ids encode reserved characters once`() {
        val id = "job /?#%"
        val events = api.backupJobEventsRequest(conn(), id)
        assertEquals(
            "/api/backups/jobs/job%20%2F%3F%23%25/events",
            events.url.encodedPath,
        )
        assertEquals(listOf("job /?#%"), events.url.pathSegments.drop(3).dropLast(1))

        jsonOk()
        api.portabilityJob(conn(), id)
        val portability = server.takeRequest()
        assertEquals("/api/plugins/qwenpaw-node-bridge/portability/jobs/job%20%2F%3F%23%25",
            portability.requestUrl!!.encodedPath)
    }

    @Test
    fun `query parameters with free text are encoded once`() {
        jsonOk()
        api.pendingApprovals(conn(), "sess /&#%=")
        assertEquals("sess /&#%=", server.takeRequest().requestUrl!!.queryParameter("session_id"))

        jsonOk()
        api.pushMessages(conn(), "sess /&#%=")
        assertEquals("sess /&#%=", server.takeRequest().requestUrl!!.queryParameter("session_id"))

        jsonOk("")
        api.stopChat(conn(), "chat /&#%=")
        assertEquals("chat /&#%=", server.takeRequest().requestUrl!!.queryParameter("chat_id"))

        jsonOk()
        api.cronDispatchTargets(conn(), channel = "频道 /&=", keyword = "k /?&#%", limit = 5)
        val url = server.takeRequest().requestUrl!!
        assertEquals("5", url.queryParameter("limit"))
        assertEquals("频道 /&=", url.queryParameter("channel"))
        assertEquals("k /?&#%", url.queryParameter("keyword"))
    }

    @Test
    fun `null query parameters are omitted and terminal segments are encoded`() {
        jsonOk()
        api.pendingApprovals(conn(), null)
        val approvalUrl = server.takeRequest().requestUrl!!
        assertNull(approvalUrl.queryParameter("session_id"))
        assertEquals(0, approvalUrl.querySize)

        jsonOk()
        api.terminalOutput(conn(), "group /", "term /?#%", 7)
        val terminalUrl = server.takeRequest().requestUrl!!
        assertEquals(
            "/api/terminals/group%20%2F/term%20%2F%3F%23%25/output",
            terminalUrl.encodedPath,
        )
        assertEquals("7", terminalUrl.queryParameter("after"))
    }

    @Test
    fun `base url path prefix and basic token fallback are kept`() {
        jsonOk("")
        api.enableSkill(conn(prefix = "/prefix", basic = true), "a")
        val request = server.takeRequest()
        assertEquals("/prefix/api/skills/a/enable", request.requestUrl!!.encodedPath)
        assertEquals("tk", request.requestUrl!!.queryParameter("token"))
        assertTrue(request.getHeader("Authorization")!!.startsWith("Basic "))
    }
}
