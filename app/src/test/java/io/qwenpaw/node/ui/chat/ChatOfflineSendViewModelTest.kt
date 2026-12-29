package io.qwenpaw.node.ui.chat

import androidx.room.Room
import io.qwenpaw.node.MainDispatcherRule
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.awaitCondition
import io.qwenpaw.node.data.local.AppDatabase
import io.qwenpaw.node.data.remote.ChatStreamClient
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.data.stream.Role
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
class ChatOfflineSendViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var server: MockWebServer
    private lateinit var db: AppDatabase
    private lateinit var viewModel: ChatViewModel
    // 记录线程在 MockWebServer 调度器上追加，断言线程遍历；synchronizedList 的遍历不加外部锁会 CME。
    private val requests = CopyOnWriteArrayList<String>()
    @Volatile
    private var createChatStatus = 200

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val method = request.method.orEmpty()
                requests += "$method $path"
                return when {
                    path == "/api/chats" && method == "POST" -> {
                        if (createChatStatus != 200) {
                            MockResponse().setResponseCode(createChatStatus)
                                .setBody("""{"detail":"server error"}""")
                        } else {
                            MockResponse().setBody(
                                """{"id":"chat-new","name":"新对话","session_id":"s-new","user_id":"admin"}""",
                            )
                        }
                    }
                    path.startsWith("/api/console/chat") && method == "POST" ->
                        MockResponse().setResponseCode(500).setBody("""{"detail":"boom"}""")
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
    }

    @After
    fun tearDown() {
        viewModel.close()
        db.close()
        mainDispatcherRule.onReset { server.shutdown() }
    }

    private fun connection() = Connection(server.url("/").toString().trimEnd('/'), token = null)

    private fun openNewChat() {
        viewModel.bind("inst-1", connection(), "admin")
        viewModel.openChat("")
        awaitCondition { !viewModel.state.value.loading }
    }

    @Test
    fun `known offline text queues one waiting bubble and persists`() = runBlocking {
        openNewChat()
        viewModel.setNetworkState(false)
        viewModel.updateDraft("离线文本")
        viewModel.send()

        val state = viewModel.state.value
        assertEquals("离线文本", state.pendingOffline?.text)
        assertFalse(state.running)
        val users = state.messages.filter { it.role == Role.USER }
        assertEquals(1, users.size)
        assertEquals("离线文本", users.single().text)
        assertTrue(users.single().offlinePending)
        awaitCondition {
            runBlocking { db.chatDao().pendingSend("inst-1", "default", "")?.text == "离线文本" }
        }

        // 待发送期间阻止重复提交
        viewModel.updateDraft("第二条")
        viewModel.send()
        assertEquals(1, viewModel.state.value.messages.count { it.role == Role.USER })
        assertEquals("离线文本", viewModel.state.value.pendingOffline?.text)

        viewModel.setNetworkState(true)
        assertTrue(viewModel.state.value.offlineRecoveryPrompt)
    }

    @Test
    fun `foreground while online prompts pending send`() = runBlocking {
        openNewChat()
        viewModel.setNetworkState(false)
        viewModel.updateDraft("回到前台再发")
        viewModel.send()
        assertFalse(viewModel.state.value.offlineRecoveryPrompt)
        viewModel.setNetworkState(true)
        viewModel.dismissOfflineRecoveryPrompt()
        assertFalse(viewModel.state.value.offlineRecoveryPrompt)
        viewModel.onAppForeground()
        assertTrue(viewModel.state.value.offlineRecoveryPrompt)
    }

    @Test
    fun `confirm sends once from same bubble and clears pending`() = runBlocking {
        openNewChat()
        viewModel.setNetworkState(false)
        viewModel.updateDraft("确认发送")
        viewModel.send()
        viewModel.setNetworkState(true)
        assertTrue(viewModel.state.value.offlineRecoveryPrompt)

        viewModel.confirmPendingOfflineSend()
        awaitCondition {
            !viewModel.state.value.running &&
                viewModel.state.value.messages.any { it.hasError } &&
                requests.any { it == "POST /api/chats" }
        }
        val state = viewModel.state.value
        assertNull(state.pendingOffline)
        assertFalse(state.offlineRecoveryPrompt)
        assertEquals(1, state.messages.count { it.role == Role.USER && it.text == "确认发送" })
        assertFalse(state.messages.any { it.offlinePending })
        assertEquals(1, requests.count { it == "POST /api/console/chat" })
        assertNull(db.chatDao().pendingSend("inst-1", "default", ""))
    }

    @Test
    fun `discard removes pending bubble and record`() = runBlocking {
        openNewChat()
        viewModel.setNetworkState(false)
        viewModel.updateDraft("丢弃我")
        viewModel.send()
        awaitCondition { runBlocking { db.chatDao().pendingSend("inst-1", "default", "") != null } }

        viewModel.discardPendingOfflineSend()
        val state = viewModel.state.value
        assertNull(state.pendingOffline)
        assertTrue(state.messages.none { it.offlinePending })
        val deleted = kotlinx.coroutines.withTimeoutOrNull(5_000) {
            while (db.chatDao().pendingSend("inst-1", "default", "") != null) kotlinx.coroutines.delay(20)
            true
        }
        assertTrue(deleted == true)
    }

    @Test
    fun `reopening chat keeps pending bubble visible`() = runBlocking {
        openNewChat()
        viewModel.setNetworkState(false)
        viewModel.updateDraft("重开仍在")
        viewModel.send()
        viewModel.openChat("")
        awaitCondition { !viewModel.state.value.loading }
        awaitCondition {
            viewModel.state.value.pendingOffline?.text == "重开仍在" &&
                viewModel.state.value.messages.count { it.offlinePending } == 1
        }
        assertEquals(1, viewModel.state.value.messages.count { it.role == Role.USER })
    }

    @Test
    fun `process recreation restores pending from room`() = runBlocking {
        openNewChat()
        viewModel.setNetworkState(false)
        viewModel.updateDraft("重启恢复")
        viewModel.send()
        awaitCondition { runBlocking { db.chatDao().pendingSend("inst-1", "default", "") != null } }

        val api = QwenPawApi()
        val restored = ChatViewModel(
            api = api,
            streamClient = ChatStreamClient(api, QwenPawApi.defaultClient()),
            db = db,
            appContext = RuntimeEnvironment.getApplication(),
        )
        try {
            restored.bind("inst-1", connection(), "admin")
            restored.openChat("")
            awaitCondition {
                restored.state.value.pendingOffline?.text == "重启恢复" &&
                    restored.state.value.messages.any { it.offlinePending && it.text == "重启恢复" }
            }
            assertTrue(restored.state.value.offlineRecoveryPrompt)
        } finally {
            restored.close()
        }
    }

    @Test
    fun `ambiguous failure stays error and is not queued`() = runBlocking {
        openNewChat()
        createChatStatus = 500
        viewModel.updateDraft("服务端可能已收到")
        viewModel.send()
        awaitCondition {
            viewModel.state.value.messages.any { it.hasError && it.retryText == "服务端可能已收到" }
        }
        val state = viewModel.state.value
        assertNull(state.pendingOffline)
        assertNotNull(state.messages.firstOrNull { it.hasError })
        assertTrue(state.messages.none { it.offlinePending })
        assertNull(db.chatDao().pendingSend("inst-1", "default", ""))
    }
}
