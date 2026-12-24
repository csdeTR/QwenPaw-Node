package io.qwenpaw.node.localplugin.install

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 从 SAF Uri 读取本地 zip；大小上限与在线安装一致。 */
class ZipSource(private val context: Context) {

    suspend fun readZip(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Cannot open selected file")
        input.use { stream ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                total += read
                if (total > ZipExtractor.MAX_ARCHIVE_BYTES) {
                    throw IOException("Archive exceeds 20 MB")
                }
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        }
    }
}
