package io.qwenpaw.node.ui.console

import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.ErrorText
import io.qwenpaw.node.data.remote.QwenPawApi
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
                withContext(Dispatchers.IO) { api.backendLogs(conn, lines) }
            }.onSuccess { raw ->
                _state.update {
                    it.copy(
                        lines = raw.lineSequence().toList(),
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
