package io.qwenpaw.node.data.remote

import io.qwenpaw.node.TestTexts
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CommunityConnectionTest {

    private lateinit var server: MockWebServer
    private lateinit var api: QwenPawApi

    @Before
    fun setUp() {
        TestTexts.install()
        server = MockWebServer()
        server.start()
        api = QwenPawApi()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun connection() = Connection(server.url("/").toString().trimEnd('/'), token = null)

    @Test
    fun `connection status exposes account and sync fields`() {
        server.enqueue(
            MockResponse().setBody(
                """{"status":"connected","configured":true,"connected":true,"password_login_supported":true,"local_login_supported":false,"messages_available":true,"sync_enabled":true,"saved_account":"alice","password_saved":true,"account":{"id":"a1","display_name":"Alice","avatar_url":null},"last_error":null}""",
            ),
        )

        val json = api.communityConnection(connection())
        assertEquals("connected", json["status"]?.toString()?.trim('"'))
        assertEquals("alice", json["saved_account"]?.toString()?.trim('"'))
        assertEquals("Alice", json["account"]?.toString()?.let { Json.parseToJsonElement(it).jsonObject["display_name"]?.toString()?.trim('"') })
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/api/community/connection", request.path)
    }

    @Test
    fun `password login posts json and surfaces credentials rejected`() {
        server.enqueue(
            MockResponse().setResponseCode(409).setBody("""{"detail":"credentials_rejected"}"""),
        )

        val error = runCatching {
            api.communityConnectPassword(connection(), "alice", "bad")
        }.exceptionOrNull()

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/community/connection/password", request.path)
        val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
        assertEquals("alice", body["account"]?.toString()?.trim('"'))
        assertEquals("bad", body["password"]?.toString()?.trim('"'))
        assertTrue(error is ApiException)
        assertEquals(409, (error as ApiException).code)
        assertTrue(error.detail.orEmpty().contains("credentials_rejected"))
    }

    @Test
    fun `sync patch and comment kind use expected methods and queries`() {
        server.enqueue(MockResponse().setBody("""{"sync_enabled":true}"""))
        api.communitySetSync(connection(), enabled = true)
        val patch = server.takeRequest()
        assertEquals("PATCH", patch.method)
        assertEquals("/api/community/connection/sync", patch.path)
        assertEquals(
            true,
            Json.parseToJsonElement(patch.body.readUtf8()).jsonObject["enabled"]?.toString()?.toBoolean(),
        )

        server.enqueue(MockResponse().setBody("""{"items":[],"total":0,"page":1}"""))
        api.communityComments(connection(), "post-1", page = 2, kind = "answer")
        val comments = server.takeRequest()
        assertEquals("/api/community/posts/post-1/comments?page=2&kind=answer", comments.path)
    }

    @Test
    fun `clear password and disconnect use delete`() {
        server.enqueue(MockResponse().setBody("""{"cleared":true}"""))
        server.enqueue(MockResponse().setBody("""{"disconnected":true,"remote_revoked":true}"""))

        api.communityClearPassword(connection())
        api.communityDisconnect(connection())

        val clear = server.takeRequest()
        assertEquals("DELETE", clear.method)
        assertEquals("/api/community/connection/password", clear.path)
        val disconnect = server.takeRequest()
        assertEquals("DELETE", disconnect.method)
        assertEquals("/api/community/connection", disconnect.path)
    }
}
