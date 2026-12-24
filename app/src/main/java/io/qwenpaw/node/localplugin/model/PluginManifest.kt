package io.qwenpaw.node.localplugin.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 端内插件清单（plugin.json，format 1）。
 *
 * 所有字段都有默认值：未知字段由解析器的 Json 配置忽略，缺字段走默认值，
 * 结构错误统一由 [io.qwenpaw.node.localplugin.manifest.PluginManifestParser] 报出，
 * 避免反序列化异常直接把安装流程变成堆栈。
 */
@Serializable
data class PluginManifest(
    val format: Int = 0,
    val id: String = "",
    val name: String = "",
    val version: String = "",
    val minAppVersion: String = "",
    val description: String = "",
    val author: String = "",
    val icon: String = "",
    val pages: List<PluginPage> = emptyList(),
    val handlers: PluginHandlers = PluginHandlers(),
    val permissions: List<Permission> = emptyList(),
    val storageScope: String = "global",
    val i18n: Map<String, String> = emptyMap(),
) {
    companion object {
        const val STORAGE_SCOPE_GLOBAL = "global"
        const val STORAGE_SCOPE_AGENT = "agent"

        val STORAGE_SCOPES: Set<String> = setOf(STORAGE_SCOPE_GLOBAL, STORAGE_SCOPE_AGENT)
    }
}

/** 一个可打开的插件页面。 */
@Serializable
data class PluginPage(
    val id: String = "",
    val title: String = "",
    /** 相对插件包根目录的 HTML 入口，例如 `ui/index.html`。 */
    val entry: String = "",
    val icon: String = "",
    val placements: List<Placement> = emptyList(),
)

/** 页面入口位置；线上格式固定为小写。 */
@Serializable
enum class Placement(val wire: String) {
    @SerialName("console")
    CONSOLE("console"),

    @SerialName("home")
    HOME("home"),

    @SerialName("tab")
    TAB("tab"),
    ;

    companion object {
        fun fromWire(value: String): Placement? =
            entries.firstOrNull { it.wire == value.trim().lowercase() }
    }
}

/** 插件可接收的聊天内容类型。 */
@Serializable
data class PluginHandlers(
    val codeLanguages: List<String> = emptyList(),
    val mimeTypes: List<String> = emptyList(),
)

/** 安装时用户可见的权限集合；线上格式固定。 */
@Serializable
enum class Permission(val wire: String) {
    @SerialName("storage")
    STORAGE("storage"),

    @SerialName("network")
    NETWORK("network"),

    @SerialName("clipboard")
    CLIPBOARD("clipboard"),

    @SerialName("qwenpawApi")
    QWENPAW_API("qwenpawApi"),
    ;

    companion object {
        fun fromWire(value: String): Permission? =
            entries.firstOrNull { it.wire == value.trim() }
    }
}

/** 插件 id 的全局格式约束（与安装目录名共用）。 */
val PLUGIN_ID_REGEX = Regex("^[a-z][a-z0-9]*(\\.[a-z0-9][a-z0-9_-]*)+$")

/**
 * 存储层使用的目录名安全检查。
 *
 * 完整格式由 [PLUGIN_ID_REGEX] 把关；这里只保证 id 不会变成跨目录路径，
 * 让已经通过校验的 id 与升级前的老数据都能安全落到文件名里。
 */
fun isSafePluginId(id: String): Boolean =
    id.isNotBlank() &&
        id != "." &&
        id != ".." &&
        id.none { it == '/' || it == '\\' || it == ':' || it == '\u0000' }
