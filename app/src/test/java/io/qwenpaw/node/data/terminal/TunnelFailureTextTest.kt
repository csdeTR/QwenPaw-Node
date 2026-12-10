package io.qwenpaw.node.data.terminal

import io.qwenpaw.node.TestTexts
import io.qwenpaw.node.data.AddressFailure
import io.qwenpaw.node.data.MultiAddressFailure
import io.qwenpaw.node.data.local.SshTunnelSpec
import io.qwenpaw.node.data.remote.ApiException
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

class TunnelFailureTextTest {

    private val tunnel = SshTunnelSpec(
        host = "ssh.example.com",
        user = "alice",
        remoteHost = "127.0.0.1",
        remotePort = 9099,
    )

    @Before
    fun setUp() {
        TestTexts.reinstall()
    }

    @Test
    fun `io failure on tunnel url mentions remote target`() {
        val text = TunnelFailureText.ofVerifyFailure(
            IOException("unexpected end of stream"),
            mapOf("http://127.0.0.1:18080" to tunnel),
            "http://127.0.0.1:18080",
            usedHttps = false,
        )
        assertTrue(text.contains("SSH 隧道已建立"))
        assertTrue(text.contains("127.0.0.1:9099"))
    }

    @Test
    fun `api exception keeps the business text`() {
        val text = TunnelFailureText.ofVerifyFailure(
            ApiException(401, "unauthorized", wwwAuthenticate = "Basic realm=\"x\""),
            mapOf("http://127.0.0.1:18080" to tunnel),
            "http://127.0.0.1:18080",
            usedHttps = false,
        )
        assertTrue(!text.contains("SSH 隧道已建立"))
    }

    @Test
    fun `direct url failure is unchanged`() {
        val text = TunnelFailureText.ofVerifyFailure(
            IOException("boom"),
            mapOf("http://127.0.0.1:18080" to tunnel),
            "http://10.0.0.2:8088",
            usedHttps = false,
        )
        assertTrue(!text.contains("SSH 隧道已建立"))
    }

    @Test
    fun `multi address failure of tunnels only uses tunnel text`() {
        val e = MultiAddressFailure(
            listOf(AddressFailure("http://127.0.0.1:18080", IOException("reset"))),
        )
        val text = TunnelFailureText.ofVerifyFailure(
            e,
            mapOf("http://127.0.0.1:18080" to tunnel),
            null,
            usedHttps = false,
        )
        assertTrue(text.contains("127.0.0.1:9099"))
    }
}
