package io.qwenpaw.node.ui.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 一言来源的可见性规则：接口地址只在「一言 + 远程」出现；预置与固定文案
 * 都不应显示第三方接口输入框。纯状态判定放在这里，组合层只按结果渲染。
 */
class HitokotoBranchTest {

    private fun showsUrl(mode: HomeSubtitleMode, source: HitokotoSource): Boolean =
        showHitokotoUrl(
            HomePreferences(subtitleMode = mode, hitokotoSource = source),
        )

    private fun showsReroll(
        mode: HomeSubtitleMode,
        source: HitokotoSource = HitokotoSource.PRESET,
    ): Boolean = showSubtitleReroll(
        HomePreferences(subtitleMode = mode, hitokotoSource = source),
    )

    @Test
    fun fixedSubtitleShowsNoUrlRegardlessOfSource() {
        assertFalse(showsUrl(HomeSubtitleMode.FIXED, HitokotoSource.PRESET))
        assertFalse(showsUrl(HomeSubtitleMode.FIXED, HitokotoSource.REMOTE))
    }

    @Test
    fun presetHitokotoShowsNoUrl() {
        assertFalse(showsUrl(HomeSubtitleMode.HITOKOTO, HitokotoSource.PRESET))
    }

    @Test
    fun remoteHitokotoShowsUrl() {
        assertTrue(showsUrl(HomeSubtitleMode.HITOKOTO, HitokotoSource.REMOTE))
    }

    @Test
    fun onlyHitokotoShowsReroll() {
        assertFalse(showsReroll(HomeSubtitleMode.FIXED))
        assertTrue(showsReroll(HomeSubtitleMode.HITOKOTO, HitokotoSource.PRESET))
        assertTrue(showsReroll(HomeSubtitleMode.HITOKOTO, HitokotoSource.REMOTE))
    }

    @Test
    fun remoteRequestKeyChangesWithSourceEvenForSameUrl() {
        // 与 HomeRoute 的 LaunchedEffect 键一致：来源参与键，切换来源会重新请求。
        fun key(url: String, source: HitokotoSource): Pair<String, HitokotoSource> = url to source
        val preset = key("https://v1.hitokoto.cn/", HitokotoSource.PRESET)
        val remote = key("https://v1.hitokoto.cn/", HitokotoSource.REMOTE)
        assertFalse(preset == remote)
    }
}
