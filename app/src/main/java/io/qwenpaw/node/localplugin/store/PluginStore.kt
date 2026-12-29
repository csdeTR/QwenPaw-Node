package io.qwenpaw.node.localplugin.store

import android.content.Context
import io.qwenpaw.node.localplugin.model.isSafePluginId
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** 已安装插件的一条注册记录。 */
@Serializable
data class InstalledPlugin(
    val id: String = "",
    val name: String = "",
    val version: String = "",
    val activeVersion: String = "",
    val enabled: Boolean = true,
    val sourceId: String = "",
    val grantedPermissions: List<String> = emptyList(),
    val installedAt: Long = 0L,
    val updatedAt: Long = 0L,
    val iconPath: String? = null,
    /** 详情弹窗里选定的默认页面；空串表示未设置。 */
    val defaultPageId: String = "",
)

@Serializable
private data class PluginRegistryFile(
    val format: Int = 1,
    val plugins: List<InstalledPlugin> = emptyList(),
)

/**
 * 已安装插件清单与版本目录管理。
 *
 * registry.json 采用 `.tmp` + rename 原子写入；所有读写都在同一把锁内完成，
 * UI 通过 [state] 订阅，安装、启停、卸载后自动刷新。旧版本目录保留，供安装器
 * 回滚或开发者模式降级。
 */
class PluginStore(context: Context) {

    private val appContext = context.applicationContext

    val baseDirectory: File = File(appContext.filesDir, BASE_DIR_NAME)
    val registryFile: File = File(baseDirectory, REGISTRY_FILE)
    val stagingDirectory: File = File(baseDirectory, STAGING_DIR)
    val dataDirectory: File = File(baseDirectory, DATA_DIR)

    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _state = MutableStateFlow<List<InstalledPlugin>>(emptyList())
    val state: StateFlow<List<InstalledPlugin>> = _state.asStateFlow()

    init {
        synchronized(lock) {
            baseDirectory.mkdirs()
            stagingDirectory.mkdirs()
            dataDirectory.mkdirs()
            _state.value = readRegistryLocked()
        }
    }

    fun list(): List<InstalledPlugin> = _state.value

    fun find(id: String): InstalledPlugin? = _state.value.firstOrNull { it.id == id }

    /** 新增或覆盖一条记录；返回 false 表示写盘失败。 */
    fun install(entry: InstalledPlugin): Boolean {
        return synchronized(lock) {
            val activeVersion = entry.activeVersion.ifBlank { entry.version }
            if (!isSafePluginId(entry.id) || !isSafeVersion(entry.version) || !isSafeVersion(activeVersion)) {
                return@synchronized false
            }
            val current = readRegistryLocked().toMutableList()
            val index = current.indexOfFirst { it.id == entry.id }
            val existing = current.getOrNull(index)
            val normalized = entry.copy(
                activeVersion = activeVersion,
                defaultPageId = entry.defaultPageId.ifBlank { existing?.defaultPageId.orEmpty() },
            )
            if (index >= 0) current[index] = normalized else current += normalized
            if (!writeRegistryLocked(current)) return@synchronized false
            _state.value = sortPlugins(current)
            true
        }
    }

    fun setEnabled(id: String, enabled: Boolean): Boolean {
        return synchronized(lock) {
            val current = readRegistryLocked()
            if (current.none { it.id == id }) return@synchronized false
            val updated = current.map {
                if (it.id == id) it.copy(enabled = enabled, updatedAt = System.currentTimeMillis()) else it
            }
            if (!writeRegistryLocked(updated)) return@synchronized false
            _state.value = sortPlugins(updated)
            true
        }
    }

    /** 设置详情弹窗里的默认页面；[pageId] 为空表示清除。 */
    fun setDefaultPage(id: String, pageId: String): Boolean {
        if (!isSafePluginId(id)) return false
        return synchronized(lock) {
            val current = readRegistryLocked()
            if (current.none { it.id == id }) return@synchronized false
            val updated = current.map {
                if (it.id == id) it.copy(defaultPageId = pageId.trim()) else it
            }
            if (!writeRegistryLocked(updated)) return@synchronized false
            _state.value = sortPlugins(updated)
            true
        }
    }

    /**
     * 卸载插件。
     *
     * 先写 registry 再删目录：写盘失败时插件仍然完整可用，不会出现“列表里没了、
     * 文件也删了”的半卸载状态。目录删除是同步的，但插件体积小，调用方本就应在
     * IO 线程执行。
     */
    fun uninstall(id: String, keepData: Boolean = false): Boolean {
        return synchronized(lock) {
            if (!isSafePluginId(id)) return@synchronized false
            val current = readRegistryLocked()
            if (current.none { it.id == id }) return@synchronized false
            val updated = current.filterNot { it.id == id }
            if (!writeRegistryLocked(updated)) return@synchronized false
            _state.value = sortPlugins(updated)
            pluginDirectory(id).deleteRecursively()
            if (!keepData) File(dataDirectory, "$id.json").delete()
            true
        }
    }

    fun activeDir(id: String): File? {
        val entry = find(id) ?: return null
        val version = entry.activeVersion.ifBlank { entry.version }
        if (!isSafeVersion(version)) return null
        return File(pluginDirectory(id), version).takeIf { it.isDirectory }
    }

    fun pluginDirectory(id: String): File {
        require(isSafePluginId(id)) { "invalid plugin id: $id" }
        return File(baseDirectory, id)
    }

    fun versionDir(id: String, version: String): File {
        require(isSafeVersion(version)) { "invalid plugin version: $version" }
        return File(pluginDirectory(id), version)
    }

    /**
     * 启动清理：删除残留的 `.staging` 与没有 registry 记录的插件目录。
     *
     * 用户数据目录不清理：插件被卸载后是否保留数据由 [uninstall] 的 keepData 决定，
     * 这里不能替用户做“删除知识库”这种不可逆选择。
     */
    fun cleanupOrphans() {
        synchronized(lock) {
            stagingDirectory.deleteRecursively()
            stagingDirectory.mkdirs()
            val known = _state.value.map { it.id }.toSet()
            baseDirectory.listFiles()?.forEach { child ->
                if (!child.isDirectory) return@forEach
                if (child.name == STAGING_DIR || child.name == DATA_DIR) return@forEach
                if (child.name !in known) {
                    child.deleteRecursively()
                    return@forEach
                }
                // 安装过程中崩溃可能留下 <version>.tmp；启动时重来一次即可。
                child.listFiles()?.filter { it.isDirectory && it.name.endsWith(".tmp") }
                    ?.forEach { it.deleteRecursively() }
            }
        }
    }

    private fun readRegistryLocked(): List<InstalledPlugin> {
        if (!registryFile.isFile) return emptyList()
        val raw = runCatching { registryFile.readText() }.getOrNull() ?: return emptyList()
        val plugins = runCatching {
            json.decodeFromString(PluginRegistryFile.serializer(), raw).plugins
        }.getOrElse {
            runCatching {
                json.decodeFromString(ListSerializer(InstalledPlugin.serializer()), raw)
            }.getOrDefault(emptyList())
        }
        return sortPlugins(
            plugins.filter { isSafePluginId(it.id) && isSafeVersion(it.version) }
                .distinctBy { it.id },
        )
    }

    private fun writeRegistryLocked(plugins: List<InstalledPlugin>): Boolean = runCatching {
        baseDirectory.mkdirs()
        val tmp = File(baseDirectory, "$REGISTRY_FILE.tmp")
        val body = json.encodeToString(
            PluginRegistryFile.serializer(),
            PluginRegistryFile(plugins = sortPlugins(plugins)),
        )
        tmp.writeText(body)
        if (!tmp.renameTo(registryFile)) {
            registryFile.delete()
            if (!tmp.renameTo(registryFile)) error("registry rename failed")
        }
    }.isSuccess

    private fun isSafeVersion(version: String): Boolean =
        version.isNotBlank() && version != "." && version != ".." &&
            version.none { it == '/' || it == '\\' }

    private fun sortPlugins(plugins: List<InstalledPlugin>): List<InstalledPlugin> =
        plugins.sortedWith(compareBy({ it.name.lowercase() }, { it.id }))

    private companion object {
        const val BASE_DIR_NAME = "local-plugins"
        const val REGISTRY_FILE = "registry.json"
        const val STAGING_DIR = ".staging"
        const val DATA_DIR = "data"
    }
}
