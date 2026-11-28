package io.qwenpaw.node.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlin.random.Random

/**
 * 首页随机文案的进程会话。
 *
 * 每次 App 从后台回到前台（`visibleCount` 0 → 1）开启新一轮：
 * 预置文案重新抽一条，远程一言重新拉一次。切换 tab 或返回首页不再触发刷新。
 */
object HomeTextSession {
    var token by mutableIntStateOf(0)
        private set

    private var remoteKey: String? = null
    private var remoteValue: String? = null

    fun beginSession() {
        token++
        remoteKey = null
        remoteValue = null
    }

    fun pick(presets: List<String>): String {
        if (presets.isEmpty()) return ""
        return presets[Random(token).nextInt(presets.size)]
    }

    fun remoteCacheKey(url: String): String = "$token|$url"

    fun cachedRemote(url: String): String? =
        remoteValue.takeIf { remoteKey == remoteCacheKey(url) }

    fun putRemote(url: String, value: String?) {
        remoteKey = remoteCacheKey(url)
        remoteValue = value
    }
}
