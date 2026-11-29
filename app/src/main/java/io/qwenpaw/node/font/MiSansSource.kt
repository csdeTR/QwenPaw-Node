package io.qwenpaw.node.font

/** MiSans 的来源：已下载字体包，或系统自带字体。 */
enum class MiSansSource {
    DOWNLOADED,
    SYSTEM;

    companion object {
        /** 旧版本只有 use_misans 布尔值；新键缺失时按原来的字体包行为处理。 */
        fun fromStored(raw: String?): MiSansSource =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DOWNLOADED
    }
}
