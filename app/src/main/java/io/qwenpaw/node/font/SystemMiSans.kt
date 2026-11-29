package io.qwenpaw.node.font

import android.graphics.Typeface
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import java.io.File

/**
 * HyperOS 自带的 MiSans。
 *
 * 系统没有名为 MiSans 的 font family，按文件直接加载才能避开用户自定义的
 * 系统默认字体。读不到文件时返回 null，由界面保持系统默认字体并给出提示。
 */
object SystemMiSans {

    private val candidates = listOf(
        "/system/fonts/MiSansVF.ttf",
        "/product/fonts/MiSansVF.ttf",
        "/system/fonts/MiSans-Regular.ttf",
        "/product/fonts/MiSans-Regular.ttf",
        "/system/fonts/MiSansL3.otf",
        "/product/fonts/MiSansL3.otf",
    ).map(::File)

    @Volatile
    private var cachedFamily: FontFamily? = null

    @Volatile
    private var cachedFile: File? = null

    fun fontFile(): File? {
        cachedFile?.let { if (it.isFile && it.canRead()) return it }
        val found = candidates.firstOrNull { it.isFile && it.canRead() } ?: return null
        cachedFile = found
        return found
    }

    fun family(): FontFamily? {
        cachedFamily?.let { return it }
        val file = fontFile() ?: return null
        return runCatching {
            // 只验证文件能解析；不按 family 名判断是否存在。
            Typeface.createFromFile(file)
            FontFamily(
                Font(file, FontWeight.Normal),
                Font(file, FontWeight.Medium),
            )
        }.getOrNull()?.also { cachedFamily = it }
    }
}
