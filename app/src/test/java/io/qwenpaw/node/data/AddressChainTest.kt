package io.qwenpaw.node.data

import io.qwenpaw.node.TestTexts
import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.AddressType
import io.qwenpaw.node.data.local.SshTunnelSpec
import io.qwenpaw.node.data.remote.ApiException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.net.ConnectException

/** 地址条目链：隧道按需启动、失败继续回退、业务错误终止。 */
class AddressChainTest {

    @Before
    fun setUp() {
        TestTexts.install()
    }

    private fun ssh(id: String, host: String = "ssh.example.com") = AddressEntry(
        id = id,
        type = AddressType.SSH,
        tunnel = SshTunnelSpec(host = host, user = "alice"),
    )

    private fun direct(id: String, url: String) = AddressEntry(id = id, url = url)

    private class FakeTunnel(private val urls: Map<String, String?>) : AddressTunnelPort {
        val started = mutableListOf<String>()

        override fun runningUrl(instanceId: String, entry: AddressEntry): String? = null

        override suspend fun ensureStarted(instanceId: String, entry: AddressEntry): String? {
            started += entry.id
            return urls[entry.id]
        }
    }

    @Test
    fun `starts tunnel only when its turn comes and falls back to the next tunnel`() = runBlocking {
        val tunnel = FakeTunnel(mapOf("t1" to "http://127.0.0.1:18080", "t2" to "http://127.0.0.1:18081"))
        val tried = mutableListOf<String>()
        val (hit, value) = AddressChain.firstReachable(
            instanceId = "inst",
            entries = listOf(ssh("t1"), ssh("t2")),
            tunnel = tunnel,
        ) { url ->
            tried += url
            if (url.endsWith("18080")) throw ConnectException("refused")
            "ok"
        }
        assertEquals(listOf("t1", "t2"), tunnel.started)
        assertEquals(listOf("http://127.0.0.1:18080", "http://127.0.0.1:18081"), tried)
        assertEquals("http://127.0.0.1:18081", hit)
        assertEquals("ok", value)
    }

    @Test
    fun `skips tunnel that cannot start and uses direct address`() = runBlocking {
        val tunnel = FakeTunnel(mapOf("t1" to null))
        val tried = mutableListOf<String>()
        val (hit, _) = AddressChain.firstReachable(
            instanceId = "inst",
            entries = listOf(ssh("t1"), direct("d1", "http://direct:8088")),
            tunnel = tunnel,
        ) { url ->
            tried += url
            "ok"
        }
        assertEquals("http://direct:8088", hit)
        assertEquals(listOf("http://direct:8088"), tried)
        assertEquals(listOf("t1"), tunnel.started)
    }

    @Test
    fun `business error aborts without starting later tunnels`() = runBlocking {
        val tunnel = FakeTunnel(mapOf("t2" to "http://127.0.0.1:18081"))
        try {
            AddressChain.firstReachable(
                instanceId = "inst",
                entries = listOf(direct("d1", "http://direct:8088"), ssh("t2")),
                tunnel = tunnel,
            ) { throw ApiException(401, "需要登录") }
            fail("应当抛出业务错误")
        } catch (e: ApiException) {
            assertEquals(401, e.code)
        }
        assertTrue(tunnel.started.isEmpty())
    }

    @Test
    fun `incomplete tunnel entries are ignored`() = runBlocking {
        val tunnel = FakeTunnel(emptyMap())
        val (hit, _) = AddressChain.firstReachable(
            instanceId = "inst",
            entries = listOf(ssh("bad", host = ""), direct("d1", "http://direct:8088")),
            tunnel = tunnel,
        ) { "ok" }
        assertEquals("http://direct:8088", hit)
        assertTrue(tunnel.started.isEmpty())
    }

    @Test
    fun `no usable entries reports missing address`() = runBlocking {
        try {
            AddressChain.firstReachable(
                instanceId = "inst",
                entries = listOf(AddressEntry(url = " "), ssh("bad", host = "")),
                tunnel = FakeTunnel(emptyMap()),
            ) { "ok" }
            fail("应当抛出异常")
        } catch (e: IllegalArgumentException) {
            assertEquals("请填写服务器地址", e.message)
        }
    }
}