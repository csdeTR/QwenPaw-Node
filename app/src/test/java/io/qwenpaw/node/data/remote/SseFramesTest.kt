package io.qwenpaw.node.data.remote

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.IOException

/**
 * `sseFrames` 的失败语义。
 *
 * 历史缺陷：非 2xx 与读异常都走 `close()`，收集方会把失败当成正常结束，
 * 界面只看到「没有结果」，不知道请求其实已经失败。
 */
class SseFramesTest {

    private lateinit var server: MockWebServer
    private val api = QwenPawApi()
    private lateinit var conn: Connection

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        conn = Connection(server.url("/").toString().trimEnd('/'), null, "default")
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `successful stream emits frames`() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody("data: one\n\ndata: two\n\n"),
        )

        assertEquals(listOf("one", "two"), api.optimizeSkillFrames(conn, "x").toList())
    }

    @Test
    fun `non 2xx becomes api exception with detail`() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(500).setBody("""{"detail":"optimize failed"}"""),
        )

        try {
            api.optimizeSkillFrames(conn, "x").toList()
            fail("应当抛出 ApiException")
        } catch (e: ApiException) {
            assertEquals(500, e.code)
            assertEquals("optimize failed", e.detail)
        }
    }

    @Test
    fun `mid stream disconnect becomes io error`() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody("data: one\n\n")
                .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY),
        )

        try {
            api.optimizeSkillFrames(conn, "x").toList()
            fail("断流应当抛出 IOException")
        } catch (_: IOException) {
            // 预期：失败不能被当成正常流结束。
        }
    }

    @Test
    fun `cancel closes stream promptly`() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody("data: one\n\n")
                .setSocketPolicy(SocketPolicy.KEEP_OPEN),
        )

        assertEquals("one", withTimeout(3_000) { api.optimizeSkillFrames(conn, "x").first() })
    }
}
