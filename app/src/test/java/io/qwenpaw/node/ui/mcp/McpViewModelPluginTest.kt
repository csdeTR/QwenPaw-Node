package io.qwenpaw.node.ui.mcp

import io.qwenpaw.node.TestTexts
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Collections
import io.qwenpaw.node.MainDispatcherRule
import org.junit.Rule

/** MCP 插件状态读取、安装、启用与更新。 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class McpViewModelPluginTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var server: MockWebServer
    private lateinit var viewModel: McpViewModel
    private val requests = Collections.synchronizedList(mutableListOf<Pair<String, String>>())
    @Volatile
    private var installed = false
    private val installBodies = Collections.synchronizedList(mutableListOf<String>())

    @Before
    fun setUp() {
        TestTexts.install()
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                requests += request.method.orEmpty() to path
                return when {
                    path == "/api/mcp-plugin" && request.method == "GET" ->
                        if (installed) {
                            MockResponse().setBody(
                                """{"id":"qwenpaw-mcp","installed":true,"enabled":true,"status":"active","available":true}""",
                            )
                        } else {
                            MockResponse().setBody(
                                """{"id":"qwenpaw-mcp","installed":false,"enabled":false,"status":"not_installed","available":false,
                                    "update":{"installed_version":"1.0.0","version":"1.1.0","source":"bundled:qwenpaw-mcp"}}""",
                            )
                        }
                    path == "/api/mcp-plugin/install" && request.method == "POST" -> {
                        installed = true
                        MockResponse().setBody(
                            """{"id":"qwenpaw-mcp","installed":true,"enabled":true,"status":"active","available":true}""",
                        )
                    }
                    path == "/api/plugins/install" && request.method == "POST" -> {
                        installBodies += request.body.readUtf8()
                        installed = true
                        MockResponse().setBody("""{"id":"qwenpaw-mcp","loaded":true,"enabled":true}""")
                    }
                    path == "/api/mcp" -> MockResponse().setBody("[]")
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
    fun `refresh reads plugin state and activate installs then reloads`() = runBlocking {
        viewModel.refresh()
        val loaded = withTimeoutOrNull(5_000) {
            while (viewModel.state.value.plugin == null || !viewModel.state.value.loaded) delay(20)
            true
        }
        assertTrue(loaded == true)
        assertEquals("not_installed", viewModel.state.value.plugin?.status)

        viewModel.activatePlugin()
        val active = withTimeoutOrNull(5_000) {
            while (!installed || viewModel.state.value.plugin?.status != "active") delay(20)
            true
        }
        assertTrue("未安装时应调用 /api/mcp-plugin/install", active == true)
        assertTrue(requests.any { it.first == "POST" && it.second == "/api/mcp-plugin/install" })
    }

    @Test
    fun `update plugin installs bundled source with force`() = runBlocking {
        viewModel.refresh()
        withTimeoutOrNull(5_000) {
            while (viewModel.state.value.plugin?.update == null) delay(20)
            true
        }
        viewModel.updatePlugin()
        val updated = withTimeoutOrNull(5_000) {
            while (installBodies.isEmpty()) delay(20)
            true
        }
        assertTrue(updated == true)
        val body = Json.parseToJsonElement(installBodies.single()).jsonObject
        assertEquals("bundled:qwenpaw-mcp", body["source"]!!.jsonPrimitive.content)
        assertEquals("true", body["force"]!!.jsonPrimitive.content)
    }
}
