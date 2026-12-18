package io.qwenpaw.node.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private val previewForm = RunningConfigForm(
    maxInputLength = "128000",
    shellCommandTimeout = "30",
    shellCommandExecutable = "/bin/bash",
    memoryManagerBackend = "reme_light",
    compactEnabled = true,
    dialogPath = "dialog",
    compactThresholdRatio = "0.5",
    reserveThresholdRatio = "0.15",
    tokenEstimateDivisor = "4",
    pruningEnabled = true,
    pruningOldMaxBytes = "2048",
    historyRetentionDays = "30",
    decisionCompactEnabled = true,
    decisionDropThreshold = "0.3",
    decisionPreserveRecent = "6",
    decisionPreviewChars = "80",
    decisionTimeout = "30",
    visualCompactEnabled = true,
    visualEffort = "medium",
    iterationGuard = true,
    doomLoopGuard = true,
    rubricGuard = true,
    memory = MemoryConfigForm(
        autoMemoryInterval = "5",
        autoMemoryIncludeImages = true,
        autoMemoryInboxPush = true,
        autoMemoryTags = false,
        memorySearchEnabled = true,
        autoRecallEnabled = true,
        autoRecallMaxResults = "5",
        rerankerEnabled = false,
        embeddingBackend = "openai",
        embeddingModel = "text-embedding-3-small",
        embeddingDimensions = "1536",
        embeddingUseDimensions = true,
    ),
)

private val previewState = RunningConfigUiState(
    raw = JsonObject(emptyMap()),
    form = previewForm,
    loaded = true,
    memoryBackends = listOf(MemoryBackendOption("reme_light", "ReMe Light")),
    language = "zh",
    timezone = "Asia/Shanghai",
    projectDir = "/workspace/qwenpaw",
)

private val previewModelRows = listOf(
    "主模型" to "qwen3-max",
    "思考强度" to "中",
    "子智能体模型" to "qwen3-coder",
    "决策模型" to "qwen3-turbo",
    "备用模型" to "qwen3-max",
)

private val previewMemoryStatus = buildJsonObject {
    put(
        "runtime",
        buildJsonObject {
            put(
                "worker",
                buildJsonObject {
                    put("status", "idle")
                    put("queue_pending", 0)
                    put("tasks_running", 0)
                },
            )
        },
    )
    put("components_total", "12")
}

@Composable
private fun PreviewRunning(initialTab: String, dark: Boolean = false) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
        RunningConfigScreen(
            state = previewState,
            onBack = {},
            onEnsureLoaded = {},
            onSave = { _, _ -> },
            onDismissNotice = {},
            modelRows = previewModelRows,
            fallbackEnabled = true,
            initialTab = initialTab,
            memoryStatus = previewMemoryStatus,
        )
    }
}

@PreviewTest
@Preview(name = "Runconfig workspace 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunningConfigWorkspacePreview() {
    PreviewRunning("workspace")
}

@PreviewTest
@Preview(name = "Runconfig execution 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunningConfigExecutionPreview() {
    PreviewRunning("execution")
}

@PreviewTest
@Preview(name = "Runconfig failure 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunningConfigFailurePreview() {
    PreviewRunning("failure")
}

@PreviewTest
@Preview(name = "Runconfig context 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunningConfigContextPreview() {
    PreviewRunning("context")
}

@PreviewTest
@Preview(name = "Runconfig memory 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunningConfigMemoryPreview() {
    PreviewRunning("memory")
}

@PreviewTest
@Preview(name = "Runconfig workspace dark 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunningConfigWorkspaceDarkPreview() {
    PreviewRunning("workspace", dark = true)
}

@PreviewTest
@Preview(name = "Runconfig execution dark 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunningConfigExecutionDarkPreview() {
    PreviewRunning("execution", dark = true)
}

@PreviewTest
@Preview(name = "Runconfig memory dark 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun RunningConfigMemoryDarkPreview() {
    PreviewRunning("memory", dark = true)
}
