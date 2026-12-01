package io.qwenpaw.node.data.languagepack

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import android.text.TextUtils
import android.view.View
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** 安装失败原因；界面据此给具体说明。 */
enum class InstallError {
    TOO_LARGE,
    FORMAT,
    TAG,
    TAG_CONFLICT,
    NOT_LTR,
    NATIVE_NAME,
    EMPTY,
    PLURAL_OTHER,
    PLACEHOLDER,
}

data class InstallFailure(val error: InstallError, val detail: String = "")

/**
 * 语言包的读取、安装与删除。
 *
 * 内置包在 `assets/language-packs/`（只读），导入/下载包在
 * `filesDir/language-packs/<tag>.json`（`.tmp` 原子改名）。解析结果按 tag
 * 进程内缓存；`attachBaseContext` 会同步读一次，体积上限 4 MB。
 */
class LanguagePackStore private constructor(private val appContext: Context) {

    private val cache = ConcurrentHashMap<String, LanguagePackDto>()
    private val unreadable = ConcurrentHashMap.newKeySet<String>()

    private fun dir(): File = File(appContext.filesDir, DIRECTORY).apply { mkdirs() }

    fun bundledTags(): List<String> = runCatching {
        appContext.assets.list(DIRECTORY)?.toList().orEmpty()
    }.getOrDefault(emptyList())
        .filter { it.endsWith(".json") }
        .map { it.removeSuffix(".json") }

    fun installedTags(): List<String> = runCatching {
        dir().listFiles()?.filter { it.isFile && it.name.endsWith(".json") }.orEmpty()
    }.getOrDefault(emptyList()).map { it.name.removeSuffix(".json") }

    fun isBundled(tag: String): Boolean = tag in bundledTags()

    fun has(tag: String): Boolean = isBundled(tag) || installedFile(tag).isFile

    fun installedFile(tag: String): File = File(dir(), "$tag.json")

    /** 读取包；内置优先于同名的已装包。读取失败返回 null 并记住，避免反复重试。 */
    fun load(tag: String): LanguagePackDto? {
        cache[tag]?.let { return it }
        if (tag in unreadable) return null
        val bytes = runCatching {
            if (isBundled(tag)) {
                appContext.assets.open("$DIRECTORY/$tag.json").use { it.readBytes() }
            } else {
                installedFile(tag).takeIf { it.isFile }?.readBytes()
            }
        }.getOrNull() ?: return null.also { unreadable.add(tag) }
        val pack = LanguagePackJson.parse(bytes) ?: return null.also { unreadable.add(tag) }
        cache[tag] = pack
        return pack
    }

    /**
     * 校验并安装一个语言包文件；成功返回 null。
     *
     * 占位符对齐以 `values/`（简体中文）为基线：导入时逐键解析一次资源，
     * 只在用户主动导入的路径上发生。
     */
    fun install(bytes: ByteArray): InstallFailure? {
        if (bytes.size > PackValidator.MAX_BYTES) return InstallFailure(InstallError.TOO_LARGE)
        val pack = LanguagePackJson.parse(bytes) ?: return InstallFailure(InstallError.FORMAT)
        if (pack.format != LanguagePackJson.FORMAT) return InstallFailure(InstallError.FORMAT)
        if (!PackValidator.isValidTag(pack.tag)) return InstallFailure(InstallError.TAG, pack.tag)
        if (PackValidator.isBuiltInTag(pack.tag) || isBundled(pack.tag)) {
            return InstallFailure(InstallError.TAG_CONFLICT, pack.tag)
        }
        if (!isLtr(pack.tag)) return InstallFailure(InstallError.NOT_LTR, pack.tag)
        if (pack.nativeName.isBlank() || pack.nativeName.length > PackValidator.MAX_NATIVE_NAME) {
            return InstallFailure(InstallError.NATIVE_NAME)
        }
        val entries = pack.strings.size + pack.plurals.size
        if (entries == 0 || entries > PackValidator.MAX_ENTRIES) return InstallFailure(InstallError.EMPTY)

        val base = zhResources()
        val pkg = appContext.packageName

        for ((key, value) in pack.strings) {
            val id = base.getIdentifier(key, "string", pkg)
            if (id == 0) continue // 客户端没有这个键：保留但计入「过时键」
            val baseline = runCatching { base.getString(id) }.getOrNull() ?: continue
            if (PackValidator.placeholderMismatch(baseline, value)) {
                return InstallFailure(InstallError.PLACEHOLDER, key)
            }
        }
        for ((key, forms) in pack.plurals) {
            if (!forms.containsKey("other")) return InstallFailure(InstallError.PLURAL_OTHER, key)
            val id = base.getIdentifier(key, "plurals", pkg)
            if (id == 0) continue
            val baseline = runCatching { base.getQuantityString(id, 2) }.getOrNull() ?: continue
            forms.forEach { (_, text) ->
                if (PackValidator.placeholderMismatch(baseline, text)) {
                    return InstallFailure(InstallError.PLACEHOLDER, key)
                }
            }
        }

        val target = installedFile(pack.tag)
        val tmp = File(target.parentFile, "${target.name}.tmp")
        val written = runCatching {
            tmp.outputStream().use { it.write(bytes) }
            if (!tmp.renameTo(target)) {
                target.delete()
                tmp.renameTo(target)
            } else {
                true
            }
        }.getOrDefault(false)
        if (!written) {
            tmp.delete()
            return InstallFailure(InstallError.FORMAT)
        }
        cache[pack.tag] = pack
        unreadable.remove(pack.tag)
        return null
    }

    /** 只删除导入/下载的包；内置包不可删。 */
    fun delete(tag: String): Boolean {
        if (isBundled(tag)) return false
        val removed = installedFile(tag).delete()
        cache.remove(tag)
        unreadable.remove(tag)
        return removed
    }

    fun invalidate(tag: String) {
        cache.remove(tag)
        unreadable.remove(tag)
    }

    private fun isLtr(tag: String): Boolean =
        TextUtils.getLayoutDirectionFromLocale(Locale.forLanguageTag(tag)) == View.LAYOUT_DIRECTION_LTR

    private fun zhResources() = appContext.createConfigurationContext(
        Configuration(appContext.resources.configuration).apply {
            setLocale(Locale.SIMPLIFIED_CHINESE)
            setLocales(LocaleList(Locale.SIMPLIFIED_CHINESE))
        },
    ).resources

    companion object {
        const val DIRECTORY = "language-packs"

        @Volatile
        private var instance: LanguagePackStore? = null

        /**
         * 进程内单例。
         *
         * `attachBaseContext` 阶段 Application 尚未创建，`applicationContext` 为 null；
         * 直接取会在「语言包激活后冷启动」时抛 NPE。这里取不到就退回传入的 base context，
         * 它的 filesDir 与 assets 与 Application 一致。
         */
        fun of(context: Context): LanguagePackStore =
            instance ?: synchronized(this) {
                instance ?: LanguagePackStore(
                    runCatching { context.applicationContext }.getOrNull() ?: context,
                ).also { instance = it }
            }

        /** 读取一个外部文件内容，超过 [maxBytes] 返回 null（防超大文件）。 */
        fun readAll(input: InputStream, maxBytes: Long = PackValidator.MAX_BYTES): ByteArray? {
            val buffer = ByteArray(64 * 1024)
            val out = java.io.ByteArrayOutputStream()
            var total = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > maxBytes) return null
                out.write(buffer, 0, count)
            }
            return out.toByteArray()
        }
    }
}
