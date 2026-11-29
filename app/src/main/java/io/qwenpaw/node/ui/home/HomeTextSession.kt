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

    fun beginSession() = reroll(emptyList(), null)

    /**
     * 用户主动换一条文案：推进会话 token，并清掉远程缓存让一言重新请求。
     * 预置文案多于一条时尽量避开当前这条，避免点一次却看不出变化。
     */
    fun reroll(presets: List<String>, avoid: String? = null) {
        token++
        remoteKey = null
        remoteValue = null
        if (presets.size <= 1 || avoid == null) return
        var guard = 0
        while (pick(presets) == avoid && guard < 8) {
            token++
            guard++
        }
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
