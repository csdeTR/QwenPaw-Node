package io.qwenpaw.node.data.stream

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 工具输出里的一张图片。
 *
 * `view_image` 的结果是「图片块 + 一行说明」，图片以 base64 内联在工具输出的
 * JSON 数组里（见 `docs/protocol.md` 第 8 节的实测记录）。界面要的是缩略图，
 * 不是那一长串字节，所以解析后从 `output` 里摘走。
 */
data class ToolImage(
    /** data URI 或 http(s)/服务端路径，可直接交给 `ChatImageLoader`。 */
    val source: String,
    val name: String? = null,
)

/**
 * 把工具输出拆成「图片」与「其余文本」。
 *
 * 只认 `type=data` 且 `source.media_type` 以 `image/` 开头的块；文本块原样保留，
 * 重新拼成 JSON 数组供工具卡片展示。非 JSON、非数组或没有图片时原样返回。
 */
object ToolOutputImages {

    /** 一次工具输出最多展示的图片数；正常调用只返回一张。 */
    const val MAX_IMAGES = 8

    fun split(output: String?): Pair<List<ToolImage>, String?> {
        if (output.isNullOrBlank()) return emptyList<ToolImage>() to output
        val array = runCatching {
            Json.parseToJsonElement(output) as? JsonArray
        }.getOrNull() ?: return emptyList<ToolImage>() to output

        val images = mutableListOf<ToolImage>()
        val rest = mutableListOf<kotlinx.serialization.json.JsonElement>()
        array.forEach { element ->
            val obj = element as? JsonObject
            val source = obj?.get("source") as? JsonObject
            val mediaType = (source?.get("media_type") as? JsonPrimitive)?.contentOrNull.orEmpty()
            val type = (source?.get("type") as? JsonPrimitive)?.contentOrNull
            val name = (obj?.get("name") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            if (source != null && mediaType.startsWith("image/") && images.size < MAX_IMAGES) {
                when (type) {
                    "base64" -> {
                        val data = (source["data"] as? JsonPrimitive)?.contentOrNull
                        if (!data.isNullOrBlank()) {
                            images += ToolImage("data:$mediaType;base64,$data", name)
                            return@forEach
                        }
                    }
                    "url" -> {
                        val url = (source["url"] as? JsonPrimitive)?.contentOrNull
                        if (!url.isNullOrBlank()) {
                            images += ToolImage(url, name)
                            return@forEach
                        }
                    }
                }
            }
            rest += element
        }
        if (images.isEmpty()) return emptyList<ToolImage>() to output
        val remaining = if (rest.isEmpty()) null else JsonArray(rest).toString()
        return images to remaining
    }
}
