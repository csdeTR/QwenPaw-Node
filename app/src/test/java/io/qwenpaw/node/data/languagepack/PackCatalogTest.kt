package io.qwenpaw.node.data.languagepack

import java.security.MessageDigest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PackCatalogTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun store() = LanguagePackStore.of(RuntimeEnvironment.getApplication())

    private fun catalog() = PackCatalog(RuntimeEnvironment.getApplication())

    private fun packBytes(tag: String): ByteArray =
        """
        {"format":1,"tag":"$tag","nativeName":"Test","version":"1",
         "strings":{"action_cancel":"Cancel"}}
        """.trimIndent().toByteArray()

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun `索引解析过滤掉非法条目`() {
        server.enqueue(
            MockResponse().setBody(
                """
                {"format":1,"packs":[
                  {"tag":"ja","nativeName":"日本語","version":"1","file":"ja.json","sha256":"","sizeBytes":10},
                  {"tag":"ja_JP","nativeName":"bad","file":"bad.json"},
                  {"tag":"","file":"x.json"}
                ]}
                """.trimIndent(),
            ),
        )
        val entries = kotlinx.coroutines.runBlocking {
            catalog().fetchIndex(server.url("/index.json").toString())
        }
        assertEquals(listOf("ja"), entries.map { it.tag })
    }

    @Test
    fun `下载后校验 sha 并安装`() {
        val body = packBytes("it")
        server.enqueue(MockResponse().setBody(String(body)))
        val entry = LanguagePackIndexEntryDto(
            tag = "it",
            nativeName = "Italiano",
            version = "1",
            file = "it.json",
            sha256 = sha256(body),
            sizeBytes = body.size.toLong(),
        )
        val failure = kotlinx.coroutines.runBlocking {
            catalog().download(entry, server.url("/index.json").toString())
        }
        assertNull(failure)
        assertTrue(store().has("it"))
        assertEquals("Cancel", store().load("it")?.strings?.get("action_cancel"))
        store().delete("it")
    }

    @Test
    fun `sha 不一致时拒绝安装`() {
        val body = packBytes("pl")
        server.enqueue(MockResponse().setBody(String(body)))
        val entry = LanguagePackIndexEntryDto(
            tag = "pl",
            nativeName = "Polski",
            version = "1",
            file = "pl.json",
            sha256 = "deadbeef",
            sizeBytes = body.size.toLong(),
        )
        val failure = kotlinx.coroutines.runBlocking {
            catalog().download(entry, server.url("/index.json").toString())
        }
        assertEquals(InstallError.FORMAT, failure?.error)
        assertTrue(!store().has("pl"))
    }

    @Test
    fun `服务端错误回失败而不是抛异常`() {
        server.enqueue(MockResponse().setResponseCode(404))
        val entry = LanguagePackIndexEntryDto(
            tag = "ja",
            nativeName = "日本語",
            file = "ja.json",
        )
        val failure = kotlinx.coroutines.runBlocking {
            catalog().download(entry, server.url("/index.json").toString())
        }
        assertEquals(InstallError.FORMAT, failure?.error)
    }
}
