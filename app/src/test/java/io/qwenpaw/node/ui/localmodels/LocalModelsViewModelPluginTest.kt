package io.qwenpaw.node.ui.localmodels

import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 本地模型页在 2.3.1 插件化后的门禁与安装引导。 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class LocalModelsViewModelPluginTest {

    private lateinit var server: MockWebServer
    private lateinit var viewModel: LocalModelsViewModel
    @Volatile
    private var installed = false
    @Volatile
    private var installRequests = 0

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.contains("/download") && installed ->
                        MockResponse().setBody(
                            """{"status":"idle","downloaded_bytes":0,"speed_bytes_per_sec":0}""",
                        )
                    path.startsWith("/api/local-models/server") == true && installed ->
                        MockResponse().setBody(
                            """{"available":true,"installable":true,"installed":true,"port":8080}""",
                        )
                    path.startsWith("/api/local-models/models") == true && installed ->
                        MockResponse().setBody("[]")
                    path.startsWith("/api/local-models/config") && installed ->
                        MockResponse().setBody("{}")
                    path.startsWith("/api/local-models/") ->
                        MockResponse().setResponseCode(404).setBody("""{"detail":"Not Found"}""")
                    path.startsWith("/api/plugins/catalog") ->
                        MockResponse().setBody(
                            """{"plugins":[{"id":"local-llamacpp","plugin_id":"local-llamacpp",
                                "name":"QwenPaw Local","install_url":"bundled:local-llamacpp","installed":false}]}""",
                        )
                    path.startsWith("/api/plugins/install") && request.method == "POST" -> {
                        installed = true
                        installRequests++
                        MockResponse().setBody(
                            """{"id":"local-llamacpp","enabled":true,"loaded":true,"status":"active"}""",
                        )
                    }
                    path == "/api/plugins" && installed ->
                        MockResponse().setBody(
                            """[{"id":"local-llamacpp","enabled":true,"loaded":true,"status":"active"}]""",
                        )
                    path == "/api/plugins" ->
                        MockResponse().setBody("[]")
                    else -> MockResponse().setBody("{}")
                }
            }
        }
        server.start()
        val conn = Connection(server.url("/").toString().trimEnd('/'), "tk")
        viewModel = LocalModelsViewModel(QwenPawApi(), { conn }, pollIntervalMs = 10L)
    }

    @After
    fun tearDown() {
        viewModel.clear()
        Dispatchers.resetMain()
        server.shutdown()
    }

    @Test
    fun `missing plugin enters guidance state then installs and reloads`() = runBlocking {
        viewModel.refresh(force = true)
        val gated = withTimeoutOrNull(5_000) {
            while (viewModel.state.value.pluginState != LocalPluginGate.MISSING) delay(20)
            true
        }
        assertTrue("404 应被识别为插件未安装", gated == true)
        assertEquals(null, viewModel.state.value.error)

        viewModel.installPlugin()
        val ready = withTimeoutOrNull(5_000) {
            while (viewModel.state.value.pluginState != LocalPluginGate.NONE || !installed) delay(20)
            true
        }
        assertTrue("安装完成后应回到正常页面", ready == true && installRequests == 1)
        assertTrue(viewModel.state.value.server?.available == true)
        assertFalse(viewModel.state.value.pluginBusy)
    }

    @Test
    fun `disabled plugin is reported as disabled`() = runBlocking {
        installed = false
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when {
                    request.path.orEmpty() == "/api/plugins" -> MockResponse().setBody(
                        """[{"id":"local-llamacpp","enabled":false,"loaded":false,"status":"disabled"}]""",
                    )
                    request.path.orEmpty().startsWith("/api/local-models/") ->
                        MockResponse().setResponseCode(404).setBody("""{"detail":"Not Found"}""")
                    else -> MockResponse().setBody("{}")
                }
            }
        }
        viewModel.refresh(force = true)
        val gated = withTimeoutOrNull(5_000) {
            while (viewModel.state.value.pluginState != LocalPluginGate.DISABLED) delay(20)
            true
        }
        assertTrue(gated == true)
    }
}
