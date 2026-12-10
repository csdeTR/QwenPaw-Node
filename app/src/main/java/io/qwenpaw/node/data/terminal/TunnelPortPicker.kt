package io.qwenpaw.node.data.terminal

import kotlin.random.Random

/**
 * 本机监听端口的挑选。
 *
 * 区间内先随机洗牌再逐个试绑，避开系统占用的端口；区间耗尽即失败，调用方提示用户放宽区间。
 * 试绑通过到 SSH 真正绑定之间仍有极短竞态，绑定失败时由隧道管理换下一个端口重试。
 */
object TunnelPortPicker {
    const val MIN_PORT = 1024
    const val MAX_PORT = 65535
    /** 一次最多扫 500 个端口：再宽就不是「区间」而是全量扫描，冷启动会被拖慢。 */
    const val MAX_SPAN = 500

    fun valid(min: Int, max: Int): Boolean =
        min in MIN_PORT..MAX_PORT && max in MIN_PORT..MAX_PORT && min <= max && max - min <= MAX_SPAN

    /** 返回区间内第一个可绑定的端口；区间非法或全部占用时返回 null。 */
    fun pick(
        min: Int,
        max: Int,
        isFree: (Int) -> Boolean,
        random: Random = Random.Default,
    ): Int? {
        if (!valid(min, max)) return null
        val ports = (min..max).shuffled(random)
        return ports.firstOrNull { runCatching { isFree(it) }.getOrDefault(false) }
    }
}