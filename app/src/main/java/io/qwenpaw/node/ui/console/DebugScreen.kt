package io.qwenpaw.node.ui.console

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSearchField
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenSegmented
import io.qwenpaw.node.ui.design.QwenTextAction
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.settings.SwitchRow
import kotlinx.coroutines.delay

/** 调试：服务端后端日志。与 console 的 /settings/debug 对齐。 */
@Composable
fun DebugScreen(
    state: DebugUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var level by rememberSaveable { mutableStateOf("all") }
    var latestFirst by rememberSaveable { mutableStateOf(true) }
    var autoRefresh by rememberSaveable { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(autoRefresh) {
        while (autoRefresh) {
            delay(5_000)
            onRefresh()
        }
    }
    LaunchedEffect(Unit) { onRefresh() }

    val filtered = remember(state.lines, query, level, latestFirst) {
        val base = state.lines.filter { line ->
            (query.isBlank() || line.contains(query, ignoreCase = true)) &&
                when (level) {
                    "info" -> line.contains(" INFO ", ignoreCase = true)
                    "warn" -> line.contains(" WARN ", ignoreCase = true)
                    "error" -> line.contains(" ERROR ", ignoreCase = true)
                    else -> true
                }
        }
        if (latestFirst) base.asReversed() else base
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = pageContentInsets(),
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.console_entry_debug),
                onBack = onBack,
                actions = {
                    QwenTextAction(
                        label = stringResource(R.string.debug_refresh),
                        onClick = onRefresh,
                    )
                    QwenTextAction(
                        label = stringResource(R.string.debug_copy),
                        onClick = { clipboard.setText(AnnotatedString(filtered.joinToString("\n"))) },
                    )
                },
            )
        },
    ) { padding ->
        QwenPage(modifier = Modifier.padding(padding)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                item(key = "filters") {
                    Column {
                        QwenSearchField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = stringResource(R.string.debug_search),
                        )
                        Spacer(Modifier.height(6.dp))
                        QwenSegmented(
                            segments = listOf(
                                QwenSegment("all", stringResource(R.string.debug_level_all)),
                                QwenSegment("info", "INFO"),
                                QwenSegment("warn", "WARN"),
                                QwenSegment("error", "ERROR"),
                            ),
                            selected = level,
                            onSelect = { level = it },
                        )
                        SwitchRow(
                            title = stringResource(R.string.debug_latest_first),
                            subtitle = "",
                            checked = latestFirst,
                            onCheckedChange = { latestFirst = it },
                        )
                        SwitchRow(
                            title = stringResource(R.string.debug_auto_refresh),
                            subtitle = "",
                            checked = autoRefresh,
                            onCheckedChange = { autoRefresh = it },
                        )
                        state.error?.let { message ->
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(vertical = 6.dp),
                            )
                        }
                    }
                }
                items(filtered) { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            line.contains(" ERROR ", ignoreCase = true) ->
                                MaterialTheme.colorScheme.error
                            line.contains(" WARN ", ignoreCase = true) ->
                                MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}
