package io.qwenpaw.node.ui.settings

import io.qwenpaw.node.TestTexts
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
import java.util.Collections
import io.qwenpaw.node.MainDispatcherRule
import org.junit.Rule

/** 语音页本地 Whisper 插件的启用、安装与状态回写。 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SettingsLocalWhisperViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var server: MockWebServer
    private lateinit var viewModel: SettingsConfigViewModel
    private val requests = Collections.synchronizedList(mutableListOf<String>())
    @Volatile
    private var enabled = false

    @Before
    fun setUp() {
        TestTexts.install()
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                requests += "${request.method} $path"
                return when {
                    path == "/api/plugins/local-whisper/enabled" -> {
                        enabled = true
                        MockResponse().setBody("{}")
                    }
                    path == "/api/workspace/local-whisper-status" ->
                        MockResponse().setBody(
                            if (enabled) {
                                """{"available":true,"ffmpeg_installed":true,"whisper_installed":true,
                                    "plugin_installed":true,"plugin_enabled":true,"plugin_status":"active","state":"ready"}"""
                            } else {
                                """{"available":false,"ffmpeg_installed":true,"whisper_installed":true,
                                    "plugin_installed":true,"plugin_enabled":false,"plugin_status":"disabled","state":"disabled"}"""
                            },
                        )
                    path == "/api/workspace/local-whisper-install" ->
                        MockResponse().setResponseCode(202).setBody(
                            """{"available":true,"ffmpeg_installed":true,"whisper_installed":true,
                                "plugin_installed":true,"plugin_enabled":true,"state":"ready"}""",
                        )
                    else -> MockResponse().setBody("{}")
                }
            }
        }
        server.start()
        val conn = Connection(server.url("/").toString().trimEnd('/'), "tk")
        viewModel = SettingsConfigViewModel(QwenPawApi(), { conn })
    }

    @After
    fun tearDown() {
        mainDispatcherRule.onReset { server.shutdown() }
        viewModel.close()
    }

    @Test
    fun `enable local whisper posts plugin enabled and refreshes status`() = runBlocking {
        viewModel.enableLocalWhisper()
        val ready = withTimeoutOrNull(5_000) {
            while (viewModel.voice.value.localWhisper?.state != "ready" ||
                viewModel.voice.value.localWhisperBusy
            ) delay(20)
            true
        }
        assertTrue(ready == true)
        assertTrue(viewModel.voice.value.localWhisperAvailable)
        assertFalse(viewModel.voice.value.localWhisperBusy)
        assertTrue(requests.contains("POST /api/plugins/local-whisper/enabled"))
        assertEquals(true, viewModel.voice.value.localWhisper?.pluginEnabled)
    }

    @Test
    fun `install local whisper posts install and applies returned state`() = runBlocking {
        viewModel.installLocalWhisper()
        val installed = withTimeoutOrNull(5_000) {
            while (viewModel.voice.value.localWhisper?.state != "ready" ||
                viewModel.voice.value.localWhisperBusy
            ) delay(20)
            true
        }
        assertTrue(installed == true)
        assertTrue(requests.contains("POST /api/workspace/local-whisper-install"))
        assertFalse(viewModel.voice.value.localWhisperBusy)
    }
}
