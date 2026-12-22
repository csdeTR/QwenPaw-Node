package io.qwenpaw.node.data.remote

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** 响应体积上限与头像 id 白名单。 */
class ByteCapsTest {

    @Test
    fun `capped stream stops at limit`() {
        val out = CappedByteArrayOutputStream(4)
        out.write(byteArrayOf(1, 2, 3))
        out.write(4)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), out.toByteArray())
        assertThrows(ImageTooLargeException::class.java) {
            out.write(byteArrayOf(5))
        }
    }

    private fun response(bytes: ByteArray): Response = Response.Builder()
        .request(Request.Builder().url("http://localhost/").build())
        .protocol(Protocol.HTTP_1_1)
        .code(200)
        .message("OK")
        .body(bytes.toResponseBody("application/octet-stream".toMediaType()))
        .build()

    @Test
    fun `readCapped accepts body under limit`() {
        val bytes = ByteArray(32) { it.toByte() }
        assertArrayEquals(bytes, response(bytes).use { readCapped(it, 64) })
    }

    @Test
    fun `readCapped rejects declared oversize`() {
        val bytes = ByteArray(32)
        assertThrows(ImageTooLargeException::class.java) {
            response(bytes).use { readCapped(it, 16) }
        }
    }

    @Test
    fun `avatar id whitelist rejects traversal and blanks`() {
        assertEquals("abc-1_2.x", safeAvatarId(" abc-1_2.x "))
        assertNull(safeAvatarId(""))
        assertNull(safeAvatarId(".."))
        assertNull(safeAvatarId("../x"))
        assertNull(safeAvatarId("a/b"))
        assertNull(safeAvatarId("a\\b"))
        assertNull(safeAvatarId("a".repeat(129)))
    }
}