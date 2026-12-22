package io.qwenpaw.node.data.plugin

import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** SSE 帧解析。重点覆盖「未知事件忽略」「坏 JSON 不抛」与阻塞读的取消。 */
class BridgeEventsTest {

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
    fun `ready frame decodes`() {
        val block = "event: ready\ndata: {\"protocol_version\":1}\n"
        assertEquals(BridgeEvent.Ready, parseBridgeEvent(block))
    }

    @Test
    fun `inbox frame carries unread count`() {
        val block = "event: inbox\ndata: {\"unread_count\":3}\n"
        val event = parseBridgeEvent(block)
        assertEquals(3, (event as BridgeEvent.Unread).unreadCount)
    }

    @Test
    fun `approval frame carries pending count`() {
        val block = "event: approval\ndata: {\"pending\":1}\n"
        val event = parseBridgeEvent(block)
        assertEquals(1, (event as BridgeEvent.PendingApproval).pending)
    }

    @Test
    fun `unknown event is ignored`() {
        val block = "event: cron\ndata: {\"running\":2}\n"
        assertNull(parseBridgeEvent(block))
    }

    @Test
    fun `malformed json does not throw`() {
        val block = "event: inbox\ndata: not-json\n"
        assertNull(parseBridgeEvent(block))
    }

    @Test
    fun `missing data is ignored`() {
        assertNull(parseBridgeEvent("event: inbox\n"))
    }

    /**
     * 服务端不应答时，收集方取消必须能立即结束，不能把 IO 线程留在阻塞读上。
     * 这条覆盖实例切换/重绑时旧连接悬挂的问题。
     */
    @Test
    fun `cancellation releases blocked stream`() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))

        val job = launch(Dispatchers.IO) {
            api.bridgeEventStream(conn).collect { }
        }
        delay(300)
        withTimeout(3_000) { job.cancelAndJoin() }

        assertEquals(true, job.isCancelled)
    }
}
