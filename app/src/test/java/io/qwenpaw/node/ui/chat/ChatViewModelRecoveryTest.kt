package io.qwenpaw.node.ui.chat

import androidx.room.Room
import io.qwenpaw.node.MainDispatcherRule
import io.qwenpaw.node.awaitCondition
import io.qwenpaw.node.data.local.AppDatabase
import io.qwenpaw.node.data.remote.ChatStreamClient
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.ui.i18n.Texts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * 重绑连接后的恢复与过期响应丢弃。
 *
 * 这一组都对应真实出现过或由代码路径推出的残留：列表刷新给同一对话走后门时
 * 不再启动轮询、工作区保存被取消后 busy 永远为真、切走对话后旧请求回写状态。
 */
@RunWith(RobolectricTestRunner::class)
class ChatViewModelRecoveryTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var server: MockWebServer
    private lateinit var db: AppDatabase
    private lateinit var viewModel: ChatViewModel
    private val approvalCalls = AtomicInteger()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val method = request.method.orEmpty()
                return when {
                    path.startsWith("/api/approval/list") -> {
                        approvalCalls.incrementAndGet()
                        MockResponse().setBody("""{"pending_approvals":[]}""")
                    }
                    path.startsWith("/api/chats?archived=false") ->
                        MockResponse().setBody(
                            """[{"id":"chat-1","name":"对话一","session_id":"s-1","user_id":"admin"}]""",
                        )
                    path.startsWith("/api/chats?archived=true") ->
                        MockResponse().setBody("[]")
                    path.startsWith("/api/chats/chat-1?") ->
                        MockResponse().setBody("""{"messages":[],"status":"idle"}""")
                    path.startsWith("/api/chats/chat-2?") ->
                        MockResponse().setBody("""{"messages":[],"status":"idle"}""")
                    path == "/api/chats/chat-1/thinking" && method == "PUT" ->
                        MockResponse().setBody("""{"model":"stale-model","model_name":"旧模型"}""")
                            .setBodyDelay(600, TimeUnit.MILLISECONDS)
                    path == "/api/chats/chat-1/project-dirs" && method == "PUT" ->
                        MockResponse().setBody("{}").setBodyDelay(600, TimeUnit.MILLISECONDS)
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

    private fun openChat(chatId: String) {
        viewModel.bind("inst-1", connection(), "admin")
        viewModel.openChat(chatId)
        awaitCondition {
            !viewModel.state.value.loading && viewModel.state.value.currentChatId == chatId
        }
    }

    /** 列表刷新的捷径在 bind 之后必须补回轮询，否则审批与状态不再更新。 */
    @Test
    fun `refresh chats restarts polling after rebind`() = runBlocking {
        viewModel.bind("inst-1", connection(), "admin")
        viewModel.refreshChats()
        awaitCondition {
            viewModel.state.value.currentChatId == "chat-1" && !viewModel.state.value.loading
        }
        awaitCondition { approvalCalls.get() >= 1 }

        // 同一实例重绑：bind 会停掉轮询，此时没有任何任务会再发审批请求。
        viewModel.bind("inst-1", connection(), "admin")
        val baseline = approvalCalls.get()
        viewModel.refreshChats()
        awaitCondition(timeoutMs = 5_000) { approvalCalls.get() > baseline }
    }

    /** 保存工作区的协程被取消后，busy 必须复位，页面不能永远不可操作。 */
    @Test
    fun `cancelled workspace save clears busy`() = runBlocking {
        openChat("chat-1")
        val job = launch(Dispatchers.IO) {
            viewModel.applyWorkspaceSelection(listOf(ChatWorkspaceDir("/srv/project")), false)
        }
        awaitCondition { viewModel.state.value.workspacePickerBusy }
        job.cancelAndJoin()
        assertFalse(viewModel.state.value.workspacePickerBusy)
    }

    /** 已切走的对话返回的思考设置不能覆盖当前对话。 */
    @Test
    fun `stale thinking response is dropped after switching chats`() = runBlocking {
        openChat("chat-1")
        viewModel.setThinking("high")
        viewModel.openChat("chat-2")
        awaitCondition {
            !viewModel.state.value.loading && viewModel.state.value.currentChatId == "chat-2"
        }
        Thread.sleep(900)
        assertNotEquals("stale-model", viewModel.state.value.thinking?.model)
    }
}
