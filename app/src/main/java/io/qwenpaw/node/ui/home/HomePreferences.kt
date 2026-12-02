package io.qwenpaw.node.ui.home

import android.content.Context
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.i18n.Texts
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDateTime

object QuickEntryIds {
    const val NEW_CHAT = "new_chat"
    const val TERMINAL = "terminal"
    const val WORKSPACE = "workspace"
    const val INBOX = "inbox"
    const val SETTINGS = "settings"
}

@Serializable
enum class HomeGreetingMode { FIXED, AUTO }

@Serializable
enum class HomeSubtitleMode { FIXED, HITOKOTO }

@Serializable
enum class HitokotoSource { PRESET, REMOTE }

@Serializable
enum class HomeCard { SERVER, AGENT, PENDING, RECENT, QUICK }

@Serializable
data class AutoGreeting(
    val morning: String = "",
    val noon: String = "",
    val afternoon: String = "",
    val evening: String = "",
    val night: String = "",
)

data class HomeDateLabels(
    val yearSuffix: String,
    val monthSuffix: String,
    val daySuffix: String,
    val weekdayPrefix: String,
    /** 周一至周日。 */
    val weekdayNames: List<String>,
    /**
     * 展开日期时使用的 Locale。简体中文沿用「2026 年 12 月 1 日 …」的拼写法；
     * 其它语言走 `DateTimeFormatter` 的本地化格式（例如 `Tue, Dec 1, 2026`）。
     */
    val locale: java.util.Locale = java.util.Locale.SIMPLIFIED_CHINESE,
)

@Serializable
data class HomeDateOptions(
    val year: Boolean = true,
    val month: Boolean = true,
    val day: Boolean = true,
    val hour: Boolean = true,
    val minute: Boolean = true,
    val second: Boolean = true,
    val weekday: Boolean = true,
)

@Serializable
data class QuickGroup(
    val id: String,
    val name: String,
    val entryIds: List<String>,
)

/**
 * 首页展示偏好。
 *
 * 只存用户选择，不存网络数据；一言内容由页面在运行时拉取，失败时回落预置。
 */
@Serializable
data class HomePreferences(
    val greetingMode: HomeGreetingMode = HomeGreetingMode.FIXED,
    val fixedGreeting: String = "",
    val autoGreeting: AutoGreeting = AutoGreeting(),
    val greetingSizeSp: Int = 30,
    val greetingWeight: Int = 700,
    val subtitleMode: HomeSubtitleMode = HomeSubtitleMode.HITOKOTO,
    val fixedSubtitle: String = "",
    val hitokotoSource: HitokotoSource = HitokotoSource.PRESET,
    /** null 表示使用内置预置；空列表表示用户清空了预置。 */
    val hitokotoPresets: List<String>? = null,
    val hitokotoUrl: String = "https://v1.hitokoto.cn/",
    val date: HomeDateOptions = HomeDateOptions(),
    val cardOrder: List<HomeCard> = DEFAULT_CARD_ORDER,
    val hiddenCards: Set<HomeCard> = emptySet(),
    val quickGroups: List<QuickGroup> = DEFAULT_QUICK_GROUPS,
    val hiddenQuickIds: Set<String> = emptySet(),
) {

    fun greeting(hour: Int): String {
        if (greetingMode == HomeGreetingMode.FIXED) {
            return fixedGreeting
        }
        return when {
            hour in 5 until 11 -> autoGreeting.morning
            hour in 11 until 13 -> autoGreeting.noon
            hour in 13 until 18 -> autoGreeting.afternoon
            hour in 18 until 23 -> autoGreeting.evening
            else -> autoGreeting.night
        }
    }

    /** 与 demo 一致：日期，时间 星期；星期在最后。 */
    fun dateText(now: LocalDateTime, labels: HomeDateLabels): String {
        if (labels.locale.language != "zh") return localizedDateText(now, labels)
        val dateParts = buildList {
            if (date.year) add("${now.year} ${labels.yearSuffix}")
            if (date.month) add("${now.monthValue} ${labels.monthSuffix}")
            if (date.day) add("${now.dayOfMonth} ${labels.daySuffix}")
        }
        val dateText = dateParts.joinToString(" ")
        val timeText = buildList {
            if (date.hour) add("%02d".format(now.hour))
            if (date.minute) add("%02d".format(now.minute))
            if (date.second) add("%02d".format(now.second))
        }.joinToString(":")
        val week = if (date.weekday) {
            labels.weekdayPrefix + labels.weekdayNames.getOrElse(now.dayOfWeek.value - 1) { "" }
        } else {
            ""
        }
        var text = dateText
        if (timeText.isNotEmpty()) text += if (text.isEmpty()) timeText else "，$timeText"
        if (week.isNotEmpty()) text += if (text.isEmpty()) week else " $week"
        return text
    }

    /**
     * 非中文语言的日期行：按启用的开关拼出 pattern，再交给 DateTimeFormatter
     * 本地化星期与月份名，避免「2026 Year 12 Month」这种逐段直译。
     */
    private fun localizedDateText(now: LocalDateTime, labels: HomeDateLabels): String {
        val dateParts = buildList {
            if (date.weekday) add("EEE,")
            if (date.month) add("MMM")
            if (date.day) add("d,")
            if (date.year) add("yyyy")
        }
        val datePattern = dateParts.joinToString(" ").trimEnd(',')
        val timePattern = buildList {
            if (date.hour) add("HH")
            if (date.minute) add("mm")
            if (date.second) add("ss")
        }.joinToString(":")
        val pattern = listOf(datePattern, timePattern).filter { it.isNotEmpty() }.joinToString(" ")
        if (pattern.isBlank()) return ""
        return runCatching {
            now.format(java.time.format.DateTimeFormatter.ofPattern(pattern, labels.locale))
        }.getOrDefault("")
    }

    /** 用户编辑过就用用户的，否则用应用内置的 13 条。 */
    fun effectivePresets(): List<String> = hitokotoPresets ?: defaultPresetTexts()

    fun normalized(): HomePreferences {
        val order = (cardOrder.distinct() + DEFAULT_CARD_ORDER).distinct()
        val hidden = hiddenCards.intersect(order.toSet())
        val groups = normalizeGroups(quickGroups)
        val allQuick = groups.flatMap { it.entryIds }.toSet()
        return copy(
            greetingSizeSp = greetingSizeSp.coerceIn(24, 38),
            greetingWeight = greetingWeight.coerceIn(400, 800),
            cardOrder = order,
            hiddenCards = hidden,
            quickGroups = groups,
            hiddenQuickIds = hiddenQuickIds.intersect(allQuick),
        )
    }

    private fun normalizeGroups(raw: List<QuickGroup>): List<QuickGroup> {
        val seenGroups = mutableSetOf<String>()
        val seenEntries = mutableSetOf<String>()
        val groups = raw.mapIndexedNotNull { index, group ->
            val id = group.id.ifBlank { "g$index" }
            if (!seenGroups.add(id)) return@mapIndexedNotNull null
            val entries = group.entryIds.filter { it.isNotBlank() && seenEntries.add(it) }
            QuickGroup(id = id, name = group.name, entryIds = entries)
        }
        return groups.ifEmpty { DEFAULT_QUICK_GROUPS }
    }

    companion object {
        fun defaultPresetTexts(): List<String> =
            Texts.get(R.string.home_hitokoto_presets)
                .lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }

        val DEFAULT_CARD_ORDER = listOf(
            HomeCard.SERVER,
            HomeCard.AGENT,
            HomeCard.PENDING,
            HomeCard.RECENT,
            HomeCard.QUICK,
        )
        val DEFAULT_QUICK_GROUPS = listOf(
            QuickGroup(
                id = "default",
                name = "",
                entryIds = listOf(
                    QuickEntryIds.NEW_CHAT,
                    QuickEntryIds.TERMINAL,
                    QuickEntryIds.WORKSPACE,
                    QuickEntryIds.INBOX,
                ),
            ),
        )
    }
}

object HomePreferencesCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(preferences: HomePreferences): String =
        json.encodeToString(HomePreferences.serializer(), preferences.normalized())

    fun decode(raw: String?): HomePreferences {
        if (raw.isNullOrBlank()) return HomePreferences()
        val decoded = runCatching {
            json.decodeFromString(HomePreferences.serializer(), raw)
        }.getOrDefault(HomePreferences()).normalized()
        // 旧版本的默认是「固定副标题」且内容为空；迁移到新的默认「随机预置」。
        // 显式填过固定副标题的用户保持原样。
        return if (decoded.subtitleMode == HomeSubtitleMode.FIXED && decoded.fixedSubtitle.isBlank()) {
            decoded.copy(subtitleMode = HomeSubtitleMode.HITOKOTO)
        } else {
            decoded
        }
    }
}

class HomePreferencesStore(context: Context) {
    private val prefs = context.getSharedPreferences("qwenpaw_ui", Context.MODE_PRIVATE)

    fun load(): HomePreferences = HomePreferencesCodec.decode(prefs.getString(KEY, null))

    fun save(preferences: HomePreferences) {
        prefs.edit().putString(KEY, HomePreferencesCodec.encode(preferences)).apply()
    }

    private companion object {
        const val KEY = "home_preferences_1_0"
    }
}
