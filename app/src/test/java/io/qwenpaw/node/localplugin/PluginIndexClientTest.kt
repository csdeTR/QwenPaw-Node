package io.qwenpaw.node.localplugin

import io.qwenpaw.node.localplugin.index.IndexFetchResult
import io.qwenpaw.node.localplugin.index.PluginIndexClient
import io.qwenpaw.node.localplugin.index.PluginSource
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginIndexClientTest {

    @Test
    fun `resolves relative urls and keeps highest version per id`() = runTest {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "format": 1,
                  "name": "Test",
                  "plugins": [
                    {"id":"io.example.a","name":"A","version":"1.0.0","icon":"icons/a.png","url":"packages/a-1.0.0.zip","sha256":"aa"},
                    {"id":"io.example.a","name":"A","version":"1.1.0","icon":"icons/a.png","url":"packages/a-1.1.0.zip","sha256":"bb"},
                    {"id":"io.example.b","name":"B","version":"1.0.0"}
                  ]
                }
                """.trimIndent(),
            ),
        )
        server.start()
        try {
            val indexUrl = server.url("/plugins/index.json").toString()
            val result = PluginIndexClient(OkHttpClient(), now = { 42L })
                .fetch(PluginSource(url = indexUrl))
            assertTrue(result is IndexFetchResult.Success)
            val success = result as IndexFetchResult.Success
            assertEquals(42L, success.fetchedAt)
            assertEquals(2, success.entries.size)
            val entry = success.entries.first { it.id == "io.example.a" }
            assertEquals("1.1.0", entry.version)
            assertEquals(server.url("/plugins/icons/a.png").toString(), entry.icon)
            assertEquals(server.url("/plugins/packages/a-1.1.0.zip").toString(), entry.url)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `bad http status is a failure`() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(500))
        server.start()
        try {
            val result = PluginIndexClient(OkHttpClient())
                .fetch(PluginSource(url = server.url("/index.json").toString()))
            assertTrue(result is IndexFetchResult.Failure)
        } finally {
            server.shutdown()
        }
    }
}
