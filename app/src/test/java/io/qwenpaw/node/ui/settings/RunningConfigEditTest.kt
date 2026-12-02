package io.qwenpaw.node.ui.settings
import io.qwenpaw.node.TestTexts
import org.junit.Before

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 运行配置的局部修改。
 *
 * 服务端要求整份回写，客户端只认其中几项；这里守的是「其余字段一个都不能丢」，
 * 以及数字输入的校验在提交前就把明显错误拦住。
 */
class RunningConfigEditTest {

    @Before
    fun setUp() {
        TestTexts.install()
    }

    private val json = Json { ignoreUnknownKeys = true }

    private fun obj(text: String) = json.parseToJsonElement(text).jsonObject

    @Test
    fun `reads editable fields including nested ratio`() {
        val raw = obj(
            """{"max_iters":80,"max_input_length":64000,"history_max_length":30,
               "shell_command_timeout":120.5,"llm_retry_enabled":false,"llm_max_retries":5,
               "approval_level":"SMART",
               "light_context_config":{"context_compact_config":{"compact_threshold_ratio":0.65}}}""",
        )
        val form = RunningConfigEdit.fromJson(raw)
        assertEquals("80", form.maxIters)
        assertEquals("64000", form.maxInputLength)
        assertEquals("30", form.historyMaxLength)
        assertEquals("120.5", form.shellCommandTimeout)
        assertEquals(false, form.llmRetryEnabled)
        assertEquals("5", form.llmMaxRetries)
        assertEquals("SMART", form.approvalLevel)
        assertEquals("0.65", form.compactThresholdRatio)
    }

    @Test
    fun `apply keeps unknown and nested fields`() {
        val raw = obj(
            """{"max_iters":80,"future":{"a":1},
               "light_context_config":{"context_compact_config":{"compact_threshold_ratio":0.65,"x":2},
                 "other":{"y":3}},
               "memory_backend_configs":{"remelight":{"api_key":"***"}}}""",
        )
        val form = RunningConfigEdit.fromJson(raw).copy(
            maxIters = "120",
            approvalLevel = "OFF",
            compactThresholdRatio = "0.5",
        )
        val out = RunningConfigEdit.apply(raw, form)
        assertEquals("120", out["max_iters"]?.jsonPrimitive?.content)
        assertEquals("OFF", out["approval_level"]?.jsonPrimitive?.content)
        assertNotNull(out["future"])
        assertNotNull(out["memory_backend_configs"])
        val light = out["light_context_config"]?.jsonObject
        assertEquals("3", light?.get("other")?.jsonObject?.get("y")?.jsonPrimitive?.content)
        val compact = light?.get("context_compact_config")?.jsonObject
        assertEquals("2", compact?.get("x")?.jsonPrimitive?.content)
        assertEquals("0.5", compact?.get("compact_threshold_ratio")?.jsonPrimitive?.content)
    }

    @Test
    fun `blank numeric does not overwrite existing value`() {
        val raw = obj("""{"max_iters":80,"shell_command_timeout":30}""")
        val form = RunningConfigEdit.fromJson(raw).copy(
            maxIters = "",
            shellCommandTimeout = "",
        )
        val out = RunningConfigEdit.apply(raw, form)
        assertEquals("80", out["max_iters"]?.jsonPrimitive?.content)
        assertEquals("30", out["shell_command_timeout"]?.jsonPrimitive?.content)
    }

    @Test
    fun `validate rejects out of range values`() {
        val base = RunningConfigForm()
        assertNotNull(RunningConfigEdit.validate(base.copy(maxIters = "0")))
        assertNotNull(RunningConfigEdit.validate(base.copy(maxIters = "abc")))
        assertNotNull(RunningConfigEdit.validate(base.copy(shellCommandTimeout = "0")))
        assertNotNull(RunningConfigEdit.validate(base.copy(compactThresholdRatio = "1.2")))
        assertNotNull(RunningConfigEdit.validate(base.copy(approvalLevel = "NOPE")))
        assertNull(RunningConfigEdit.validate(base.copy(maxIters = "5", compactThresholdRatio = "1")))
    }

    @Test
    fun `apply writes booleans and integers`() {
        val raw = obj("""{"llm_retry_enabled":true,"llm_max_retries":3}""")
        val out = RunningConfigEdit.apply(
            raw,
            RunningConfigEdit.fromJson(raw).copy(llmRetryEnabled = false, llmMaxRetries = "0"),
        )
        assertEquals("false", out["llm_retry_enabled"]?.jsonPrimitive?.content)
        assertEquals("0", out["llm_max_retries"]?.jsonPrimitive?.content)
        assertTrue(out.containsKey("llm_retry_enabled"))
    }

    @Test
    fun `reads and writes runtime tab fields`() {
        val raw = obj(
            """{"shell_command_executable":"/bin/sh","memory_manager_backend":"remelight",
               "auto_title_config":{"enabled":false,"x":1},
               "llm_backoff_base":1.5,"llm_backoff_cap":20,"llm_max_concurrent":8,
               "llm_max_qpm":30,"llm_rate_limit_pause":15,"llm_rate_limit_jitter":2,
               "llm_acquire_timeout":60}""",
        )
        val form = RunningConfigEdit.fromJson(raw)
        assertEquals("/bin/sh", form.shellCommandExecutable)
        assertEquals("remelight", form.memoryManagerBackend)
        assertEquals(false, form.autoTitleEnabled)
        assertEquals("1.5", form.llmBackoffBase)
        assertEquals("8", form.llmMaxConcurrent)
        assertEquals("30", form.llmMaxQpm)

        val out = RunningConfigEdit.apply(
            raw,
            form.copy(
                shellCommandExecutable = "/bin/zsh",
                memoryManagerBackend = "custom",
                autoTitleEnabled = true,
                llmBackoffCap = "5",
                llmMaxConcurrent = "4",
            ),
        )
        assertEquals("/bin/zsh", out["shell_command_executable"]?.jsonPrimitive?.content)
        assertEquals("custom", out["memory_manager_backend"]?.jsonPrimitive?.content)
        assertEquals(
            "true",
            out["auto_title_config"]?.jsonObject?.get("enabled")?.jsonPrimitive?.content,
        )
        // 嵌套对象里的其它键不能丢
        assertEquals("1", out["auto_title_config"]?.jsonObject?.get("x")?.jsonPrimitive?.content)
        // 退避参数是浮点字段，整数值也会写成 5.0；服务端按 float 接收。
        assertEquals("5.0", out["llm_backoff_cap"]?.jsonPrimitive?.content)
        assertEquals("4", out["llm_max_concurrent"]?.jsonPrimitive?.content)
    }

    @Test
    fun `reads and writes memory config without touching unknown keys`() {
        val raw = obj(
            """{"reme_light_memory_config":{
               "auto_memory_interval":5,"auto_memory_include_images":false,
               "auto_memory_search_config":{"enabled":true,"max_results":4,"x":1},
               "daily_paper_cron":"0 9 * * *","auto_fin_window_hours":24.0,
               "reranker_config":{"enabled":false,"base_url":"https://r.example/v1","timeout":10},
               "embedding_model_config":{"backend":"openai","model_name":"text-embedding-3-small",
                 "dimensions":1024,"enable_cache":true,"keep":"yes"}}}""",
        )
        val form = RunningConfigEdit.fromJson(raw)
        assertEquals("5", form.memory.autoMemoryInterval)
        assertEquals(false, form.memory.autoMemoryIncludeImages)
        assertEquals(true, form.memory.autoRecallEnabled)
        assertEquals("4", form.memory.autoRecallMaxResults)
        assertEquals(false, form.memory.rerankerEnabled)
        assertEquals("24.0", form.memory.autoFinWindowHours)
        assertEquals("1024", form.memory.embeddingDimensions)
        assertNull(form.memory.autoMemoryTags)

        val out = RunningConfigEdit.apply(
            raw,
            form.copy(
                memory = form.memory.copy(
                    autoMemoryInterval = "0",
                    autoMemoryIncludeImages = true,
                    autoRecallMaxResults = "6",
                    rerankerEnabled = true,
                    rerankerModel = "bge-reranker",
                    embeddingBackend = "ollama",
                    embeddingModel = "bge-m3",
                ),
            ),
        )
        val mem = out["reme_light_memory_config"]?.jsonObject
        assertEquals("0", mem?.get("auto_memory_interval")?.jsonPrimitive?.content)
        assertEquals("true", mem?.get("auto_memory_include_images")?.jsonPrimitive?.content)
        // 未在界面上出现的布尔项不凭空写入
        assertTrue(mem?.containsKey("auto_memory_generate_tags") == false)
        val search = mem?.get("auto_memory_search_config")?.jsonObject
        assertEquals("6", search?.get("max_results")?.jsonPrimitive?.content)
        assertEquals("1", search?.get("x")?.jsonPrimitive?.content)
        val reranker = mem?.get("reranker_config")?.jsonObject
        assertEquals("bge-reranker", reranker?.get("model_name")?.jsonPrimitive?.content)
        assertEquals("https://r.example/v1", reranker?.get("base_url")?.jsonPrimitive?.content)
        val embedding = mem?.get("embedding_model_config")?.jsonObject
        assertEquals("ollama", embedding?.get("backend")?.jsonPrimitive?.content)
        assertEquals("bge-m3", embedding?.get("model_name")?.jsonPrimitive?.content)
        assertEquals("yes", embedding?.get("keep")?.jsonPrimitive?.content)
        assertEquals("1024", embedding?.get("dimensions")?.jsonPrimitive?.content)
    }

    @Test
    fun `validate checks memory fields`() {
        val enabled = MemoryConfigForm(
            rerankerEnabled = true,
            rerankerBaseUrl = "https://r.example/v1",
            rerankerModel = "bge-reranker",
        )
        assertNotNull(
            RunningConfigEdit.validate(
                RunningConfigForm(memory = enabled.copy(rerankerBaseUrl = "")),
            ),
        )
        assertNull(RunningConfigEdit.validate(RunningConfigForm(memory = enabled)))
        assertNotNull(
            RunningConfigEdit.validate(
                RunningConfigForm(memory = MemoryConfigForm(autoMemoryInterval = "-1")),
            ),
        )
        assertNotNull(
            RunningConfigEdit.validate(
                RunningConfigForm(memory = MemoryConfigForm(embeddingBackend = "openai")),
            ),
        )
        assertNull(
            RunningConfigEdit.validate(
                RunningConfigForm(
                    memory = MemoryConfigForm(
                        autoMemoryInterval = "0",
                        embeddingBackend = "openai",
                        embeddingModel = "text-embedding-3-small",
                    ),
                ),
            ),
        )
    }

    @Test
    fun `validate enforces retry and rate bounds`() {
        val base = RunningConfigForm()
        assertNotNull(RunningConfigEdit.validate(base.copy(llmBackoffBase = "2", llmBackoffCap = "1")))
        assertNotNull(RunningConfigEdit.validate(base.copy(llmBackoffBase = "0.05")))
        assertNotNull(RunningConfigEdit.validate(base.copy(llmMaxConcurrent = "0")))
        assertNotNull(RunningConfigEdit.validate(base.copy(llmAcquireTimeout = "5")))
        assertNull(RunningConfigEdit.validate(base.copy(llmMaxQpm = "0", llmRateLimitJitter = "0")))
        assertNull(RunningConfigEdit.validate(base.copy(llmBackoffBase = "1", llmBackoffCap = "10")))
    }
}
