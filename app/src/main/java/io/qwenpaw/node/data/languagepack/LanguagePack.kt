package io.qwenpaw.node.data.languagepack

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 语言包文件格式。
 *
 * 键是 `res/values` 里的资源名（跨版本稳定），`strings` 与 `plurals` 分开存放，
 * 因为 `R.string.foo` 与 `R.plurals.foo` 可以同名。复数按 CLDR 数量类别存，
 * 至少要有 `other`。
 */
@Serializable
data class LanguagePackDto(
    val format: Int = 0,
    val tag: String = "",
    @SerialName("nativeName") val nativeName: String = "",
    val version: String = "",
    val translator: String = "",
    val strings: Map<String, String> = emptyMap(),
    val plurals: Map<String, Map<String, String>> = emptyMap(),
)

/** 下载目录索引（仓库 language-packs/index.json）。 */
@Serializable
data class LanguagePackIndexDto(
    val format: Int = 0,
    val packs: List<LanguagePackIndexEntryDto> = emptyList(),
)

@Serializable
data class LanguagePackIndexEntryDto(
    val tag: String = "",
    @SerialName("nativeName") val nativeName: String = "",
    val version: String = "",
    val file: String = "",
    val sha256: String = "",
    val sizeBytes: Long = 0,
    @SerialName("minAppVersionCode") val minAppVersionCode: Int = 0,
)

object LanguagePackJson {

    /** 当前支持的包格式版本；不匹配的包直接拒绝。 */
    const val FORMAT = 1

    val json = Json { ignoreUnknownKeys = true }

    fun parse(bytes: ByteArray): LanguagePackDto? =
        runCatching {
            json.decodeFromString(LanguagePackDto.serializer(), bytes.decodeToString())
        }.getOrNull()

    fun parseIndex(text: String): LanguagePackIndexDto? =
        runCatching {
            json.decodeFromString(LanguagePackIndexDto.serializer(), text)
        }.getOrNull()
}
