package io.qwenpaw.node.data.channel

import androidx.annotation.StringRes
import io.qwenpaw.node.R

enum class ChannelFormAlertLevel {
    INFO,
    WARNING,
}

data class ChannelFormAlert(
    @StringRes val textRes: Int,
    val level: ChannelFormAlertLevel = ChannelFormAlertLevel.INFO,
)

enum class ChannelFormControl {
    DEFAULT,
    SELECT,
    SLIDER,
    TEXT,
    TEXTAREA,
}

data class ChannelFormFieldSpec(
    val name: String,
    val control: ChannelFormControl = ChannelFormControl.DEFAULT,
    /** 下拉选项；只在 [control] 为 [ChannelFormControl.SELECT] 时使用。 */
    val options: List<String> = emptyList(),
    /** 覆盖服务端或公共映射里的说明。 */
    @StringRes val helpRes: Int? = null,
    val visibleWhen: ((ChannelFormValues) -> Boolean)? = null,
)

data class ChannelFormGroupSpec(
    val key: String,
    @StringRes val titleRes: Int,
    val fields: List<ChannelFormFieldSpec>,
    val defaultExpanded: Boolean = false,
)

data class ChannelQrSpec(
    val pollIntervalMs: Long = 2_000,
    /** 页面上的入口标题，也是二维码面板标题。 */
    @StringRes val labelRes: Int,
    /** 入口按钮的文案；console 与标题分开。 */
    @StringRes val actionRes: Int,
    @StringRes val hintRes: Int,
)

data class ChannelFormSpec(
    val channelKey: String,
    val alerts: List<ChannelFormAlert> = emptyList(),
    /** 频道专属折叠组，按 console 顺序排列。 */
    val groups: List<ChannelFormGroupSpec> = emptyList(),
    /** 频道专属的平铺字段（console 没有分组时）。 */
    val fields: List<ChannelFormFieldSpec> = emptyList(),
    val qr: ChannelQrSpec? = null,
)

/**
 * 频道配置页的声明式目录。
 *
 * 成员只描述 console 的呈现结构：字段顺序、分组、控件类型、提示与二维码参数。
 * 字段的标题、说明与占位符仍由 [ChannelField] 的公共资源提供，避免同一份文案
 * 在目录与资源里各写一遍。未登记目录的频道继续按 schema 平铺渲染。
 */
object ChannelFormCatalog {

    private const val CHANNEL_DOC_PREFIX = "https://qwenpaw.agentscope.io/docs/channels/?lang="

    private val DOC_URL_EN = mapOf(
        "dingtalk" to CHANNEL_DOC_PREFIX + "en#DingTalk-recommended",
        "feishu" to CHANNEL_DOC_PREFIX + "en#Feishu-Lark",
        "imessage" to CHANNEL_DOC_PREFIX + "en#iMessage-macOS-only",
        "discord" to CHANNEL_DOC_PREFIX + "en#Discord",
        "qq" to CHANNEL_DOC_PREFIX + "en#QQ",
        "telegram" to CHANNEL_DOC_PREFIX + "en#Telegram",
        "mqtt" to CHANNEL_DOC_PREFIX + "en#MQTT",
        "mattermost" to CHANNEL_DOC_PREFIX + "en#Mattermost",
        "matrix" to CHANNEL_DOC_PREFIX + "en#Matrix",
        "sip" to CHANNEL_DOC_PREFIX + "en#SIP",
        "wecom" to CHANNEL_DOC_PREFIX + "en#WeCom-WeChat-Work",
        "wechat" to CHANNEL_DOC_PREFIX + "en#WeChat-Personal-iLink",
        "xiaoyi" to "https://developer.huawei.com/consumer/cn/doc/service/openclaw-0000002518410344",
        "yuanbao" to CHANNEL_DOC_PREFIX + "en#Yuanbao",
        "onebot" to CHANNEL_DOC_PREFIX + "en#OneBot-v11-NapCat--QQ-full-protocol",
        "slack" to CHANNEL_DOC_PREFIX + "en#Slack",
    )

    private val DOC_URL_ZH = mapOf(
        "dingtalk" to CHANNEL_DOC_PREFIX + "zh#%E9%92%89%E9%92%89%E6%8E%A8%E8%8D%90",
        "feishu" to CHANNEL_DOC_PREFIX + "zh#%E9%A3%9E%E4%B9%A6",
        "imessage" to CHANNEL_DOC_PREFIX + "zh#iMessage%E4%BB%85-macOS",
        "discord" to CHANNEL_DOC_PREFIX + "zh#Discord",
        "qq" to CHANNEL_DOC_PREFIX + "zh#QQ",
        "telegram" to CHANNEL_DOC_PREFIX + "zh#Telegram",
        "mqtt" to CHANNEL_DOC_PREFIX + "zh#MQTT",
        "mattermost" to CHANNEL_DOC_PREFIX + "zh#Mattermost",
        "matrix" to CHANNEL_DOC_PREFIX + "zh#Matrix",
        "sip" to CHANNEL_DOC_PREFIX + "zh#SIP",
        "wecom" to CHANNEL_DOC_PREFIX + "zh#%E4%BC%81%E4%B8%9A%E5%BE%AE%E4%BF%A1",
        "wechat" to CHANNEL_DOC_PREFIX + "zh#%E5%BE%AE%E4%BF%A1%E4%B8%AA%E4%BA%BAiLink",
        "xiaoyi" to "https://developer.huawei.com/consumer/cn/doc/service/openclaw-0000002518410344",
        "yuanbao" to CHANNEL_DOC_PREFIX + "zh#%E8%85%BE%E8%AE%AF%E5%85%83%E5%AE%9DYuanbao",
        "onebot" to CHANNEL_DOC_PREFIX + "zh#OneBot-v11NapCat--QQ-%E5%AE%8C%E6%95%B4%E5%8D%8F%E8%AE%AE",
        "slack" to CHANNEL_DOC_PREFIX + "zh#Slack",
    )

    private val STREAMING_CHANNELS = setOf(
        "wecom", "telegram", "dingtalk", "feishu", "qq",
        "discord", "slack", "matrix", "xiaoyi",
    )

    private val ACCESS_CONTROL_CHANNELS = setOf(
        "telegram", "dingtalk", "discord", "feishu", "wecom", "mattermost",
        "matrix", "wechat", "imessage", "onebot", "qq", "mqtt", "xiaoyi",
        "yuanbao", "slack",
    )

    fun docUrl(channel: String, zh: Boolean): String? =
        (if (zh) DOC_URL_ZH else DOC_URL_EN)[channel]

    /** 频道专属目录；返回 null 表示该频道尚未登记，按 schema 平铺渲染。 */
    fun forChannel(channel: String): ChannelFormSpec? = when (channel) {
        "dingtalk" -> dingtalk()
        "wechat" -> wechat()
        "voice" -> voice()
        else -> null
    }

    /**
     * 公共的「消息呈现」组。
     *
     * 工具长度只在对应开关打开时出现；流式输出按 console 的频道白名单显示，
     * 钉钉额外带「仅 card 生效」说明；飞书的折叠思考只在流式输出开启时出现。
     */
    fun presentationGroup(channel: String): ChannelFormGroupSpec {
        val fields = buildList {
            if (channel != "voice") add(ChannelFormFieldSpec("bot_prefix"))
            add(ChannelFormFieldSpec("show_tool_calls"))
            add(
                ChannelFormFieldSpec(
                    name = "tool_call_max_length",
                    control = ChannelFormControl.SLIDER,
                    visibleWhen = { it.switches["show_tool_calls"] == true },
                ),
            )
            add(ChannelFormFieldSpec("show_tool_results"))
            add(
                ChannelFormFieldSpec(
                    name = "tool_result_max_length",
                    control = ChannelFormControl.SLIDER,
                    visibleWhen = { it.switches["show_tool_results"] == true },
                ),
            )
            if (channel != "console") add(ChannelFormFieldSpec("show_thinking"))
            if (channel in STREAMING_CHANNELS) {
                add(
                    ChannelFormFieldSpec(
                        name = "streaming_enabled",
                        helpRes = if (channel == "dingtalk") {
                            R.string.channels_streaming_dingtalk_hint
                        } else {
                            null
                        },
                    ),
                )
            }
            if (channel == "feishu") {
                add(
                    ChannelFormFieldSpec(
                        name = "auto_collapse_thinking",
                        visibleWhen = { it.switches["streaming_enabled"] == true },
                    ),
                )
            }
        }
        return ChannelFormGroupSpec(
            key = "presentation",
            titleRes = R.string.channels_group_presentation,
            fields = fields,
            defaultExpanded = channel == "console",
        )
    }

    /** 公共的「高级」组；15 个内置频道带访问控制三开关。 */
    fun advancedGroup(channel: String): ChannelFormGroupSpec? {
        if (channel == "console") return null
        val fields = buildList {
            if (channel in ACCESS_CONTROL_CHANNELS) {
                add(ChannelFormFieldSpec("access_control_dm"))
                add(ChannelFormFieldSpec("access_control_group"))
                add(ChannelFormFieldSpec("require_mention"))
            }
            if (channel == "feishu") add(ChannelFormFieldSpec("ignore_mention_all"))
            add(ChannelFormFieldSpec("no_text_debounce"))
        }
        return ChannelFormGroupSpec(
            key = "advanced",
            titleRes = R.string.channels_group_advanced,
            fields = fields,
        )
    }

    private fun dingtalk() = ChannelFormSpec(
        channelKey = "dingtalk",
        alerts = listOf(
            ChannelFormAlert(R.string.channels_alert_dingtalk_setup),
        ),
        qr = ChannelQrSpec(
            pollIntervalMs = 5_000,
            labelRes = R.string.channels_qr_dingtalk_label,
            actionRes = R.string.channels_qr_dingtalk_action,
            hintRes = R.string.channels_qr_dingtalk_hint,
        ),
        groups = listOf(
            ChannelFormGroupSpec(
                key = "credentials",
                titleRes = R.string.channels_group_manual_credentials,
                fields = listOf(
                    ChannelFormFieldSpec("client_id"),
                    ChannelFormFieldSpec("client_secret"),
                ),
            ),
            ChannelFormGroupSpec(
                key = "delivery",
                titleRes = R.string.channels_group_delivery,
                fields = listOf(
                    ChannelFormFieldSpec(
                        name = "message_type",
                        control = ChannelFormControl.SELECT,
                        options = listOf("markdown", "card"),
                    ),
                    ChannelFormFieldSpec(
                        name = "cron_message_type",
                        control = ChannelFormControl.SELECT,
                        options = listOf("markdown", "card"),
                    ),
                    ChannelFormFieldSpec(
                        name = "card_template_id",
                        visibleWhen = { it.text["message_type"] == "card" || it.text["cron_message_type"] == "card" },
                    ),
                    ChannelFormFieldSpec(
                        name = "card_template_key",
                        visibleWhen = { it.text["message_type"] == "card" || it.text["cron_message_type"] == "card" },
                    ),
                    ChannelFormFieldSpec(
                        name = "card_auto_layout",
                        visibleWhen = { it.text["message_type"] == "card" || it.text["cron_message_type"] == "card" },
                    ),
                    ChannelFormFieldSpec("robot_code"),
                    ChannelFormFieldSpec("endpoint"),
                    ChannelFormFieldSpec("at_sender_on_reply"),
                    ChannelFormFieldSpec("share_session_in_group"),
                ),
            ),
        ),
    )

    private fun wechat() = ChannelFormSpec(
        channelKey = "wechat",
        alerts = listOf(
            ChannelFormAlert(R.string.channels_alert_wechat_setup),
            ChannelFormAlert(
                R.string.channels_alert_wechat_context,
                ChannelFormAlertLevel.WARNING,
            ),
        ),
        qr = ChannelQrSpec(
            pollIntervalMs = 2_000,
            labelRes = R.string.channels_qr_wechat_label,
            actionRes = R.string.channels_qr_wechat_action,
            hintRes = R.string.channels_qr_wechat_hint,
        ),
        fields = listOf(
            ChannelFormFieldSpec("bot_token"),
            ChannelFormFieldSpec("bot_token_file", control = ChannelFormControl.TEXT),
            ChannelFormFieldSpec("media_dir"),
            ChannelFormFieldSpec("message_merge_enabled"),
            ChannelFormFieldSpec(
                name = "message_merge_delay_ms",
                visibleWhen = { it.switches["message_merge_enabled"] == true },
            ),
        ),
    )

    private fun voice() = ChannelFormSpec(
        channelKey = "voice",
        alerts = listOf(
            ChannelFormAlert(R.string.channels_alert_voice_setup),
        ),
        fields = listOf(
            ChannelFormFieldSpec("twilio_account_sid"),
            ChannelFormFieldSpec("twilio_auth_token"),
            ChannelFormFieldSpec("phone_number"),
            ChannelFormFieldSpec("phone_number_sid"),
            ChannelFormFieldSpec("tts_provider"),
            ChannelFormFieldSpec("tts_voice"),
            ChannelFormFieldSpec("stt_provider"),
            ChannelFormFieldSpec("language"),
            ChannelFormFieldSpec("welcome_greeting", control = ChannelFormControl.TEXTAREA),
        ),
    )
}
