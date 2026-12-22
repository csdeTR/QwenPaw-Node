package io.qwenpaw.node.ui.console

import io.qwenpaw.node.MainDispatcherRule
import io.qwenpaw.node.awaitCondition
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class DebugLogTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var server: MockWebServer
    private lateinit var viewModel: DebugViewModel

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val api = QwenPawApi()
        val conn = Connection(server.url("/").toString().trimEnd('/'), token = "tk")
        viewModel = DebugViewModel(api) { conn }
    }

    @After
    fun tearDown() {
        viewModel.close()
        mainDispatcherRule.onReset { server.shutdown() }
    }

    @Test
    fun `backend logs parse content and request line count`() {
        server.enqueue(
            MockResponse().setBody(
                """{"exists":true,"content":"line1\nline2 ERROR boom\nline3"}""",
            ),
        )
        viewModel.refresh(lines = 500)
        awaitCondition { viewModel.state.value.loaded && !viewModel.state.value.loading }
        val request = server.takeRequest()
        assertEquals("/api/console/debug/backend-logs", request.requestUrl?.encodedPath)
        assertEquals("500", request.requestUrl?.queryParameter("lines"))
        assertEquals(
            listOf("line1", "line2 ERROR boom", "line3"),
            viewModel.state.value.lines,
        )
    }

    @Test
    fun `missing backend log file yields empty list`() {
        server.enqueue(MockResponse().setBody("""{"exists":false}"""))
        viewModel.refresh()
        awaitCondition { viewModel.state.value.loaded && !viewModel.state.value.loading }
        assertTrue(viewModel.state.value.lines.isEmpty())
        assertEquals(null, viewModel.state.value.error)
    }

    @Test
    fun `filter supports search level and latest first`() {
        val lines = listOf(
            "10:00 INFO started",
            "10:01 WARN slow",
            "10:02 ERROR failed worker",
            "10:03 INFO worker retry",
        )
        assertEquals(
            listOf("10:02 ERROR failed worker"),
            filterDebugLines(lines, query = "", level = "error", latestFirst = false),
        )
        assertEquals(
            listOf("10:03 INFO worker retry", "10:02 ERROR failed worker"),
            filterDebugLines(lines, query = "worker", level = "all", latestFirst = true),
        )
    }

    @Test
    fun `auto refresh loop can tick with injected period`() = runBlocking {
        var count = 0
        val job = launch { debugAutoRefreshLoop(periodMs = 10L) { count++ } }
        try {
            awaitCondition(timeoutMs = 1_000) { count >= 2 }
        } finally {
            job.cancel()
        }
        assertTrue(count >= 2)
    }
}
