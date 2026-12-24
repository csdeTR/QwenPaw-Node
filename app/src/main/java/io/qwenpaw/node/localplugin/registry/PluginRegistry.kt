package io.qwenpaw.node.localplugin.registry

import io.qwenpaw.node.localplugin.handlers.HandlerMatcher
import io.qwenpaw.node.localplugin.manifest.PluginManifestParseResult
import io.qwenpaw.node.localplugin.manifest.PluginManifestParser
import io.qwenpaw.node.localplugin.model.Placement
import io.qwenpaw.node.localplugin.model.PluginHandlers
import io.qwenpaw.node.localplugin.store.InstalledPlugin
import io.qwenpaw.node.localplugin.store.PluginStore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** 一个可路由到的插件页面；同一页面按 placement 会出现多条。 */
data class PluginPageRef(
    val pluginId: String,
    val pluginName: String,
    val pageId: String,
    val title: String,
    val iconFile: String?,
    val placement: Placement,
    val sourceId: String,
)

data class PluginSnapshot(
    val installed: List<InstalledPlugin> = emptyList(),
    val pages: List<PluginPageRef> = emptyList(),
)

/**
 * 已安装插件的只读视图。
 *
 * 构造时订阅 [PluginStore.state]，安装、启停、卸载后自动重建快照，UI 不必手动
 * 通知。manifest 解析失败或入口文件缺失的插件会被跳过：注册表不能让一个坏插件
 * 阻止其他插件显示。
 */
class PluginRegistry(
    private val store: PluginStore,
    private val parser: PluginManifestParser = PluginManifestParser(),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {

    private data class PageBinding(
        val page: PluginPageRef,
        val handlers: PluginHandlers,
    )

    private val _state = MutableStateFlow(PluginSnapshot())
    val state: StateFlow<PluginSnapshot> = _state.asStateFlow()

    @Volatile
    private var bindings: List<PageBinding> = emptyList()

    init {
        refresh()
        scope.launch {
            store.state.collect { refresh() }
        }
    }

    @Synchronized
    fun refresh() {
        val installed = store.list()
        val pages = mutableListOf<PluginPageRef>()
        val nextBindings = mutableListOf<PageBinding>()
        for (plugin in installed.filter { it.enabled }) {
            val dir = store.activeDir(plugin.id) ?: continue
            val manifestFile = File(dir, "plugin.json")
            if (!manifestFile.isFile) continue
            val result = runCatching { parser.parse(manifestFile.readBytes()) }.getOrNull()
            val manifest = (result as? PluginManifestParseResult.Success)?.manifest ?: continue
            if (manifest.id != plugin.id) continue
            for (page in manifest.pages) {
                val entryFile = File(dir, page.entry)
                if (!entryFile.isFile) continue
                for (placement in page.placements) {
                    val ref = PluginPageRef(
                        pluginId = plugin.id,
                        pluginName = plugin.name.ifBlank { manifest.name },
                        pageId = page.id,
                        title = page.title.ifBlank { page.id },
                        iconFile = resolveIcon(dir, page.icon.ifBlank { manifest.icon }),
                        placement = placement,
                        sourceId = plugin.sourceId,
                    )
                    pages += ref
                    nextBindings += PageBinding(ref, manifest.handlers)
                }
            }
        }
        bindings = nextBindings
        _state.value = PluginSnapshot(installed = installed, pages = pages)
    }

    fun pagesFor(placement: Placement): List<PluginPageRef> =
        state.value.pages.filter { it.placement == placement }

    fun pagesFor(placement: String): List<PluginPageRef> =
        Placement.fromWire(placement)?.let { pagesFor(it) }.orEmpty()

    fun matchCode(language: String): List<PluginPageRef> {
        if (language.isBlank()) return emptyList()
        return bindings
            .filter { HandlerMatcher.matchesCode(it.handlers, language) }
            .map { it.page }
            .distinctBy { it.pluginId to it.pageId }
    }

    fun matchMime(mime: String): List<PluginPageRef> {
        val text = mime.trim()
        if (text.isEmpty()) return emptyList()
        return bindings
            .filter { HandlerMatcher.matchesMime(it.handlers, text) }
            .map { it.page }
            .distinctBy { it.pluginId to it.pageId }
    }

    /** 代码块与附件入口共用：语言或 MIME 任一命中即可。 */
    fun matchHandlers(language: String?, mime: String?): List<PluginPageRef> {
        val result = LinkedHashMap<Pair<String, String>, PluginPageRef>()
        if (!language.isNullOrBlank()) {
            matchCode(language).forEach { result[it.pluginId to it.pageId] = it }
        }
        if (!mime.isNullOrBlank()) {
            matchMime(mime).forEach { result[it.pluginId to it.pageId] = it }
        }
        return result.values.toList()
    }

    fun tabCandidates(): List<PluginPageRef> = pagesFor(Placement.TAB)

    fun page(pluginId: String, pageId: String): PluginPageRef? =
        state.value.pages.firstOrNull { it.pluginId == pluginId && it.pageId == pageId }

    fun isTabPageAvailable(pluginId: String, pageId: String): Boolean =
        state.value.pages.any {
            it.pluginId == pluginId && it.pageId == pageId && it.placement == Placement.TAB
        }

    fun close() {
        scope.cancel()
    }

    private fun resolveIcon(pluginDir: File, path: String): String? {
        if (path.isBlank()) return null
        return runCatching {
            val root = pluginDir.canonicalFile
            val file = File(pluginDir, path).canonicalFile
            if (file.path.startsWith(root.path + File.separator) && file.isFile) file.absolutePath else null
        }.getOrNull()
    }
}
