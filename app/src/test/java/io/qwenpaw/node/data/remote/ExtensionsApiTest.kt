package io.qwenpaw.node.data.remote

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** 扩展页新增端点的报文形状。 */
class ExtensionsApiTest {

    private lateinit var server: MockWebServer
    private val api = QwenPawApi()
    private lateinit var conn: Connection

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        conn = Connection(server.url("/").toString().trimEnd('/'), "tk")
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `plugin market search sends all filters`() {
        server.enqueue(MockResponse().setBody("""{"success":true,"data":{"total":0,"plugins":[]}}"""))
        api.pluginMarketSearch(
            conn,
            "notes",
            pageNumber = 2,
            pageSize = 10,
            category = "app",
            sortBy = "downloads",
            isFeatured = true,
            isTrending = true,
        )
        val request = server.takeRequest()
        assertEquals("/api/plugins/market/search", request.requestUrl!!.encodedPath)
        assertEquals("2", request.requestUrl!!.queryParameter("page_number"))
        assertEquals("10", request.requestUrl!!.queryParameter("page_size"))
        assertEquals("notes", request.requestUrl!!.queryParameter("search"))
        assertEquals("app", request.requestUrl!!.queryParameter("category"))
        assertEquals("downloads", request.requestUrl!!.queryParameter("sort_by"))
        assertEquals("true", request.requestUrl!!.queryParameter("is_featured"))
        assertEquals("true", request.requestUrl!!.queryParameter("is_trending"))
    }

    @Test
    fun `pawapps parse localized descriptions and installation origin`() {
        server.enqueue(
            MockResponse().setBody(
                """{"apps":[{"id":"agent-kanban","name":"Agent Kanban","version":"0.1.2",
                   "description":"A kanban board.","description_i18n":{"zh-CN":"看板","en-US":"Kanban"},
                   "installation_origin":{"provider":"agentscope-platform",
                     "resource_id":"@zhijianma/agent-kanban","resource_type":"app",
                     "installed_version":"0.1.2","source_url":"/plugins/@zhijianma/agent-kanban"}}],"total":1}""",
            ),
        )
        val apps = api.pawApps(conn).apps
        assertEquals(1, apps.size)
        assertEquals("看板", apps[0].descriptionI18n?.get("zh-CN"))
        assertEquals("@zhijianma/agent-kanban", apps[0].installationOrigin?.resourceId)
        assertEquals("/api/pawapps", server.takeRequest().requestUrl!!.encodedPath)
    }

    @Test
    fun `pawapp iframe parses nullable url`() {
        server.enqueue(MockResponse().setBody("""{"app_id":"a","iframe_url":null,"error":"no"}"""))
        val result = api.pawAppIframe(conn, "a b")
        assertNull(result.iframeUrl)
        assertEquals("no", result.error)
        assertEquals("/api/pawapps/a%20b/iframe", server.takeRequest().requestUrl!!.encodedPath)
    }

    @Test
    fun `pawapp uninstall sends interrupt query`() {
        server.enqueue(MockResponse().setResponseCode(200))
        api.uninstallPawApp(conn, "a", interruptTasks = true)
        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/api/pawapps/a", request.requestUrl!!.encodedPath)
        assertEquals("true", request.requestUrl!!.queryParameter("interrupt_tasks"))
    }

    @Test
    fun `pool import sends provider version and target`() {
        server.enqueue(MockResponse().setBody("{}"))
        api.importPoolSkill(conn, "https://x/s.zip", "qwenpaw", "1.2.0", "notes")
        val request = server.takeRequest()
        assertEquals("/api/skills/pool/import", request.requestUrl!!.encodedPath)
        val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
        assertEquals("https://x/s.zip", body["bundle_url"]!!.jsonPrimitive.content)
        assertEquals("qwenpaw", body["provider_key"]!!.jsonPrimitive.content)
        assertEquals("1.2.0", body["version"]!!.jsonPrimitive.content)
        assertEquals("notes", body["target_name"]!!.jsonPrimitive.content)
    }
}
