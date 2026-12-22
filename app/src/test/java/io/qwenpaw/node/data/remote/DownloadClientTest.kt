package io.qwenpaw.node.data.remote

import io.qwenpaw.node.awaitCondition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

class DownloadClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: DownloadClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = DownloadClient(OkHttpClient())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun request(path: String = "/download"): Request =
        Request.Builder().url(server.url(path)).build()

    @Test
    fun `writes whole body and reports content length`() = runBlocking {
        val payload = ByteArray(4096) { (it % 251).toByte() }
        server.enqueue(MockResponse().setBody(okio.Buffer().write(payload)))

        val sink = ByteArrayOutputStream()
        var reported: Pair<Long, Long?>? = null
        val written = client.download(request(), sink) { read, total -> reported = read to total }

        assertEquals(payload.size.toLong(), written)
        assertTrue(payload.contentEquals(sink.toByteArray()))
        assertEquals(payload.size.toLong(), reported?.first)
        assertEquals(payload.size.toLong(), reported?.second)
    }

    @Test
    fun `chunked response reports unknown total`() = runBlocking {
        val payload = "没有长度".toByteArray()
        server.enqueue(MockResponse().setChunkedBody(okio.Buffer().write(payload), 4))

        val sink = ByteArrayOutputStream()
        var total: Long? = -1
        client.download(request(), sink) { _, length -> total = length }

        assertTrue(payload.contentEquals(sink.toByteArray()))
        assertNull(total)
    }

    /**
     * 取消必须真的停下。用 1 字节 / 100 ms 的慢响应，先等请求真正到达服务端
     * 且至少写入一个字节，再取消；写入量应远小于完整长度。
     *
     * 固定 `delay(250)` 在慢 runner 上可能在请求发出前就取消，测试退化成
     * 「取消一个还没开始的下载」，并不能证明流式写入会中止。
     */
    @Test
    fun `cancellation stops mid stream`() = runBlocking {
        val payload = ByteArray(1000) { 1 }
        server.enqueue(
            MockResponse()
                .setBody(okio.Buffer().write(payload))
                .throttleBody(1, 100, TimeUnit.MILLISECONDS),
        )

        val sink = ByteArrayOutputStream()
        val job = launch(Dispatchers.IO) { client.download(request(), sink) }
        assertNotNull("请求应在 2 秒内到达服务端", server.takeRequest(2, TimeUnit.SECONDS))
        awaitCondition(timeoutMs = 5_000) { sink.size() > 0 }
        withTimeout(10_000) { job.cancelAndJoin() }

        assertTrue(job.isCancelled)
        assertTrue("取消后不应写完整文件", sink.size() < payload.size)
    }

    /**
     * 服务端迟迟不发正文时，`read()` 会阻塞；只靠块间的 `ensureActive` 无法返回，
     * 必须在协程取消时 `call.cancel()` 才能立即释放连接。
     */
    @Test
    fun `cancellation during body delay returns promptly`() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.NO_RESPONSE))

        val job = launch(Dispatchers.IO) {
            client.download(request(), ByteArrayOutputStream())
        }
        assertNotNull("请求应在 2 秒内到达服务端", server.takeRequest(2, TimeUnit.SECONDS))
        val startedAt = System.currentTimeMillis()
        // 宽限到 10 秒，阈值 5 秒：慢 runner 上 3 秒超时会先于断言触发，
        // 失败信息变成 TimeoutCancellationException，看不出「取消不返回」。
        withTimeout(10_000) { job.cancelAndJoin() }
        val elapsed = System.currentTimeMillis() - startedAt

        assertTrue("取消应在 5 秒内返回，实际 ${elapsed}ms", elapsed < 5_000)
    }

    @Test
    fun `server error surfaces detail`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"detail":"File not found"}"""))
        try {
            client.download(request(), ByteArrayOutputStream())
            fail("应当抛出 ApiException")
        } catch (e: ApiException) {
            assertEquals(404, e.code)
            assertEquals("File not found", e.detail)
        }
    }

    /**
     * 服务端不支持 Range：中断后重下必须得到与原文件一致的字节。
     * 这里模拟「第一次写到一半失败」，第二次完整下载后对比。
     */
    @Test
    fun `redownload after failure yields identical bytes`() = runBlocking {
        val payload = ByteArray(3000) { (it * 7 % 256).toByte() }
        server.enqueue(MockResponse().setBody(okio.Buffer().write(payload)))
        server.enqueue(MockResponse().setBody(okio.Buffer().write(payload)))

        val failing = object : java.io.OutputStream() {
            private var written = 0
            override fun write(b: Int) {
                if (++written > 100) throw IOException("磁盘已满")
            }

            override fun write(b: ByteArray, off: Int, len: Int) {
                if (written + len > 100) throw IOException("磁盘已满")
                written += len
            }
        }
        try {
            client.download(request(), failing)
            fail("应当因写入失败而中止")
        } catch (_: IOException) {
        }

        val second = ByteArrayOutputStream()
        client.download(request(), second)
        assertTrue(payload.contentEquals(second.toByteArray()))
    }
}
