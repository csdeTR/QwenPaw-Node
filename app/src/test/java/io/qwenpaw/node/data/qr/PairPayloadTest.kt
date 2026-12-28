package io.qwenpaw.node.data.qr

import io.qwenpaw.node.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 配对码的编解码。
 *
 * 这里的样例串与 `docs/protocol.md` 第 37 节、以及插件 `test_pairing.py` 里的
 * 那条保持一致：三处任意一处改了格式，这里会先红。
 */
class PairPayloadTest {

    @Test
    fun `encode then parse round trips`() {
        val raw = PairQr.encode(
            listOf("http://10.10.0.211:8088", "https://a.example.com:8443"),
            "eyJzdWIiOiJkZW1vIn0.c2ln",
        )
        val parsed = PairQr.parse(raw)
        parsed as PairParse.Ok
        assertEquals(listOf("http://10.10.0.211:8088", "https://a.example.com:8443"), parsed.pair.addresses)
        assertEquals("eyJzdWIiOiJkZW1vIn0.c2ln", parsed.pair.token)
        assertEquals(1, parsed.pair.version)
    }

    @Test
    fun `documented sample parses`() {
        // 协议文档第 37 节与插件 test_pairing.py 共用的那条样例串，字面量写死。
        val sample = "qwenpaw-node://pair?v=1" +
            "&name=%E5%AE%B6%E5%BA%AD%E6%9C%8D%E5%8A%A1%E5%99%A8" +
            "&addr=http%3A%2F%2F10.10.0.211%3A8088" +
            "&addr=https%3A%2F%2Fa.example.com%3A8443" +
            "&alias=%E5%B1%80%E5%9F%9F%E7%BD%91&alias=" +
            "&buser=proxy&bpass=s3cret" +
            "&token=eyJzdWIiOiJkZW1vIn0.c2ln"
        val parsed = PairQr.parse(sample)
        parsed as PairParse.Ok
        assertEquals(2, parsed.pair.addresses.size)
        assertEquals("家庭服务器", parsed.pair.name)
        assertEquals(listOf<String?>("局域网", null), parsed.pair.aliases)
        assertEquals("proxy", parsed.pair.basicUser)
        assertEquals("s3cret", parsed.pair.basicPassword)
        assertEquals("eyJzdWIiOiJkZW1vIn0.c2ln", parsed.pair.token)
    }

    @Test
    fun `address order is preserved`() {
        val raw = PairQr.encode(listOf("http://b:1", "http://a:2", "http://c:3"), "t")
        val parsed = PairQr.parse(raw) as PairParse.Ok
        assertEquals(listOf("http://b:1", "http://a:2", "http://c:3"), parsed.pair.addresses)
    }

    @Test
    fun `reserved characters survive the round trip`() {
        val token = "a+b%c?d&e=f 空格"
        val parsed = PairQr.parse(PairQr.encode(listOf("http://h:1"), token)) as PairParse.Ok
        assertEquals(token, parsed.pair.token)
    }

    @Test
    fun `address with query and port round trips`() {
        val address = "https://example.com:8443/base/path?a=1&b=2"
        val parsed = PairQr.parse(PairQr.encode(listOf(address), "t")) as PairParse.Ok
        assertEquals(listOf(address), parsed.pair.addresses)
    }

    @Test
    fun `wrapping quotes and whitespace are stripped`() {
        val raw = PairQr.encode(listOf("http://h:1"), "tok")
        for (wrapped in listOf("\"$raw\"", "’$raw’", "\n$raw\n", "  $raw  ")) {
            assertTrue("should parse $wrapped", PairQr.parse(wrapped) is PairParse.Ok)
        }
    }

    @Test
    fun `foreign qr codes are not treated as pair payload`() {
        assertEquals(PairParse.NotPairQr, PairQr.parse("https://example.com/whatever"))
        assertEquals(PairParse.NotPairQr, PairQr.parse("hello world"))
    }

    @Test
    fun `newer version is reported as unsupported`() {
        val parsed = PairQr.parse("qwenpaw-node://pair?v=2&addr=http%3A%2F%2Fh%3A1&token=t")
        parsed as PairParse.Unsupported
        assertEquals(2, parsed.version)
    }

    @Test
    fun `missing token is broken`() {
        val parsed = PairQr.parse("qwenpaw-node://pair?v=1&addr=http%3A%2F%2Fh%3A1")
        parsed as PairParse.Broken
        assertEquals(R.string.pair_qr_no_token, parsed.reasonRes)
    }

    @Test
    fun `token only payload parses without address`() {
        // Bridge 1.0.0 的「仅令牌」模式只带 v 与 token；地址由用户在表单里补充。
        val pair = (PairQr.parse("qwenpaw-node://pair?v=1&token=t") as PairParse.Ok).pair
        assertTrue(pair.addresses.isEmpty())
        assertEquals("t", pair.token)
    }

    @Test
    fun `malformed percent escape is broken`() {
        val parsed = PairQr.parse("qwenpaw-node://pair?v=1&addr=http%3A%2F%2Fh&token=%zz")
        parsed as PairParse.Broken
        assertEquals(R.string.pair_qr_malformed, parsed.reasonRes)
    }

    @Test
    fun `oversized payload is broken`() {
        val parsed = PairQr.parse("qwenpaw-node://pair?v=1&token=" + "a".repeat(PairQr.MAX_LEN))
        parsed as PairParse.Broken
        assertEquals(R.string.pair_qr_too_long, parsed.reasonRes)
    }

    @Test
    fun `blank token value is broken`() {
        val parsed = PairQr.parse("qwenpaw-node://pair?v=1&addr=http%3A%2F%2Fh%3A1&token=%20")
        parsed as PairParse.Broken
        assertEquals(R.string.pair_qr_no_token, parsed.reasonRes)
    }

    @Test
    fun `unknown parameters are ignored`() {
        val parsed = PairQr.parse(
            "qwenpaw-node://pair?v=1&addr=http%3A%2F%2Fh%3A1&token=t&extra=1",
        )
        assertTrue(parsed is PairParse.Ok)
    }

    @Test
    fun `non http scheme is rejected`() {
        val parsed = PairQr.parse(
            "qwenpaw-node://pair?v=1&addr=ftp%3A%2F%2Fh%2F1&token=t",
        )
        parsed as PairParse.Broken
        assertEquals(R.string.pair_qr_bad_address, parsed.reasonRes)
    }

    @Test
    fun `userinfo is rejected`() {
        val parsed = PairQr.parse(
            "qwenpaw-node://pair?v=1&addr=http%3A%2F%2Fuser%3Apass%40h%3A1&token=t",
        )
        parsed as PairParse.Broken
        assertEquals(R.string.pair_qr_bad_address, parsed.reasonRes)
    }

    @Test
    fun `fragment is rejected`() {
        val parsed = PairQr.parse(
            "qwenpaw-node://pair?v=1&addr=http%3A%2F%2Fh%3A1%2F%23frag&token=t",
        )
        parsed as PairParse.Broken
        assertEquals(R.string.pair_qr_bad_address, parsed.reasonRes)
    }

    @Test
    fun `too many addresses are rejected`() {
        val addresses = (0 until PairQr.MAX_ADDRESSES + 1)
            .joinToString("&") { "addr=http%3A%2F%2Fh%3A${it + 1}" }
        val parsed = PairQr.parse("qwenpaw-node://pair?v=1&$addresses&token=t")
        parsed as PairParse.Broken
        assertEquals(R.string.pair_qr_bad_address, parsed.reasonRes)
    }

    @Test
    fun `grouped aliases parse in address order`() {
        // 插件侧固定顺序：先全部 addr，再全部 alias（空别名也占位）。
        val sample = "qwenpaw-node://pair?v=1&name=%E5%AE%B6" +
            "&addr=http%3A%2F%2Fh1%3A1" +
            "&addr=http%3A%2F%2Fh2%3A2" +
            "&alias=LAN&alias=&buser=u&bpass=p&token=t"
        val pair = (PairQr.parse(sample) as PairParse.Ok).pair
        assertEquals("家", pair.name)
        assertEquals(listOf("LAN", null), pair.aliases)
        assertEquals("u", pair.basicUser)
        assertEquals("p", pair.basicPassword)
    }

    @Test
    fun `new fields round trip`() {
        val raw = PairQr.encode(
            addresses = listOf("http://h1:1", "http://h2:2"),
            token = "t",
            name = "家里",
            aliases = listOf("LAN", null),
            basicUser = "proxy",
            basicPassword = "s3cret",
        )
        val pair = (PairQr.parse(raw) as PairParse.Ok).pair
        assertEquals("家里", pair.name)
        assertEquals(listOf("LAN", null), pair.aliases)
        assertEquals("proxy", pair.basicUser)
        assertEquals("s3cret", pair.basicPassword)
    }

    @Test
    fun `old payload has no new fields`() {
        val sample = "qwenpaw-node://pair?v=1&addr=http%3A%2F%2Fh%3A1&token=t"
        val pair = (PairQr.parse(sample) as PairParse.Ok).pair
        assertEquals(null, pair.name)
        assertEquals(listOf<String?>(null), pair.aliases)
        assertEquals(null, pair.basicUser)
        assertEquals(null, pair.basicPassword)
    }

    @Test
    fun `extra aliases are truncated and missing ones padded`() {
        val extra = "qwenpaw-node://pair?v=1&addr=http%3A%2F%2Fh%3A1&alias=a&alias=b&token=t"
        assertEquals(listOf<String?>("a"), (PairQr.parse(extra) as PairParse.Ok).pair.aliases)
        val missing = "qwenpaw-node://pair?v=1&addr=http%3A%2F%2Fh%3A1" +
            "&addr=http%3A%2F%2Fh%3A2&alias=a&token=t"
        assertEquals(
            listOf<String?>("a", null),
            (PairQr.parse(missing) as PairParse.Ok).pair.aliases,
        )
    }

    @Test
    fun `overlong name is rejected`() {
        val tooLong = "x".repeat(PairQr.MAX_NAME + 1)
        val sample = "qwenpaw-node://pair?v=1&name=$tooLong&addr=http%3A%2F%2Fh%3A1&token=t"
        val parsed = PairQr.parse(sample)
        parsed as PairParse.Broken
        assertEquals(R.string.pair_qr_field_too_long, parsed.reasonRes)
    }

    @Test
    fun `half basic credentials are ignored`() {
        val sample = "qwenpaw-node://pair?v=1&addr=http%3A%2F%2Fh%3A1&buser=u&token=t"
        val pair = (PairQr.parse(sample) as PairParse.Ok).pair
        assertEquals(null, pair.basicUser)
        assertEquals(null, pair.basicPassword)
    }

    @Test
    fun `legacy tunnel keys degrade to direct addresses`() {
        // 旧版 Bridge 的混排码：ai/tun/tpass 现在都按未知键忽略，只保留直连地址。
        val enc = { text: String -> java.net.URLEncoder.encode(text, Charsets.UTF_8.name()) }
        val sample = buildString {
            append("qwenpaw-node://pair?v=1")
            append("&addr=").append(enc("http://10.0.0.2:8088"))
            append("&alias=").append(enc("home"))
            append("&ai=0")
            append("&tun=").append(enc("1|ssh.example.com|22|alice|key|1|deploy"))
            append("&tpass=").append(enc("secret"))
            append("&token=tk")
        }
        val pair = (PairQr.parse(sample) as PairParse.Ok).pair
        assertEquals(listOf("http://10.0.0.2:8088"), pair.addresses)
        assertEquals(1, pair.entries.size)
        assertEquals("http://10.0.0.2:8088", pair.entries.single().url)
        assertEquals("home", pair.entries.single().alias)
    }

    @Test
    fun `pure tunnel payload degrades to token only`() {
        // 纯隧道码没有直连地址：解析通过，由向导/表单提示补充服务器地址。
        val enc = { text: String -> java.net.URLEncoder.encode(text, Charsets.UTF_8.name()) }
        val sample = "qwenpaw-node://pair?v=1" +
            "&tun=" + enc("0|ssh.example.com|22|alice|key|0|") +
            "&token=tk"
        val pair = (PairQr.parse(sample) as PairParse.Ok).pair
        assertTrue(pair.addresses.isEmpty())
        assertTrue(pair.entries.isEmpty())
        assertEquals("tk", pair.token)
    }

    @Test
    fun `malformed legacy tunnel value is ignored`() {
        val sample = "qwenpaw-node://pair?v=1&tun=not-a-tunnel&token=t"
        val pair = (PairQr.parse(sample) as PairParse.Ok).pair
        assertTrue(pair.addresses.isEmpty())
        assertEquals("t", pair.token)
    }
}