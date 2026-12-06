package io.qwenpaw.node.ui.console

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.preview.fixtures.PreviewFixtures
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.settings.CronUiState
import io.qwenpaw.node.ui.settings.EnvsUiState
import io.qwenpaw.node.ui.settings.HeartbeatUiState
import io.qwenpaw.node.ui.settings.OffloadUiState
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@Composable
private fun PreviewShell(content: @Composable () -> Unit) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT) { content() }
}

@PreviewTest
@Preview(name = "Console tools 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ConsoleToolsPreview() {
    PreviewShell {
        ToolsScreen(
            state = PreviewFixtures.tools(),
            onBack = {},
            onEnsureLoaded = {},
            onToggleTool = {},
            onToolAsync = { _, _ -> },
            onSaveToolConfig = { _, _ -> },
            onBulkToggle = {},
        )
    }
}

@PreviewTest
@Preview(name = "Console envs 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ConsoleEnvsPreview() {
    PreviewShell {
        EnvironmentsScreen(
            state = EnvsUiState(),
            onBack = {},
            onEnsureLoaded = {},
            onSaveEnvs = {},
            onSaveAuthEnabled = {},
            onDeleteEnv = {},
            onResetEnv = {},
        )
    }
}

@PreviewTest
@Preview(name = "Console offload 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ConsoleOffloadPreview() {
    PreviewShell {
        OffloadScreen(
            state = OffloadUiState(),
            onBack = {},
            onEnsureLoaded = {},
            onSetOffload = {},
        )
    }
}

@PreviewTest
@Preview(name = "Console heartbeat 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ConsoleHeartbeatPreview() {
    PreviewShell {
        HeartbeatScreen(
            state = HeartbeatUiState(),
            onBack = {},
            onEnsureLoaded = {},
            onEnabled = {},
            onEvery = {},
            onTarget = {},
            onActiveHours = {},
            onTimeout = {},
            onRun = {},
        )
    }
}

@PreviewTest
@Preview(name = "Console cron 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ConsoleCronPreview() {
    PreviewShell {
        CronScreen(
            state = CronUiState(),
            onBack = {},
            onEnsureLoaded = {},
            onToggle = { _, _ -> },
            onRun = {},
            onPromote = {},
            onDelete = {},
            onLoadHistory = {},
            dismissRowError = {},
            dismissError = {},
            onSetTimezone = {},
            onNew = {},
            onEdit = {},
        )
    }
}

@PreviewTest
@Preview(name = "Console cron edit 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ConsoleCronEditPreview() {
    PreviewShell {
        CronEditScreen(
            initial = null,
            targets = emptyList(),
            targetChannels = emptyList(),
            chatNames = emptyMap(),
            serverTimezone = "Asia/Shanghai",
            saving = false,
            error = null,
            onBack = {},
            onLoadTargets = {},
            onSave = { _, _ -> },
        )
    }
}
