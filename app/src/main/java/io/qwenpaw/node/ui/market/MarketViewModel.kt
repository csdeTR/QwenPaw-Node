package io.qwenpaw.node.ui.market

import io.qwenpaw.node.R
import io.qwenpaw.node.data.market.MarketLinkResolver
import io.qwenpaw.node.data.model.MarketCategoryDto
import io.qwenpaw.node.data.model.MarketProviderDto
import io.qwenpaw.node.data.model.MarketResultDto
import io.qwenpaw.node.data.model.PluginCatalogDto
import io.qwenpaw.node.data.model.PluginCatalogEntryDto
import io.qwenpaw.node.data.model.PluginListItemDto
import io.qwenpaw.node.data.model.PluginMarketEntryDto
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.ui.common.ScopedComponent
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import io.qwenpaw.node.data.remote.ErrorText
import io.qwenpaw.node.data.model.SkillImportResultDto
import io.qwenpaw.node.data.remote.ApiException
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.data.remote.SafZipSource
import io.qwenpaw.node.localplugin.index.compareVersions
import io.qwenpaw.node.ui.extensions.AppMarketFilter
import io.qwenpaw.node.ui.extensions.InstallGate
import io.qwenpaw.node.ui.extensions.MarketSort
import io.qwenpaw.node.ui.extensions.PluginViewMode
import io.qwenpaw.node.ui.extensions.PluginsTab
import io.qwenpaw.node.ui.extensions.SkillInstallTarget
import io.qwenpaw.node.ui.extensions.SkillInstallTaskUi
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.plugins.PluginConflict
import io.qwenpaw.node.ui.plugins.pluginConflictOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.cancel

/** 市场页的两段。 */
enum class MarketTab { SKILLS, PLUGINS }

/** 插件安装的界面状态。`conflictSource` 非空时展示「覆盖 / 取消」。 */
data class PluginInstallUi(
    val label: String,
    val stage: String = "installing",
    val read: Long = 0,
    val total: Long? = null,
    val error: String? = null,
    val conflictSource: String? = null,
    /**
     * 安装来源对应的列表条目，用于在那一张卡片内显示进度。
     *
     * `official:<plugin_id>` 对应官方目录分组，`market:<id>` 对应市场卡片；
     * 从文件或 URL 安装没有对应条目，保持 null，改在按钮行下方显示一行进度。
     */
    val targetId: String? = null,
)

/** 技能 URL 导入的异步任务。 */
data class HubInstallUi(
    val taskId: String,
    val bundleUrl: String,
    val providerKey: String? = null,
    val version: String = "",
    val status: String = "pending",
    val error: String? = null,
    val result: SkillImportResultDto? = null,
) {
    val isTerminal: Boolean
        get() = status == "completed" || status == "failed" || status == "cancelled"
}

/**
 * 扩展市场页状态。
 *
 * 三段数据分别独立：技能市场的来源与分类、技能搜索结果、插件目录与在线插件市场。
 * 任何一段失败都只在自己那段显示错误，因为用户打开这一页可能只想看其中一段。
 */
data class MarketUiState(
    val tab: MarketTab = MarketTab.SKILLS,
    val pluginsTab: PluginsTab = PluginsTab.INSTALLED,
    val pluginViewMode: PluginViewMode = PluginViewMode.CARD,
    val installedQuery: String = "",
    val officialQuery: String = "",
    val pluginKindFilter: String? = null,
    val pluginMarketCategory: String? = null,
    val pluginMarketSort: MarketSort = MarketSort.DOWNLOADS,
    val pluginMarketFilter: AppMarketFilter = AppMarketFilter.ALL,
    val pluginMarketPage: Int = 1,
    val pluginMarketHasMore: Boolean = false,
    val pluginMarketTotal: Int = 0,
    val providers: List<MarketProviderDto> = emptyList(),
    val categories: List<MarketCategoryDto> = emptyList(),
    val metaLoading: Boolean = false,
    val metaLoaded: Boolean = false,
    val metaError: String? = null,
    val query: String = "",
    val selectedCategory: String? = null,
    val selectedSources: Set<String> = emptySet(),
    val skillInstallTarget: SkillInstallTarget = SkillInstallTarget.AGENT,
    val skillQueue: List<SkillInstallTaskUi> = emptyList(),
    val results: List<MarketResultDto> = emptyList(),
    val resultErrors: List<String> = emptyList(),
    /** 有来源返回了更多结果，界面提示换更具体的关键词而不是翻页。 */
    val truncated: Boolean = false,
    val skillHasMore: Boolean = false,
    val searching: Boolean = false,
    val searched: Boolean = false,
    val searchError: String? = null,
    val catalog: PluginCatalogDto? = null,
    val catalogLoading: Boolean = false,
    val catalogLoaded: Boolean = false,
    val catalogError: String? = null,
    val pluginQuery: String = "",
    val pluginResults: List<PluginMarketEntryDto> = emptyList(),
    val pluginSearching: Boolean = false,
    val pluginSearched: Boolean = false,
    val pluginError: String? = null,
    /** 正在解析落地地址的那条结果（QwenPaw 来源需要先换出 UUID）。 */
    val resolvingSource: String? = null,
    val pluginInstall: PluginInstallUi? = null,
    val hubInstall: HubInstallUi? = null,
    /** 已安装插件（`GET /api/plugins`），插件页的「已安装」段。 */
    val installedPlugins: List<PluginListItemDto> = emptyList(),
    val installedLoading: Boolean = false,
    val installedLoaded: Boolean = false,
    val installedError: String? = null,
    val pluginBusyId: String? = null,
    val updatingAll: Boolean = false,
    /**
     * 安装被依赖升级拦住时的操作 id。
     *
     * 与「同名冲突」分开放：依赖冲突的出口是依赖升级页，不是覆盖安装。
     */
    val dependencyOperationId: String? = null,
    val dependencyMessage: String? = null,
    /** 从其他页面跳来时预填并自动打开的插件 URL；消费后清空。 */
    val prefillInstallUrl: String? = null,
    val notice: String? = null,
) {
    /** 可参与搜索的来源。不可用的来源不能出现在 `provider_pages` 里，否则服务端回 400。 */
    val searchableProviders: List<MarketProviderDto>
        get() = providers.filter { it.available && (selectedSources.isEmpty() || it.key in selectedSources) }
}

/**
 * 扩展市场：技能市场与插件目录，都只读。
 *
 * 搜索在本版只有两个动作：打开结果对应的网页，和不搜。
 * 安装、下载、配置表单都在 Web 控制台。
 */
class MarketViewModel(
    private val api: QwenPawApi,
    private val connection: () -> Connection?,
    private val linkResolver: MarketLinkResolver = MarketLinkResolver(),
    private val installGate: InstallGate = InstallGate(),
) : ScopedComponent {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(MarketUiState())
    val state: StateFlow<MarketUiState> = _state.asStateFlow()

    private var pendingPluginSource: SafZipSource? = null
    private var pendingPluginUrl: String? = null
    private var pendingPluginTargetId: String? = null
    private var pendingPluginLabel: String? = null
    private var installLease: InstallGate.Lease? = null
    private var installJob: Job? = null
    private var hubPollJob: Job? = null
    private var skillNextPages: Map<String, Int> = emptyMap()
    private val skillServerTaskIds = mutableMapOf<String, String>()

    /**
     * 三块基础数据各自独立加载：来源与分类、插件目录、已安装插件。
     *
     * 任一段失败只影响自己那一段：用户打开这一页可能只想看已装的插件，
     * 目录 CDN 拉不到不该让整页显示成错误。
     */
    fun ensureLoaded() {
        loadMarketMeta()
        loadCatalog()
        loadInstalled()
    }

    private fun loadMarketMeta() {
        val current = _state.value
        if (current.metaLoaded || current.metaLoading) return
        val conn = connection() ?: run {
            _state.update {
                it.copy(
                    metaLoaded = true,
                    metaError = Texts.get(R.string.market_error_not_connected),
                )
            }
            return
        }
        _state.update { it.copy(metaLoading = true, metaError = null) }
        scope.launch {
            val providersJob = async {
                runCatching { withContext(Dispatchers.IO) { api.marketProviders(conn) } }
            }
            val categoriesJob = async {
                runCatching { withContext(Dispatchers.IO) { api.marketCategories(conn) } }
            }
            val providers = providersJob.await()
            val categories = categoriesJob.await()
            _state.update { state ->
                val failure = providers.exceptionOrNull() ?: categories.exceptionOrNull()
                state.copy(
                    providers = providers.getOrNull() ?: state.providers,
                    categories = categories.getOrNull() ?: state.categories,
                    metaLoading = false,
                    metaLoaded = true,
                    metaError = failure?.let { ErrorText.of(it) },
                )
            }
        }
    }

    private fun loadCatalog() {
        val current = _state.value
        if (current.catalogLoaded || current.catalogLoading) return
        val conn = connection() ?: run {
            _state.update {
                it.copy(catalogLoaded = true, catalogError = Texts.get(R.string.market_error_not_connected))
            }
            return
        }
        _state.update { it.copy(catalogLoading = true, catalogError = null) }
        scope.launch {
            val catalog = runCatching { withContext(Dispatchers.IO) { api.pluginCatalog(conn) } }
            _state.update { state ->
                val value = catalog.getOrNull()
                state.copy(
                    catalog = value ?: state.catalog,
                    catalogLoading = false,
                    catalogLoaded = true,
                    // 目录「成功了但 error 非空」表示 CDN 拉不到，服务端仍回 200。
                    catalogError = catalog.exceptionOrNull()?.let { ErrorText.of(it) }
                        ?: value?.error?.takeIf { it.isNotBlank() },
                )
            }
        }
    }

    /** 已安装插件列表。安装、卸载后由 [refreshInstalled] 重拉。 */
    private fun loadInstalled() {
        val current = _state.value
        if (current.installedLoaded || current.installedLoading) return
        val conn = connection() ?: run {
            _state.update {
                it.copy(
                    installedLoaded = true,
                    installedError = Texts.get(R.string.market_error_not_connected),
                )
            }
            return
        }
        _state.update { it.copy(installedLoading = true, installedError = null) }
        scope.launch {
            val plugins = runCatching { withContext(Dispatchers.IO) { api.plugins(conn) } }
            _state.update { state ->
                state.copy(
                    installedPlugins = plugins.getOrNull() ?: state.installedPlugins,
                    installedLoading = false,
                    installedLoaded = true,
                    installedError = plugins.exceptionOrNull()?.let { ErrorText.of(it) },
                )
            }
        }
    }

    /** 安装结果出来后重拉已安装列表；目录里的 installed 标记同时也失效了。 */
    fun refreshInstalled() {
        _state.update { it.copy(installedLoaded = false) }
        loadInstalled()
    }

    /** 已安装段与目录的手动刷新。管理页里改过状态后回到市场用这个。 */
    fun refreshPlugins() {
        _state.update { it.copy(installedLoaded = false, catalogLoaded = false, metaLoaded = false) }
        ensureLoaded()
    }

    /** 技能页下拉刷新：来源与分类重新拉取；已搜过则按当前条件重搜。 */
    fun refreshSkills() {
        val searched = _state.value.searched
        _state.update { it.copy(metaLoaded = false) }
        loadMarketMeta()
        if (searched) search()
    }

    fun setPluginEnabled(pluginId: String, enabled: Boolean) {
        val conn = connection() ?: return
        if (_state.value.pluginBusyId != null) return
        _state.update { it.copy(pluginBusyId = pluginId) }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.setPluginEnabled(conn, pluginId, enabled) } }
                .onSuccess {
                    _state.update { state ->
                        state.copy(
                            pluginBusyId = null,
                            installedPlugins = state.installedPlugins.map {
                                if (it.id == pluginId) it.copy(enabled = enabled) else it
                            },
                            notice = Texts.get(R.string.plugin_admin_notice_enabled_changed),
                        )
                    }
                    refreshPlugins()
                }
                .onFailure { e ->
                    _state.update { it.copy(pluginBusyId = null, notice = ErrorText.of(e)) }
                }
        }
    }

    fun uninstallPlugin(pluginId: String) {
        val conn = connection() ?: return
        if (_state.value.pluginBusyId != null) return
        _state.update { it.copy(pluginBusyId = pluginId) }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.deletePlugin(conn, pluginId) } }
                .onSuccess {
                    _state.update {
                        it.copy(pluginBusyId = null, notice = Texts.get(R.string.plugin_admin_notice_deleted))
                    }
                    refreshPlugins()
                }
                .onFailure { e ->
                    _state.update { it.copy(pluginBusyId = null, notice = ErrorText.of(e)) }
                }
        }
    }

    fun repairPlugin(pluginId: String) {
        val conn = connection() ?: return
        if (_state.value.pluginBusyId != null) return
        _state.update { it.copy(pluginBusyId = pluginId) }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.repairPluginDependencies(conn, pluginId) } }
                .onSuccess {
                    _state.update {
                        it.copy(pluginBusyId = null, notice = Texts.get(R.string.plugin_admin_notice_repair_requested))
                    }
                    refreshPlugins()
                }
                .onFailure { e ->
                    if (e is ApiException && e.code == 409) {
                        val detail = api.apiErrorDetailOf(e)
                        val conflict = pluginConflictOf(detail)
                        if (conflict is PluginConflict.DependencyUpgrade && conflict.operationId.isNotBlank()) {
                            _state.update {
                                it.copy(
                                    pluginBusyId = null,
                                    dependencyOperationId = conflict.operationId,
                                    dependencyMessage = detail?.message,
                                )
                            }
                            return@onFailure
                        }
                    }
                    _state.update { it.copy(pluginBusyId = null, notice = ErrorText.of(e)) }
                }
        }
    }

    /** 官方目录里所有可升级项，按 `plugin_id` 取最高版本后逐个覆盖安装。 */
    fun updateAllPlugins() {
        val conn = connection() ?: return
        if (_state.value.updatingAll) return
        val latest = _state.value.catalog?.plugins.orEmpty()
            .filter { it.upgradeAvailable }
            .groupBy { it.pluginId }
            .mapNotNull { (_, entries) -> entries.maxWithOrNull { a, b -> compareVersions(a.version, b.version) } }
        if (latest.isEmpty()) return
        val lease = installGate.tryAcquire("plugin:update-all") ?: return
        _state.update { it.copy(updatingAll = true) }
        installJob = scope.launch {
            try {
                var failed = 0
                for (entry in latest) {
                    val ok = runCatching {
                        withContext(Dispatchers.IO) { api.installPlugin(conn, entry.installUrl, force = true) }
                    }.isSuccess
                    if (!ok) failed++
                }
                _state.update {
                    it.copy(
                        updatingAll = false,
                        notice = if (failed == 0) {
                            Texts.get(R.string.extensions_plugins_updated_all, latest.size)
                        } else {
                            Texts.get(R.string.extensions_plugins_update_failed, failed)
                        },
                        catalogLoaded = false,
                        installedLoaded = false,
                    )
                }
                ensureLoaded()
            } finally {
                installGate.release(lease)
                installJob = null
            }
        }
    }

    /** 在线市场条目没有 `install_url`，下载地址由 owner/name 拼出。 */
    fun installMarketPlugin(entry: PluginMarketEntryDto) {
        val url = io.qwenpaw.node.data.market.buildMarketDownloadUrl(entry)
        if (url.isBlank()) {
            _state.update { it.copy(notice = Texts.get(R.string.extensions_app_error_url)) }
            return
        }
        startPluginInstall(
            url = url,
            targetId = "market:${entry.id}",
            label = entry.displayName.ifBlank { entry.id },
        )
    }

    /** 官方目录条目：按 `plugin_id` 定位分组，安装进度画在该组卡片里。 */
    fun installCatalogPlugin(entry: PluginCatalogEntryDto) {
        startPluginInstall(
            url = entry.installUrl,
            targetId = "official:${entry.pluginId}",
            label = entry.name.ifBlank { entry.pluginId },
        )
    }

    fun setTab(tab: MarketTab) {
        _state.update { it.copy(tab = tab) }
    }

    fun setPluginsTab(tab: PluginsTab) {
        _state.update { it.copy(pluginsTab = tab) }
        when (tab) {
            PluginsTab.INSTALLED -> loadInstalled()
            PluginsTab.OFFICIAL -> loadCatalog()
            PluginsTab.MARKET -> if (!_state.value.pluginSearched) searchPlugins(reset = true)
        }
    }

    fun setPluginViewMode(mode: PluginViewMode) {
        _state.update { it.copy(pluginViewMode = mode) }
    }

    fun setInstalledQuery(text: String) {
        _state.update { it.copy(installedQuery = text) }
    }

    fun setOfficialQuery(text: String) {
        _state.update { it.copy(officialQuery = text) }
    }

    fun setPluginKindFilter(kind: String?) {
        _state.update { it.copy(pluginKindFilter = kind) }
    }

    fun setPluginMarketCategory(category: String?) {
        _state.update { it.copy(pluginMarketCategory = category) }
        searchPlugins(reset = true)
    }

    fun setPluginMarketSort(sort: MarketSort) {
        _state.update { it.copy(pluginMarketSort = sort) }
        searchPlugins(reset = true)
    }

    fun setPluginMarketFilter(filter: AppMarketFilter) {
        _state.update { it.copy(pluginMarketFilter = filter) }
        searchPlugins(reset = true)
    }

    /** 来源为空表示「全部可用来源」；弹窗确认时至少保留一个。 */
    fun setSelectedSources(sources: Set<String>) {
        _state.update { it.copy(selectedSources = sources) }
    }

    /** 旧市场页的来源切换入口，保留以兼容既有页面。 */
    fun toggleSource(key: String) {
        _state.update { state ->
            val next = if (key in state.selectedSources) {
                state.selectedSources - key
            } else {
                state.selectedSources + key
            }
            state.copy(selectedSources = next)
        }
    }

    fun setSkillInstallTarget(target: SkillInstallTarget) {
        _state.update { it.copy(skillInstallTarget = target) }
    }

    /** 从设置或运行时页跳来安装：切到插件 Tab 并预填 URL。 */
    fun openInstallUrlDialog(url: String) {
        _state.update { it.copy(tab = MarketTab.PLUGINS, prefillInstallUrl = url) }
    }

    /** 对话框已经打开，清掉一次性预填值。 */
    fun consumePrefill() {
        _state.update { it.copy(prefillInstallUrl = null) }
    }

    fun setQuery(text: String) {
        _state.update { it.copy(query = text) }
    }

    fun setCategory(id: String?) {
        _state.update { it.copy(selectedCategory = id) }
    }

    fun setPluginQuery(text: String) {
        _state.update { it.copy(pluginQuery = text) }
    }

    /**
     * 搜索技能市场。
     *
     * `provider_pages` 只填可用来源，每个都是第 1 页。填一个未注册或不可用的 key
     * 会被服务端判成 400，而界面上看不出是这个原因。
     */
    fun search(additional: Boolean = false) {
        val current = _state.value
        if (current.searching) return
        val conn = connection() ?: return
        val pages = if (additional) {
            skillNextPages.filterKeys { key ->
                current.searchableProviders.any { it.key == key }
            }
        } else {
            current.searchableProviders.associate { it.key to 1 }
        }
        if (pages.isEmpty()) {
            _state.update { it.copy(searchError = Texts.get(R.string.market_error_no_provider)) }
            return
        }
        _state.update {
            it.copy(
                searching = true,
                searchError = null,
                resultErrors = emptyList(),
                searched = if (additional) it.searched else false,
            )
        }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.marketSearch(
                        conn = conn,
                        query = current.query.trim(),
                        providerPages = pages,
                        limit = SEARCH_LIMIT,
                        lang = "zh",
                        category = current.selectedCategory,
                    )
                }
            }
                .onSuccess { response ->
                    val labelOf = current.providers.associate { it.key to it.label }
                    skillNextPages = response.byProvider
                        .filterValues { it.hasMore }
                        .mapValues { (key, _) -> (pages[key] ?: 1) + 1 }
                    _state.update { state ->
                        state.copy(
                            results = if (additional) state.results + response.results else response.results,
                            // 来源名换成中文标签：服务端给的是 key，界面上出现英文 key 没有意义。
                            resultErrors = response.errors.map { error ->
                                val label = labelOf[error.provider] ?: error.provider
                                Texts.get(
                                    R.string.market_error_provider_unavailable,
                                    label,
                                    error.message,
                                )
                            },
                            truncated = response.byProvider.values.any { page -> page.hasMore },
                            skillHasMore = skillNextPages.isNotEmpty(),
                            searching = false,
                            searched = true,
                        )
                    }
                }
                .onFailure { e ->
                    _state.update { it.copy(searching = false, searched = true, searchError = ErrorText.of(e)) }
                }
        }
    }

    fun loadMoreSkills() {
        if (_state.value.searching || !_state.value.skillHasMore) return
        search(additional = true)
    }

    /** 搜索在线插件市场。 */
    fun searchPlugins(reset: Boolean = true, force: Boolean = false) {
        val current = _state.value
        if (current.pluginSearching) return
        if (!reset && !current.pluginMarketHasMore) return
        val conn = connection() ?: return
        val page = if (reset) 1 else current.pluginMarketPage + 1
        _state.update {
            it.copy(
                pluginSearching = true,
                pluginError = null,
                pluginSearched = if (reset && !force) false else it.pluginSearched,
            )
        }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.pluginMarketSearch(
                        conn = conn,
                        search = current.pluginQuery.trim(),
                        pageNumber = page,
                        pageSize = PLUGIN_PAGE_SIZE,
                        category = current.pluginMarketCategory,
                        sortBy = current.pluginMarketSort.wire,
                        isFeatured = current.pluginMarketFilter == AppMarketFilter.FEATURED,
                        isTrending = current.pluginMarketFilter == AppMarketFilter.TRENDING,
                    )
                }
            }
                .onSuccess { response ->
                    _state.update { state ->
                        val next = if (reset) response.data.plugins else state.pluginResults + response.data.plugins
                        state.copy(
                            pluginResults = next,
                            pluginSearching = false,
                            pluginSearched = true,
                            pluginMarketPage = page,
                            pluginMarketTotal = response.data.total,
                            pluginMarketHasMore = next.size < response.data.total,
                        )
                    }
                }
                .onFailure { e ->
                    _state.update {
                        it.copy(
                            pluginSearching = false,
                            pluginSearched = true,
                            pluginError = Texts.get(
                                R.string.market_error_online_plugins,
                                ErrorText.of(e),
                            ),
                        )
                    }
                }
        }
    }

    fun loadMorePlugins() {
        searchPlugins(reset = false)
    }

    /**
     * 换算一条市场结果的落地地址，并把它交给 [onOpen]。
     *
     * QwenPaw 来源的 `source_url` 是安装用地址（`/skills/@owner/name`），
     * 平台前端只认 UUID，直接打开会落到「未找到技能详情」。这里先换一次；
     * 换不到就退回平台技能列表并在页面上说明原因。
     *
     * 解析期间记下这条结果的 `source`，界面据此把这一行的点击禁掉，
     * 避免连点产生多次并发解析。
     */
    fun openResult(result: MarketResultDto, onOpen: (String) -> Unit, onNote: (String) -> Unit) {
        if (_state.value.resolvingSource != null) return
        if (result.source != MarketLinkResolver.QWENPAW_SOURCE) {
            onOpen(normalizeUrl(result.sourceUrl))
            return
        }
        _state.update { it.copy(resolvingSource = result.source) }
        scope.launch {
            val outcome = linkResolver.landingUrl(result)
            _state.update { it.copy(resolvingSource = null) }
            when (outcome) {
                is MarketLinkResolver.Outcome.Direct -> onOpen(outcome.url)
                is MarketLinkResolver.Outcome.Fallback -> {
                    onNote(outcome.reason)
                    // 空地址表示这条结果没有可打开的地方，此时连提示都不必给跳转。
                    if (outcome.url.isNotBlank()) onOpen(outcome.url)
                }
            }
        }
    }

    // ---------- 安装与导入 ----------

    fun installPluginFromFile(source: SafZipSource) {
        val lease = installGate.tryAcquire("plugin:file:${source.fileName}")
        if (lease == null) {
            source.cleanup()
            return
        }
        installLease = lease
        pendingPluginSource = source
        pendingPluginUrl = null
        pendingPluginTargetId = null
        pendingPluginLabel = source.fileName
        doPluginInstall(force = false)
    }

    fun installPluginFromUrl(source: String) {
        val url = source.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            _state.update {
                it.copy(notice = Texts.get(R.string.market_error_install_url))
            }
            return
        }
        startPluginInstall(url = url, targetId = null, label = url)
    }

    /**
     * 所有安装入口的公共段：校验地址、抢许可、记住来源。
     *
     * [targetId] 指向列表里那张卡片（`official:*` / `market:*`）；文件与裸 URL
     * 安装没有对应条目，传 null，界面改在按钮行下方显示一行进度。
     */
    private fun startPluginInstall(url: String, targetId: String?, label: String) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            _state.update {
                it.copy(notice = Texts.get(R.string.market_error_install_url))
            }
            return
        }
        val lease = installGate.tryAcquire("plugin:url:$url") ?: return
        installLease = lease
        pendingPluginSource = null
        pendingPluginUrl = url
        pendingPluginTargetId = targetId
        pendingPluginLabel = label
        doPluginInstall(force = false)
    }

    fun forcePluginInstall() {
        // 冲突确认沿用安装时持有的租约，不再重新获取。
        if (installLease == null) return
        doPluginInstall(force = true)
    }

    private fun releaseInstallLease() {
        installGate.release(installLease)
        installLease = null
    }

    /** 只释放本任务持有的租约；字段可能已被后续安装换成新租约。 */
    private fun releaseLease(lease: InstallGate.Lease?) {
        installGate.release(lease)
        if (installLease === lease) installLease = null
    }

    private fun clearPendingPlugin() {
        pendingPluginSource?.cleanup()
        pendingPluginSource = null
        pendingPluginUrl = null
        pendingPluginTargetId = null
        pendingPluginLabel = null
    }

    private fun doPluginInstall(force: Boolean) {
        val conn = connection() ?: run {
            clearPendingPlugin()
            releaseInstallLease()
            return
        }
        val source = pendingPluginSource
        val url = pendingPluginUrl
        if (source == null && url.isNullOrBlank()) {
            releaseInstallLease()
            return
        }
        val label = pendingPluginLabel ?: source?.fileName ?: url.orEmpty()
        val targetId = pendingPluginTargetId
        val jobLease = installLease
        _state.update {
            it.copy(
                pluginInstall = PluginInstallUi(label = label, targetId = targetId),
                notice = null,
            )
        }
        installJob = scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    if (source != null) {
                        api.uploadPlugin(conn, source, force) { read, total ->
                            _state.update { state ->
                                state.copy(
                                    pluginInstall = state.pluginInstall?.copy(read = read, total = total),
                                )
                            }
                        }
                    } else {
                        api.installPlugin(conn, url.orEmpty(), force)
                    }
                }
                source?.cleanup()
                pendingPluginSource = null
                pendingPluginUrl = null
                pendingPluginTargetId = null
                pendingPluginLabel = null
                _state.update {
                    it.copy(
                        // 进度改在条目卡片里显示；安装结束就撤掉，成功与失败
                        // 都由 notice 告知，不再需要一个不能关的进度弹窗。
                        pluginInstall = null,
                        notice = if (result.loaded) {
                            Texts.get(
                                R.string.market_notice_plugin_installed,
                                result.name.ifBlank { result.id },
                            )
                        } else {
                            Texts.get(
                                R.string.market_notice_plugin_installed_restart,
                                result.name.ifBlank { result.id },
                            )
                        },
                        catalogLoaded = false,
                        installedLoaded = false,
                    )
                }
                ensureLoaded()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is ApiException && e.code == 409) {
                    // 同名冲突仍算占用：用户要在「覆盖 / 取消」之间选择。
                    // 依赖升级冲突没有待确认安装，handleInstallConflict 内部会释放。
                    handleInstallConflict(e, label)
                } else {
                    val message = ErrorText.of(e)
                    clearPendingPlugin()
                    _state.update {
                        it.copy(
                            pluginInstall = null,
                            notice = message,
                        )
                    }
                }
            } finally {
                if (_state.value.pluginInstall?.conflictSource == null) {
                    releaseLease(jobLease)
                }
                installJob = null
            }
        }
    }

    /**
     * 安装 409 的两种含义。
     *
     * 先判依赖升级：`DEPENDENCY_UPGRADE_REQUIRED` 带 `operation` 时，用户该去依赖升级页，
     * 显示成「覆盖安装」会把依赖冲突错误地引导成覆盖，装完仍然起不来。
     * 只有不是依赖冲突时才落到原有的同名冲突确认。
     */
    private fun handleInstallConflict(error: ApiException, label: String) {
        val detail = api.apiErrorDetailOf(error)
        val conflict = pluginConflictOf(detail)
        if (conflict is PluginConflict.DependencyUpgrade) {
            val message = detail?.message?.takeIf { it.isNotBlank() }
                ?: Texts.get(R.string.plugin_admin_market_dependency_message)
            clearPendingPlugin()
            // 依赖冲突没有待确认安装，立即释放，不阻塞其它安装。
            releaseInstallLease()
            if (conflict.operationId.isBlank()) {
                // 没有操作 id 就没有可打开的升级页，直接说明要去 Web 控制台。
                _state.update {
                    it.copy(
                        pluginInstall = null,
                        notice = Texts.get(R.string.plugin_admin_market_error_dependency_no_operation),
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        pluginInstall = null,
                        dependencyOperationId = conflict.operationId,
                        dependencyMessage = message,
                    )
                }
            }
            return
        }
        _state.update {
            it.copy(pluginInstall = it.pluginInstall?.copy(conflictSource = label))
        }
    }

    /** 界面消费掉依赖操作 id 后调用，避免返回市场时重复弹同一条。 */
    fun dismissDependencyConflict() {
        _state.update { it.copy(dependencyOperationId = null, dependencyMessage = null) }
    }

    /** 关闭安装结果弹窗。进行中的安装不允许关闭，避免状态被清掉而请求仍在跑。 */
    fun dismissPluginInstall() {
        val install = _state.value.pluginInstall ?: return
        if (install.stage == "installing" && install.conflictSource == null) return
        clearPendingPlugin()
        _state.update { it.copy(pluginInstall = null) }
        releaseInstallLease()
    }

    /** 从技能市场导入当前智能体。异步任务，1 秒轮询，离开页面时调用 [stopHubPolling]。 */
    fun startHubInstall(result: MarketResultDto) {
        val conn = connection() ?: return
        val url = result.sourceUrl.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            _state.update { it.copy(notice = Texts.get(R.string.market_error_no_import_url)) }
            return
        }
        scope.launch {
            try {
                val task = withContext(Dispatchers.IO) {
                    api.hubInstallStart(
                        conn = conn,
                        bundleUrl = url,
                        providerKey = result.source,
                        version = result.version.orEmpty(),
                    )
                }
                _state.update {
                    it.copy(
                        hubInstall = HubInstallUi(
                            taskId = task.taskId,
                            bundleUrl = url,
                            providerKey = result.source,
                            version = result.version.orEmpty(),
                            status = task.status,
                            error = task.error,
                        ),
                    )
                }
                pollHubInstall(task.taskId)
            } catch (e: Exception) {
                _state.update {
                    it.copy(notice = Texts.get(R.string.market_error_import, ErrorText.of(e)))
                }
            }
        }
    }

    /** 安装队列：切换页签不清空，逐条更新状态。 */
    fun enqueueSkillInstall(result: MarketResultDto, target: SkillInstallTarget) {
        val conn = connection() ?: return
        val url = result.sourceUrl.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            _state.update { it.copy(notice = Texts.get(R.string.market_error_no_import_url)) }
            return
        }
        val id = java.util.UUID.randomUUID().toString()
        val task = SkillInstallTaskUi(
            id = id,
            label = result.name.ifBlank { result.slug },
            target = target,
            bundleUrl = url,
            providerKey = result.source,
            version = result.version.orEmpty(),
            stage = "running",
            status = "pending",
        )
        _state.update { it.copy(skillQueue = it.skillQueue + task) }
        runSkillTask(conn, task)
    }

    private fun runSkillTask(conn: Connection, task: SkillInstallTaskUi) {
        scope.launch {
            try {
                if (task.target == SkillInstallTarget.POOL) {
                    val payload = withContext(Dispatchers.IO) {
                        api.importPoolSkill(
                            conn = conn,
                            bundleUrl = task.bundleUrl,
                            providerKey = task.providerKey,
                            version = task.version,
                            targetName = task.label,
                        )
                    }
                    updateSkillTask(task.id) {
                        it.copy(stage = "done", status = "completed", result = null)
                    }
                    _state.update { it.copy(notice = Texts.get(R.string.extensions_skills_pool_imported, task.label)) }
                } else {
                    val started = withContext(Dispatchers.IO) {
                        api.hubInstallStart(
                            conn = conn,
                            bundleUrl = task.bundleUrl,
                            providerKey = task.providerKey,
                            version = task.version,
                        )
                    }
                    skillServerTaskIds[task.id] = started.taskId
                    updateSkillTask(task.id) { it.copy(status = started.status, error = started.error) }
                    pollSkillTask(conn, task.id, started.taskId)
                }
            } catch (e: Exception) {
                updateSkillTask(task.id) {
                    it.copy(stage = "failed", status = "failed", error = ErrorText.of(e))
                }
            }
        }
    }

    private suspend fun pollSkillTask(conn: Connection, localId: String, serverId: String) {
        repeat(90) {
            delay(1_000)
            val current = _state.value.skillQueue.firstOrNull { it.id == localId } ?: return
            if (current.stage == "cancelled") return
            val status = runCatching {
                withContext(Dispatchers.IO) { api.hubInstallStatus(conn, serverId) }
            }.getOrNull() ?: return@repeat
            updateSkillTask(localId) {
                it.copy(
                    status = status.status,
                    error = status.error,
                    result = status.result,
                    stage = if (status.isTerminal) {
                        if (status.status == "failed") "failed" else "done"
                    } else {
                        "running"
                    },
                )
            }
            if (status.isTerminal) return
        }
        updateSkillTask(localId) {
            it.copy(stage = "failed", status = "timeout", error = Texts.get(R.string.extensions_skills_timeout))
        }
    }

    private fun updateSkillTask(id: String, transform: (SkillInstallTaskUi) -> SkillInstallTaskUi) {
        _state.update { state ->
            state.copy(skillQueue = state.skillQueue.map { if (it.id == id) transform(it) else it })
        }
    }

    fun cancelSkillTask(id: String) {
        val task = _state.value.skillQueue.firstOrNull { it.id == id } ?: return
        val conn = connection()
        val serverId = skillServerTaskIds[id]
        if (conn != null && serverId != null) {
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { api.hubInstallCancel(conn, serverId) } }
            }
        }
        updateSkillTask(id) { it.copy(stage = "cancelled", status = "cancelled") }
        if (task.target == SkillInstallTarget.POOL) {
            updateSkillTask(id) { it.copy(stage = "cancelled", status = "cancelled") }
        }
    }

    fun retrySkillTask(id: String) {
        val task = _state.value.skillQueue.firstOrNull { it.id == id } ?: return
        val conn = connection() ?: return
        _state.update { state ->
            state.copy(skillQueue = state.skillQueue.filterNot { it.id == id })
        }
        val retry = task.copy(
            id = java.util.UUID.randomUUID().toString(),
            stage = "running",
            status = "pending",
            error = null,
            result = null,
        )
        _state.update { it.copy(skillQueue = it.skillQueue + retry) }
        runSkillTask(conn, retry)
    }

    fun clearFinishedSkillTasks() {
        _state.update { state -> state.copy(skillQueue = state.skillQueue.filter { it.busy }) }
    }

    fun cancelHubInstall() {
        val conn = connection() ?: return
        val taskId = _state.value.hubInstall?.taskId ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.hubInstallCancel(conn, taskId) } }
        }
    }

    fun dismissHubInstall() {
        hubPollJob?.cancel()
        _state.update { it.copy(hubInstall = null) }
    }

    fun stopHubPolling() {
        hubPollJob?.cancel()
    }

    private fun pollHubInstall(taskId: String) {
        val conn = connection() ?: return
        hubPollJob?.cancel()
        hubPollJob = scope.launch {
            repeat(600) {
                delay(1_000)
                val task = runCatching {
                    withContext(Dispatchers.IO) { api.hubInstallStatus(conn, taskId) }
                }.getOrNull() ?: return@repeat
                _state.update {
                    it.copy(
                        hubInstall = it.hubInstall?.copy(
                            status = task.status,
                            error = task.error,
                            result = task.result,
                        ),
                    )
                }
                if (task.isTerminal) return@launch
            }
        }
    }

    fun dismissNotice() {
        _state.update { it.copy(notice = null) }
    }

    fun clear() {
        installJob?.cancel()
        installJob = null
        hubPollJob?.cancel()
        clearPendingPlugin()
        releaseInstallLease()
        _state.value = MarketUiState()
    }

    override fun close() {
        clear()
        scope.cancel()
    }

    /** 地址两侧的空白会让 `Uri.parse` 得出一个打不开的 URL。 */
    private fun normalizeUrl(url: String): String = url.trim()

    companion object {
        /** 每个来源取的条数。服务端上限 50，取 20 是为了让三个来源加起来仍能一屏看完。 */
        const val SEARCH_LIMIT = 20

        /** 在线插件市场的每页条数。 */
        const val PLUGIN_PAGE_SIZE = 20
    }
}
