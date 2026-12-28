package io.qwenpaw.node.ui.localmodels

import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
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
import io.qwenpaw.node.MainDispatcherRule
import org.junit.Rule

/** 本地模型页在 2.3.1 插件化后的门禁与安装引导。 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class LocalModelsViewModelPluginTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var server: MockWebServer
    private lateinit var viewModel: LocalModelsViewModel
    @Volatile
    private var installed = false
    @Volatile
    private var installRequests = 0
    private val configPuts = java.util.Collections.synchronizedList(mutableListOf<String>())

    @Before
    fun setUp() {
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
                    path.startsWith("/api/local-models/config") && installed -> {
                        if (request.method == "PUT") configPuts += request.body.readUtf8()
                        MockResponse().setBody(
                            """{"max_context_length":65536,"port":null,"gpu_acceleration":true,"auto_update":false}""",
                        )
                    }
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
        mainDispatcherRule.onReset { server.shutdown() }
        viewModel.close()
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


    /**
     * 两个开关必须真的进 PUT 请求体。
     *
     * 这条用例来自设备验收：页面里开关能切、保存按钮也能亮，但 `saveConfig`
     * 构造 DTO 时漏了 `gpuAcceleration`/`autoUpdate`，服务端值一直不变。
     */
    @Test
    fun `saving the switches includes both flags in the PUT body`() = runBlocking {
        installed = true
        viewModel.refresh(force = true)
        val ready = withTimeoutOrNull(5_000) {
            while (viewModel.state.value.configDraft == null) delay(20)
            true
        }
        assertTrue("配置未加载", ready == true)
        val draft = viewModel.state.value.configDraft ?: error("config draft missing")
        assertTrue(draft.isDirty.not())

        viewModel.updateConfigDraft(draft.copy(gpuAcceleration = false, autoUpdate = true))
        assertTrue(viewModel.state.value.configDraft!!.isDirty)

        viewModel.saveConfig()
        val saved = withTimeoutOrNull(5_000) {
            while (configPuts.isEmpty()) delay(20)
            configPuts.first()
        }.orEmpty()
        assertTrue("PUT body: $saved", saved.contains("\"gpu_acceleration\":false"))
        assertTrue("PUT body: $saved", saved.contains("\"auto_update\":true"))
    }
}
