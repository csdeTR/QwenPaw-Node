package io.qwenpaw.node.localplugin.install

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * 插件 zip 的安全解压。
 *
 * 独立于 Android，单测可以直接用内存 zip 构造恶意条目验证拒绝逻辑。所有限制
 * 都按“压缩包大小、条目数、单条解压后大小、解压总量”四层执行；路径检查先看
 * 字面量，再用 canonicalPath 兜底，防止符号链接或大小写等平台差异。
 */
object ZipExtractor {

    const val MAX_ARCHIVE_BYTES = 20 * 1024 * 1024
    const val MAX_TOTAL_BYTES = 50L * 1024 * 1024
    const val MAX_ENTRIES = 2000
    const val MAX_ENTRY_BYTES = 16 * 1024 * 1024

    const val CODE_TOO_LARGE = "zip_too_large"
    const val CODE_ENTRY_TOO_LARGE = "zip_entry_too_large"
    const val CODE_TOO_MANY_ENTRIES = "zip_too_many_entries"
    const val CODE_UNSAFE_PATH = "zip_unsafe_path"
    const val CODE_SYMLINK = "zip_symlink"
    const val CODE_DUPLICATE_ENTRY = "zip_duplicate_entry"
    const val CODE_INVALID = "zip_invalid"
    const val CODE_IO = "zip_io_error"

    sealed interface Result {
        data object Success : Result

        data class Failure(val code: String, val message: String) : Result
    }

    fun extract(bytes: ByteArray, targetDir: File): Result =
        extract(ByteArrayInputStream(bytes), targetDir)

    fun extract(input: InputStream, targetDir: File): Result {
        if (targetDir.exists() && !targetDir.isDirectory) {
            return Result.Failure(CODE_IO, "Target path is not a directory")
        }
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            return Result.Failure(CODE_IO, "Cannot create extraction directory")
        }

        val bytes = runCatching { readLimited(input, MAX_ARCHIVE_BYTES.toLong()) }.getOrElse {
            return Result.Failure(CODE_IO, it.message ?: "Failed to read archive")
        } ?: return Result.Failure(CODE_TOO_LARGE, "Archive exceeds 20 MB")

        // 符号链接模式只存在于中央目录的 external attributes 里，ZipInputStream
        // 不暴露它；先解析出名字集合，再在流式解压时拒绝同名条目。
        val symlinks = runCatching { unixSymlinkNames(bytes) }.getOrElse {
            return Result.Failure(CODE_INVALID, "Invalid zip central directory")
        }

        val root = runCatching { targetDir.canonicalFile }.getOrElse {
            return Result.Failure(CODE_IO, "Cannot parse extraction directory")
        }
        val rootPrefix = root.path + File.separator
        val seen = mutableSetOf<String>()
        var entryCount = 0
        var totalBytes = 0L

        return try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entryCount++
                    if (entryCount > MAX_ENTRIES) {
                        return Result.Failure(CODE_TOO_MANY_ENTRIES, "Archive has more than $MAX_ENTRIES entries")
                    }
                    val name = entry.name
                    if (name.isEmpty()) return Result.Failure(CODE_INVALID, "Empty entry name")
                    if (name in symlinks) {
                        return Result.Failure(CODE_SYMLINK, "Symlink not allowed: $name")
                    }
                    if (!isSafeName(name)) {
                        return Result.Failure(CODE_UNSAFE_PATH, "Unsafe entry path: $name")
                    }
                    val dedupeKey = name.trimEnd('/')
                    if (!seen.add(dedupeKey)) {
                        return Result.Failure(CODE_DUPLICATE_ENTRY, "Duplicate entry: $name")
                    }

                    val target = File(root, name)
                    val canonical = target.canonicalFile
                    if (canonical.path != root.path && !canonical.path.startsWith(rootPrefix)) {
                        return Result.Failure(CODE_UNSAFE_PATH, "Entry escapes extraction directory: $name")
                    }
                    if (entry.isDirectory || name.endsWith("/")) {
                        if (!canonical.exists() && !canonical.mkdirs()) {
                            return Result.Failure(CODE_IO, "Cannot create directory: $name")
                        }
                        zip.closeEntry()
                        continue
                    }
                    if (entry.size > MAX_ENTRY_BYTES) {
                        return Result.Failure(CODE_ENTRY_TOO_LARGE, "Entry exceeds 16 MB after extraction: $name")
                    }
                    canonical.parentFile?.mkdirs()
                    var entryBytes = 0L
                    canonical.outputStream().buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = zip.read(buffer)
                            if (read < 0) break
                            entryBytes += read
                            totalBytes += read
                            if (entryBytes > MAX_ENTRY_BYTES) {
                                return Result.Failure(CODE_ENTRY_TOO_LARGE, "Entry exceeds 16 MB after extraction: $name")
                            }
                            if (totalBytes > MAX_TOTAL_BYTES) {
                                return Result.Failure(CODE_TOO_LARGE, "Total extracted size exceeds 50 MB")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                    zip.closeEntry()
                }
            }
            Result.Success
        } catch (e: Exception) {
            Result.Failure(CODE_INVALID, e.message ?: "Corrupted archive")
        }
    }

    /**
     * 字面量路径检查；canonicalPath 只作为第二道保险，不能代替这里的白名单式判断。
     */
    private fun isSafeName(name: String): Boolean {
        if (name.startsWith("/") || name.startsWith("\\")) return false
        if (name.contains('\\') || name.contains(':') || name.contains('\u0000')) return false
        if (name.length > 512) return false
        val segments = name.split('/')
        if (segments.any { it == ".." || it == "." }) return false
        // 只允许目录条目以 "/" 结尾；中间出现空段（a//b）同样拒绝。
        if (segments.dropLast(1).any { it.isEmpty() }) return false
        if (segments.lastOrNull().isNullOrEmpty() && !name.endsWith("/")) return false
        return true
    }

    private fun readLimited(input: InputStream, limit: Long): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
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

    /**
     * 读取 zip 中央目录，返回 Unix 符号链接条目的名字。
     *
     * 只支持普通 zip（拒绝 zip64）：插件包上限 20MB，没有 zip64 的合理用途，
     * 而支持它会把这段解析复杂化。
     */
    private fun unixSymlinkNames(bytes: ByteArray): Set<String> {
        val eocd = findEndOfCentralDirectory(bytes) ?: throw IOException("missing end of central directory")
        val entryCount = readU16(bytes, eocd + 10)
        val centralOffset = readU32(bytes, eocd + 16)
        if (entryCount == 0xFFFF || centralOffset == 0xFFFFFFFFL) {
            throw IOException("zip64 is not supported")
        }
        var offset = centralOffset.toInt()
        val names = mutableSetOf<String>()
        repeat(entryCount) {
            if (offset < 0 || offset + 46 > bytes.size) throw IOException("bad central directory")
            if (readU32(bytes, offset) != CENTRAL_DIRECTORY_SIGNATURE) {
                throw IOException("bad central directory signature")
            }
            val madeBy = readU16(bytes, offset + 4)
            val nameLength = readU16(bytes, offset + 28)
            val extraLength = readU16(bytes, offset + 30)
            val commentLength = readU16(bytes, offset + 32)
            val externalAttributes = readU32(bytes, offset + 38)
            if (offset + 46 + nameLength + extraLength + commentLength > bytes.size) {
                throw IOException("truncated central directory")
            }
            val name = String(bytes, offset + 46, nameLength, Charsets.UTF_8)
            val platform = (madeBy ushr 8) and 0xFF
            if (platform == UNIX_MADE_BY) {
                val mode = (externalAttributes ushr 16) and 0xFFFFL
                if ((mode and 0xF000L) == 0xA000L) names += name
            }
            offset += 46 + nameLength + extraLength + commentLength
        }
        return names
    }

    private fun findEndOfCentralDirectory(bytes: ByteArray): Int? {
        val lowest = maxOf(0, bytes.size - 22 - 0xFFFF)
        for (index in bytes.size - 22 downTo lowest) {
            if (readU32(bytes, index) == END_OF_CENTRAL_DIRECTORY_SIGNATURE) return index
        }
        return null
    }

    private fun readU16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun readU32(bytes: ByteArray, offset: Int): Long =
        (readU16(bytes, offset).toLong() and 0xFFFFL) or
            ((readU16(bytes, offset + 2).toLong() and 0xFFFFL) shl 16)

    private const val UNIX_MADE_BY = 3
    private const val END_OF_CENTRAL_DIRECTORY_SIGNATURE = 0x06054b50L
    private const val CENTRAL_DIRECTORY_SIGNATURE = 0x02014b50L
}
