package io.qwenpaw.node.data.remote

import java.io.ByteArrayOutputStream
import java.io.IOException
import okhttp3.Response

/** 响应体积超过上限。调用方按「无法预览」处理，不要重试整包。 */
internal class ImageTooLargeException : IOException("payload exceeds limit")

/**
 * 有上限的内存流。
 *
 * 预览与头像不需要把任意大的文件都读进内存；超过 [maxBytes] 立刻抛错，
 * 由 OkHttp 的 `use` 关闭连接。
 */
internal class CappedByteArrayOutputStream(
    private val maxBytes: Int,
) : ByteArrayOutputStream() {

    override fun write(b: ByteArray, off: Int, len: Int) {
        if (size() + len > maxBytes) throw ImageTooLargeException()
        super.write(b, off, len)
    }

    override fun write(b: Int) {
        if (size() + 1 > maxBytes) throw ImageTooLargeException()
        super.write(b)
    }
}

/**
 * 读取响应体并限制上限。
 *
 * 先看 `Content-Length`，未知长度时按块累计，任何时刻越界立即停止。
 */
internal fun readCapped(response: Response, maxBytes: Int): ByteArray {
    val body = response.body ?: return ByteArray(0)
    val declared = body.contentLength()
    if (declared > maxBytes) {
        response.close()
        throw ImageTooLargeException()
    }
    val out = CappedByteArrayOutputStream(maxBytes)
    body.byteStream().use { input ->
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
        }
    }
    return out.toByteArray()
}

/** 头像上限：服务端单张限制 2 MB，留出余量。 */
internal const val AVATAR_MAX_BYTES = 3 * 1024 * 1024

/** 聊天图片与工作区二进制上限。 */
internal const val BINARY_MAX_BYTES = 16 * 1024 * 1024

/** 智能体本地数据包：下载总量与单个条目上限。 */
internal const val BUNDLE_MAX_BYTES = 64 * 1024 * 1024
internal const val BUNDLE_ENTRY_MAX_BYTES = 16 * 1024 * 1024
internal const val BUNDLE_MAX_ENTRIES = 2000