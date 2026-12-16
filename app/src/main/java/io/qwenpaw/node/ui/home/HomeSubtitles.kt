package io.qwenpaw.node.ui.home

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

@Serializable
private data class HomeSubtitlesFile(
    val version: Int = 1,
    val items: List<String> = emptyList(),
)

internal object HomeSubtitlesCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun encode(items: List<String>): String =
        json.encodeToString(HomeSubtitlesFile.serializer(), HomeSubtitlesFile(items = items))

    fun decode(raw: String): List<String>? = runCatching {
        json.decodeFromString(HomeSubtitlesFile.serializer(), raw).items
    }.getOrNull()

    /** 旧版把列表放在首页偏好 JSON 的 hitokotoPresets 字段；null 表示没有自定义列表。 */
    fun legacyItems(rawPreferences: String?): List<String>? {
        if (rawPreferences.isNullOrBlank()) return null
        val root = runCatching { Json.parseToJsonElement(rawPreferences).jsonObject }.getOrNull()
            ?: return null
        val element = root["hitokotoPresets"] ?: return null
        if (element is JsonNull) return null
        return runCatching {
            element.jsonArray.map { it.jsonPrimitive.content }
        }.getOrNull()
    }
}

internal object HomeSubtitlesText {
    /** 一行一条；去掉首尾空白并丢弃空行。 */
    fun parse(raw: String): List<String> =
        raw.lines().map { it.trim() }.filter { it.isNotEmpty() }

    fun format(items: List<String>): String = items.joinToString("\n")
}

/**
 * 首页自定义随机副标题。
 *
 * 用户文件不存在表示使用随包提供的默认 JSON；用户文件存在且 items 为空表示用户清空了预置。
 */
class HomeSubtitlesStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val dir = File(appContext.filesDir, DIRECTORY)
    private val file = File(dir, FILE_NAME)
    private var defaultsCache: List<String>? = null

    fun defaults(): List<String> = defaultsCache ?: runCatching {
        appContext.assets.open(DEFAULT_ASSET).use { stream ->
            HomeSubtitlesCodec.decode(stream.readBytes().toString(Charsets.UTF_8))
        }
    }.getOrNull().orEmpty().also { defaultsCache = it }

    fun effective(): List<String> = load() ?: defaults()

    fun load(): List<String>? {
        migrateLegacyIfNeeded()
        if (!file.isFile) return null
        val raw = runCatching { file.readText() }.getOrNull() ?: return null
        return HomeSubtitlesCodec.decode(raw)
    }

    fun save(items: List<String>): Boolean {
        val written = write(items)
        if (written) markMigrated()
        return written
    }

    fun reset() {
        file.delete()
        File(dir, "$FILE_NAME.tmp").delete()
        markMigrated()
    }

    private fun migrateLegacyIfNeeded() {
        if (file.isFile || prefs.getBoolean(KEY_MIGRATED, false)) return
        val legacy = HomeSubtitlesCodec.legacyItems(prefs.getString(HOME_PREFERENCES_KEY, null))
        if (legacy == null) {
            markMigrated()
            return
        }
        if (write(legacy)) markMigrated()
    }

    private fun write(items: List<String>): Boolean = runCatching {
        dir.mkdirs()
        val tmp = File(dir, "$FILE_NAME.tmp")
        tmp.writeText(HomeSubtitlesCodec.encode(items))
        if (tmp.renameTo(file)) {
            true
        } else {
            file.delete()
            tmp.renameTo(file)
        }
    }.getOrDefault(false)

    private fun markMigrated() {
        prefs.edit().putBoolean(KEY_MIGRATED, true).apply()
    }

    private companion object {
        const val PREFS_NAME = "qwenpaw_ui"
        const val HOME_PREFERENCES_KEY = "home_preferences_1_0"
        const val KEY_MIGRATED = "home_subtitles_migrated_1"
        const val DIRECTORY = "home"
        const val FILE_NAME = "subtitles.json"
        const val DEFAULT_ASSET = "home/subtitles.json"
    }
}
