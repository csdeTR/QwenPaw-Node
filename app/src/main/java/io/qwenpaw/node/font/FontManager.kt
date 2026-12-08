package io.qwenpaw.node.font

import android.content.Context
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.i18n.Texts
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** MiSans 字体的下载与安装状态。 */
sealed interface FontState {
    data object NotInstalled : FontState
    data class Downloading(val progress: Float) : FontState
    data object Ready : FontState
    data class Failed(val message: String) : FontState
}

/**
 * MiSans 字体管理。
 *
 * 字体是单个可变字体文件，约 20MB；全部打进 APK 会让包体无谓变大，
 * 因此改为按需下载：默认用系统字体，用户在设置里主动下载后才会用上 MiSans。
 *
 * 字体文件来自 dist.csdetr.dpdns.org，版权归小米科技有限责任公司所有，
 * 遵循 MiSans 字体知识产权许可协议（允许免费商用，但禁止再分发字体本体），
 * 所以这里只在运行时下载，不把字体文件放进本仓库、也不随 APK 分发。
 */
class FontManager(private val context: Context) {

    private val _state = MutableStateFlow<FontState>(
        if (isReady()) FontState.Ready else FontState.NotInstalled,
    )
    val state: StateFlow<FontState> = _state.asStateFlow()

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.MINUTES)
        .addInterceptor(io.qwenpaw.node.log.LoggingInterceptor(io.qwenpaw.node.log.LogKind.STORAGE))
        .build()

    private fun root(): File = File(context.filesDir, "fonts").apply { mkdirs() }

    private fun fontFile(): File = File(root(), FILE)

    fun isReady(): Boolean = fontFile().let { it.isFile && it.length() > MIN_SIZE }

    /** 构造 Compose 字体族；字体没下载时返回 null，交给系统默认字体。 */
    fun family(): FontFamily? {
        if (!isReady()) return null
        val file = fontFile()
        return FontFamily(
            Font(
                file = file,
                weight = FontWeight.Normal,
                style = FontStyle.Normal,
                variationSettings = FontVariation.Settings(FontVariation.weight(400)),
            ),
            Font(
                file = file,
                weight = FontWeight.Medium,
                style = FontStyle.Normal,
                variationSettings = FontVariation.Settings(FontVariation.weight(500)),
            ),
        )
    }

    /**
     * 下载可变字体到应用私有目录。
     *
     * 先下到 `.tmp`，完整后再原子改名，避免下载中途失败留下半个字体
     * 让下次启动误判为「已安装」。
     */
    suspend fun download() = withContext(Dispatchers.IO) {
        try {
            _state.value = FontState.Downloading(0f)
            val tmp = File(root(), "$FILE.tmp")
            tmp.delete()
            fetch(URL, tmp) { fraction ->
                _state.value = FontState.Downloading(fraction)
            }
            if (!tmp.isFile || tmp.length() <= MIN_SIZE) {
                throw IllegalStateException(Texts.get(R.string.font_error_incomplete))
            }
            if (!tmp.renameTo(fontFile())) {
                throw IllegalStateException(Texts.get(R.string.font_error_incomplete))
            }
            File(root(), "misans_regular.ttf").delete()
            File(root(), "misans_medium.ttf").delete()
            _state.value = FontState.Ready
        } catch (e: Exception) {
            File(root(), "$FILE.tmp").delete()
            fontFile().delete()
            _state.value = FontState.Failed(
                e.message ?: Texts.get(R.string.font_error_download_incomplete),
            )
        }
    }

    private fun fetch(url: String, target: File, onProgress: (Float) -> Unit) {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException(
                    Texts.get(R.string.font_error_download_status, response.code),
                )
            }
            val body = response.body
                ?: throw IllegalStateException(Texts.get(R.string.font_error_download_empty))
            val total = body.contentLength()
            var written = 0L
            body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        written += read
                        if (total > 0) {
                            onProgress((written.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            if (total > 0 && written != total) {
                throw IllegalStateException(Texts.get(R.string.font_error_incomplete))
            }
        }
    }

    /** 删除已下载字体，回到系统默认字体。 */
    fun remove() {
        root().deleteRecursively()
        _state.value = FontState.NotInstalled
    }

    companion object {
        internal const val FILE = "misans_variable.ttf"

        /** 小于这个体积一律视为损坏（完整文件约 20MB）。 */
        internal const val MIN_SIZE = 8L * 1024 * 1024

        /** 单文件可变字体；HTTP 与 HTTPS 均可用，这里走 HTTPS。 */
        internal const val URL = "https://dist.csdetr.dpdns.org/MiSansVF.ttf"
    }
}