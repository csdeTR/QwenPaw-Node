package io.qwenpaw.node.ui.community

import io.qwenpaw.node.MainDispatcherRule
import io.qwenpaw.node.TestTexts
import io.qwenpaw.node.awaitCondition
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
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
import org.junit.Rule
import org.junit.Test
import java.util.Collections

class CommunityEditorTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var server: MockWebServer
    private lateinit var viewModel: CommunityViewModel
    private val requests = Collections.synchronizedList(mutableListOf<RecordedRequest>())

    @Before
    fun setUp() {
        TestTexts.install()
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                val path = request.path.orEmpty().substringBefore('?')
                return when {
                    path == "/api/community/connection" -> MockResponse().setBody(CONNECTED)
                    path == "/api/community/posts" && request.method == "POST" ->
                        MockResponse().setBody("""{"id":"p-new"}""")

                    path == "/api/community/posts" ->
                        MockResponse().setBody("""{"items":[],"total":0}""")

                    path == "/api/community/posts/p1" -> MockResponse().setBody(
                        """{"id":"p1","title":"原标题","body_text":"原正文","article_type":"article","article_type_label":"文章","author_name":"作者","author_user_id":"a1","github_link":"https://github.com/old/repo","liked":false,"favorited":false,"like_count":0,"favorite_count":0,"comment_count":0,"view_count":1}""",
                    )

                    path == "/api/community/posts/p1/resources" ->
                        MockResponse().setBody("""{"resources":[]}""")

                    path == "/api/community/posts/p1/comments" ->
                        MockResponse().setBody("""{"items":[],"total":0,"page":1}""")

                    path == "/api/community/posts/p1" && request.method == "PUT" ->
                        MockResponse().setBody("""{"id":"p1"}""")

                    path == "/api/community/drafts/d1" -> MockResponse().setBody(
                        """{"id":"d1","title":"富文本草稿","content":"富文本内容","type":"article","editable":false}""",
                    )

                    path == "/api/community/drafts" -> MockResponse().setBody(
                        """{"items":[],"total":0,"page":1}""",
                    )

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

    private suspend fun connected() {
        viewModel.ensureLoaded()
        awaitCondition { viewModel.state.value.connection != null }
    }

    /**
     * 发布成功后会再触发列表与草稿的后台刷新，其中草稿刷新没有 loading 标记。
     * 结束用例前留一小段收敛时间，避免后台协程回主线程时与下个用例的 setMain 竞争。
     */
    private suspend fun settle() = delay(150)

    @Test
    fun `publish sends full post body and closes editor`() = runBlocking {
        connected()
        viewModel.openEditor()
        viewModel.setEditorTitle("新帖子标题")
        viewModel.setEditorContent("新帖子正文")
        viewModel.setEditorType("article")
        viewModel.setEditorGithubLink("https://github.com/example/repo")
        viewModel.publishEditor()
        awaitCondition { !viewModel.state.value.editorOpen && !viewModel.state.value.editorSaving }
        awaitCondition { !viewModel.state.value.loading && !viewModel.state.value.connectionLoading }
        settle()
        val post = requests.first { it.method == "POST" && it.path.orEmpty() == "/api/community/posts" }
        val body = post.body.readUtf8()
        assertTrue(body.contains("\"account_id\":\"a1\""))
        assertTrue(body.contains("\"title\":\"新帖子标题\""))
        assertTrue(body.contains("\"content\":\"新帖子正文\""))
        assertTrue(body.contains("\"article_type\":\"article\""))
        assertTrue(body.contains("\"github_link\":\"https://github.com/example/repo\""))
        assertTrue(body.contains("\"media_ids\":[]"))
        assertFalse(body.contains("\"draft_id\""))
        assertNull(viewModel.state.value.editorPostId)
    }

    @Test
    fun `publish rejects empty title or content without request`() = runBlocking {
        connected()
        viewModel.openEditor()
        viewModel.setEditorTitle("只有标题")
        viewModel.publishEditor()
        awaitCondition { viewModel.state.value.editorError != null }
        assertEquals("请填写标题与正文", viewModel.state.value.editorError)
        assertTrue(requests.none { it.method == "POST" && it.path.orEmpty() == "/api/community/posts" })
        assertTrue(viewModel.state.value.editorOpen)
    }

    @Test
    fun `editing current post sends PUT and keeps list refreshed`() = runBlocking {
        connected()
        viewModel.openPost("p1")
        awaitCondition { viewModel.state.value.detail != null }
        viewModel.openEditCurrentPost()
        awaitCondition { viewModel.state.value.editorOpen }
        assertEquals("原标题", viewModel.state.value.editorTitle)
        viewModel.setEditorTitle("修改后的标题")
        viewModel.setEditorContent("修改后的正文")
        viewModel.publishEditor()
        awaitCondition { !viewModel.state.value.editorOpen && !viewModel.state.value.editorSaving }
        awaitCondition { !viewModel.state.value.loading && !viewModel.state.value.connectionLoading }
        settle()

        val put = requests.first {
            it.method == "PUT" && it.path.orEmpty().startsWith("/api/community/posts/p1")
        }
        val body = put.body.readUtf8()
        assertTrue(body.contains("\"title\":\"修改后的标题\""))
        assertTrue(body.contains("\"content\":\"修改后的正文\""))
        assertTrue(body.contains("\"account_id\":\"a1\""))
    }

    @Test
    fun `rich text draft blocks saving locally`() = runBlocking {
        connected()
        viewModel.openDraft("d1")
        awaitCondition { !viewModel.state.value.editorLoading }
        assertTrue(viewModel.state.value.editorRichTextBlocked)
        viewModel.setEditorContent("改一改")
        viewModel.saveDraft()
        viewModel.publishEditor()
        assertTrue(requests.none { it.path.orEmpty() == "/api/community/drafts" && it.method == "PUT" })
        assertTrue(requests.none { it.method == "POST" && it.path.orEmpty() == "/api/community/posts" })
    }

    @Test
    fun `editor requires account and opens account page when disconnected`() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                MockResponse().setBody(DISCONNECTED)
        }
        viewModel.ensureLoaded()
        awaitCondition { viewModel.state.value.connection != null }
        viewModel.openEditor()
        viewModel.setEditorTitle("标题")
        viewModel.setEditorContent("正文")
        viewModel.publishEditor()
        awaitCondition { viewModel.state.value.accountOpen && !viewModel.state.value.connectionLoading }
        settle()
        assertTrue(viewModel.state.value.editorOpen)
        assertTrue(requests.none { it.method == "POST" && it.path.orEmpty() == "/api/community/posts" })
    }

    private companion object {
        const val CONNECTED =
            """{"status":"connected","configured":true,"connected":true,"password_login_supported":true,"messages_available":true,"sync_enabled":true,"saved_account":"alice","password_saved":true,"account":{"id":"a1","display_name":"Alice"},"last_error":null}"""
        const val DISCONNECTED =
            """{"status":"disconnected","configured":true,"connected":false,"password_login_supported":true,"messages_available":true,"sync_enabled":false,"saved_account":"","password_saved":false,"account":null,"last_error":null}"""
    }
}