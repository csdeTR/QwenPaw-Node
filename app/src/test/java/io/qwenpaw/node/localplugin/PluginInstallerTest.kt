package io.qwenpaw.node.localplugin

import io.qwenpaw.node.localplugin.install.ZipExtractor
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginInstallerTest {

    private fun zipOf(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun tempDir(): File = Files.createTempDirectory("qp-plugin-test").toFile()

    @Test
    fun `normal zip extracts files under target`() {
        val dir = tempDir()
        try {
            val result = ZipExtractor.extract(
                zipOf(
                    "plugin.json" to """{"format":1}""",
                    "ui/index.html" to "<html></html>",
                ),
                dir,
            )
            assertEquals(ZipExtractor.Result.Success, result)
            assertEquals("""{"format":1}""", File(dir, "plugin.json").readText())
            assertEquals("<html></html>", File(dir, "ui/index.html").readText())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `dot dot entry is rejected and does not escape target`() {
        val dir = tempDir()
        try {
            val result = ZipExtractor.extract(
                zipOf("../evil.txt" to "evil", "plugin.json" to "{}"),
                dir,
            )
            assertTrue(result is ZipExtractor.Result.Failure)
            assertEquals(ZipExtractor.CODE_UNSAFE_PATH, (result as ZipExtractor.Result.Failure).code)
            assertFalse(File(dir.parentFile, "evil.txt").exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `absolute entry is rejected`() {
        val dir = tempDir()
        try {
            val result = ZipExtractor.extract(
                zipOf("/tmp/qp-evil.txt" to "evil", "plugin.json" to "{}"),
                dir,
            )
            assertEquals(ZipExtractor.CODE_UNSAFE_PATH, (result as ZipExtractor.Result.Failure).code)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `backslash entry is rejected`() {
        val dir = tempDir()
        try {
            val result = ZipExtractor.extract(
                zipOf("ui\\evil.html" to "evil", "plugin.json" to "{}"),
                dir,
            )
            assertEquals(ZipExtractor.CODE_UNSAFE_PATH, (result as ZipExtractor.Result.Failure).code)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `unix symlink entry is rejected`() {
        val dir = tempDir()
        try {
            val bytes = markAsUnixSymlink(zipOf("link" to "/etc/passwd"), "link")
            val result = ZipExtractor.extract(bytes, dir)
            assertEquals(ZipExtractor.CODE_SYMLINK, (result as ZipExtractor.Result.Failure).code)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `too many entries are rejected`() {
        val dir = tempDir()
        try {
            val entries = (0..ZipExtractor.MAX_ENTRIES).map { "f$it.txt" to "x" }
            val result = ZipExtractor.extract(zipOf(*entries.toTypedArray()), dir)
            assertEquals(ZipExtractor.CODE_TOO_MANY_ENTRIES, (result as ZipExtractor.Result.Failure).code)
        } finally {
            dir.deleteRecursively()
        }
    }

    /**
     * 把指定条目的中央目录记录改成 Unix 符号链接（mode 0xA1FF）。
     * 只改中央目录：ZipInputStream 本地头仍按普通文件读，但我们应当在读取前就拒绝。
     */
    private fun markAsUnixSymlink(zip: ByteArray, targetName: String): ByteArray {
        val bytes = zip.copyOf()
        val eocd = findSignature(bytes, 0x06054b50L)
        var offset = readU32(bytes, eocd + 16).toInt()
        val count = readU16(bytes, eocd + 10)
        repeat(count) {
            val nameLength = readU16(bytes, offset + 28)
            val extraLength = readU16(bytes, offset + 30)
            val commentLength = readU16(bytes, offset + 32)
            val name = String(bytes, offset + 46, nameLength, Charsets.UTF_8)
            if (name == targetName) {
                bytes[offset + 5] = 3 // versionMadeBy 高字节：Unix
                bytes[offset + 38] = 0
                bytes[offset + 39] = 0
                bytes[offset + 40] = 0xFF.toByte()
                bytes[offset + 41] = 0xA1.toByte() // external attributes 高 16 位：0xA1FF
            }
            offset += 46 + nameLength + extraLength + commentLength
        }
        return bytes
    }

    private fun findSignature(bytes: ByteArray, signature: Long): Int {
        for (index in bytes.size - 22 downTo 0) {
            if (readU32(bytes, index) == signature) return index
        }
        error("signature not found")
    }

    private fun readU16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun readU32(bytes: ByteArray, offset: Int): Long =
        (readU16(bytes, offset).toLong() and 0xFFFFL) or
            ((readU16(bytes, offset + 2).toLong() and 0xFFFFL) shl 16)
}
