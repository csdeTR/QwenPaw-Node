package io.qwenpaw.node.localplugin.store

import android.content.Context
import io.qwenpaw.node.localplugin.model.isSafePluginId
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * 每个插件一个 JSON 文件的本地键值存储。
 *
 * 文件位于 `filesDir/local-plugins/data/<id>.json`，内容始终是一个 JSON 对象。
 * 单插件上限 1MB，写入使用 `.tmp` + rename；读取时解析失败按空对象处理，避免
 * 一条坏数据让插件管理页整页崩溃。
 */
class PluginDataStore(context: Context) {

    private val directory = File(context.applicationContext.filesDir, "local-plugins/data")
    private val lock: Any get() = GLOBAL_LOCK
    private val json = Json { ignoreUnknownKeys = true }

    fun get(pluginId: String, key: String, default: JsonElement? = null): JsonElement? = synchronized(lock) {
        readObject(pluginId)[key] ?: default
    }

    fun put(pluginId: String, key: String, value: JsonElement): Boolean {
        return synchronized(lock) {
            if (key.isBlank()) return@synchronized false
            val map = readObject(pluginId).toMutableMap()
            map[key] = value
            writeObject(pluginId, map)
        }
    }

    fun remove(pluginId: String, key: String): Boolean {
        return synchronized(lock) {
            val map = readObject(pluginId).toMutableMap()
            if (map.remove(key) == null) return@synchronized true
            writeObject(pluginId, map)
        }
    }

    fun clear(pluginId: String): Boolean {
        return synchronized(lock) {
            val file = fileFor(pluginId) ?: return@synchronized false
            file.delete() || !file.exists()
        }
    }

    fun sizeBytes(pluginId: String): Long {
        return synchronized(lock) {
            fileFor(pluginId)?.takeIf { it.isFile }?.length() ?: 0L
        }
    }

    fun totalSizeBytes(): Long {
        return synchronized(lock) {
            directory.listFiles()?.filter { it.isFile && it.name.endsWith(".json") }?.sumOf { it.length() } ?: 0L
        }
    }

    fun exportJson(pluginId: String): String {
        return synchronized(lock) {
            JsonObject(readObject(pluginId)).toString()
        }
    }

    fun importJson(pluginId: String, text: String): Boolean {
        return synchronized(lock) {
            val parsed = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                ?: return@synchronized false
            writeObject(pluginId, parsed)
        }
    }

    private fun readObject(pluginId: String): Map<String, JsonElement> {
        val file = fileFor(pluginId) ?: return emptyMap()
        if (!file.isFile) return emptyMap()
        val text = runCatching { file.readText() }.getOrNull() ?: return emptyMap()
        return runCatching { json.parseToJsonElement(text).jsonObject }
            .getOrElse { JsonObject(emptyMap<String, JsonElement>()) }
            .entries
            .associateTo(LinkedHashMap<String, JsonElement>()) { it.key to it.value }
    }

    private fun writeObject(pluginId: String, values: Map<String, JsonElement>): Boolean {
        val file = fileFor(pluginId) ?: return false
        val body = JsonObject(values).toString()
        if (body.toByteArray(Charsets.UTF_8).size > MAX_BYTES) return false
        return runCatching {
            directory.mkdirs()
            val tmp = File(directory, "${file.name}.tmp")
            tmp.writeText(body)
            if (!tmp.renameTo(file)) {
                file.delete()
                if (!tmp.renameTo(file)) error("data rename failed")
            }
            true
        }.getOrDefault(false)
    }

    private fun fileFor(pluginId: String): File? {
        if (!isSafePluginId(pluginId)) return null
        return File(directory, "$pluginId.json")
    }

    private companion object {
        val GLOBAL_LOCK = Any()
        const val MAX_BYTES = 1024 * 1024
    }
}
