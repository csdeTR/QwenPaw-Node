package io.qwenpaw.node.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class HomePreferencesTest {

    private val labels = HomeDateLabels(
        yearSuffix = "年",
        monthSuffix = "月",
        daySuffix = "日",
        weekdayPrefix = "周",
        weekdayNames = listOf("一", "二", "三", "四", "五", "六", "日"),
    )

    @Test
    fun `auto greeting covers all periods`() {
        val prefs = HomePreferences(
            greetingMode = HomeGreetingMode.AUTO,
            autoGreeting = AutoGreeting(
                morning = "早上好",
                noon = "中午好",
                afternoon = "下午好",
                evening = "晚上好",
                night = "晚安",
            ),
        )
        assertEquals("早上好", prefs.greeting(6))
        assertEquals("早上好", prefs.greeting(10))
        assertEquals("中午好", prefs.greeting(12))
        assertEquals("下午好", prefs.greeting(15))
        assertEquals("晚上好", prefs.greeting(20))
        assertEquals("晚安", prefs.greeting(23))
        assertEquals("晚安", prefs.greeting(3))
    }

    @Test
    fun `date puts weekday after time`() {
        val prefs = HomePreferences(
            date = HomeDateOptions(
                year = true,
                month = true,
                day = true,
                hour = true,
                minute = true,
                second = true,
                weekday = true,
            ),
        )
        val text = prefs.dateText(LocalDateTime.of(2026, 11, 21, 8, 57, 33), labels)
        assertEquals("2026 年 11 月 21 日，08:57:33 周六", text)
    }

    @Test
    fun `date skips disabled parts`() {
        val prefs = HomePreferences(
            date = HomeDateOptions(
                year = true,
                month = true,
                day = true,
                hour = false,
                minute = false,
                second = false,
                weekday = false,
            ),
        )
        assertEquals("2026 年 11 月 21 日", prefs.dateText(LocalDateTime.of(2026, 11, 21, 8, 57, 33), labels))
    }

    @Test
    fun `normalize keeps cards complete and unique`() {
        val prefs = HomePreferences(
            cardOrder = listOf(HomeCard.QUICK, HomeCard.SERVER, HomeCard.QUICK),
            hiddenCards = setOf(HomeCard.RECENT),
        ).normalized()

        assertEquals(prefs.cardOrder.distinct(), prefs.cardOrder)
        assertTrue(prefs.cardOrder.containsAll(HomePreferences.DEFAULT_CARD_ORDER))
        assertEquals(setOf(HomeCard.RECENT), prefs.hiddenCards)
    }

    @Test
    fun `quick groups deduplicate entries and keep default when empty`() {
        val prefs = HomePreferences(
            quickGroups = listOf(
                QuickGroup("a", "常用", listOf("terminal", "terminal")),
                QuickGroup("a", "重复", listOf("models")),
                QuickGroup("b", "", listOf("models")),
            ),
        ).normalized()

        assertEquals(listOf("a", "b"), prefs.quickGroups.map { it.id })
        assertEquals(listOf("terminal"), prefs.quickGroups[0].entryIds)
        assertEquals(listOf("models"), prefs.quickGroups[1].entryIds)
        assertEquals("", prefs.quickGroups[1].name)

        val empty = HomePreferences(quickGroups = emptyList()).normalized()
        assertEquals(HomePreferences.DEFAULT_QUICK_GROUPS, empty.quickGroups)
    }

    @Test
    fun `custom preset texts survive codec and empty list stays empty`() {
        val custom = listOf("第一条", "第二条")
        val decoded = HomePreferencesCodec.decode(
            HomePreferencesCodec.encode(HomePreferences(hitokotoPresets = custom)),
        )
        assertEquals(custom, decoded.effectivePresets())

        val cleared = HomePreferences(hitokotoPresets = emptyList())
        assertEquals(emptyList<String>(), cleared.effectivePresets())
    }

    @Test
    fun `random text session advances and caches within one session`() {
        val before = HomeTextSession.token
        HomeTextSession.beginSession()
        assertEquals(before + 1, HomeTextSession.token)
        val picked = HomeTextSession.pick(listOf("a", "b", "c"))
        assertTrue(picked in setOf("a", "b", "c"))
        assertEquals("", HomeTextSession.pick(emptyList()))

        HomeTextSession.putRemote("https://example.test", "缓存")
        assertEquals("缓存", HomeTextSession.cachedRemote("https://example.test"))
        HomeTextSession.beginSession()
        assertEquals(null, HomeTextSession.cachedRemote("https://example.test"))
    }

    @Test
    fun `reroll advances token, clears remote cache and avoids current preset`() {
        HomeTextSession.putRemote("https://example.test", "缓存")
        val before = HomeTextSession.token
        HomeTextSession.reroll(listOf("a", "b"), avoid = "a")
        assertTrue(HomeTextSession.token > before)
        assertEquals(null, HomeTextSession.cachedRemote("https://example.test"))
        assertTrue(HomeTextSession.pick(listOf("a", "b")) in setOf("a", "b"))
    }

    @Test
    fun `codec round trip survives bad json`() {
        val prefs = HomePreferences(
            fixedGreeting = "早上好",
            cardOrder = listOf(HomeCard.AGENT, HomeCard.SERVER),
            hiddenCards = setOf(HomeCard.QUICK),
        ).normalized()
        val decoded = HomePreferencesCodec.decode(HomePreferencesCodec.encode(prefs))
        assertEquals(prefs, decoded)

        assertEquals(HomePreferences(), HomePreferencesCodec.decode("{broken"))
        assertEquals(HomePreferences(), HomePreferencesCodec.decode(null))
    }
}
