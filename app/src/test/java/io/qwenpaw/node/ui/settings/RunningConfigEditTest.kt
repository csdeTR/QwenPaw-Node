package io.qwenpaw.node.ui.settings
import io.qwenpaw.node.TestTexts
import org.junit.Before

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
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
    fun `context capacity fields round trip without dropping siblings`() {
        val raw = obj(
            """{"light_context_config":{
                 "token_count_estimate_divisor":4.0,
                 "context_compact_config":{"enabled":true,"compact_threshold_ratio":0.8,
                   "reserve_threshold_ratio":0.1,"future":1},
                 "tool_result_pruning_config":{"enabled":true,"pruning_old_msg_max_bytes":3000},
                 "scroll_config":{"history_retention_days":30},
                 "decision_compact_config":{"enabled":false,"drop_threshold":0.1,
                   "preserve_recent_messages":6,"preview_chars":300,"total_timeout_seconds":30.0},
                 "visual_compact_config":{"enabled":false,"effort":"low"}}}""",
        )
        val form = RunningConfigEdit.fromJson(raw)
        assertEquals(true, form.compactEnabled)
        assertEquals("0.8", form.compactThresholdRatio)
        assertEquals("0.1", form.reserveThresholdRatio)
        assertEquals("4.0", form.tokenEstimateDivisor)
        assertEquals("30", form.historyRetentionDays)
        assertEquals("3000", form.pruningOldMaxBytes)
        assertEquals(false, form.decisionCompactEnabled)
        assertEquals("6", form.decisionPreserveRecent)
        assertEquals("300", form.decisionPreviewChars)
        assertEquals("30.0", form.decisionTimeout)
        assertEquals("low", form.visualEffort)

        val out = RunningConfigEdit.apply(
            raw,
            form.copy(
                reserveThresholdRatio = "0.2",
                visualEffort = "high",
                decisionCompactEnabled = true,
            ),
        )
        val ctx = out["light_context_config"]!!.jsonObject
        assertEquals(
            "0.2",
            ctx["context_compact_config"]!!.jsonObject["reserve_threshold_ratio"]!!.jsonPrimitive.content,
        )
        assertEquals("1", ctx["context_compact_config"]!!.jsonObject["future"]!!.jsonPrimitive.content)
        assertEquals("high", ctx["visual_compact_config"]!!.jsonObject["effort"]!!.jsonPrimitive.content)
        assertEquals("true", ctx["decision_compact_config"]!!.jsonObject["enabled"]!!.jsonPrimitive.content)
        assertEquals("3000", ctx["tool_result_pruning_config"]!!.jsonObject["pruning_old_msg_max_bytes"]!!.jsonPrimitive.content)
    }

    @Test
    fun `retry preview caps at max retries and backoff ceiling`() {
        assertEquals(listOf(1.0, 2.0, 4.0), RunningConfigEdit.retryWaitPreview("3", "1", "10"))
        assertEquals(listOf(1.0, 2.0, 2.0), RunningConfigEdit.retryWaitPreview("3", "1", "2"))
        assertEquals(emptyList<Double>(), RunningConfigEdit.retryWaitPreview("", "1", "10"))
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

    @Test
    fun `memory model object is read and untouched when unchanged`() {
        val raw = obj(
            """{"reme_light_memory_config":{"memory_model":{"provider_id":"p1","model":"m1"},"keep":1}}""",
        )
        val form = RunningConfigEdit.fromJson(raw)
        assertEquals(MemoryModelForm.Set("p1", "m1"), form.memory.memoryModel)
        val out = RunningConfigEdit.apply(raw, form)
        assertEquals(
            raw["reme_light_memory_config"],
            out["reme_light_memory_config"],
        )
        assertEquals("1", out["reme_light_memory_config"]!!.jsonObject["keep"]!!.jsonPrimitive.content)
    }

    @Test
    fun `memory model bare string is read with empty provider`() {
        val raw = obj("""{"reme_light_memory_config":{"memory_model":"m-only"}}""")
        val form = RunningConfigEdit.fromJson(raw)
        assertEquals(MemoryModelForm.Set("", "m-only"), form.memory.memoryModel)
    }

    @Test
    fun `memory model can be set and cleared`() {
        val raw = obj("""{"reme_light_memory_config":{"keep":1}}""")
        val form = RunningConfigEdit.fromJson(raw)
        val setOut = RunningConfigEdit.apply(
            raw,
            form.copy(memory = form.memory.copy(memoryModel = MemoryModelForm.Set("p2", "m2"))),
        )
        val setObj = setOut["reme_light_memory_config"]!!.jsonObject["memory_model"]!!.jsonObject
        assertEquals("p2", setObj["provider_id"]!!.jsonPrimitive.content)
        assertEquals("m2", setObj["model"]!!.jsonPrimitive.content)
        assertEquals("1", setOut["reme_light_memory_config"]!!.jsonObject["keep"]!!.jsonPrimitive.content)

        val clearOut = RunningConfigEdit.apply(
            raw,
            form.copy(memory = form.memory.copy(memoryModel = MemoryModelForm.Clear)),
        )
        assertTrue(clearOut["reme_light_memory_config"]!!.jsonObject["memory_model"] is JsonNull)
    }

    @Test
    fun `reads and writes loop protection toggles without losing loop siblings`() {
        val raw = obj(
            """{"loop":{"iteration":{"enabled":true,"max_iterations":100},
               "doom_loop":{"enabled":true,"window_size":3,"stages":[{"after":3}]},
               "rubric":{"enabled":false,"prompt":"x"}}}""",
        )
        val form = RunningConfigEdit.fromJson(raw)
        assertEquals(true, form.iterationGuard)
        assertEquals(true, form.doomLoopGuard)
        assertEquals(false, form.rubricGuard)
        val out = RunningConfigEdit.apply(
            raw,
            form.copy(iterationGuard = false, doomLoopGuard = false, rubricGuard = true),
        )
        val loop = out["loop"]?.jsonObject
        assertEquals("false", loop?.get("iteration")?.jsonObject?.get("enabled")?.jsonPrimitive?.content)
        assertEquals(
            "100",
            loop?.get("iteration")?.jsonObject?.get("max_iterations")?.jsonPrimitive?.content,
        )
        assertEquals("false", loop?.get("doom_loop")?.jsonObject?.get("enabled")?.jsonPrimitive?.content)
        assertNotNull(loop?.get("doom_loop")?.jsonObject?.get("stages"))
        assertEquals("true", loop?.get("rubric")?.jsonObject?.get("enabled")?.jsonPrimitive?.content)
        assertEquals("x", loop?.get("rubric")?.jsonObject?.get("prompt")?.jsonPrimitive?.content)
    }
    @Test
    fun `baseline invalid embedding is ignored until related field changes`() {
        val form = RunningConfigForm(
            memory = MemoryConfigForm(
                embeddingBackend = "openai",
                embeddingModel = "",
                embeddingDimensions = "1024",
            ),
        )
        assertNotNull(RunningConfigEdit.validate(form))
        assertNull(RunningConfigEdit.validate(form, form))
        val moved = form.copy(maxIters = "120")
        assertNull(RunningConfigEdit.validate(moved, form))
        val changedBackend = form.copy(
            memory = form.memory.copy(embeddingBackend = "ollama"),
        )
        assertNotNull(RunningConfigEdit.validate(changedBackend, form))
        val fixedModel = form.copy(
            memory = form.memory.copy(embeddingModel = "text-embedding-3-small"),
        )
        assertNull(RunningConfigEdit.validate(fixedModel, form))
    }

    @Test
    fun `apply with baseline does not materialize untouched defaults`() {
        val raw = obj(
            """{"max_iters":80,
               "reme_light_memory_config":{"embedding_model_config":{"backend":"openai"}}}""",
        )
        val baseline = RunningConfigEdit.fromJson(raw)
        val out = RunningConfigEdit.apply(raw, baseline.copy(maxIters = "90"), baseline)
        assertEquals("90", out["max_iters"]?.jsonPrimitive?.content)
        assertNull(out["auto_title_config"])
        assertNull(out["llm_retry_enabled"])
        assertNull(out["approval_level"])
        val memory = out["reme_light_memory_config"]?.jsonObject
        assertEquals(
            "openai",
            memory?.get("embedding_model_config")?.jsonObject?.get("backend")?.jsonPrimitive?.content,
        )
    }

}
