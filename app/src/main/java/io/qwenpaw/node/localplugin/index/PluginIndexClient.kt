package io.qwenpaw.node.localplugin.index

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
data class PluginIndex(
    val format: Int = 0,
    val name: String = "",
    val plugins: List<PluginIndexEntry> = emptyList(),
)

@Serializable
data class PluginIndexEntry(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val version: String = "",
    val minAppVersion: String = "",
    val author: String = "",
    val icon: String = "",
    val url: String = "",
    val sha256: String = "",
    val size: Long = 0L,
    val category: String = "",
    val tags: List<String> = emptyList(),
    val i18n: Map<String, String> = emptyMap(),
)

sealed interface IndexFetchResult {
    data class Success(val entries: List<PluginIndexEntry>, val fetchedAt: Long) : IndexFetchResult

    data class Failure(val message: String) : IndexFetchResult
}

/**
 * 拉取并解析一个来源的插件索引。
 *
 * 每个来源使用独立的客户端（默认 30s 连接 / 60s 读取），索引上限 512KB；
 * 相对 icon/url 按索引地址解析。同 id 保留最高版本，避免多条目索引在 UI 上重复。
 */
class PluginIndexClient(
    private val client: OkHttpClient = defaultClient(),
    private val now: () -> Long = { System.currentTimeMillis() },
) {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetch(source: PluginSource): IndexFetchResult = withContext(Dispatchers.IO) {
        val indexUrl = source.url.trim()
        if (indexUrl.isEmpty()) return@withContext IndexFetchResult.Failure("Index URL is empty")
        val request = runCatching { Request.Builder().url(indexUrl).get().build() }.getOrElse {
            return@withContext IndexFetchResult.Failure("Invalid index URL")
        }
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext IndexFetchResult.Failure("HTTP ${response.code}")
                }
                val body = response.body ?: return@withContext IndexFetchResult.Failure("Index body is empty")
                if (body.contentLength() > MAX_INDEX_BYTES) {
                    return@withContext IndexFetchResult.Failure("Index exceeds 512 KB")
                }
                val bytes = body.byteStream().use { readLimited(it, MAX_INDEX_BYTES) }
                    ?: return@withContext IndexFetchResult.Failure("Index exceeds 512 KB")
                val text = bytes.toString(Charsets.UTF_8)
                val index = runCatching {
                    json.decodeFromString(PluginIndex.serializer(), text)
                }.getOrElse {
                    return@withContext IndexFetchResult.Failure("Index is not valid JSON")
                }
                // format 缺省时按旧索引处理；显式写出的其他版本则拒绝。
                if (index.format != 0 && index.format != FORMAT) {
                    return@withContext IndexFetchResult.Failure("Unsupported index format: ${index.format}")
                }
                val resolved = index.plugins.map { resolveRelativeUrls(it, indexUrl) }
                IndexFetchResult.Success(dedupe(resolved), now())
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            IndexFetchResult.Failure(e.message ?: "Failed to fetch index")
        }
    }

    private fun resolveRelativeUrls(entry: PluginIndexEntry, indexUrl: String): PluginIndexEntry {
        fun resolve(value: String): String {
            val text = value.trim()
            if (text.isEmpty()) return ""
            return runCatching { URI(indexUrl).resolve(text).toString() }.getOrDefault(text)
        }
        return entry.copy(icon = resolve(entry.icon), url = resolve(entry.url))
    }

    private fun dedupe(entries: List<PluginIndexEntry>): List<PluginIndexEntry> {
        val best = LinkedHashMap<String, PluginIndexEntry>()
        for (entry in entries) {
            if (entry.id.isBlank()) continue
            val current = best[entry.id]
            if (current == null || compareVersions(entry.version, current.version) > 0) {
                best[entry.id] = entry
            }
        }
        return best.values.toList()
    }

    private fun readLimited(input: InputStream, limit: Long): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > limit) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private companion object {
        const val FORMAT = 1
        const val MAX_INDEX_BYTES = 512L * 1024

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
