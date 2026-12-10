package io.qwenpaw.node.data.qr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PairTunnelQrTest {

    private fun enc(text: String): String =
        java.net.URLEncoder.encode(text, Charsets.UTF_8.name())

    @Test
    fun directAndTunnelAreMergedByIndex() {
        val raw = buildString {
            append("qwenpaw-node://pair?v=1")
            append("&addr=").append(enc("http://10.0.0.2:8088"))
            append("&alias=").append(enc("home"))
            append("&ai=0")
            append("&tun=").append(enc("1|ssh.example.com|22|alice|key|1|deploy"))
            append("&token=").append(enc("tk"))
        }
        val pair = (PairQr.parse(raw) as PairParse.Ok).pair
        assertEquals(1, pair.addresses.size)
        assertEquals(2, pair.entries.size)
        assertEquals("http://10.0.0.2:8088", pair.entries[0].url)
        val tunnel = pair.entries[1].tunnel!!
        assertEquals("ssh.example.com", tunnel.host)
        assertEquals(22, tunnel.port)
        assertEquals("alice", tunnel.user)
        assertEquals("key", tunnel.auth)
        assertTrue(tunnel.needsPassphrase)
        assertEquals("deploy", tunnel.label)
    }

    @Test
    fun oldPayloadStillParsesAsDirectEntries() {
        val raw = "qwenpaw-node://pair?v=1&addr=" + enc("http://10.0.0.2:8088") + "&token=tk"
        val pair = (PairQr.parse(raw) as PairParse.Ok).pair
        assertEquals(1, pair.entries.size)
        assertEquals("http://10.0.0.2:8088", pair.entries.single().url)
        assertTrue(pair.entries.single().tunnel == null)
    }

    @Test
    fun badTunnelAuthIsRejected() {
        val raw = buildString {
            append("qwenpaw-node://pair?v=1")
            append("&tun=").append(enc("0|ssh.example.com|22|alice|agent|0|"))
            append("&token=tk")
        }
        assertTrue(PairQr.parse(raw) is PairParse.Broken)
    }

    @Test
    fun moreThanThreeTunnelsAreRejected() {
        val raw = buildString {
            append("qwenpaw-node://pair?v=1")
            for (index in 0..3) {
                append("&tun=").append(enc("$index|h$index|22|u|key|0|"))
            }
            append("&token=tk")
        }
        assertTrue(PairQr.parse(raw) is PairParse.Broken)
    }

    @Test
    fun tpassAlignsWithTunnelOrder() {
        val raw = buildString {
            append("qwenpaw-node://pair?v=1")
            append("&tun=").append(enc("0|h0|22|u|password|0|"))
            append("&tun=").append(enc("1|h1|22|u|password|0|"))
            append("&tpass=").append(enc("first"))
            append("&tpass=").append(enc("second"))
            append("&token=tk")
        }
        val pair = (PairQr.parse(raw) as PairParse.Ok).pair
        assertEquals("first", pair.entries[0].tunnel!!.password)
        assertEquals("second", pair.entries[1].tunnel!!.password)
    }

    @Test
    fun missingTpassKeepsPasswordNull() {
        val raw = buildString {
            append("qwenpaw-node://pair?v=1")
            append("&tun=").append(enc("0|h|22|u|password|0|"))
            append("&token=tk")
        }
        val pair = (PairQr.parse(raw) as PairParse.Ok).pair
        assertTrue(pair.entries.single().tunnel!!.password == null)
    }

    @Test
    fun keyTunnelDropsTpass() {
        val raw = buildString {
            append("qwenpaw-node://pair?v=1")
            append("&tun=").append(enc("0|h|22|u|key|0|"))
            append("&tpass=").append(enc("should-be-ignored"))
            append("&token=tk")
        }
        val pair = (PairQr.parse(raw) as PairParse.Ok).pair
        assertTrue(pair.entries.single().tunnel!!.password == null)
    }

    @Test
    fun extraTpassIsIgnored() {
        val raw = buildString {
            append("qwenpaw-node://pair?v=1")
            append("&tun=").append(enc("0|h|22|u|password|0|"))
            append("&tpass=").append(enc("one"))
            append("&tpass=").append(enc("extra"))
            append("&token=tk")
        }
        val pair = (PairQr.parse(raw) as PairParse.Ok).pair
        assertEquals("one", pair.entries.single().tunnel!!.password)
    }

    @Test
    fun tooLongTpassIsRejected() {
        val raw = buildString {
            append("qwenpaw-node://pair?v=1")
            append("&tun=").append(enc("0|h|22|u|password|0|"))
            append("&tpass=").append("x".repeat(129))
            append("&token=tk")
        }
        assertTrue(PairQr.parse(raw) is PairParse.Broken)
    }
}