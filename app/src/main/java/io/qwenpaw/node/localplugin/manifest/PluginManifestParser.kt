package io.qwenpaw.node.localplugin.manifest

import io.qwenpaw.node.localplugin.model.PLUGIN_ID_REGEX
import io.qwenpaw.node.localplugin.model.Permission
import io.qwenpaw.node.localplugin.model.Placement
import io.qwenpaw.node.localplugin.model.PluginManifest
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** 通过校验的插件包：清单 + 必须存在于包内的入口文件。 */
data class ParsedPlugin(
    val manifest: PluginManifest,
    val entryFiles: List<String> = manifest.pages.map { it.entry }.distinct(),
)

sealed interface PluginManifestParseResult {
    data class Success(val manifest: PluginManifest) : PluginManifestParseResult {
        val parsed: ParsedPlugin get() = ParsedPlugin(manifest)

        val entryFiles: List<String> get() = parsed.entryFiles
    }

    data class Failure(val reason: String, val code: String) : PluginManifestParseResult
}

/**
 * plugin.json 的纯函数解析与校验。
 *
 * 数量、路径、枚举与权限规则都集中在这里：安装器只负责把字节交给它，
 * 注册表刷新时也复用同一套判断，避免两处规则漂移。
 */
class PluginManifestParser(private val maxBytes: Int = 256 * 1024) {

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(bytes: ByteArray): PluginManifestParseResult {
        if (bytes.size > maxBytes) {
            return failure("plugin.json exceeds ${maxBytes / 1024} KB", CODE_TOO_LARGE)
        }
        val text = runCatching { bytes.decodeToString(throwOnInvalidSequence = true) }.getOrElse {
            return failure("plugin.json is not valid UTF-8", CODE_INVALID_JSON)
        }
        return parseText(text)
    }

    fun parseText(text: String): PluginManifestParseResult {
        if (text.toByteArray(Charsets.UTF_8).size > maxBytes) {
            return failure("plugin.json exceeds ${maxBytes / 1024} KB", CODE_TOO_LARGE)
        }
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject
            ?: return failure("plugin.json is not a valid JSON object", CODE_INVALID_JSON)

        // 先按线上格式核对枚举字段，未知权限/placement 才能得到明确错误码，
        // 而不是在 decodeFromJsonElement 时退化成一个笼统的序列化异常。
        val permissions = strings(root["permissions"], "permissions") ?: return stringError("permissions")
        val permissionWires = Permission.entries.map { it.wire }.toSet()
        permissions.firstOrNull { it !in permissionWires }?.let {
            return failure("Unknown permission: $it", CODE_PERMISSION)
        }

        val placementWires = Placement.entries.map { it.wire }.toSet()
        val pagesElement = root["pages"]
        if (pagesElement != null && pagesElement !is JsonNull) {
            val pages = pagesElement as? JsonArray
                ?: return failure("pages must be an array", CODE_PAGES)
            for (pageElement in pages) {
                val page = pageElement as? JsonObject
                    ?: return failure("pages entries must be objects", CODE_PAGES)
                val placements = strings(page["placements"], "placements") ?: return stringError("placements")
                placements.firstOrNull { it !in placementWires }?.let {
                    return failure("Unknown placement: $it", CODE_PLACEMENT)
                }
            }
        }

        val format = (root["format"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
        if (format != 1) return failure("Unsupported format: ${format ?: "missing"}", CODE_FORMAT)

        val manifest = runCatching {
            json.decodeFromJsonElement(PluginManifest.serializer(), root)
        }.getOrElse {
            return failure(it.message ?: "Invalid plugin.json structure", CODE_INVALID_JSON)
        }

        if (!PLUGIN_ID_REGEX.matches(manifest.id)) {
            return failure("Invalid plugin id: ${manifest.id}", CODE_ID)
        }
        if (manifest.name.isBlank()) return failure("name must not be empty", CODE_NAME)
        if (!VERSION_REGEX.matches(manifest.version)) {
            return failure("version must contain three numeric parts: ${manifest.version}", CODE_VERSION)
        }
        if (manifest.minAppVersion.isNotBlank() && !MIN_APP_VERSION_REGEX.matches(manifest.minAppVersion)) {
            return failure("Invalid minAppVersion: ${manifest.minAppVersion}", CODE_MIN_APP_VERSION)
        }
        if (manifest.storageScope !in PluginManifest.STORAGE_SCOPES) {
            return failure("storageScope must be global or agent", CODE_STORAGE_SCOPE)
        }
        if (manifest.pages.size !in 1..MAX_PAGES) {
            return failure("pages count must be between 1 and $MAX_PAGES", CODE_PAGES)
        }
        if (manifest.handlers.codeLanguages.size > MAX_HANDLERS || manifest.handlers.mimeTypes.size > MAX_HANDLERS) {
            return failure("Each handlers list allows at most $MAX_HANDLERS items", CODE_HANDLERS)
        }

        val pageIds = mutableSetOf<String>()
        for (page in manifest.pages) {
            if (!PAGE_ID_REGEX.matches(page.id)) {
                return failure("Invalid page id: ${page.id}", CODE_PAGE_ID)
            }
            if (!pageIds.add(page.id)) {
                return failure("Duplicate page id: ${page.id}", CODE_PAGE_ID)
            }
            if (!isSafeEntry(page.entry)) {
                return failure("Page entry must be a relative .html path: ${page.entry}", CODE_ENTRY)
            }
            if (page.placements.isEmpty()) {
                return failure("Page ${page.id} must declare placements", CODE_PLACEMENT)
            }
        }
        if (manifest.pages.count { Placement.TAB in it.placements } > 1) {
            return failure("A plugin can declare at most one tab page", CODE_PLACEMENT)
        }

        return PluginManifestParseResult.Success(manifest)
    }

    /**
     * 入口必须是包内相对路径。
     *
     * 反斜杠、盘符与 `..` 都排除：它们要么在 Android 上被当成普通字符（绕开校验后
     * 变成另一个文件），要么在后续 canonicalPath 检查时指向包外。`%` 也排除，
     * 免得 URL 层解码后重新出现 `..`。
     */
    private fun isSafeEntry(entry: String): Boolean {
        if (entry.isBlank()) return false
        if (!entry.endsWith(".html", ignoreCase = true)) return false
        if (entry.startsWith("/") || entry.startsWith("\\")) return false
        if (entry.contains('\\') || entry.contains(':') || entry.contains('%')) return false
        if (File(entry).isAbsolute) return false
        val segments = entry.split('/')
        return segments.none { it.isEmpty() || it == "." || it == ".." }
    }

    private fun strings(element: JsonElement?, field: String): List<String>? {
        if (element == null || element is JsonNull) return emptyList()
        val array = element as? JsonArray ?: return null
        val values = ArrayList<String>(array.size)
        for (item in array) {
            val value = (item as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
            values += value
        }
        return values
    }

    private fun stringError(field: String) =
        failure("$field must be an array of strings", CODE_INVALID_JSON)

    private fun failure(message: String, code: String) =
        PluginManifestParseResult.Failure(reason = message, code = code)

    companion object {
        const val MAX_MANIFEST_BYTES = 256 * 1024
        const val MAX_PAGES = 16
        const val MAX_HANDLERS = 16

        const val CODE_TOO_LARGE = "manifest_too_large"
        const val CODE_INVALID_JSON = "manifest_invalid_json"
        const val CODE_FORMAT = "manifest_bad_format"
        const val CODE_ID = "manifest_bad_id"
        const val CODE_NAME = "manifest_bad_name"
        const val CODE_VERSION = "manifest_bad_version"
        const val CODE_MIN_APP_VERSION = "manifest_bad_min_app_version"
        const val CODE_PAGES = "manifest_bad_pages"
        const val CODE_PAGE_ID = "manifest_bad_page_id"
        const val CODE_ENTRY = "manifest_bad_entry"
        const val CODE_PLACEMENT = "manifest_bad_placement"
        const val CODE_HANDLERS = "manifest_bad_handlers"
        const val CODE_PERMISSION = "manifest_unknown_permission"
        const val CODE_STORAGE_SCOPE = "manifest_bad_storage_scope"

        private val VERSION_REGEX = Regex("^\\d+\\.\\d+\\.\\d+$")
        private val MIN_APP_VERSION_REGEX = Regex("^\\d+(\\.\\d+)*$")
        private val PAGE_ID_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$")
    }
}
