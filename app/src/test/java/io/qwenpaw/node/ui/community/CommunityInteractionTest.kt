package io.qwenpaw.node.ui.community

import io.qwenpaw.node.MainDispatcherRule
import io.qwenpaw.node.TestTexts
import io.qwenpaw.node.awaitCondition
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

class CommunityInteractionTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var server: MockWebServer
    private lateinit var viewModel: CommunityViewModel
    private val requests = Collections.synchronizedList(mutableListOf<RecordedRequest>())
    private val likeCalls = AtomicInteger(0)
    private val commentPostCalls = AtomicInteger(0)

    @Volatile private var connected = true
    @Volatile private var liked = false
    @Volatile private var likeCount = 1
    @Volatile private var failLike = false
    @Volatile private var blockLikeMs = 0L

    @Before
    fun setUp() {
        TestTexts.install()
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                val path = request.path.orEmpty().substringBefore('?')
                return when {
                    path == "/api/community/connection" -> MockResponse().setBody(
                        if (connected) {
                            """{"status":"connected","configured":true,"connected":true,"password_login_supported":true,"messages_available":true,"sync_enabled":true,"saved_account":"alice","password_saved":true,"account":{"id":"a1","display_name":"Alice"},"last_error":null}"""
                        } else {
                            """{"status":"disconnected","configured":true,"connected":false,"password_login_supported":true,"messages_available":true,"sync_enabled":false,"saved_account":"","password_saved":false,"account":null,"last_error":null}"""
                        },
                    )

                    path == "/api/community/posts" ->
                        MockResponse().setBody("""{"items":[],"total":0}""")

                    path == "/api/community/posts/p1" -> MockResponse().setBody(
                        """{"id":"p1","title":"标题","body_text":"正文","summary":"摘要","article_type":"question","article_type_label":"问题求助","author_name":"作者","liked":$liked,"favorited":false,"like_count":$likeCount,"favorite_count":0,"comment_count":1,"view_count":10}""",
                    )

                    path == "/api/community/posts/p1/resources" ->
                        MockResponse().setBody("""{"resources":[]}""")

                    path == "/api/community/posts/p1/comments" && request.method == "POST" -> {
                        commentPostCalls.incrementAndGet()
                        MockResponse().setBody("""{"id":"c-new","content":"新评论"}""")
                    }

                    path == "/api/community/posts/p1/comments" -> MockResponse().setBody(
                        """{"items":[{"id":"c1","kind":"answer","content":"回答一","author_name":"oc***","accepted":false,"liked":false,"like_count":1}],"total":1,"page":1}""",
                    )

                    path == "/api/community/posts/p1/interactions/like" -> {
                        likeCalls.incrementAndGet()
                        if (blockLikeMs > 0) Thread.sleep(blockLikeMs)
                        if (failLike) {
                            MockResponse().setResponseCode(409)
                                .setBody("""{"detail":"authorization_expired"}""")
                        } else {
                            liked = !liked
                            likeCount += if (liked) 1 else -1
                            MockResponse().setBody("""{"liked":$liked,"like_count":$likeCount}""")
                        }
                    }

                    path == "/api/community/comments/c1/like" -> MockResponse().setBody("""{"liked":true}""")

                    path == "/api/community/posts/p1/comments/c1/accept" ->
                        MockResponse().setBody("""{"accepted":true}""")

                    path == "/api/community/posts/p1/comments" -> MockResponse().setBody(
                        """{"items":[],"total":0,"page":1}""",
                    )

                    path == "/api/community/posts/p1/comments" && request.method == "POST" -> {
                        commentPostCalls.incrementAndGet()
                        MockResponse().setBody("""{"id":"c-new","content":"新评论"}""")
                    }

                    else -> MockResponse().setResponseCode(404).setBody("""{"detail":"not found"}""")
                }
            }
        }
        server.start()
        viewModel = CommunityViewModel(QwenPawApi()) {
            Connection(server.url("/").toString().trimEnd('/'), token = null)
        }
    }

    @After
    fun tearDown() {
        viewModel.close()
        mainDispatcherRule.onReset { server.shutdown() }
    }

    private suspend fun openPost() {
        viewModel.ensureLoaded()
        awaitCondition { viewModel.state.value.connection != null }
        viewModel.openPost("p1")
        awaitCondition { viewModel.state.value.detail != null && !viewModel.state.value.commentsLoading }
    }

    @Test
    fun `post like updates from server state`() = runBlocking {
        openPost()
        assertFalse(viewModel.state.value.detail!!.get("liked")!!.toString().toBoolean())

        viewModel.togglePostLike()
        awaitCondition {
            viewModel.state.value.detail?.get("liked")?.toString()?.toBoolean() == true &&
                viewModel.state.value.interactionBusyKey == null
        }
        assertEquals(2, viewModel.state.value.detail!!.get("like_count")!!.toString().toInt())
        assertEquals(1, likeCalls.get())
    }

    @Test
    fun `post like failure rolls back and shows notice`() = runBlocking {
        failLike = true
        openPost()
        viewModel.togglePostLike()
        awaitCondition {
            viewModel.state.value.notice != null && viewModel.state.value.interactionBusyKey == null
        }
        val detail = viewModel.state.value.detail!!
        assertFalse(detail["liked"]!!.toString().toBoolean())
        assertEquals("1", detail["like_count"]!!.toString())
        assertTrue(viewModel.state.value.notice!!.contains("过期"))
    }

    @Test
    fun `duplicate click while busy only sends one request`() = runBlocking {
        blockLikeMs = 300
        openPost()
        viewModel.togglePostLike()
        viewModel.togglePostLike()
        viewModel.togglePostLike()
        awaitCondition { viewModel.state.value.interactionBusyKey == null }
        assertEquals(1, likeCalls.get())
    }

    @Test
    fun `comment like network failure rolls back`() = runBlocking {
        // 让点赞请求直接断开连接，验证失败后状态回滚。
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty().substringBefore('?')
                return when {
                    path == "/api/community/connection" -> MockResponse().setBody(
                        """{"status":"connected","configured":true,"connected":true,"password_login_supported":true,"messages_available":true,"sync_enabled":true,"saved_account":"alice","password_saved":true,"account":{"id":"a1","display_name":"Alice"},"last_error":null}""",
                    )
                    path == "/api/community/posts" -> MockResponse().setBody("""{"items":[],"total":0}""")
                    path == "/api/community/posts/p1" -> MockResponse().setBody(
                        """{"id":"p1","title":"标题","body_text":"正文","article_type":"question","author_name":"作者","liked":false,"favorited":false,"like_count":1,"favorite_count":0,"comment_count":1,"view_count":10}""",
                    )
                    path == "/api/community/posts/p1/resources" -> MockResponse().setBody("""{"resources":[]}""")
                    path == "/api/community/posts/p1/comments" -> MockResponse().setBody(
                        """{"items":[{"id":"c1","kind":"comment","content":"评论","author_name":"oc***","accepted":false,"liked":false,"like_count":1}],"total":1,"page":1}""",
                    )
                    path == "/api/community/comments/c1/like" ->
                        MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START)
                    else -> MockResponse().setResponseCode(404).setBody("""{"detail":"not found"}""")
                }
            }
        }
        openPost()
        viewModel.toggleCommentLike("c1")
        awaitCondition {
            viewModel.state.value.notice != null && viewModel.state.value.interactionBusyKey == null
        }
        val comment = viewModel.state.value.comments.first().toString()
        assertTrue(comment.contains("\"liked\":false"))
        assertTrue(comment.contains("\"like_count\":1"))
    }

    @Test
    fun `comment requires account and opens account page when disconnected`() = runBlocking {
        connected = false
        viewModel.ensureLoaded()
        awaitCondition { viewModel.state.value.connection != null }
        viewModel.openPost("p1")
        awaitCondition { viewModel.state.value.detail != null }

        viewModel.setCommentDraft("未登录评论")
        viewModel.submitComment()
        awaitCondition { viewModel.state.value.accountOpen }
        assertNotNull(viewModel.state.value.notice)
        assertEquals(0, commentPostCalls.get())
    }

    @Test
    fun `comment post sends kind and parent then reloads`() = runBlocking {
        openPost()
        viewModel.replyTo("c1", "oc***")
        viewModel.setCommentDraft("回复内容")
        viewModel.submitComment()
        awaitCondition { viewModel.state.value.commentDraft.isBlank() && !viewModel.state.value.commentSubmitting }
        val post = requests.first { it.method == "POST" && it.path.orEmpty().endsWith("/comments") }
        val body = post.body.readUtf8()
        assertTrue(body.contains("\"content\":\"回复内容\""))
        assertTrue(body.contains("\"kind\":\"comment\""))
        assertTrue(body.contains("\"parent_id\":\"c1\""))
        assertEquals(1, commentPostCalls.get())
    }
}
