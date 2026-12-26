package io.qwenpaw.node.localplugin.index

import android.content.SharedPreferences
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** 一个插件市场索引来源。 */
@Serializable
data class PluginSource(
    val id: String = "",
    val title: String = "",
    val url: String = "",
    val enabled: Boolean = true,
    val sort: Int = 0,
    val addedAt: Long = 0L,
    val official: Boolean = false,
)

/** 来源列表的序列化；抽成纯函数便于 JVM 单测。 */
object PluginSourceCodec {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(sources: List<PluginSource>): String = json.encodeToString(sources)

    fun decode(raw: String?): List<PluginSource> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<PluginSource>>(raw) }.getOrDefault(emptyList())
    }
}

/** 只接受 http/https；市场索引与 zip 都不应出现 file、content 等本地协议。 */
fun isValidSourceUrl(url: String): Boolean {
    val parsed = url.trim().toHttpUrlOrNull() ?: return false
    return parsed.scheme == "http" || parsed.scheme == "https"
}

const val OFFICIAL_SOURCE_ID = "official"

/** 由调用方传入 BuildConfig 中的官方索引地址，存储层不直接读 BuildConfig。 */
fun officialSource(url: String): PluginSource = PluginSource(
    id = OFFICIAL_SOURCE_ID,
    title = "QwenPaw Node",
    url = url.trim(),
    official = true,
)

/**
 * 插件市场来源的 SharedPreferences 存储。
 *
 * 排序值由保存时的列表顺序统一重排，调用方只需要移动列表元素；官方源只能通过
 * [ensureOfficial] 维护，[remove] 会拒绝删除 official 条目。
 */
class PluginSourceStore(
    private val prefs: SharedPreferences,
    private val now: () -> Long = { System.currentTimeMillis() },
) {

    private val lock = Any()

    fun load(): List<PluginSource> = synchronized(lock) {
        val raw = runCatching { prefs.getString(KEY_SOURCES, null) }.getOrNull()
        PluginSourceCodec.decode(raw).sortedWith(compareBy({ it.sort }, { it.addedAt }))
    }

    fun save(list: List<PluginSource>) {
        synchronized(lock) {
            val normalized = list.mapIndexed { index, source -> source.copy(sort = index) }
            runCatching {
                prefs.edit().putString(KEY_SOURCES, PluginSourceCodec.encode(normalized)).apply()
            }
        }
    }

    fun add(title: String, url: String): Result<PluginSource> {
        return synchronized(lock) {
            val trimmedUrl = url.trim()
            if (!isValidSourceUrl(trimmedUrl)) {
                return@synchronized Result.failure(IllegalArgumentException("Only http/https URLs are allowed"))
            }
            val current = load()
            if (current.any { it.url.trim().equals(trimmedUrl, ignoreCase = true) }) {
                return@synchronized Result.failure(IllegalArgumentException("Source already exists"))
            }
            val parsed = trimmedUrl.toHttpUrlOrNull()
            val source = PluginSource(
                id = UUID.randomUUID().toString(),
                title = title.trim().ifBlank { parsed?.host.orEmpty() },
                url = trimmedUrl,
                sort = current.size,
                addedAt = now(),
            )
            save(current + source)
            Result.success(source)
        }
    }

    /** 官方源不可删除；返回 false 表示未找到或被拒绝。 */
    fun remove(id: String): Boolean {
        return synchronized(lock) {
            val current = load()
            val target = current.firstOrNull { it.id == id } ?: return@synchronized false
            if (target.official) return@synchronized false
            save(current.filterNot { it.id == id })
            true
        }
    }

    fun move(id: String, delta: Int): Boolean {
        return synchronized(lock) {
            val current = load().toMutableList()
            val from = current.indexOfFirst { it.id == id }
            if (from < 0) return@synchronized false
            val to = (from + delta).coerceIn(0, current.lastIndex)
            if (to == from) return@synchronized true
            val item = current.removeAt(from)
            current.add(to, item)
            save(current)
            true
        }
    }

    fun updateTitle(id: String, title: String): Boolean {
        return synchronized(lock) {
            val trimmed = title.trim()
            if (trimmed.isEmpty()) return@synchronized false
            val current = load()
            if (current.none { it.id == id }) return@synchronized false
            save(current.map { if (it.id == id) it.copy(title = trimmed) else it })
            true
        }
    }

    /**
     * 保证官方源存在并跟随最新地址。
     *
     * 官方地址来自 BuildConfig，升级后可能变化；这里只更新 official 条目本身，
     * 不影响用户添加的其他来源。
     */
    fun ensureOfficial(official: PluginSource): List<PluginSource> {
        return synchronized(lock) {
            val current = load()
            val existing = current.firstOrNull { it.id == official.id }
            val updated = when {
                existing == null -> if (official.url.isBlank()) current else current + official.copy(sort = current.size)
                official.url.isNotBlank() && (existing.url != official.url || existing.title != official.title) ->
                    current.map { if (it.id == official.id) official.copy(sort = it.sort, addedAt = it.addedAt) else it }
                else -> current
            }
            if (updated != current) save(updated)
            load()
        }
    }

    private companion object {
        const val KEY_SOURCES = "plugin_sources_json"
    }
}
