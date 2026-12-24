package io.qwenpaw.node.localplugin.index

/**
 * 比较两个版本号，返回 -1（前者旧）/ 0（相同）/ 1（前者新）。
 *
 * 规则与 `data/update/UpdateChecker.compareVersions` 一致：去掉 `v` 前缀、
 * 构建元数据（`+` 之后）与预发布后缀（`-` 之后），按点分数字段比较，
 * 缺失段按 0 处理，非数字段取前缀数字（取不到按 0）。
 *
 * 复制一份而不是直接引用 `UpdateChecker`：插件模块需要在 JVM 单测里独立编译，
 * 不应把 `data/update` 里的 object 初始化或 Android 依赖带进来。
 */
fun compareVersions(a: String, b: String): Int {
    val left = versionNumbers(a)
    val right = versionNumbers(b)
    for (index in 0 until maxOf(left.size, right.size)) {
        val diff = (left.getOrNull(index) ?: 0) - (right.getOrNull(index) ?: 0)
        if (diff != 0) return if (diff > 0) 1 else -1
    }
    return 0
}

private fun versionNumbers(raw: String): List<Int> {
    var text = raw.trim()
    if (text.startsWith("v", ignoreCase = true)) text = text.substring(1)
    text = text.substringBefore('+').substringBefore('-')
    return text.split('.').map { part ->
        part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
    }
}
