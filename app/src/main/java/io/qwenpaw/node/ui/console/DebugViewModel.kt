package io.qwenpaw.node.ui.console

import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.ErrorText
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.data.remote.SecretMask
import io.qwenpaw.node.ui.common.ScopedComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.cancel

const val DEBUG_AUTO_REFRESH_MS = 5_000L

/** 服务端日志的搜索、级别过滤与正序/倒序，供界面与单测共用。 */
fun filterDebugLines(
    lines: List<String>,
    query: String,
    level: String,
    latestFirst: Boolean,
): List<String> {
    val filtered = lines.filter { line ->
        (query.isBlank() || line.contains(query, ignoreCase = true)) &&
            when (level) {
                "info" -> line.contains(" INFO ", ignoreCase = true)
                "warn" -> line.contains(" WARN ", ignoreCase = true)
                "error" -> line.contains(" ERROR ", ignoreCase = true)
                else -> true
            }
    }
    return if (latestFirst) filtered.asReversed() else filtered
}

/** 服务端日志里也可能出现密码、令牌或查询串；展示与复制前统一脱敏。 */
fun redactDebugLines(lines: List<String>): List<String> = lines.map { SecretMask.mask(it) }

/** 自动刷新循环；周期可注入，便于单测不用等待 5 秒。 */
suspend fun debugAutoRefreshLoop(
    periodMs: Long = DEBUG_AUTO_REFRESH_MS,
    onRefresh: () -> Unit,
) {
    while (true) {
        kotlinx.coroutines.delay(periodMs)
        onRefresh()
    }
}

data class DebugUiState(
    val lines: List<String> = emptyList(),
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
)

/** 服务端后端日志查看器。与 console /settings/debug 对齐。 */
class DebugViewModel(
    private val api: QwenPawApi,
    private val connection: () -> Connection?,
) : ScopedComponent {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun close() {
        scope.cancel()
    }
    private val _state = MutableStateFlow(DebugUiState())
    val state: StateFlow<DebugUiState> = _state.asStateFlow()

    fun refresh(lines: Int = 500) {
        val conn = connection() ?: return
        if (_state.value.loading) return
        _state.update { it.copy(loading = true, error = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val raw = api.backendLogs(conn, lines)
                    if (raw.isEmpty()) emptyList() else redactDebugLines(raw.lineSequence().toList())
                }
            }.onSuccess { masked ->
                _state.update {
                    it.copy(
                        lines = masked,
                        loading = false,
                        loaded = true,
                    )
                }
            }.onFailure { e ->
                _state.update { it.copy(loading = false, loaded = true, error = ErrorText.of(e)) }
            }
        }
    }
}
