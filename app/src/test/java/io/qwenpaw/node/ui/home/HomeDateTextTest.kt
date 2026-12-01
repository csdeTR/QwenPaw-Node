package io.qwenpaw.node.ui.home

import java.time.LocalDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeDateTextTest {

    private val now = LocalDateTime.of(2026, 12, 1, 6, 2, 53)

    private fun labels(locale: Locale) = HomeDateLabels(
        yearSuffix = "年",
        monthSuffix = "月",
        daySuffix = "日",
        weekdayPrefix = "周",
        weekdayNames = listOf("一", "二", "三", "四", "五", "六", "日"),
        locale = locale,
    )

    @Test
    fun `简体中文沿用逐段拼写`() {
        val text = HomePreferences().dateText(now, labels(Locale.SIMPLIFIED_CHINESE))
        assertEquals("2026 年 12 月 1 日，06:02:53 周二", text)
    }

    @Test
    fun `英文使用本地化日期而不是逐段直译`() {
        val text = HomePreferences().dateText(now, labels(Locale.ENGLISH))
        assertEquals("Tue, Dec 1, 2026 06:02:53", text)
    }

    @Test
    fun `关闭年份时英文不残留逗号`() {
        val prefs = HomePreferences(date = HomeDateOptions(year = false))
        val text = prefs.dateText(now, labels(Locale.ENGLISH))
        assertEquals("Tue, Dec 1 06:02:53", text)
    }

    @Test
    fun `全部关闭时返回空串`() {
        val prefs = HomePreferences(
            date = HomeDateOptions(
                year = false,
                month = false,
                day = false,
                hour = false,
                minute = false,
                second = false,
                weekday = false,
            ),
        )
        assertEquals("", prefs.dateText(now, labels(Locale.ENGLISH)))
        assertEquals("", prefs.dateText(now, labels(Locale.SIMPLIFIED_CHINESE)))
    }
}
