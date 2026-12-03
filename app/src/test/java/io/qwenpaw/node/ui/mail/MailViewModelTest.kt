package io.qwenpaw.node.ui.mail

import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.TestTexts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MailViewModelTest {

    private lateinit var server: MockWebServer
    private lateinit var viewModel: MailViewModel
    private var savedBody: JsonObject? = null

    private val initialAgent = JsonObject(        mapOf(
            "id" to kotlinx.serialization.json.JsonPrimitive("agent-1"),
            "mail" to JsonObject(
                mapOf(
                    "is_new_account" to kotlinx.serialization.json.JsonPrimitive(false),
                    "credential" to JsonObject(
                        mapOf(
                            "name" to kotlinx.serialization.json.JsonPrimitive("old"),
                            "domain" to kotlinx.serialization.json.JsonPrimitive("163.com"),
                            "provider" to kotlinx.serialization.json.JsonPrimitive("163"),
                            "auth_code" to kotlinx.serialization.json.JsonPrimitive("aaaaaaaaaaaaaaaa"),
                        ),
                    ),
                    "push" to JsonObject(
                        mapOf(
                            "mode" to kotlinx.serialization.json.JsonPrimitive("off"),
                            "access_control_enabled" to kotlinx.serialization.json.JsonPrimitive(false),
                        ),
                    ),
                ),
            ),
        ),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        TestTexts.install()
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/api/mail-access-control/pending/count") ->
                        MockResponse().setBody("""{"count":2}""")
                    request.method == "PUT" && path.startsWith("/api/agents/") -> {
                        val body = kotlinx.serialization.json.Json.parseToJsonElement(
                            request.body.readUtf8(),
                        ).jsonObject
                        savedBody = body
                        MockResponse().setBody(body.toString())
                    }
                    path.startsWith("/api/agents/") ->
                        MockResponse().setBody(initialAgent.toString())
                    else -> MockResponse().setBody("{}")
                }
            }
        }
        server.start()
        val conn = Connection(server.url("/").toString().trimEnd('/'), null, "agent-1")
        viewModel = MailViewModel(QwenPawApi(), { conn })
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        server.shutdown()
    }

    @Test
    fun `save config writes credential mode and push`() = runBlocking {
        viewModel.ensureLoaded()
        val loaded = withTimeoutOrNull(5_000) {
            while (!viewModel.state.value.loaded) delay(20)
            true
        }
        assertTrue("应先读到智能体配置", loaded == true)

        viewModel.saveConfig(
            mode = "dedicated",
            name = "bot",
            suffix = "corp.example",
            authCode = "1234567890abcdef",
            provider = "tencent_exmail",
            pushMode = "agent_all",
            accessControl = true,
        )
        val saved = withTimeoutOrNull(5_000) {
            while (savedBody == null) delay(20)
            true
        }
        assertTrue("应提交整份智能体配置", saved == true)
        withTimeoutOrNull(5_000) {
            while (viewModel.state.value.saving) delay(20)
            true
        }

        val mail = savedBody!!["mail"]!!.jsonObject
        assertTrue(mail["is_new_account"]!!.jsonPrimitive.boolean)
        val credential = mail["credential"]!!.jsonObject
        assertEquals("bot", credential["name"]!!.jsonPrimitive.content)
        assertEquals("corp.example", credential["domain"]!!.jsonPrimitive.content)
        assertEquals("1234567890abcdef", credential["auth_code"]!!.jsonPrimitive.content)
        assertEquals("tencent_exmail", credential["provider"]!!.jsonPrimitive.content)
        val push = mail["push"]!!.jsonObject
        assertEquals("agent_all", push["mode"]!!.jsonPrimitive.content)
        assertTrue(push["access_control_enabled"]!!.jsonPrimitive.boolean)
    }
}
