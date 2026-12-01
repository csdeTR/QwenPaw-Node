package io.qwenpaw.node.data.languagepack

import android.content.Context
import io.qwenpaw.node.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 语言包下载目录。
 *
 * 索引在 [BuildConfig.LANGUAGE_PACK_INDEX_URL]（默认是仓库 language-packs/index.json），
 * 包文件 URL 按索引地址解析为相对路径。下载后校验 sha256 再交给
 * [LanguagePackStore.install] 做结构与占位符校验。
 *
 * 独立 OkHttpClient，参照 FontManager 的下载先例：语言包下载不该和聊天、
 * 工具流共用连接池与超时。
 */
class PackCatalog(private val appContext: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.MINUTES)
        .build()

    val defaultIndexUrl: String = BuildConfig.LANGUAGE_PACK_INDEX_URL

    suspend fun fetchIndex(indexUrl: String = defaultIndexUrl): List<LanguagePackIndexEntryDto> =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(indexUrl).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = response.body?.string().orEmpty()
                if (body.length > MAX_INDEX_CHARS) throw IOException("index too large")
                val index = LanguagePackJson.parseIndex(body)
                    ?: throw IOException("bad index")
                index.packs.filter {
                    it.tag.isNotBlank() && it.file.isNotBlank() && PackValidator.isValidTag(it.tag)
                }
            }
        }

    suspend fun download(
        entry: LanguagePackIndexEntryDto,
        indexUrl: String = defaultIndexUrl,
        onProgress: (Float) -> Unit = {},
    ): InstallFailure? = withContext(Dispatchers.IO) {
        val fileUrl = runCatching {
            java.net.URI(indexUrl).resolve(entry.file).toString()
        }.getOrElse { return@withContext InstallFailure(InstallError.FORMAT) }
        val request = Request.Builder().url(fileUrl).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext InstallFailure(InstallError.FORMAT)
            val body = response.body ?: return@withContext InstallFailure(InstallError.FORMAT)
            val total = body.contentLength()
            val digest = MessageDigest.getInstance("SHA-256")
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            var read = 0L
            body.byteStream().use { input ->
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    read += count
                    if (read > PackValidator.MAX_BYTES) {
                        return@withContext InstallFailure(InstallError.TOO_LARGE)
                    }
                    out.write(buffer, 0, count)
                    digest.update(buffer, 0, count)
                    if (total > 0) onProgress((read.toFloat() / total).coerceIn(0f, 1f))
                }
            }
            onProgress(1f)
            if (entry.sha256.isNotBlank()) {
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actual.equals(entry.sha256, ignoreCase = true)) {
                    return@withContext InstallFailure(InstallError.FORMAT)
                }
            }
            LanguagePackStore.of(appContext).install(out.toByteArray())
        }
    }

    private companion object {
        const val MAX_INDEX_CHARS = 512 * 1024
    }
}
