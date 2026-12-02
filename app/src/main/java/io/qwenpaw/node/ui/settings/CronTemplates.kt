package io.qwenpaw.node.ui.settings

import androidx.annotation.StringRes
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.CRON_TIMEZONE
import io.qwenpaw.node.data.model.CronJobSpecDto
import io.qwenpaw.node.data.model.CronScheduleDto
import io.qwenpaw.node.ui.i18n.Texts
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 控制台内置的定时任务模板。
 *
 * 只带常用参数：用户选中后进入编辑器继续调整，模板本身不直接创建任务。
 */
internal data class CronTemplate(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    val cron: String? = null,
    val onceInDays: Long? = null,
    val repeatEveryDays: Int? = null,
    val repeatEndType: String? = null,
    val repeatCount: Int? = null,
    @StringRes val agentPromptRes: Int? = null,
    @StringRes val textRes: Int? = null,
) {
    fun toSpec(timezone: String = CRON_TIMEZONE): CronJobSpecDto {
        val schedule = if (cron != null) {
            CronScheduleDto(type = "cron", cron = cron, timezone = timezone)
        } else {
            val runAt = LocalDateTime.now(ZoneId.of(timezone))
                .plusDays(onceInDays ?: 1)
                .withHour(9)
                .withMinute(0)
                .withSecond(0)
                .withNano(0)
                .atZone(ZoneId.of(timezone))
                .toOffsetDateTime()
                .toString()
            CronScheduleDto(
                type = "once",
                runAt = runAt,
                timezone = timezone,
                repeatEveryDays = repeatEveryDays,
                repeatEndType = if (repeatEveryDays == null) null else repeatEndType,
                repeatCount = if (repeatEndType == "count") repeatCount else null,
            )
        }
        val prompt = agentPromptRes?.let { Texts.get(it) }
        val content = textRes?.let { Texts.get(it) }
        val request = prompt?.let {
            JsonObject(mapOf("input" to JsonPrimitive(it)))
        }
        return CronJobSpecDto(
            name = Texts.get(titleRes),
            schedule = schedule,
            taskType = if (prompt != null) "agent" else "text",
            text = content,
            request = request,
            meta = JsonObject(
                mapOf(
                    "template_id" to JsonPrimitive(id),
                    "template_source" to JsonPrimitive("builtin"),
                ),
            ),
        )
    }
}

internal val CRON_TEMPLATES: List<CronTemplate> = listOf(
    CronTemplate(
        id = "daily_tech_news_brief",
        titleRes = R.string.cron_template_tech_news,
        descriptionRes = R.string.cron_template_tech_news_desc,
        cron = "30 9 * * 1-5",
        agentPromptRes = R.string.cron_template_tech_news_prompt,
    ),
    CronTemplate(
        id = "weekend_relaxation_reminder",
        titleRes = R.string.cron_template_weekend,
        descriptionRes = R.string.cron_template_weekend_desc,
        cron = "0 10 * * 6,0",
        agentPromptRes = R.string.cron_template_weekend_prompt,
    ),
    CronTemplate(
        id = "pomodoro_break_reminder",
        titleRes = R.string.cron_template_pomodoro,
        descriptionRes = R.string.cron_template_pomodoro_desc,
        cron = "*/25 9-17 * * 1-5",
        textRes = R.string.cron_template_pomodoro_text,
    ),
    CronTemplate(
        id = "once_business_trip_prep",
        titleRes = R.string.cron_template_trip,
        descriptionRes = R.string.cron_template_trip_desc,
        onceInDays = 1,
        agentPromptRes = R.string.cron_template_trip_prompt,
    ),
    CronTemplate(
        id = "repeat_medicine_reminder",
        titleRes = R.string.cron_template_medicine,
        descriptionRes = R.string.cron_template_medicine_desc,
        onceInDays = 1,
        repeatEveryDays = 1,
        repeatEndType = "count",
        repeatCount = 14,
        textRes = R.string.cron_template_medicine_text,
    ),
)
