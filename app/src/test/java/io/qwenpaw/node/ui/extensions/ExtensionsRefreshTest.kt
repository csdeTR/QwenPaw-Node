package io.qwenpaw.node.ui.extensions

import io.qwenpaw.node.MainDispatcherRule
import io.qwenpaw.node.awaitCondition
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.ui.apps.AppCenterViewModel
import io.qwenpaw.node.ui.market.MarketViewModel
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * 扩展页三个页签的下拉刷新。
 *
 * 刷新必须绕过「已加载就不再请求」的守卫；否则下拉之后指示器转一圈，
 * 数据还是旧的那一份，用户会以为刷新失败。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ExtensionsRefreshTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var server: MockWebServer
    private val requests = CopyOnWriteArrayList<RecordedRequest>()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                val path = request.path.orEmpty().substringBefore('?')
                return when {
                    path == "/api/pawapps" -> MockResponse().setBody("""{"apps":[]}""")
                    path == "/api/plugins" -> MockResponse().setBody("""{"plugins":[]}""")
                    path == "/api/plugins/catalog" -> MockResponse().setBody("""{"entries":[]}""")
                    path == "/api/market/providers" -> MockResponse().setBody("""[]""")
                    path == "/api/market/categories" -> MockResponse().setBody("""[]""")
                    path == "/api/plugins/market/search" -> MockResponse().setBody(
                        """{"items":[],"total":0,"page_number":1,"page_size":20}""",
                    )
                    else -> MockResponse().setBody("""{}""")
                }
            }
        }
        server.start()
    }

    @After
    fun tearDown() {
        mainDispatcherRule.onReset { server.shutdown() }
    }

    private fun connection() = Connection("http://${server.hostName}:${server.port}", "tk")

    private fun count(path: String) = requests.count {
        it.path.orEmpty().substringBefore('?') == path
    }

    @Test
    fun `app center refresh re-requests the active sub tab`() {
        val viewModel = AppCenterViewModel(api = QwenPawApi(), connection = { connection() })
        try {
            viewModel.refresh(force = true)
            awaitCondition(message = "apps not loaded") { viewModel.state.value.loaded }
            val first = count("/api/pawapps")

            viewModel.refreshCurrent()

            awaitCondition(message = "apps not re-requested") { count("/api/pawapps") > first }
        } finally {
            viewModel.close()
        }
    }

    @Test
    fun `plugin refresh resets the market meta so providers are re-requested`() {
        val viewModel = MarketViewModel(api = QwenPawApi(), connection = { connection() })
        try {
            viewModel.ensureLoaded()
            awaitCondition(message = "meta not loaded") { viewModel.state.value.metaLoaded }
            val first = count("/api/market/providers")

            viewModel.refreshPlugins()

            awaitCondition(message = "providers not re-requested") { count("/api/market/providers") > first }
        } finally {
            viewModel.close()
        }
    }

    @Test
    fun `skill refresh re-runs the search only when it has run before`() {
        val viewModel = MarketViewModel(api = QwenPawApi(), connection = { connection() })
        try {
            viewModel.ensureLoaded()
            awaitCondition(message = "meta not loaded") { viewModel.state.value.metaLoaded }

            viewModel.refreshSkills()
            awaitCondition(message = "providers not re-requested") { count("/api/market/providers") >= 2 }
            assertTrue(count("/api/market/search") == 0)
        } finally {
            viewModel.close()
        }
    }
}
