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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Collections

class CommunityDraftTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var server: MockWebServer
    private lateinit var viewModel: CommunityViewModel
    private val requests = Collections.synchronizedList(mutableListOf<RecordedRequest>())

    @Volatile private var draftsDeleteFails = false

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

                    path == "/api/community/drafts" && request.method == "PUT" ->
                        MockResponse().setBody("""{"id":"d-new"}""")

                    path == "/api/community/drafts" -> MockResponse().setBody(DRAFTS)

                    path == "/api/community/drafts/d1" && request.method == "DELETE" -> {
                        if (draftsDeleteFails) {
                            MockResponse().setResponseCode(409)
                                .setBody("""{"detail":"authorization_expired"}""")
                        } else {
                            MockResponse().setBody("""{"deleted":true}""")
                        }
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

    private suspend fun connected() {
        viewModel.ensureLoaded()
        awaitCondition { viewModel.state.value.connection != null }
    }

    /** 保存与发布成功会再触发无 loading 标记的后台刷新，留出收敛时间避免跨用例的 setMain 竞争。 */
    private suspend fun settle() = delay(150)

    @Test
    fun `save draft omits draft id first then sends it on update`() = runBlocking {
        connected()
        viewModel.openEditor()
        viewModel.setEditorTitle("草稿标题")
        viewModel.setEditorContent("草稿正文")
        viewModel.setEditorType("question")
        viewModel.saveDraft()
        awaitCondition { !viewModel.state.value.editorSaving && viewModel.state.value.editorDraftId != null }
        assertEquals("d-new", viewModel.state.value.editorDraftId)

        val first = requests.first { it.method == "PUT" && it.path.orEmpty() == "/api/community/drafts" }
        val firstBody = first.body.readUtf8()
        assertTrue(firstBody.contains("\"account_id\":\"a1\""))
        assertTrue(firstBody.contains("\"title\":\"草稿标题\""))
        assertTrue(firstBody.contains("\"content\":\"草稿正文\""))
        assertFalse(firstBody.contains("\"draft_id\""))

        viewModel.setEditorContent("草稿正文第二版")
        viewModel.saveDraft()
        awaitCondition {
            requests.count { it.method == "PUT" && it.path.orEmpty() == "/api/community/drafts" } == 2
        }
        awaitCondition { !viewModel.state.value.editorSaving }
        awaitCondition {
            requests.count { it.method == "GET" && it.path.orEmpty().startsWith("/api/community/drafts") } >= 2
        }
        settle()
        val secondBody = requests.last {
            it.method == "PUT" && it.path.orEmpty() == "/api/community/drafts"
        }.body.readUtf8()
        assertTrue(secondBody.contains("\"draft_id\":\"d-new\""))
        assertTrue(secondBody.contains("草稿正文第二版"))
    }

    @Test
    fun `drafts page lists drafts and delete removes item`() = runBlocking {
        connected()
        viewModel.openDrafts()
        awaitCondition { viewModel.state.value.draftsOpen }
        awaitCondition { !viewModel.state.value.draftsLoading && viewModel.state.value.drafts.isNotEmpty() }
        assertEquals(2, viewModel.state.value.drafts.size)

        viewModel.deleteDraft("d1")
        awaitCondition { viewModel.state.value.draftBusyId == null && viewModel.state.value.drafts.size == 1 }
        val delete = requests.first { it.method == "DELETE" && it.path.orEmpty().startsWith("/api/community/drafts/d1") }
        val body = delete.body.readUtf8()
        assertTrue(body.contains("\"account_id\":\"a1\""))
        assertEquals("草稿已删除", viewModel.state.value.notice)
    }

    @Test
    fun `delete draft failure keeps item and shows error`() = runBlocking {
        draftsDeleteFails = true
        connected()
        viewModel.openDrafts()
        awaitCondition { !viewModel.state.value.draftsLoading && viewModel.state.value.drafts.isNotEmpty() }
        viewModel.deleteDraft("d1")
        awaitCondition { viewModel.state.value.draftBusyId == null && viewModel.state.value.draftsError != null }
        assertEquals(2, viewModel.state.value.drafts.size)
        assertTrue(viewModel.state.value.draftsError!!.contains("过期"))
    }

    @Test
    fun `publish draft posts body and removes item`() = runBlocking {
        connected()
        viewModel.openDrafts()
        awaitCondition { !viewModel.state.value.draftsLoading && viewModel.state.value.drafts.isNotEmpty() }
        viewModel.publishDraft("d1")
        awaitCondition { viewModel.state.value.draftBusyId == null && viewModel.state.value.drafts.size == 1 }
        awaitCondition { !viewModel.state.value.loading && !viewModel.state.value.connectionLoading }
        settle()

        val post = requests.first { it.method == "POST" && it.path.orEmpty() == "/api/community/posts" }
        val body = post.body.readUtf8()
        assertTrue(body.contains("\"draft_id\":\"d1\""))
        assertTrue(body.contains("\"title\":\"草稿一标题\""))
        assertTrue(body.contains("\"content\":\"草稿一正文\""))
        assertTrue(body.contains("\"article_type\":\"question\""))
        assertEquals("已发布", viewModel.state.value.notice)
    }

    @Test
    fun `drafts page requires account and opens account page`() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                MockResponse().setBody(DISCONNECTED)
        }
        viewModel.ensureLoaded()
        awaitCondition { viewModel.state.value.connection != null }
        viewModel.openDrafts()
        awaitCondition { viewModel.state.value.accountOpen && !viewModel.state.value.connectionLoading }
        settle()
        assertTrue(viewModel.state.value.draftsOpen)
        assertFalse(viewModel.state.value.draftsLoading)
        assertTrue(requests.none { it.path.orEmpty().startsWith("/api/community/drafts") })
    }

    private companion object {
        const val CONNECTED =
            """{"status":"connected","configured":true,"connected":true,"password_login_supported":true,"messages_available":true,"sync_enabled":true,"saved_account":"alice","password_saved":true,"account":{"id":"a1","display_name":"Alice"},"last_error":null}"""
        const val DISCONNECTED =
            """{"status":"disconnected","configured":true,"connected":false,"password_login_supported":true,"messages_available":true,"sync_enabled":false,"saved_account":"","password_saved":false,"account":null,"last_error":null}"""
        const val DRAFTS =
            """{"items":[{"id":"d1","title":"草稿一标题","content":"草稿一正文","summary":"摘要一","type":"question","updated_at":"12-20 18:30"},{"id":"d2","title":"草稿二标题","content":"草稿二正文","summary":"摘要二","type":"article","updated_at":"12-18 09:12"}],"total":2,"page":1}"""
    }
}