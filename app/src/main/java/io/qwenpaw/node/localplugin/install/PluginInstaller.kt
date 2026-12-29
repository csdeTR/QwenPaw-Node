package io.qwenpaw.node.localplugin.install

import android.content.Context
import io.qwenpaw.node.localplugin.index.compareVersions
import io.qwenpaw.node.localplugin.manifest.PluginManifestParseResult
import io.qwenpaw.node.localplugin.manifest.PluginManifestParser
import io.qwenpaw.node.localplugin.store.InstalledPlugin
import io.qwenpaw.node.localplugin.store.PluginStore
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

sealed interface InstallResult {
    data class Success(
        val id: String,
        val version: String,
        val permissions: List<String>,
        val warnings: List<String> = emptyList(),
    ) : InstallResult

    data class Failure(val code: String, val message: String) : InstallResult

    /** 需要用户二次确认；[existing] 是当前已安装的版本，供对话框展示来源与版本。 */
    data class NeedsConfirmation(
        val code: String,
        val message: String,
        val existing: InstalledPlugin,
    ) : InstallResult
}

@Serializable
private data class PackageMetadata(
    val sha256: String = "",
    val sourceId: String = "",
    val sourceUrl: String? = null,
    val installedAt: Long = 0L,
)

/**
 * 插件 zip 安装器。
 *
 * 流程：校验大小与 SHA → 解压到 `.staging` → 解析 manifest → 校验入口文件 →
 * 同版本/跨来源/降级判定 → 移动到 `<id>/<version>.tmp` 再改正式目录 → 写 registry。
 * 任一步失败都只删除 staging，旧版本目录与 registry 保持原样。
 */
class PluginInstaller(
    @Suppress("UNUSED_PARAMETER") context: Context,
    private val store: PluginStore,
    private val currentAppVersion: String,
    private val now: () -> Long = { System.currentTimeMillis() },
) {

    private val parser = PluginManifestParser()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun installZip(
        bytes: ByteArray,
        sourceId: String,
        sourceUrl: String?,
        expectedSha256: String?,
        isUpdate: Boolean,
        onProgress: (Float) -> Unit,
    ): InstallResult = withContext(Dispatchers.IO) {
        if (bytes.size > ZipExtractor.MAX_ARCHIVE_BYTES) {
            return@withContext InstallResult.Failure(ERROR_ZIP_TOO_LARGE, "Archive exceeds 20 MB")
        }
        onProgress(0f)
        val actualSha = sha256(bytes)
        if (!expectedSha256.isNullOrBlank() && !actualSha.equals(expectedSha256.trim(), ignoreCase = true)) {
            return@withContext InstallResult.Failure(ERROR_SHA256, "Archive checksum mismatch")
        }
        onProgress(0.05f)

        val staging = File(store.stagingDirectory, UUID.randomUUID().toString())
        if (!staging.mkdirs()) {
            return@withContext InstallResult.Failure(ERROR_IO, "Cannot create install staging directory")
        }
        try {
            when (val extracted = ZipExtractor.extract(bytes, staging)) {
                is ZipExtractor.Result.Failure ->
                    return@withContext InstallResult.Failure(extracted.code, extracted.message)
                ZipExtractor.Result.Success -> Unit
            }
            onProgress(0.3f)

            val manifestFile = File(staging, MANIFEST_FILE)
            if (!manifestFile.isFile) {
                return@withContext InstallResult.Failure(ERROR_MANIFEST, "Archive is missing plugin.json")
            }
            val parsed = when (val result = parser.parse(manifestFile.readBytes())) {
                is PluginManifestParseResult.Success -> result.parsed
                is PluginManifestParseResult.Failure ->
                    return@withContext InstallResult.Failure(result.code, result.reason)
            }
            val manifest = parsed.manifest

            if (manifest.minAppVersion.isNotBlank() &&
                compareVersions(currentAppVersion, manifest.minAppVersion) < 0
            ) {
                return@withContext InstallResult.Failure(
                    ERROR_MIN_APP_VERSION,
                    "This plugin requires App ${manifest.minAppVersion} or newer",
                )
            }

            val stagingRoot = staging.canonicalFile
            for (entry in parsed.entryFiles) {
                val file = File(staging, entry)
                if (!file.isFile || !file.canonicalFile.path.startsWith(stagingRoot.path + File.separator)) {
                    return@withContext InstallResult.Failure(ERROR_MISSING_ENTRY, "Archive is missing page file: $entry")
                }
            }
            onProgress(0.55f)

            val existing = store.find(manifest.id)
            if (existing != null) {
                if (existing.sourceId.isNotBlank() && existing.sourceId != sourceId && !isUpdate) {
                    return@withContext InstallResult.NeedsConfirmation(
                        CONFIRM_SOURCE_CHANGE,
                        "Already installed from another source: ${existing.name}. Replace it with this source?",
                        existing,
                    )
                }
                val versionDiff = compareVersions(manifest.version, existing.version)
                if (versionDiff == 0) {
                    val installedSha = readInstalledSha(existing)
                    if (!isUpdate && (installedSha == null || !installedSha.equals(actualSha, ignoreCase = true))) {
                        return@withContext InstallResult.NeedsConfirmation(
                            CONFIRM_SAME_VERSION,
                            "Same version has different content. Overwrite?",
                            existing,
                        )
                    }
                } else if (versionDiff < 0 && !isUpdate) {
                    return@withContext InstallResult.Failure(
                        ERROR_DOWNGRADE,
                        "Downgrade to ${manifest.version} is not allowed outside developer mode",
                    )
                }
            }

            File(staging, PACKAGE_META_FILE).writeText(
                json.encodeToString(
                    PackageMetadata.serializer(),
                    PackageMetadata(
                        sha256 = actualSha,
                        sourceId = sourceId,
                        sourceUrl = sourceUrl,
                        installedAt = now(),
                    ),
                ),
            )

            val pluginDir = store.pluginDirectory(manifest.id)
            if (!pluginDir.isDirectory && !pluginDir.mkdirs()) {
                return@withContext InstallResult.Failure(ERROR_IO, "Cannot create plugin directory")
            }
            val versionDir = File(pluginDir, manifest.version)
            val workDir = File(pluginDir, "${manifest.version}.tmp")
            workDir.deleteRecursively()
            if (!staging.renameTo(workDir)) {
                return@withContext InstallResult.Failure(ERROR_IO, "Cannot move installed files")
            }
            val backupDir = File(pluginDir, "${manifest.version}.bak")
            backupDir.deleteRecursively()
            val hadExistingVersion = versionDir.exists()
            if (hadExistingVersion && !versionDir.renameTo(backupDir)) {
                workDir.deleteRecursively()
                return@withContext InstallResult.Failure(ERROR_IO, "Cannot replace previous version directory")
            }
            if (!workDir.renameTo(versionDir)) {
                if (hadExistingVersion) backupDir.renameTo(versionDir)
                workDir.deleteRecursively()
                return@withContext InstallResult.Failure(ERROR_IO, "Cannot write version directory")
            }
            onProgress(0.85f)

            val iconPath = resolveIcon(versionDir, manifest.icon.ifBlank { manifest.pages.firstOrNull()?.icon.orEmpty() })
            val entry = InstalledPlugin(
                id = manifest.id,
                name = manifest.name,
                version = manifest.version,
                activeVersion = manifest.version,
                enabled = existing?.enabled ?: true,
                sourceId = sourceId,
                grantedPermissions = manifest.permissions.map { it.wire }.distinct(),
                installedAt = existing?.installedAt ?: now(),
                updatedAt = now(),
                iconPath = iconPath,
                defaultPageId = existing?.defaultPageId.orEmpty(),
            )
            if (!store.install(entry)) {
                versionDir.deleteRecursively()
                if (hadExistingVersion) backupDir.renameTo(versionDir)
                return@withContext InstallResult.Failure(ERROR_REGISTRY, "Cannot write plugin registry")
            }
            backupDir.deleteRecursively()
            onProgress(1f)
            InstallResult.Success(
                id = manifest.id,
                version = manifest.version,
                permissions = entry.grantedPermissions,
                warnings = buildList {
                    if (iconPath == null && manifest.icon.isNotBlank()) {
                        add("Icon file is missing: ${manifest.icon}")
                    }
                },
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            InstallResult.Failure(ERROR_IO, e.message ?: "Installation failed")
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun readInstalledSha(existing: InstalledPlugin): String? {
        val dir = store.versionDir(existing.id, existing.version)
        val meta = File(dir, PACKAGE_META_FILE)
        if (!meta.isFile) return null
        return runCatching {
            json.decodeFromString(PackageMetadata.serializer(), meta.readText()).sha256.ifBlank { null }
        }.getOrNull()
    }

    private fun resolveIcon(versionDir: File, path: String): String? {
        if (path.isBlank()) return null
        return runCatching {
            val root = versionDir.canonicalFile
            val file = File(versionDir, path).canonicalFile
            if (file.path.startsWith(root.path + File.separator) && file.isFile) file.absolutePath else null
        }.getOrNull()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    companion object {
        const val MANIFEST_FILE = "plugin.json"
        const val PACKAGE_META_FILE = ".qwenpaw-install.json"

        const val ERROR_ZIP_TOO_LARGE = "zip_too_large"
        const val ERROR_SHA256 = "sha256_mismatch"
        const val ERROR_MANIFEST = "manifest_invalid"
        const val ERROR_MIN_APP_VERSION = "min_app_version"
        const val ERROR_MISSING_ENTRY = "missing_entry"
        const val ERROR_DOWNGRADE = "downgrade_not_allowed"
        const val ERROR_IO = "io_error"
        const val ERROR_REGISTRY = "registry_write_failed"

        const val CONFIRM_SOURCE_CHANGE = "confirm_source_change"
        const val CONFIRM_SAME_VERSION = "confirm_same_version"
    }
}
