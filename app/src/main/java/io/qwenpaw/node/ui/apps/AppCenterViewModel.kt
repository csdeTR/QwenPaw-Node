package io.qwenpaw.node.ui.apps

import io.qwenpaw.node.R
import io.qwenpaw.node.data.market.buildMarketDownloadUrl
import io.qwenpaw.node.data.model.PawAppDto
import io.qwenpaw.node.data.model.PluginMarketEntryDto
import io.qwenpaw.node.data.remote.ApiException
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.ErrorText
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.ui.common.ScopedComponent
import io.qwenpaw.node.ui.extensions.AppMarketFilter
import io.qwenpaw.node.ui.extensions.AppsTab
import io.qwenpaw.node.ui.extensions.InstallGate
import io.qwenpaw.node.ui.extensions.MarketSort
import io.qwenpaw.node.ui.i18n.Texts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.cancel

data class PawAppIframeResult(
    val iframeUrl: String? = null,
    val serverError: String? = null,
    val failure: String? = null,
)

data class AppCenterUiState(
    val apps: List<PawAppDto> = emptyList(),
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    val tab: AppsTab = AppsTab.INSTALLED,
    val query: String = "",
    val category: String? = null,
    val officialApps: List<PluginMarketEntryDto> = emptyList(),
    val officialLoading: Boolean = false,
    val officialLoaded: Boolean = false,
    val officialError: String? = null,
    val marketApps: List<PluginMarketEntryDto> = emptyList(),
    val marketLoading: Boolean = false,
    val marketLoaded: Boolean = false,
    val marketError: String? = null,
    val marketFilter: AppMarketFilter = AppMarketFilter.ALL,
    val marketSort: MarketSort = MarketSort.DOWNLOADS,
    val marketPage: Int = 1,
    val marketHasMore: Boolean = false,
    val marketTotal: Int = 0,
    val installingId: String? = null,
    val uninstallingId: String? = null,
    val pendingUninstallId: String? = null,
    val pendingUninstallInterrupt: Boolean = false,
    val notice: String? = null,
)

/** 应用页签状态：已安装列表、官方应用与应用市场共用同一个接口。 */
class AppCenterViewModel(
    private val api: QwenPawApi,
    private val connection: () -> Connection?,
    private val installGate: InstallGate = InstallGate(),
) : ScopedComponent {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(AppCenterUiState())
    val state: StateFlow<AppCenterUiState> = _state.asStateFlow()

    private var installLease: InstallGate.Lease? = null
    private var installJob: Job? = null

    fun refresh(force: Boolean = false) {
        if (!force && (_state.value.loaded || _state.value.loading)) return
        val conn = connection() ?: run {
            _state.update {
                it.copy(
                    loading = false,
                    loaded = true,
                    error = Texts.get(R.string.appcenter_error_not_connected),
                )
            }
            return
        }
        _state.update { it.copy(loading = true, error = null) }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.pawApps(conn) } }
                .onSuccess { page ->
                    _state.update {
                        it.copy(
                            apps = page.apps,
                            loading = false,
                            loaded = true,
                            error = null,
                        )
                    }
                }
                .onFailure { e ->
                    _state.update {
                        it.copy(loading = false, loaded = true, error = ErrorText.of(e))
                    }
                }
        }
    }

    fun setTab(tab: AppsTab) {
        _state.update { it.copy(tab = tab) }
        refreshCurrent()
    }

    /** 下拉刷新：按当前子页签重拉，忽略已加载守卫。 */
    fun refreshCurrent() {
        when (_state.value.tab) {
            AppsTab.INSTALLED -> refresh(force = true)
            AppsTab.OFFICIAL -> loadOfficial(force = true)
            AppsTab.MARKET -> searchMarket(reset = true, force = true)
        }
    }

    fun setQuery(value: String) {
        _state.update { it.copy(query = value) }
    }

    fun setCategory(value: String?) {
        _state.update { it.copy(category = value) }
    }

    fun setMarketFilter(filter: AppMarketFilter) {
        _state.update { it.copy(marketFilter = filter) }
        searchMarket(reset = true)
    }

    fun setMarketSort(sort: MarketSort) {
        _state.update { it.copy(marketSort = sort) }
        searchMarket(reset = true)
    }

    /** 官方应用：`category=app` 且 `is_featured=true`。 */
    fun loadOfficial(force: Boolean = false) {
        val current = _state.value
        if (!force && (current.officialLoaded || current.officialLoading)) return
        val conn = connection() ?: run {
            _state.update {
                it.copy(
                    officialLoaded = true,
                    officialError = Texts.get(R.string.appcenter_error_not_connected),
                )
            }
            return
        }
        _state.update { it.copy(officialLoading = true, officialError = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.pluginMarketSearch(
                        conn = conn,
                        search = current.query.trim(),
                        pageNumber = 1,
                        pageSize = APP_PAGE_SIZE,
                        category = "app",
                        isFeatured = true,
                    )
                }
            }
                .onSuccess { response ->
                    _state.update {
                        it.copy(
                            officialApps = response.data.plugins.filter(::isApp),
                            officialLoading = false,
                            officialLoaded = true,
                        )
                    }
                }
                .onFailure { e ->
                    _state.update {
                        it.copy(
                            officialLoading = false,
                            officialLoaded = true,
                            officialError = ErrorText.of(e),
                        )
                    }
                }
        }
    }

    fun searchMarket(reset: Boolean = true, force: Boolean = false) {
        val current = _state.value
        if (current.marketLoading) return
        if (!force && current.marketLoaded && reset) {
            // 条件变化后仍要重查，不能沿用旧结果。
        }
        val conn = connection() ?: run {
            _state.update {
                it.copy(
                    marketLoaded = true,
                    marketError = Texts.get(R.string.appcenter_error_not_connected),
                )
            }
            return
        }
        val page = if (reset) 1 else current.marketPage + 1
        _state.update { it.copy(marketLoading = true, marketError = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.pluginMarketSearch(
                        conn = conn,
                        search = current.query.trim(),
                        pageNumber = page,
                        pageSize = APP_PAGE_SIZE,
                        category = "app",
                        sortBy = current.marketSort.wire,
                        isFeatured = current.marketFilter == AppMarketFilter.FEATURED,
                        isTrending = current.marketFilter == AppMarketFilter.TRENDING,
                    )
                }
            }
                .onSuccess { response ->
                    _state.update {
                        val next = if (reset) response.data.plugins else it.marketApps + response.data.plugins
                        it.copy(
                            marketApps = next.filter(::isApp),
                            marketLoading = false,
                            marketLoaded = true,
                            marketPage = page,
                            marketTotal = response.data.total,
                            marketHasMore = next.size < response.data.total,
                        )
                    }
                }
                .onFailure { e ->
                    _state.update {
                        it.copy(
                            marketLoading = false,
                            marketLoaded = true,
                            marketError = ErrorText.of(e),
                        )
                    }
                }
        }
    }

    fun loadMoreMarket() {
        val current = _state.value
        if (current.marketLoading || !current.marketHasMore) return
        searchMarket(reset = false)
    }

    fun installApp(entry: PluginMarketEntryDto) {
        val conn = connection() ?: return
        val url = buildMarketDownloadUrl(entry)
        if (url.isBlank()) {
            _state.update { it.copy(notice = Texts.get(R.string.extensions_app_error_url)) }
            return
        }
        if (_state.value.installingId != null) return
        val lease = installGate.tryAcquire("app:${entry.id}") ?: return
        installLease = lease
        _state.update { it.copy(installingId = entry.id, notice = null) }
        installJob = scope.launch {
            try {
                runCatching { withContext(Dispatchers.IO) { api.installPlugin(conn, url, force = true) } }
                    .onSuccess { result ->
                        _state.update {
                            it.copy(
                                installingId = null,
                                notice = Texts.get(
                                    R.string.extensions_app_installed_notice,
                                    result.name.ifBlank { result.id },
                                ),
                            )
                        }
                        refresh(force = true)
                        loadOfficial(force = true)
                        searchMarket(reset = true, force = true)
                    }
                    .onFailure { e ->
                        _state.update {
                            it.copy(
                                installingId = null,
                                notice = ErrorText.of(e),
                            )
                        }
                    }
            } finally {
                installGate.release(lease)
                if (installLease === lease) installLease = null
                installJob = null
            }
        }
    }

    fun requestUninstall(appId: String) {
        _state.update { it.copy(pendingUninstallId = appId, pendingUninstallInterrupt = false) }
    }

    fun dismissUninstall() {
        _state.update { it.copy(pendingUninstallId = null, pendingUninstallInterrupt = false) }
    }

    fun confirmUninstall(interruptTasks: Boolean = false) {
        val appId = _state.value.pendingUninstallId ?: return
        val conn = connection() ?: return
        if (_state.value.uninstallingId != null) return
        _state.update { it.copy(uninstallingId = appId, pendingUninstallInterrupt = false) }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.uninstallPawApp(conn, appId, interruptTasks) } }
                .onSuccess {
                    _state.update {
                        it.copy(
                            uninstallingId = null,
                            pendingUninstallId = null,
                            notice = Texts.get(R.string.extensions_app_uninstalled),
                        )
                    }
                    refresh(force = true)
                }
                .onFailure { e ->
                    if (e is ApiException && e.code == 409 && !interruptTasks) {
                        _state.update { it.copy(uninstallingId = null, pendingUninstallInterrupt = true) }
                    } else {
                        _state.update {
                            it.copy(
                                uninstallingId = null,
                                pendingUninstallId = null,
                                notice = ErrorText.of(e),
                            )
                        }
                    }
                }
        }
    }

    fun dismissNotice() {
        _state.update { it.copy(notice = null) }
    }

    fun resolvePawAppUrl(appId: String, onResolved: (PawAppIframeResult) -> Unit) {
        val conn = connection()
        if (conn == null) {
            onResolved(PawAppIframeResult(failure = Texts.get(R.string.appcenter_error_not_connected)))
            return
        }
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { api.pawAppIframe(conn, appId) }
            }
            val value = result.getOrNull()
            if (value != null) {
                onResolved(
                    PawAppIframeResult(
                        iframeUrl = value.iframeUrl?.takeIf { it.isNotBlank() },
                        serverError = value.error?.takeIf { it.isNotBlank() },
                    ),
                )
            } else {
                val error = result.exceptionOrNull()
                // 2.3.1 及以前没有 /iframe 路由，404 表示回退 /apps/{id}，不是页面错误。
                if (error is ApiException && error.code == 404) {
                    onResolved(PawAppIframeResult())
                } else {
                    onResolved(PawAppIframeResult(failure = error?.let { ErrorText.of(it) }))
                }
            }
        }
    }

    fun clear() {
        installJob?.cancel()
        installJob = null
        installGate.release(installLease)
        installLease = null
        _state.value = AppCenterUiState()
    }

    override fun close() {
        clear()
        scope.cancel()
    }

    private fun isApp(entry: PluginMarketEntryDto): Boolean =
        entry.locales?.values?.any { it.category.trim().equals("app", ignoreCase = true) } == true

    companion object {
        const val APP_PAGE_SIZE = 20
    }
}
