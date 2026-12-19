package io.qwenpaw.node.ui.acl

import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.delay
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Collections
import io.qwenpaw.node.MainDispatcherRule
import org.junit.Rule

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class AclViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var server: MockWebServer
    private lateinit var viewModel: AclViewModel
    private val paths = Collections.synchronizedList(mutableListOf<String>())

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                paths += path
                return when {
                    path.startsWith("/api/access-control/pending/all") ->
                        MockResponse().setBody("[]")
                    path.startsWith("/api/access-control") ->
                        MockResponse().setBody("{}")
                    path.startsWith("/api/mail-access-control/whitelist/add") ->
                        MockResponse().setResponseCode(503).setBody(
                            """{"detail":{"code":"mcp_plugin_unavailable","message":"MCP plugin is unavailable"}}""",
                        )
                    path.startsWith("/api/mail-access-control/pending/count") ->
                        MockResponse().setBody("{\"count\":0}")
                    path.startsWith("/api/mail-access-control/pending/all") ->
                        MockResponse().setBody("[]")
                    path.startsWith("/api/mail-access-control/agents") ->
                        MockResponse().setBody("{\"agents\":[]}")
                    path.startsWith("/api/mail-access-control/processing-pauses") ->
                        MockResponse().setBody("[]")
                    path.startsWith("/api/mail-access-control") ->
                        MockResponse().setBody("{}")
                    else -> MockResponse().setBody("{}")
                }
            }
        }
        server.start()
        val conn = Connection(server.url("/").toString().trimEnd('/'), null, "agent-1")
        viewModel = AclViewModel(QwenPawApi(), { conn })
    }

    @After
    fun tearDown() {
        mainDispatcherRule.onReset { server.shutdown() }
        viewModel.close()
    }

    @Test
    fun `mail write rejected by mcp plugin gate exposes guidance state`() = runBlocking {
        viewModel.addMember("agent-1", "sender@example.com", "", mail = true)

        val flagged = withTimeoutOrNull(5_000) {
            while (!viewModel.state.value.mcpUnavailable) delay(20)
            true
        }
        assertTrue("503 mcp_plugin_unavailable 应标记为插件不可用", flagged == true)
        assertTrue(!viewModel.state.value.busy)
        assertTrue(!viewModel.state.value.error.isNullOrBlank())

        viewModel.dismissNotice()
        assertFalse(viewModel.state.value.mcpUnavailable)
    }

    @Test
    fun `channel scoped add ignores mail tab and posts chat endpoint`() = runBlocking {
        viewModel.addMember("console", "user-1", "", mail = false)

        val posted = withTimeoutOrNull(5_000) {
            while (synchronized(paths) {
                    paths.none { it.startsWith("/api/access-control/whitelist/add") }
                }
            ) {
                delay(20)
            }
            true
        }
        assertTrue("应请求聊天频道白名单端点", posted == true)
        assertFalse(
            synchronized(paths) {
                paths.any { it.startsWith("/api/mail-access-control/whitelist/add") }
            },
        )
    }
}
