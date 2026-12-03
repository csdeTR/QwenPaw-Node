package io.qwenpaw.node.ui.mail

import io.qwenpaw.node.R
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.ErrorText
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.ui.i18n.Texts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class MailUiState(
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    /** none / personal / dedicated */
    val mode: String = "none",
    val address: String = "",
    val provider: String = "",
    /** off / rules_only / rules_then_agent / agent_all */
    val pushMode: String = "off",
    val accessControl: Boolean = false,
    val pendingCount: Int = 0,
) {
    val configured: Boolean get() = mode != "none"
}

/**
 * 邮件页：读取智能体配置里的 `mail`，修改 push mode 与访问控制开关。
 *
 * 服务端没有独立的邮件状态端点；邮箱地址来自智能体配置，待审批计数来自
 * `mail-access-control/pending/count`。写入走整份 PUT，保留其余字段。
 */
class MailViewModel(
    private val api: QwenPawApi,
    private val connection: () -> Connection?,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(MailUiState())
    val state: StateFlow<MailUiState> = _state.asStateFlow()

    private var raw: JsonObject? = null

    fun ensureLoaded() {
        if (_state.value.loaded || _state.value.loading) return
        load()
    }

    fun load() {
        val conn = connection() ?: return
        _state.update { it.copy(loading = true, error = null, notice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val agent = api.agentRaw(conn, conn.agentId)
                    val pending = runCatching { api.mailAclPendingCount(conn) }.getOrDefault(0)
                    agent to pending
                }
            }.onSuccess { (agent, pending) ->
                raw = agent
                val mail = agent["mail"] as? JsonObject
                val credential = mail?.get("credential") as? JsonObject
                val push = mail?.get("push") as? JsonObject
                val name = credential?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
                val domain = credential?.get("domain")?.jsonPrimitive?.contentOrNull.orEmpty()
                _state.update {
                    it.copy(
                        loading = false,
                        loaded = true,
                        mode = when {
                            mail == null -> "none"
                            mail["is_new_account"]?.jsonPrimitive?.booleanOrNull == true -> "dedicated"
                            else -> "personal"
                        },
                        address = if (name.isBlank() || domain.isBlank()) "" else "$name@$domain",
                        provider = credential?.get("provider")?.jsonPrimitive?.contentOrNull.orEmpty(),
                        pushMode = push?.get("mode")?.jsonPrimitive?.contentOrNull ?: "off",
                        accessControl = push?.get("access_control_enabled")
                            ?.jsonPrimitive?.booleanOrNull == true,
                        pendingCount = pending,
                    )
                }
            }.onFailure { e ->
                _state.update { it.copy(loading = false, loaded = true, error = ErrorText.of(e)) }
            }
        }
    }

    fun setPushMode(mode: String) = updatePush(mode = mode)
    fun setAccessControl(enabled: Boolean) = updatePush(accessControl = enabled)

    private fun updatePush(mode: String? = null, accessControl: Boolean? = null) {
        val conn = connection() ?: return
        val base = raw ?: return
        val mail = base["mail"] as? JsonObject ?: return
        if (_state.value.saving) return
        val old = _state.value
        val push = mail["push"] as? JsonObject ?: JsonObject(emptyMap())
        val nextPush = JsonObject(
            push + buildMap {
                mode?.let { put("mode", JsonPrimitive(it)) }
                accessControl?.let { put("access_control_enabled", JsonPrimitive(it)) }
            },
        )
        val body = JsonObject(base + ("mail" to JsonObject(mail + ("push" to nextPush))))
        _state.update {
            it.copy(
                saving = true,
                error = null,
                notice = null,
                pushMode = mode ?: it.pushMode,
                accessControl = accessControl ?: it.accessControl,
            )
        }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.updateAgentRaw(conn, conn.agentId, body) }
            }.onSuccess { saved ->
                raw = saved
                _state.update {
                    it.copy(saving = false, notice = Texts.get(R.string.mail_saved))
                }
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        saving = false,
                        pushMode = old.pushMode,
                        accessControl = old.accessControl,
                        error = ErrorText.of(e),
                    )
                }
            }
        }
    }

    fun dismissNotice() = _state.update { it.copy(error = null, notice = null) }

    fun clear() {
        raw = null
        _state.value = MailUiState()
    }
}
