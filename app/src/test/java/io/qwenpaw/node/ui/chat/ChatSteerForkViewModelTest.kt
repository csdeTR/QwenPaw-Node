package io.qwenpaw.node.ui.chat

import androidx.room.Room
import io.qwenpaw.node.R
import io.qwenpaw.node.data.local.AppDatabase
import io.qwenpaw.node.data.remote.ChatStreamClient
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.data.stream.Role
import io.qwenpaw.node.ui.i18n.Texts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.Collections

/** 2.3.1 的 fork / steer / context_state 在 ViewModel 层的落点。 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ChatSteerForkViewModelTest {

    private lateinit var server: MockWebServer
    private lateinit var db: AppDatabase
    private lateinit var viewModel: ChatViewModel
    private lateinit var collectJob: Job
    private val notes = Collections.synchronizedList(mutableListOf<String>())
    private val requests = Collections.synchronizedList(mutableListOf<String>())
    private val steerBodies = Collections.synchronizedList(mutableListOf<String>())

    @Volatile
    private var canSteer = true
    @Volatile
    private var historyBody = """{"status":"idle","messages":[]}"""
    @Volatile
    private var forkCanFork = true
    @Volatile
    private var forkReason: String? = null
    @Volatile
    private var steerPostResponse: () -> MockResponse = {
        MockResponse().setBody("""{"turn_id":"turn-1","client_message_id":"","status":"accepted"}""")
    }
    @Volatile
    private var forkPostResponse: () -> MockResponse = {
        MockResponse().setBody("""{"id":"chat-new","name":"分支","session_id":"s-new","user_id":"admin"}""")
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val method = request.method.orEmpty()
                requests += "$method $path"
                return when {
                    path.startsWith("/api/chats/chat-1/steer") && method == "GET" ->
                        MockResponse().setBody(
                            """{"scope":"turn","turn_id":"turn-1","can_steer":$canSteer}""",
                        )
                    path.startsWith("/api/chats/chat-1/steer") && method == "POST" -> {
                        steerBodies += request.body.readUtf8()
                        steerPostResponse.invoke()
                    }
                    path.startsWith("/api/chats/chat-1/fork-capability") ->
                        MockResponse().setBody(
                            if (forkCanFork) {
                                """{"can_fork":true}"""
                            } else {
                                """{"can_fork":false,"reason":${Json.encodeToString(String.serializer(), forkReason.orEmpty())}}"""
                            },
                        )
                    path == "/api/chats/chat-1/fork" && method == "POST" -> {
                        forkPostResponse.invoke()
                    }
                    path.startsWith("/api/chats/chat-1?") ->
                        MockResponse().setBody(historyBody)
                    path.startsWith("/api/chats/chat-new?") ->
                        MockResponse().setBody("""{"status":"idle","messages":[]}""")
                    path.startsWith("/api/chats?") ->
                        if (path.contains("archived=true")) {
                            MockResponse().setBody("[]")
                        } else {
                            MockResponse().setBody(
                                """[{"id":"chat-new","name":"分支","session_id":"s-new","user_id":"admin"},
                                    {"id":"chat-1","name":"原对话","session_id":"s-1","user_id":"admin"}]""",
                            )
                        }
                    path.startsWith("/api/approval/list") ->
                        MockResponse().setBody("""{"pending_approvals":[]}""")
                    else -> MockResponse().setBody("{}")
                }
            }
        }
        server.start()
        val context = RuntimeEnvironment.getApplication()
        Texts.install(context)
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val api = QwenPawApi()
        viewModel = ChatViewModel(
            api = api,
            streamClient = ChatStreamClient(api, QwenPawApi.defaultClient()),
            db = db,
            appContext = context,
        )
        collectJob = CoroutineScope(Dispatchers.Unconfined).launch {
            viewModel.notifications.collect { notes += it }
        }
    }

    @After
    fun tearDown() {
        collectJob.cancel()
        runCatching {
            val field = ChatViewModel::class.java.getDeclaredField("scope")
            field.isAccessible = true
            (field.get(viewModel) as CoroutineScope).cancel()
        }
        db.close()
        Dispatchers.resetMain()
        server.shutdown()
    }

    private fun connection() = Connection(server.url("/").toString().trimEnd('/'), token = null)

    /** `running` 只有内部流程会置位，这里直接改状态流，避免启动真实 SSE 与轮询。 */
    @Suppress("UNCHECKED_CAST")
    private fun markRunning(chatId: String) {
        val field = ChatViewModel::class.java.getDeclaredField("_state")
        field.isAccessible = true
        val state = field.get(viewModel) as MutableStateFlow<ChatUiState>
        state.value = state.value.copy(running = true, currentChatId = chatId)
    }

    @Test
    fun `steer appends message and updates receipt status`() = runBlocking {
        viewModel.bind("inst-1", connection(), "admin")
        markRunning("chat-1")
        viewModel.updateDraft("补充一句")
        viewModel.send()
        val done = withTimeoutOrNull(5_000) {
            while (viewModel.state.value.messages.none { it.steerStatus == "accepted" }) delay(20)
            true
        }
        assertTrue("steer 回执未更新消息状态", done == true)
        val message = viewModel.state.value.messages.single { it.clientMessageId != null }
        assertEquals(Role.USER, message.role)
        assertEquals("补充一句", message.text)
        assertEquals("steer", message.inputKind)
        assertEquals("accepted", message.steerStatus)
        assertEquals("", viewModel.state.value.draft)
        assertNull(viewModel.state.value.error)

        val body = Json.parseToJsonElement(steerBodies.single()).jsonObject
        assertEquals("turn-1", body["turn_id"]!!.jsonPrimitive.content)
        assertEquals(message.clientMessageId, body["client_message_id"]!!.jsonPrimitive.content)
        val content = body["content"]!!.jsonArray
        assertEquals("text", content[0].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("补充一句", content[0].jsonObject["text"]!!.jsonPrimitive.content)
    }

    @Test
    fun `steer rejection marks message failed and surfaces server message`() = runBlocking {
        steerPostResponse = {
            MockResponse().setResponseCode(400).setBody("""{"detail":"该轮已经结束"}""")
        }
        viewModel.bind("inst-1", connection(), "admin")
        markRunning("chat-1")
        viewModel.updateDraft("补充一句")
        viewModel.send()
        val done = withTimeoutOrNull(5_000) {
            while (viewModel.state.value.messages.none { it.steerStatus == "failed" }) delay(20)
            true
        }
        assertTrue("4xx 应把消息标为 failed", done == true)
        assertTrue(
            "错误条应显示服务端给的原因",
            viewModel.state.value.error.orEmpty().contains("该轮已经结束"),
        )
    }

    @Test
    fun `steer unavailable keeps message out of timeline`() = runBlocking {
        canSteer = false
        viewModel.bind("inst-1", connection(), "admin")
        markRunning("chat-1")
        viewModel.updateDraft("补充一句")
        viewModel.send()
        val done = withTimeoutOrNull(5_000) {
            while (viewModel.state.value.error == null) delay(20)
            true
        }
        assertTrue(done == true)
        assertEquals(Texts.get(R.string.chatvm_steer_unavailable), viewModel.state.value.error)
        assertTrue(viewModel.state.value.messages.isEmpty())
        assertTrue("不可修正时不应提交 steer", steerBodies.isEmpty())
    }

    @Test
    fun `open chat restores context state usage`() = runBlocking {
        historyBody = """
            {"status":"idle","messages":[],
             "context_state":{"generation":1,"usage":{"context_usage":
               {"estimated_tokens":500,"max_input_length":1000,"context_usage_ratio":50.0}}}}
        """.trimIndent()
        viewModel.bind("inst-1", connection(), "admin")
        viewModel.openChat("chat-1")
        val done = withTimeoutOrNull(5_000) {
            while (viewModel.state.value.currentChatId != "chat-1" || viewModel.state.value.loading) {
                delay(20)
            }
            true
        }
        assertTrue(done == true)
        assertEquals(0.5, viewModel.state.value.contextUsage, 0.0001)
        assertEquals(500L, viewModel.state.value.contextTokens)
        assertEquals(1000L, viewModel.state.value.contextMax)
    }

    @Test
    fun `check fork capability passes server reason when not forkable`() = runBlocking {
        forkCanFork = false
        forkReason = "该轮仍在使用工具"
        viewModel.bind("inst-1", connection(), "admin")
        var result: Pair<Boolean, String?>? = null
        viewModel.checkForkCapability("chat-1", "turn-1") { can, reason -> result = can to reason }
        val done = withTimeoutOrNull(5_000) {
            while (result == null) delay(20)
            true
        }
        assertTrue(done == true)
        assertEquals(false, result!!.first)
        assertEquals("该轮仍在使用工具", result!!.second)
    }

    @Test
    fun `fork creates branch and switches to it`() = runBlocking {
        viewModel.bind("inst-1", connection(), "admin")
        viewModel.forkFromTurn("chat-1", "turn-1")
        val done = withTimeoutOrNull(5_000) {
            while (viewModel.state.value.currentChatId != "chat-new" ||
                requests.none { it.startsWith("GET /api/chats/chat-new?") }
            ) {
                delay(20)
            }
            true
        }
        assertTrue("fork 成功后应切到新会话", done == true)
        assertEquals(Texts.get(R.string.chatvm_fork_created), notes.firstOrNull())
        assertTrue(requests.any { it == "POST /api/chats/chat-1/fork" })
        assertTrue(requests.any { it.startsWith("GET /api/chats/chat-new?") })
    }

    @Test
    fun `fork rejected notifies reason without creating branch`() = runBlocking {
        forkCanFork = false
        forkReason = "该轮尚未完成"
        viewModel.bind("inst-1", connection(), "admin")
        viewModel.forkFromTurn("chat-1", "turn-1")
        val done = withTimeoutOrNull(5_000) {
            while (notes.isEmpty()) delay(20)
            true
        }
        assertTrue(done == true)
        assertEquals("该轮尚未完成", notes.first())
        assertFalse(requests.any { it == "POST /api/chats/chat-1/fork" })
    }
}
