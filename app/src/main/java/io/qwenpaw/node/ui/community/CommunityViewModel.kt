package io.qwenpaw.node.ui.community

import io.qwenpaw.node.R
import io.qwenpaw.node.data.remote.ApiException
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.ErrorText
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.ui.common.ScopedComponent
import io.qwenpaw.node.ui.i18n.Texts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** 社区账号与同步状态。字段与服务端 `GET /api/community/connection` 对应。 */
data class CommunityConnectionInfo(
    val status: String,
    val configured: Boolean,
    val connected: Boolean,
    val passwordLoginSupported: Boolean,
    val messagesAvailable: Boolean,
    val syncEnabled: Boolean,
    val savedAccount: String,
    val passwordSaved: Boolean,
    val accountName: String?,
    val lastError: String?,
) {
    companion object {
        fun from(json: JsonObject): CommunityConnectionInfo {
            val account = json["account"] as? JsonObject
            return CommunityConnectionInfo(
                status = json.str("status").ifBlank { "disconnected" },
                configured = json.bool("configured"),
                connected = json.bool("connected"),
                passwordLoginSupported = json.bool("password_login_supported"),
                messagesAvailable = json.bool("messages_available"),
                syncEnabled = json.bool("sync_enabled"),
                savedAccount = json.str("saved_account"),
                passwordSaved = json.bool("password_saved"),
                accountName = account?.str("display_name")?.takeIf { it.isNotBlank() }
                    ?: account?.str("id")?.takeIf { it.isNotBlank() },
                lastError = json.str("last_error").takeIf { it.isNotBlank() },
            )
        }
    }
}

/** 社区只读页状态：列表、详情、评论、资源与账号。 */
data class CommunityUiState(
    val posts: JsonArray = JsonArray(emptyList()),
    val total: Int = 0,
    val page: Int = 1,
    val keyword: String = "",
    val postType: String = "all",
    val sort: String = "recommended",
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    val detail: JsonObject? = null,
    val detailLoading: Boolean = false,
    val detailError: String? = null,
    val resources: JsonArray = JsonArray(emptyList()),
    val comments: JsonArray = JsonArray(emptyList()),
    val commentsTotal: Int = 0,
    val commentsPage: Int = 1,
    val commentsKind: String = "all",
    val commentsLoading: Boolean = false,
    val commentsLoadingMore: Boolean = false,
    val commentsError: String? = null,
    val connection: CommunityConnectionInfo? = null,
    val connectionLoading: Boolean = false,
    val connectionError: String? = null,
    val accountOpen: Boolean = false,
    val authBusy: Boolean = false,
    val notice: String? = null,
) {
    val hasMore: Boolean get() = posts.size < total
    val hasMoreComments: Boolean get() = comments.size < commentsTotal
}

/**
 * 社区浏览与账号状态的数据层。
 *
 * 列表与详情公开可读；账号状态只影响点赞、评论与发帖等写操作。
 * 分页按服务端 `total` 判断是否还有下一页，避免最后补一次空请求。
 */
class CommunityViewModel(
    private val api: QwenPawApi,
    private val connection: () -> Connection?,
) : ScopedComponent {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var listJob: Job? = null
    private var keywordJob: Job? = null
    private var detailJob: Job? = null
    private var commentsJob: Job? = null
    private var connectionJob: Job? = null
    private var authJob: Job? = null
    private var currentPostId: String? = null

    override fun close() {
        scope.cancel()
    }

    /** 切换实例时清空，避免沿用上一个服务器的社区数据。 */
    fun clear() {
        listJob?.cancel()
        keywordJob?.cancel()
        detailJob?.cancel()
        commentsJob?.cancel()
        connectionJob?.cancel()
        authJob?.cancel()
        currentPostId = null
        _state.value = CommunityUiState()
    }

    private val _state = MutableStateFlow(CommunityUiState())
    val state: StateFlow<CommunityUiState> = _state.asStateFlow()

    fun ensureLoaded() {
        if (_state.value.connection == null && !_state.value.connectionLoading) {
            refreshConnection()
        }
        if (_state.value.loaded || _state.value.loading) return
        fetch(page = 1, append = false)
    }

    fun refresh() {
        refreshConnection()
        fetch(page = 1, append = false)
    }

    fun loadMore() {
        val current = _state.value
        if (current.loading || current.loadingMore || !current.hasMore) return
        fetch(page = current.page + 1, append = true)
    }

    fun setKeyword(value: String) {
        _state.update { it.copy(keyword = value) }
        keywordJob?.cancel()
        keywordJob = scope.launch {
            delay(250)
            fetch(page = 1, append = false)
        }
    }

    fun setPostType(value: String) {
        _state.update { it.copy(postType = value) }
        fetch(page = 1, append = false)
    }

    fun setSort(value: String) {
        _state.update { it.copy(sort = value) }
        fetch(page = 1, append = false)
    }

    private fun fetch(page: Int, append: Boolean) {
        val conn = connection() ?: return
        val current = _state.value
        listJob?.cancel()
        _state.update {
            it.copy(
                loading = !append,
                loadingMore = append,
                error = null,
            )
        }
        listJob = scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.communityPosts(
                        conn = conn,
                        page = page,
                        keyword = current.keyword,
                        postType = current.postType,
                        sort = current.sort,
                    )
                }
            }.onSuccess { json ->
                val items = json["items"]?.jsonArray ?: JsonArray(emptyList())
                val total = json["total"]?.jsonPrimitive?.intOrNull ?: items.size
                _state.update { state ->
                    state.copy(
                        posts = if (append) {
                            JsonArray(state.posts + items)
                        } else {
                            items
                        },
                        total = total,
                        page = page,
                        loading = false,
                        loadingMore = false,
                        loaded = true,
                    )
                }
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        loading = false,
                        loadingMore = false,
                        loaded = true,
                        error = ErrorText.of(e),
                    )
                }
            }
        }
    }

    fun openPost(postId: String) {
        val conn = connection() ?: return
        currentPostId = postId
        detailJob?.cancel()
        commentsJob?.cancel()
        _state.update {
            it.copy(
                detail = null,
                detailLoading = true,
                detailError = null,
                resources = JsonArray(emptyList()),
                comments = JsonArray(emptyList()),
                commentsTotal = 0,
                commentsPage = 1,
                commentsKind = "all",
                commentsLoading = true,
                commentsLoadingMore = false,
                commentsError = null,
            )
        }
        detailJob = scope.launch {
            val detail = runCatching {
                withContext(Dispatchers.IO) { api.communityPost(conn, postId) }
            }
            if (currentPostId != postId) return@launch
            val resources = runCatching {
                withContext(Dispatchers.IO) { api.communityPostResources(conn, postId) }
            }
            if (currentPostId != postId) return@launch
            _state.update {
                it.copy(
                    detail = detail.getOrNull(),
                    detailLoading = false,
                    detailError = detail.exceptionOrNull()?.let(ErrorText::of),
                    resources = resources.getOrNull()?.get("resources")?.jsonArray
                        ?: JsonArray(emptyList()),
                )
            }
        }
        loadComments(postId, page = 1, append = false)
    }

    fun closePost() {
        currentPostId = null
        detailJob?.cancel()
        commentsJob?.cancel()
        _state.update {
            it.copy(
                detail = null,
                detailError = null,
                resources = JsonArray(emptyList()),
                comments = JsonArray(emptyList()),
                commentsTotal = 0,
                commentsError = null,
            )
        }
    }

    fun setCommentsKind(value: String) {
        if (_state.value.commentsKind == value) return
        _state.update { it.copy(commentsKind = value) }
        val postId = currentPostId ?: return
        loadComments(postId, page = 1, append = false)
    }

    fun loadMoreComments() {
        val postId = currentPostId ?: return
        val current = _state.value
        if (current.commentsLoading || current.commentsLoadingMore || !current.hasMoreComments) return
        loadComments(postId, page = current.commentsPage + 1, append = true)
    }

    private fun loadComments(postId: String, page: Int, append: Boolean) {
        val conn = connection() ?: return
        val kind = _state.value.commentsKind
        commentsJob?.cancel()
        _state.update {
            it.copy(
                commentsLoading = !append,
                commentsLoadingMore = append,
                commentsError = null,
            )
        }
        commentsJob = scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.communityComments(
                        conn = conn,
                        postId = postId,
                        page = page,
                        kind = kind.takeUnless { it == "all" },
                    )
                }
            }.onSuccess { json ->
                if (currentPostId != postId) return@onSuccess
                val items = json["items"]?.jsonArray ?: JsonArray(emptyList())
                val total = json["total"]?.jsonPrimitive?.intOrNull ?: items.size
                _state.update { state ->
                    state.copy(
                        comments = if (append) {
                            JsonArray(state.comments + items)
                        } else {
                            items
                        },
                        commentsTotal = total,
                        commentsPage = page,
                        commentsLoading = false,
                        commentsLoadingMore = false,
                    )
                }
            }.onFailure { e ->
                if (currentPostId != postId) return@onFailure
                _state.update {
                    it.copy(
                        commentsLoading = false,
                        commentsLoadingMore = false,
                        commentsError = ErrorText.of(e),
                    )
                }
            }
        }
    }

    fun openAccount() {
        _state.update { it.copy(accountOpen = true, connectionError = null) }
        refreshConnection()
    }

    fun closeAccount() {
        _state.update { it.copy(accountOpen = false, connectionError = null) }
    }

    fun refreshConnection() {
        val conn = connection() ?: return
        connectionJob?.cancel()
        _state.update { it.copy(connectionLoading = true, connectionError = null) }
        connectionJob = scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.communityConnection(conn) }
            }.onSuccess { json ->
                _state.update {
                    it.copy(
                        connection = CommunityConnectionInfo.from(json),
                        connectionLoading = false,
                    )
                }
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        connectionLoading = false,
                        connectionError = ErrorText.of(e),
                    )
                }
            }
        }
    }

    fun login(account: String, password: String) {
        if (_state.value.authBusy) return
        val conn = connection() ?: return
        authJob?.cancel()
        _state.update { it.copy(authBusy = true, connectionError = null) }
        authJob = scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.communityConnectPassword(conn, account.trim(), password)
                }
            }.onSuccess {
                _state.update {
                    it.copy(
                        authBusy = false,
                        notice = Texts.get(R.string.community_login_success),
                    )
                }
                refreshConnection()
                refresh()
            }.onFailure { e ->
                _state.update {
                    it.copy(authBusy = false, connectionError = actionError(e))
                }
            }
        }
    }

    fun clearCredentials() {
        if (_state.value.authBusy) return
        val conn = connection() ?: return
        authJob?.cancel()
        _state.update { it.copy(authBusy = true, connectionError = null) }
        authJob = scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.communityClearPassword(conn) }
            }.onSuccess {
                _state.update {
                    it.copy(
                        authBusy = false,
                        notice = Texts.get(R.string.community_credentials_cleared),
                    )
                }
                refreshConnection()
            }.onFailure { e ->
                _state.update {
                    it.copy(authBusy = false, connectionError = actionError(e))
                }
            }
        }
    }

    fun disconnect() {
        if (_state.value.authBusy) return
        val conn = connection() ?: return
        authJob?.cancel()
        _state.update { it.copy(authBusy = true, connectionError = null) }
        authJob = scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.communityDisconnect(conn) }
            }.onSuccess {
                _state.update {
                    it.copy(
                        authBusy = false,
                        notice = Texts.get(R.string.community_disconnected),
                    )
                }
                refreshConnection()
            }.onFailure { e ->
                _state.update {
                    it.copy(authBusy = false, connectionError = actionError(e))
                }
            }
        }
    }

    fun setSyncEnabled(enabled: Boolean) {
        if (_state.value.authBusy) return
        val conn = connection() ?: return
        authJob?.cancel()
        _state.update { it.copy(authBusy = true, connectionError = null) }
        authJob = scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.communitySetSync(conn, enabled) }
            }.onSuccess {
                _state.update {
                    it.copy(
                        authBusy = false,
                        notice = Texts.get(R.string.community_sync_saved),
                    )
                }
                refreshConnection()
            }.onFailure { e ->
                _state.update {
                    it.copy(authBusy = false, connectionError = actionError(e))
                }
            }
        }
    }

    fun consumeNotice() {
        _state.update { it.copy(notice = null) }
    }

    private fun actionError(e: Throwable): String {
        val detail = (e as? ApiException)?.detail.orEmpty()
        val messageRes = when {
            detail.contains("not_configured") -> R.string.community_error_not_configured
            detail.contains("credentials_required") -> R.string.community_error_credentials_required
            detail.contains("credentials_rejected") -> R.string.community_error_credentials_rejected
            detail.contains("permission_not_granted") -> R.string.community_error_permission_not_granted
            detail.contains("authorization_expired") -> R.string.community_error_authorization_expired
            detail.contains("connection_changed") -> R.string.community_error_connection_changed
            detail.contains("messages_not_configured") -> R.string.community_error_messages_not_configured
            detail.contains("invalid_message_type") -> R.string.community_error_invalid_message_type
            else -> null
        }
        return messageRes?.let(Texts::get) ?: ErrorText.of(e)
    }
}

private fun JsonObject.str(key: String): String =
    this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

private fun JsonObject.bool(key: String): Boolean =
    this[key]?.jsonPrimitive?.booleanOrNull ?: false
