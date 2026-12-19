package io.qwenpaw.node.ui.settings

import io.qwenpaw.node.TestTexts
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Collections
import io.qwenpaw.node.MainDispatcherRule
import org.junit.Rule

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SecurityScannerTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Before
    fun setUp() {
        TestTexts.install()
    }

    @Test
    fun `blocked history parses findings and content hash`() {
        val history = Json.parseToJsonElement(
            """
            [{"skill_name":"make-skill","blocked_at":"2026-11-01T01:11:18Z",
              "max_severity":"CRITICAL",
              "findings":[{"severity":"CRITICAL","title":"执行任意代码",
                "description":"运行时拼接并执行命令",
                "file_path":"scripts/validate_skill.py","line_number":432,
                "rule_id":"COMMAND_INJECTION_EVAL"}],
              "content_hash":"be8d0a13e4ddce845694e4389888666aeaf84629",
              "action":"warned"}]
            """.trimIndent(),
        ).jsonArray
        val records = parseScanRecords(history)
        assertEquals(1, records.size)
        val record = records.single()
        assertEquals(0, record.index)
        assertEquals("make-skill", record.skillName)
        assertEquals("warned", record.action)
        assertEquals("be8d0a13e4ddce845694e4389888666aeaf84629", record.contentHash)
        assertEquals(1, record.findings.size)
        val finding = record.findings.single()
        assertEquals("CRITICAL", finding.severity)
        assertEquals("scripts/validate_skill.py", finding.filePath)
        assertEquals(432, finding.lineNumber)
        assertEquals("COMMAND_INJECTION_EVAL", finding.ruleId)
    }

    @Test
    fun `whitelist parses skill name hash and time`() {
        val scanner = Json.parseToJsonElement(
            """
            {"mode":"warn","timeout":30,"whitelist":[
              {"skill_name":"trusted","content_hash":"abc123","added_at":"2026-11-03T08:00:00Z"}]}
            """.trimIndent(),
        ).jsonObject
        val entries = parseWhitelist(scanner)
        assertEquals(1, entries.size)
        assertEquals("trusted", entries.single().skillName)
        assertEquals("abc123", entries.single().contentHash)
        assertEquals("2026-11-03T08:00:00Z", entries.single().addedAt)
    }

    @Test
    fun `add whitelist sends hash deletes alert and refreshes`() = runBlocking {
        val requests = Collections.synchronizedList(mutableListOf<RecordedRequest>())
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                val path = request.path.orEmpty()
                return when {
                    path == "/api/config/security/skill-scanner/whitelist" &&
                        request.method == "POST" ->
                        MockResponse().setBody("""{"whitelisted":true,"skill_name":"make-skill"}""")
                    path == "/api/config/security/skill-scanner/blocked-history/0" &&
                        request.method == "DELETE" ->
                        MockResponse().setBody("""{"removed":true}""")
                    path == "/api/config/security/skill-scanner" ->
                        MockResponse().setBody(
                            """{"mode":"warn","timeout":30,"whitelist":[
                                {"skill_name":"make-skill","content_hash":"abc","added_at":"2026-11-03T08:00:00Z"}]}""",
                        )
                    path == "/api/config/security/skill-scanner/blocked-history" ->
                        MockResponse().setBody("[]")
                    else -> MockResponse().setBody("{}")
                }
            }
        }
        server.start()
        var viewModel: SettingsConfigViewModel? = null
        try {
            val conn = Connection(server.url("/").toString().trimEnd('/'), null, "agent-1")
            val vm = SettingsConfigViewModel(QwenPawApi(), { conn })
            viewModel = vm
            val viewModel = vm
            viewModel.addSkillWhitelist(
                SkillScanRecord(
                    index = 0,
                    skillName = "make-skill",
                    action = "warned",
                    blockedAt = "2026-11-01T01:11:18Z",
                    maxSeverity = "CRITICAL",
                    contentHash = "abc",
                ),
            )

            val finished = withTimeoutOrNull(5_000) {
                while (viewModel.security.value.notice == null) delay(20)
                true
            }
            assertEquals(true, finished)

            val post = requests.firstOrNull { it.method == "POST" }
            assertTrue("应提交白名单", post != null)
            assertTrue(post!!.body.readUtf8().contains("\"content_hash\":\"abc\""))
            assertTrue(
                "应删除对应告警",
                requests.any { it.method == "DELETE" && it.path == "/api/config/security/skill-scanner/blocked-history/0" },
            )
            assertEquals(1, viewModel.security.value.whitelistEntries.size)
            assertTrue(viewModel.security.value.scanRecords.isEmpty())
            assertFalse(viewModel.security.value.saving)
        } finally {
            viewModel?.close()
            mainDispatcherRule.onReset { server.shutdown() }
        }
    }
}
