package io.qwenpaw.node.ui

import io.qwenpaw.node.R
import io.qwenpaw.node.TestTexts
import io.qwenpaw.node.ui.i18n.Texts
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.assertEquals

/**
 * relativeDay 的月日部分必须跟随生效语言，而不是运行环境的默认 Locale：
 * 中文设备装英文界面时曾输出「12月 1」这种混排。
 *
 * 时区固定为 Asia/Shanghai 并显式传给 [TimeLabels] 的每个入口，
 * 不依赖运行环境的默认值：UTC 的 CI runner 上「6 月 15 日零点」
 * 会被解析成 6 月 14 日，断言随环境漂移。
 */
class TimeLabelsLocaleTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    /** 今年内另一月的 15 日，避开「今天/昨天」与跨年分支。 */
    private fun sameYearTarget(): Pair<LocalDate, String> {
        val today = LocalDate.now(zone)
        val month = if (today.monthValue == 6) 1 else 6
        val date = today.withMonth(month).withDayOfMonth(15)
        return date to date.atStartOfDay(zone).toInstant().toString()
    }

    @Before
    fun setUp() {
        TestTexts.install()
    }

    @After
    fun tearDown() {
        Texts.clearLocaleOverride()
        TestTexts.reinstall()
    }

    @Test
    fun `英文界面用英文月名`() {
        Texts.installResolver { id, _ ->
            when (id) {
                R.string.time_pattern_month_day -> "MMM d"
                R.string.time_today -> "Today"
                R.string.time_yesterday -> "Yesterday"
                else -> id.toString()
            }
        }
        Texts.installLocale(Locale.ENGLISH)
        val (target, raw) = sameYearTarget()
        val expected = target.format(
            java.time.format.DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH),
        )
        assertEquals(expected, TimeLabels.relativeDay(raw, zone))
    }

    @Test
    fun `中文界面保持中文月日`() {
        Texts.installResolver { id, _ ->
            when (id) {
                R.string.time_pattern_month_day -> "M月d日"
                R.string.time_today -> "今天"
                R.string.time_yesterday -> "昨天"
                else -> id.toString()
            }
        }
        Texts.installLocale(Locale.SIMPLIFIED_CHINESE)
        val (target, raw) = sameYearTarget()
        assertEquals("${target.monthValue}月${target.dayOfMonth}日", TimeLabels.relativeDay(raw, zone))
    }
}
