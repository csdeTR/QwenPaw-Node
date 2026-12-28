package io.qwenpaw.node.ui.mcp

import io.qwenpaw.node.MainDispatcherRule
import io.qwenpaw.node.TestTexts
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Collections

/**
 * MCP 连接状态与重连（服务端 2.3.1.post1 起）。
 *
 * 重连端点的 `client_key` 走 `{client_key:path}`，可能含 `/`，
 * 因此请求路径必须原样保留斜杠，不能被分段编码成 `%2F`。
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class McpReconnectTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var server: MockWebServer
    private lateinit var viewModel: McpViewModel
    private val requests = Collections.synchronizedList(mutableListOf<Pair<String, String>>())

    @Volatile
    private var reconnectStatus = 202

    private fun clientJson(key: String, status: String, error: String? = null): String {
        val err = if (error == null) "null" else "\"$error\""
        return """{"key":"$key","name":"Srv","enabled":true,"transport":"stdio","command":"x","args":[],"env":{},"cwd":"","tools":null,"connection_status":"$status","connection_error":$err}"""
    }

    @Before
    fun setUp() {
        TestTexts.install()
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                requests += request.method.orEmpty() to path
                return when {
                    path == "/api/mcp" && request.method == "GET" ->
                        MockResponse().setBody("[${clientJson("srv/a", "failed", "boom")}]")
                    path.startsWith("/api/mcp/reconnect/") && request.method == "POST" -> {
                        if (reconnectStatus == 202) {
                            MockResponse().setResponseCode(202)
                                .setBody(clientJson("srv/a", "active"))
                        } else {
                            MockResponse().setResponseCode(reconnectStatus)
                                .setBody("""{"detail":"Enable the MCP client to reconnect"}""")
                        }
                    }
                    else -> MockResponse().setBody("{}")
                }
            }
        }
        server.start()
        val conn = Connection(server.url("/").toString().trimEnd('/'), "tk")
        viewModel = McpViewModel(QwenPawApi(), { conn })
    }

    @After
    fun tearDown() {
        mainDispatcherRule.onReset { server.shutdown() }
        viewModel.close()
    }

    @Test
    fun `refresh exposes connection status and error`() = runBlocking {
        viewModel.refresh()
        val loaded = withTimeoutOrNull(5_000) {
            while (viewModel.state.value.clients.isEmpty()) kotlinx.coroutines.delay(20)
            viewModel.state.value
        }
        val state = requireNotNull(loaded)
        val row = state.clients.single()
        assertEquals("failed", row.connectionStatus)
        assertEquals("boom", row.connectionError)
    }

    @Test
    fun `reconnect keeps slashes in the client key and replaces the row`() = runBlocking {
        viewModel.refresh()
        withTimeoutOrNull(5_000) {
            while (viewModel.state.value.clients.isEmpty()) kotlinx.coroutines.delay(20)
        }
        viewModel.reconnect("srv/a")
        val state = withTimeoutOrNull(5_000) {
            while (viewModel.state.value.clients.singleOrNull()?.connectionStatus != "active") {
                kotlinx.coroutines.delay(20)
            }
            viewModel.state.value
        }
        val current = requireNotNull(state)
        assertEquals("active", current.clients.single().connectionStatus)
        assertTrue(current.rowErrors.isEmpty())

        val reconnectCall = requests.firstOrNull { it.second == "/api/mcp/reconnect/srv/a" }
        assertTrue("reconnect path must keep the slash", reconnectCall != null)
    }

    @Test
    fun `reconnect on a disabled client surfaces a hint`() = runBlocking {
        reconnectStatus = 409
        viewModel.refresh()
        withTimeoutOrNull(5_000) {
            while (viewModel.state.value.clients.isEmpty()) kotlinx.coroutines.delay(20)
        }
        viewModel.reconnect("srv/a")
        val state = withTimeoutOrNull(5_000) {
            while (viewModel.state.value.rowErrors.isEmpty()) kotlinx.coroutines.delay(20)
            viewModel.state.value
        }
        val current = requireNotNull(state)
        assertTrue(current.rowErrors.keys.contains("srv/a"))
    }
}
