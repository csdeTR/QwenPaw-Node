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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Collections

class CommunityViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var server: MockWebServer
    private lateinit var viewModel: CommunityViewModel
    private val requests = Collections.synchronizedList(mutableListOf<RecordedRequest>())
    private val connectionCalls = java.util.concurrent.atomic.AtomicInteger(0)

    @Before
    fun setUp() {
        TestTexts.install()
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                val path = request.path.orEmpty().substringBefore('?')
                val query = request.requestUrl?.queryParameter("page")?.toIntOrNull() ?: 1
                return when {
                    path == "/api/community/connection" -> {
                        val call = connectionCalls.incrementAndGet()
                        if (call == 1) connectionJson(
                            status = "expired",
                            connected = false,
                            savedAccount = "alice",
                            passwordSaved = true,
                            syncEnabled = false,
                        ) else connectionJson(
                            status = "connected",
                            connected = true,
                            savedAccount = "alice",
                            passwordSaved = true,
                            syncEnabled = true,
                        )
                    }

                    path == "/api/community/connection/password" ->
                        MockResponse().setBody("""{"connected":true}""")

                    path == "/api/community/posts" && query == 1 -> MockResponse().setBody(
                        """{"items":[{"id":"p1","title":"第一篇"},{"id":"p2","title":"第二篇"}],"total":3}""",
                    )

                    path == "/api/community/posts" -> MockResponse().setBody(
                        """{"items":[{"id":"p3","title":"第三篇"}],"total":3}""",
                    )

                    path == "/api/community/posts/p1" -> MockResponse().setBody(
                        """{"id":"p1","title":"第一篇","body_text":"正文","summary":"摘要","article_type":"question","article_type_label":"问题求助","author_name":"作者","like_count":2,"favorite_count":1,"comment_count":3,"view_count":9}""",
                    )

                    path == "/api/community/posts/p1/resources" -> MockResponse().setBody(
                        """{"resources":[{"id":"skill-a","type":"skill","name":"示例技能","url":"https://platform.agentscope.io/skills/skill-a"}]}""",
                    )

                    path == "/api/community/posts/p1/comments" -> {
                        val kind = request.requestUrl?.queryParameter("kind")
                        when {
                            kind == "answer" -> MockResponse().setBody(
                                """{"items":[{"id":"c3","kind":"answer","content":"回答"}],"total":1,"page":1}""",
                            )
                            query == 1 -> MockResponse().setBody(
                                """{"items":[{"id":"c1","kind":"answer","content":"回答一"},{"id":"c2","kind":"comment","content":"评论一"}],"total":3,"page":1}""",
                            )
                            else -> MockResponse().setBody(
                                """{"items":[{"id":"c3","kind":"answer","content":"回答二"}],"total":3,"page":2}""",
                            )
                        }
                    }

                    else -> MockResponse().setResponseCode(404).setBody("""{"detail":"not found"}""")
                }
            }
        }
        server.start()
        viewModel = CommunityViewModel(QwenPawApi()) { connection() }
    }

    @After
    fun tearDown() {
        viewModel.close()
        mainDispatcherRule.onReset { server.shutdown() }
    }

    private fun connection() = Connection(server.url("/").toString().trimEnd('/'), token = null)

    private fun connectionJson(
        status: String,
        connected: Boolean,
        savedAccount: String,
        passwordSaved: Boolean,
        syncEnabled: Boolean,
    ): MockResponse = MockResponse().setBody(
        """{"status":"$status","configured":true,"connected":$connected,"password_login_supported":true,"local_login_supported":true,"messages_available":true,"sync_enabled":$syncEnabled,"saved_account":"$savedAccount","password_saved":$passwordSaved,"account":${if (connected) """{"id":"a1","display_name":"Alice"}""" else "null"},"last_error":null}""",
    )

    @Test
    fun `list pagination merges pages and stops at total`() = runBlocking {
        viewModel.ensureLoaded()
        awaitCondition { viewModel.state.value.posts.size == 2 && viewModel.state.value.loaded }

        viewModel.loadMore()
        awaitCondition {
            viewModel.state.value.posts.size == 3 && !viewModel.state.value.loadingMore
        }
        val state = viewModel.state.value
        assertEquals(3, state.total)
        assertEquals(2, state.page)
        assertFalse(state.hasMore)
        assertEquals(2, requests.count { it.path.orEmpty().startsWith("/api/community/posts?") })
    }

    @Test
    fun `filters are sent as query parameters`() = runBlocking {
        viewModel.ensureLoaded()
        awaitCondition { viewModel.state.value.loaded }

        viewModel.setPostType("work_share")
        awaitCondition(
            message = "requests=" + requests.map { it.path },
        ) {
            requests.any { it.requestUrl?.queryParameter("post_type") == "work_share" }
        }
        viewModel.setSort("latest")
        awaitCondition {
            requests.any {
                it.requestUrl?.queryParameter("post_type") == "work_share" &&
                    it.requestUrl?.queryParameter("sort") == "latest"
            }
        }
        viewModel.setKeyword("动画")
        awaitCondition {
            requests.any {
                it.requestUrl?.queryParameter("keyword") == "动画" &&
                    it.requestUrl?.queryParameter("sort") == "latest"
            }
        }
    }

    @Test
    fun `detail loads resources and comments support kind filter and pagination`() = runBlocking {
        viewModel.openPost("p1")
        awaitCondition {
            viewModel.state.value.detail != null &&
                viewModel.state.value.resources.size == 1 &&
                viewModel.state.value.comments.size == 2
        }
        val state = viewModel.state.value
        assertEquals("正文", state.detail?.get("body_text")?.toString()?.trim('"'))
        assertEquals(3, state.commentsTotal)
        assertTrue(state.hasMoreComments)

        viewModel.loadMoreComments()
        awaitCondition { viewModel.state.value.comments.size == 3 }
        assertEquals(2, viewModel.state.value.commentsPage)

        viewModel.setCommentsKind("answer")
        awaitCondition {
            viewModel.state.value.comments.size == 1 &&
                requests.any {
                    it.requestUrl?.queryParameter("kind") == "answer" &&
                        it.requestUrl?.queryParameter("page") == "1"
                }
        }
        assertEquals("answer", viewModel.state.value.commentsKind)
    }

    @Test
    fun `connection status is parsed and login refreshes it`() = runBlocking {
        viewModel.ensureLoaded()
        awaitCondition { viewModel.state.value.connection != null }
        val first = viewModel.state.value.connection!!
        assertEquals("expired", first.status)
        assertEquals("alice", first.savedAccount)
        assertTrue(first.passwordSaved)
        assertFalse(first.connected)

        viewModel.login("alice", "secret")
        awaitCondition {
            viewModel.state.value.connection?.connected == true && !viewModel.state.value.authBusy
        }
        val second = viewModel.state.value.connection!!
        assertEquals("connected", second.status)
        assertEquals("Alice", second.accountName)
        assertTrue(second.syncEnabled)

        val login = requests.first { it.path.orEmpty().endsWith("/connection/password") }
        assertEquals("POST", login.method)
        val body = login.body.readUtf8()
        assertTrue(body.contains("\"account\":\"alice\""))
        assertTrue(body.contains("\"password\":\"secret\""))
    }

    @Test
    fun `clear resets data for instance switch`() = runBlocking {
        viewModel.ensureLoaded()
        awaitCondition { viewModel.state.value.loaded && viewModel.state.value.connection != null }

        viewModel.clear()
        val state = viewModel.state.value
        assertEquals(0, state.posts.size)
        assertNull(state.connection)
        assertFalse(state.loaded)
        assertNotNull(state)
    }
}
