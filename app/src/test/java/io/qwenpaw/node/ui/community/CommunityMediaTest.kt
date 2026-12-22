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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Collections

class CommunityMediaTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var server: MockWebServer
    private lateinit var viewModel: CommunityViewModel
    private val requests = Collections.synchronizedList(mutableListOf<RecordedRequest>())

    @Volatile private var uploadFails = false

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
                    path == "/api/community/posts" -> MockResponse().setBody("""{"items":[],"total":0}""")
                    path == "/api/community/posts/p1" -> MockResponse().setBody(
                        """{"id":"p1","title":"标题","body_text":"正文","article_type":"question","author_name":"作者","liked":false,"favorited":false,"like_count":0,"favorite_count":0,"comment_count":0,"view_count":1}""",
                    )

                    path == "/api/community/posts/p1/resources" ->
                        MockResponse().setBody("""{"resources":[]}""")

                    path == "/api/community/posts/p1/comments" && request.method == "POST" ->
                        MockResponse().setBody("""{"id":"c-new"}""")

                    path == "/api/community/posts/p1/comments" ->
                        MockResponse().setBody("""{"items":[],"total":0,"page":1}""")

                    path == "/api/community/media" -> {
                        if (uploadFails) {
                            MockResponse().setResponseCode(413)
                                .setBody("""{"detail":"media_too_large"}""")
                        } else {
                            MockResponse().setBody("""{"media_id":"m1","id":"m1"}""")
                        }
                    }

                    path == "/api/community/media/m1" && request.method == "DELETE" ->
                        MockResponse().setBody("""{"deleted":true}""")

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

    private suspend fun openPost() {
        connected()
        viewModel.openPost("p1")
        awaitCondition { viewModel.state.value.detail != null && !viewModel.state.value.commentsLoading }
    }

    /** 删除媒体与详情刷新都没有 loading 标记，留出收敛时间避免跨用例的 setMain 竞争。 */
    private suspend fun settle() = delay(150)

    @Test
    fun `editor upload sends multipart with body purpose`() = runBlocking {
        connected()
        viewModel.openEditor()
        viewModel.uploadEditorMedia("fake-image".toByteArray(), "cat.png", "image/png")
        awaitCondition { !viewModel.state.value.editorMediaUploading && viewModel.state.value.editorMedia.isNotEmpty() }

        val ref = viewModel.state.value.editorMedia.single()
        assertEquals("m1", ref.id)
        assertEquals("cat.png", ref.name)

        val upload = requests.first { it.method == "POST" && it.path.orEmpty().startsWith("/api/community/media") }
        assertTrue(upload.path.orEmpty().contains("account_id=a1"))
        assertTrue(upload.path.orEmpty().contains("purpose=body"))
        assertTrue(upload.getHeader("Content-Type").orEmpty().startsWith("multipart/form-data"))
        val body = upload.body.readUtf8()
        assertTrue(body.contains("name=\"file\""))
        assertTrue(body.contains("filename=\"cat.png\""))
        assertTrue(body.contains("Content-Type: image/png"))
        assertTrue(body.contains("fake-image"))
    }

    @Test
    fun `comment media is attached as media ids and cleared after submit`() = runBlocking {
        openPost()
        viewModel.uploadCommentMedia("shot".toByteArray(), "shot.jpg", "image/jpeg")
        awaitCondition { !viewModel.state.value.commentMediaUploading && viewModel.state.value.commentMedia.isNotEmpty() }

        val upload = requests.first { it.method == "POST" && it.path.orEmpty().startsWith("/api/community/media") }
        assertTrue(upload.path.orEmpty().contains("purpose=comment"))

        viewModel.setCommentDraft("带图评论")
        viewModel.submitComment()
        awaitCondition { !viewModel.state.value.commentSubmitting && viewModel.state.value.commentDraft.isBlank() }
        awaitCondition {
            !viewModel.state.value.commentsLoading &&
                requests.count { it.path.orEmpty().startsWith("/api/community/posts/p1") && it.method == "GET" } >= 2
        }
        settle()
        assertTrue(viewModel.state.value.commentMedia.isEmpty())

        val comment = requests.first {
            it.method == "POST" && it.path.orEmpty().startsWith("/api/community/posts/p1/comments")
        }
        assertTrue(comment.body.readUtf8().contains("\"media_ids\":[\"m1\"]"))
    }

    @Test
    fun `oversized comment image is rejected before upload`() = runBlocking {
        openPost()
        viewModel.uploadCommentMedia(ByteArray(10 * 1024 * 1024 + 1), "big.png", "image/png")
        awaitCondition { viewModel.state.value.notice != null }
        assertEquals("图片超过大小限制", viewModel.state.value.notice)
        assertTrue(viewModel.state.value.commentMedia.isEmpty())
        assertTrue(requests.none { it.method == "POST" && it.path.orEmpty().startsWith("/api/community/media") })
    }

    @Test
    fun `upload failure keeps lists empty and shows notice`() = runBlocking {
        uploadFails = true
        connected()
        viewModel.openEditor()
        viewModel.uploadEditorMedia("fake".toByteArray(), "bad.png", "image/png")
        awaitCondition { !viewModel.state.value.editorMediaUploading && viewModel.state.value.notice != null }
        assertEquals("图片上传失败", viewModel.state.value.notice)
        assertTrue(viewModel.state.value.editorMedia.isEmpty())
    }

    @Test
    fun `removing editor media deletes it on server`() = runBlocking {
        connected()
        viewModel.openEditor()
        viewModel.uploadEditorMedia("fake".toByteArray(), "cat.png", "image/png")
        awaitCondition { viewModel.state.value.editorMedia.isNotEmpty() }
        viewModel.removeEditorMedia("m1")
        awaitCondition {
            requests.any { it.method == "DELETE" && it.path.orEmpty().startsWith("/api/community/media/m1") }
        }
        settle()
        assertTrue(viewModel.state.value.editorMedia.isEmpty())
        val delete = requests.first { it.method == "DELETE" && it.path.orEmpty().startsWith("/api/community/media/m1") }
        assertTrue(delete.path.orEmpty().contains("account_id=a1"))
    }

    private companion object {
        const val CONNECTED =
            """{"status":"connected","configured":true,"connected":true,"password_login_supported":true,"messages_available":true,"sync_enabled":true,"saved_account":"alice","password_saved":true,"account":{"id":"a1","display_name":"Alice"},"last_error":null}"""
    }
}