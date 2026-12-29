package io.qwenpaw.node.ui.localplugin

import android.content.Context
import android.net.Uri
import io.qwenpaw.node.BuildConfig
import io.qwenpaw.node.R
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.localplugin.index.IndexFetchResult
import io.qwenpaw.node.localplugin.index.PluginIndexClient
import io.qwenpaw.node.localplugin.index.PluginIndexEntry
import io.qwenpaw.node.localplugin.index.PluginSource
import io.qwenpaw.node.localplugin.index.PluginSourceStore
import io.qwenpaw.node.localplugin.index.officialSource
import io.qwenpaw.node.localplugin.install.InstallResult
import io.qwenpaw.node.localplugin.install.PluginInstaller
import io.qwenpaw.node.localplugin.install.ZipExtractor
import io.qwenpaw.node.localplugin.install.ZipSource
import io.qwenpaw.node.localplugin.manifest.PluginManifestParseResult
import io.qwenpaw.node.localplugin.manifest.PluginManifestParser
import io.qwenpaw.node.localplugin.registry.PluginPageRef
import io.qwenpaw.node.localplugin.registry.PluginRegistry
import io.qwenpaw.node.localplugin.store.InstalledPlugin
import io.qwenpaw.node.localplugin.store.PluginDataStore
import io.qwenpaw.node.localplugin.store.PluginStore
import io.qwenpaw.node.ui.common.ScopedComponent
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 一个索引来源的加载状态。
 *
 * 每个来源各持一份：拉取、失败、条目都只落在自己的份里，界面按来源分区展示，
 * 绝不把多个来源的插件混成一张列表——两家索引同 id 的条目未必是同一个东西。
 */
data class SourceMarketState(
    val sourceId: String,
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    val entries: List<PluginIndexEntry> = emptyList(),
    val fetchedAt: Long = 0L,
)

/**
 * 一次安装的进度与冲突状态。
 *
 * [read]/[total] 在下载阶段是字节数，进入安装阶段后按百分比（total=100）展示；
 * [conflict] 非空表示安装器要求二次确认（同名覆盖或跨来源替换），界面据它弹覆盖对话框。
 */
data class InstallProgress(
    val label: String,
    val read: Long = 0L,
    val total: Long? = null,
    val error: String? = null,
    val conflict: InstalledPlugin? = null,
    val conflictCode: String? = null,
)

/** 安装前的权限确认。用户同意后才真正调用安装器。 */
data class PermissionPrompt(
    val pluginName: String,
    val permissions: List<String>,
)

/** 插件管理与市场页共用的状态。 */
data class LocalPluginUiState(
    val installed: List<InstalledPlugin> = emptyList(),
    val sources: List<PluginSource> = emptyList(),
    val market: Map<String, SourceMarketState> = emptyMap(),
    val installing: InstallProgress? = null,
    val permissionPrompt: PermissionPrompt? = null,
    val notice: String? = null,
    val error: String? = null,
    /** 每个插件的本地数据体积，懒加载；值为 0 表示没有数据文件。 */
    val dataSizes: Map<String, Long> = emptyMap(),
)

/**
 * 端内插件管理与插件市场的状态机。
 *
 * 安装链路统一走「下载 / 读盘 → 解包读 manifest 弹权限 → 调用安装器」三步：
 * 权限对话框展示的是 manifest 里真实声明的权限，而不是安装完成后的回填。
 * 安装器返回 NeedsConfirmation 时缓存同一份 bytes，用户确认后以 isUpdate=true 重试，
 * 不再重复下载。
 *
 * 不持有 payload（管理页用不到）；Bridge 数据上传 / 恢复依赖 QwenPawApi 的连接信息，
 * 当前构造不注入，暂以提示「只能保存在本机」占位，待主流程接线后再落地。
 */
class LocalPluginViewModel(
    private val context: Context,
    private val store: PluginStore,
    private val registry: PluginRegistry,
    private val sourceStore: PluginSourceStore,
    private val installer: PluginInstaller,
    private val indexClient: PluginIndexClient,
    private val dataStore: PluginDataStore,
    private val connection: () -> Connection? = { null },
    private val api: QwenPawApi? = null,
    private val zipSource: ZipSource = ZipSource(context),
    private val client: OkHttpClient = newPluginHttpClient(),
) : ScopedComponent {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(LocalPluginUiState())
    val state: StateFlow<LocalPluginUiState> = _state.asStateFlow()

    /** 已下载但尚未落地的安装包；用于权限确认与冲突覆盖时复用同一份字节。 */
    private var pendingInstall: PendingInstall? = null

    private data class PendingInstall(
        val bytes: ByteArray,
        val sourceId: String,
        val sourceUrl: String?,
        val expectedSha256: String?,
        val label: String,
    )

    init {
        val sources = sourceStore.ensureOfficial(officialSource(BuildConfig.PLUGIN_INDEX_URL))
        _state.update { it.copy(installed = store.list(), sources = sources) }
        scope.launch {
            store.state.collect { installed ->
                _state.update { it.copy(installed = installed) }
                refreshDataSizes()
            }
        }
    }

    // ---------- 市场 ----------

    /** 刷新来源索引；[sourceId] 为 null 时刷新全部启用的来源。 */
    fun refreshMarket(sourceId: String? = null) {
        val targets = _state.value.sources.filter {
            it.enabled && (sourceId == null || it.id == sourceId)
        }
        targets.forEach(::fetchSource)
    }

    fun addSource(title: String, url: String) {
        sourceStore.add(title, url)
            .onSuccess { source ->
                reloadSources()
                _state.update { it.copy(notice = context.getString(R.string.local_plugin_source_added)) }
                fetchSource(source)
            }
            .onFailure { e ->
                _state.update { it.copy(error = e.message ?: context.getString(R.string.local_plugin_source_url_hint)) }
            }
    }

    fun removeSource(id: String) {
        // 官方源不可删除；界面不会为非官方以外的来源提供删除入口。
        if (!sourceStore.remove(id)) return
        reloadSources()
        _state.update { s -> s.copy(market = s.market - id) }
    }

    private fun fetchSource(source: PluginSource) {
        if (_state.value.market[source.id]?.loading == true) return
        _state.update { s ->
            val prev = s.market[source.id] ?: SourceMarketState(source.id)
            s.copy(market = s.market + (source.id to prev.copy(sourceId = source.id, loading = true, error = null)))
        }
        scope.launch {
            val result = indexClient.fetch(source)
            _state.update { s ->
                val prev = s.market[source.id] ?: SourceMarketState(source.id)
                val next = when (result) {
                    is IndexFetchResult.Success -> prev.copy(
                        loading = false,
                        loaded = true,
                        error = null,
                        entries = result.entries,
                        fetchedAt = result.fetchedAt,
                    )
                    is IndexFetchResult.Failure -> prev.copy(
                        loading = false,
                        loaded = true,
                        error = result.message,
                    )
                }
                s.copy(market = s.market + (source.id to next))
            }
        }
    }

    // ---------- 安装入口 ----------

    fun installFromIndex(sourceId: String, entry: PluginIndexEntry) {
        if (entry.url.isBlank()) {
            _state.update { it.copy(error = context.getString(R.string.local_plugin_install_failed, entry.name)) }
            return
        }
        startDownloadInstall(
            label = entry.name.ifBlank { entry.id },
            url = entry.url,
            sourceId = sourceId.ifBlank { "index" },
            sourceUrl = entry.url,
            expectedSha256 = entry.sha256.takeIf { it.isNotBlank() },
        )
    }

    fun installUrl(url: String) {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            _state.update { it.copy(error = context.getString(R.string.local_plugin_install_failed, trimmed)) }
            return
        }
        startDownloadInstall(
            label = trimmed,
            url = trimmed,
            sourceId = "url",
            sourceUrl = trimmed,
            expectedSha256 = null,
        )
    }

    fun installZip(uri: Uri) {
        _state.update { it.copy(installing = InstallProgress(label = uri.lastPathSegment ?: "plugin.zip"), error = null, notice = null) }
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { zipSource.readZip(uri) }
                prepareAndPrompt(bytes, "local", null, null, uri.lastPathSegment ?: "plugin.zip")
            } catch (e: Exception) {
                _state.update { it.copy(installing = it.installing?.copy(error = e.message ?: context.getString(R.string.local_plugin_error_read))) }
            }
        }
    }

    private fun startDownloadInstall(
        label: String,
        url: String,
        sourceId: String,
        sourceUrl: String?,
        expectedSha256: String?,
    ) {
        _state.update { it.copy(installing = InstallProgress(label = label), error = null, notice = null) }
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    downloadZip(url) { read, total -> updateDownloadProgress(read, total) }
                }
                prepareAndPrompt(bytes, sourceId, sourceUrl, expectedSha256, label)
            } catch (e: Exception) {
                _state.update { it.copy(installing = it.installing?.copy(error = e.message ?: context.getString(R.string.local_plugin_error_download))) }
            }
        }
    }

    private fun downloadZip(url: String, onProgress: (Long, Long?) -> Unit): ByteArray {
        val request = runCatching { Request.Builder().url(url).get().build() }
            .getOrElse { throw IllegalArgumentException(context.getString(R.string.local_plugin_error_bad_url)) }
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            val body = response.body ?: throw IllegalStateException(context.getString(R.string.local_plugin_error_empty_zip))
            val total = body.contentLength().takeIf { it > 0 }
            if (total != null && total > ZipExtractor.MAX_ARCHIVE_BYTES) {
                throw IllegalStateException(context.getString(R.string.local_plugin_error_zip_too_large))
            }
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            var read = 0L
            body.byteStream().use { stream ->
                while (true) {
                    val n = stream.read(buffer)
                    if (n < 0) break
                    read += n
                    if (read > ZipExtractor.MAX_ARCHIVE_BYTES) throw IllegalStateException(context.getString(R.string.local_plugin_error_zip_too_large))
                    out.write(buffer, 0, n)
                    onProgress(read, total)
                }
            }
            return out.toByteArray()
        }
    }

    private fun updateDownloadProgress(read: Long, total: Long?) {
        _state.update { s ->
            s.copy(installing = s.installing?.copy(read = read, total = total))
        }
    }

    /**
     * 解包读 manifest，决定是否需要弹权限。
     *
     * 需要权限时把 bytes 缓存进 [pendingInstall]，等用户在对话框点同意后再安装；
     * 不需要权限（或无 manifest 可读）时直接调用安装器，由它给出详细错误。
     */
    private suspend fun prepareAndPrompt(
        bytes: ByteArray,
        sourceId: String,
        sourceUrl: String?,
        expectedSha256: String?,
        label: String,
    ) {
        val inspect = withContext(Dispatchers.IO) { inspectManifest(bytes) }
        val pending = PendingInstall(bytes, sourceId, sourceUrl, expectedSha256, label)
        if (inspect != null && inspect.second.isNotEmpty()) {
            pendingInstall = pending
            _state.update {
                it.copy(
                    installing = null,
                    permissionPrompt = PermissionPrompt(pluginName = inspect.first, permissions = inspect.second),
                )
            }
        } else {
            runInstall(pending, isUpdate = false)
        }
    }

    /** 返回 (显示名, 权限 wire 列表)；任意一步失败都返回 null 交由安装器判定。 */
    private fun inspectManifest(bytes: ByteArray): Pair<String, List<String>>? {
        val tmp = File(context.cacheDir, "plugin-inspect-${UUID.randomUUID()}")
        return try {
            when (ZipExtractor.extract(bytes, tmp)) {
                is ZipExtractor.Result.Failure -> null
                ZipExtractor.Result.Success -> {
                    val manifestFile = File(tmp, PluginInstaller.MANIFEST_FILE)
                    if (!manifestFile.isFile) return null
                    val parsed = PluginManifestParser().parse(manifestFile.readBytes())
                    val manifest = (parsed as? PluginManifestParseResult.Success)?.manifest ?: return null
                    manifest.name.ifBlank { manifest.id } to manifest.permissions.map { it.wire }
                }
            }
        } catch (e: Exception) {
            null
        } finally {
            tmp.deleteRecursively()
        }
    }

    private fun runInstall(pending: PendingInstall, isUpdate: Boolean) {
        _state.update { it.copy(installing = InstallProgress(label = pending.label), error = null) }
        scope.launch {
            val result = installer.installZip(
                bytes = pending.bytes,
                sourceId = pending.sourceId,
                sourceUrl = pending.sourceUrl,
                expectedSha256 = pending.expectedSha256,
                isUpdate = isUpdate,
            ) { fraction ->
                _state.update { s ->
                    s.copy(installing = s.installing?.copy(read = (fraction * 100).toLong(), total = 100L))
                }
            }
            when (result) {
                is InstallResult.Success -> {
                    pendingInstall = null
                    withContext(Dispatchers.IO) { registry.refresh() }
                    _state.update { it.copy(installing = null, notice = context.getString(R.string.local_plugin_install_done)) }
                    refreshDataSizes()
                }
                is InstallResult.Failure -> {
                    pendingInstall = null
                    _state.update { s -> s.copy(installing = s.installing?.copy(error = result.message)) }
                }
                is InstallResult.NeedsConfirmation -> {
                    pendingInstall = pending
                    _state.update { s -> s.copy(installing = s.installing?.copy(conflict = result.existing, conflictCode = result.code)) }
                }
            }
        }
    }

    /**
     * 用户在权限对话框点「同意」或在冲突对话框点「覆盖」时调用。
     *
     * [continueAction] 供界面在确认后做后续动作（例如关闭自身弹窗），与安装本身无关。
     * 权限阶段用 isUpdate=false 首次安装；冲突阶段复用缓存的 bytes 以 isUpdate=true 重试。
     */
    fun confirmInstall(continueAction: () -> Unit = {}) {
        if (_state.value.permissionPrompt != null) {
            _state.update { it.copy(permissionPrompt = null) }
            pendingInstall?.let { runInstall(it, isUpdate = false) }
            continueAction()
            return
        }
        if (_state.value.installing?.conflict != null) {
            pendingInstall?.let { runInstall(it, isUpdate = true) }
            continueAction()
        }
    }

    fun dismissPrompt() {
        pendingInstall = null
        _state.update { it.copy(permissionPrompt = null, installing = null) }
    }

    fun dismissInstall() {
        pendingInstall = null
        _state.update { it.copy(installing = null) }
    }

    // ---------- 已安装管理 ----------

    fun setEnabled(id: String, enabled: Boolean) {
        if (store.setEnabled(id, enabled)) {
            registry.refresh()
        } else {
            _state.update { it.copy(error = context.getString(R.string.local_plugin_error_toggle)) }
        }
    }

    fun uninstall(id: String) {
        if (store.uninstall(id)) {
            registry.refresh()
            refreshDataSizes()
        } else {
            _state.update { it.copy(error = context.getString(R.string.local_plugin_error_uninstall)) }
        }
    }

    /** 每个插件可打开的页面，供管理页「详情」列出来源与入口。 */
    fun pagesFor(pluginId: String): List<PluginPageRef> =
        registry.state.value.pages.filter { it.pluginId == pluginId }

    /** 重新统计各插件本地数据体积。 */
    fun refreshDataSizes() {
        val sizes = store.list().associate { it.id to dataStore.sizeBytes(it.id) }
        _state.update { it.copy(dataSizes = sizes) }
    }

    // ---------- 插件数据（Bridge 待接入） ----------

    fun uploadPluginData(pluginId: String, scopeName: String) {
        val api = api
        val conn = connection()
        if (api == null || conn == null) {
            _state.update { it.copy(notice = context.getString(R.string.local_plugin_data_bridge_unavailable)) }
            return
        }
        scope.launch {
            val result = runCatching {
                val bytes = withContext(Dispatchers.IO) { dataStore.exportJson(pluginId).toByteArray() }
                withContext(Dispatchers.IO) { api.uploadBridgePluginData(conn, pluginId, scopeName, bytes) }
            }
            _state.update {
                it.copy(
                    notice = if (result.isSuccess) {
                        context.getString(R.string.local_plugin_data_upload_done)
                    } else {
                        null
                    },
                    error = result.exceptionOrNull()?.message
                        ?: if (result.isSuccess) null else context.getString(R.string.local_plugin_data_bridge_unavailable),
                )
            }
        }
    }

    fun downloadPluginData(pluginId: String, scopeName: String) {
        val api = api
        val conn = connection()
        if (api == null || conn == null) {
            _state.update { it.copy(notice = context.getString(R.string.local_plugin_data_bridge_unavailable)) }
            return
        }
        scope.launch {
            val result = runCatching {
                val request = api.bridgePluginDataRequest(conn, pluginId, scopeName)
                withContext(Dispatchers.IO) {
                    client.newCall(request).execute().use { response ->
                        if (response.code == 404) return@use null
                        if (!response.isSuccessful) error("HTTP ${response.code}")
                        response.body?.bytes() ?: error("empty body")
                    }
                }
            }
            val bytes = result.getOrNull()
            if (bytes == null) {
                _state.update {
                    it.copy(
                        notice = null,
                        error = if (result.isSuccess) {
                            context.getString(R.string.local_plugin_data_bridge_empty)
                        } else {
                            result.exceptionOrNull()?.message
                        },
                    )
                }
                return@launch
            }
            val imported = withContext(Dispatchers.IO) {
                dataStore.importJson(pluginId, bytes.toString(Charsets.UTF_8))
            }
            refreshDataSizes()
            _state.update {
                it.copy(
                    notice = if (imported) context.getString(R.string.local_plugin_data_download_done) else null,
                    error = if (imported) null else context.getString(R.string.local_plugin_data_invalid),
                )
            }
        }
    }

    fun dismissNotice() {
        _state.update { it.copy(notice = null) }
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    private fun reloadSources() {
        _state.update { it.copy(sources = sourceStore.load()) }
    }

    override fun close() {
        scope.cancel()
    }
}

/** 安装包下载专用的独立客户端；超时比普通 API 略长，避免大包在慢网下被截断。 */
private fun newPluginHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(30, TimeUnit.SECONDS)
    .readTimeout(60, TimeUnit.SECONDS)
    .build()
