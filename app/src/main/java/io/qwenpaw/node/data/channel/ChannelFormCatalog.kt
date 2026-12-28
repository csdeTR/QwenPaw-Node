package io.qwenpaw.node.data.channel

import androidx.annotation.StringRes
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.common.secretMergeValue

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

enum class ChannelFormValidation {
    PORT,
    NON_NEGATIVE_INTEGER,
    MIN_ONE,
}

data class ChannelFormFieldSpec(
    val name: String,
    val control: ChannelFormControl = ChannelFormControl.DEFAULT,
    /** 下拉选项；只在 [control] 为 [ChannelFormControl.SELECT] 时使用。 */
    val options: List<String> = emptyList(),
    /** 覆盖服务端或公共映射里的说明。 */
    @StringRes val helpRes: Int? = null,
    val visibleWhen: ((ChannelFormValues) -> Boolean)? = null,
    val validation: ChannelFormValidation? = null,
    /** 条件必填；console 里随其它字段变化而必填的字段用它表达。 */
    val requiredWhen: ((ChannelFormValues) -> Boolean)? = null,
    /** schema 未声明、只存在于 console 表单里的字段，用它补出控件类型。 */
    val syntheticType: ChannelFieldType? = null,
    /** 下拉字段没有值时显示默认值。 */
    val defaultValue: String = "",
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
        "console" -> ChannelFormSpec(channelKey = "console")
        "dingtalk" -> dingtalk()
        "discord" -> discord()
        "feishu" -> feishu()
        "imessage" -> imessage()
        "matrix" -> matrix()
        "mattermost" -> mattermost()
        "mqtt" -> mqtt()
        "onebot" -> onebot()
        "qq" -> qq()
        "sip" -> sip()
        "slack" -> slack()
        "telegram" -> telegram()
        "voice" -> voice()
        "wechat" -> wechat()
        "wecom" -> wecom()
        "xiaoyi" -> xiaoyi()
        "yuanbao" -> yuanbao()
        else -> null
    }

    /**
     * 目录里声明的数值校验。
     *
     * 密码字段（如 OneBot 的访问令牌）在 [ChannelFormValues.secrets] 里，读值时要走
     * [secretMergeValue]，否则用户刚输入的新值会被漏掉。
     */
    fun validate(channel: String, values: ChannelFormValues): Map<String, ChannelFieldError> {
        val spec = forChannel(channel) ?: return emptyMap()
        val errors = linkedMapOf<String, ChannelFieldError>()
        val fields = spec.fields + spec.groups.flatMap { it.fields }
        fields.forEach { field ->
            val raw = fieldValue(field.name, values).trim()
            if (field.requiredWhen?.invoke(values) == true && raw.isEmpty()) {
                errors[field.name] = ChannelFieldError.REQUIRED
                return@forEach
            }
            when (field.validation) {
                ChannelFormValidation.PORT -> {
                    val port = raw.toLongOrNull()
                    if (raw.isNotEmpty() && (port == null || port !in 1..65_535)) {
                        errors[field.name] = ChannelFieldError.RANGE
                    }
                }

                ChannelFormValidation.NON_NEGATIVE_INTEGER -> {
                    val number = raw.toLongOrNull()
                    if (raw.isNotEmpty() && (number == null || number < 0)) {
                        errors[field.name] = ChannelFieldError.NON_NEGATIVE
                    }
                }

                ChannelFormValidation.MIN_ONE -> {
                    val number = raw.toLongOrNull()
                    if (raw.isNotEmpty() && (number == null || number < 1)) {
                        errors[field.name] = ChannelFieldError.MIN_ONE
                    }
                }

                null -> Unit
            }
        }
        return errors
    }

    private fun fieldValue(name: String, values: ChannelFormValues): String =
        values.text[name] ?: values.secrets[name]?.let(::secretMergeValue) ?: ""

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
                validation = ChannelFormValidation.NON_NEGATIVE_INTEGER,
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

    private fun feishu() = ChannelFormSpec(
        channelKey = "feishu",
        alerts = listOf(ChannelFormAlert(R.string.channels_alert_feishu_setup)),
        qr = ChannelQrSpec(
            pollIntervalMs = 2_000,
            labelRes = R.string.channels_qr_feishu_label,
            actionRes = R.string.channels_qr_feishu_action,
            hintRes = R.string.channels_qr_feishu_hint,
        ),
        fields = listOf(
            ChannelFormFieldSpec(
                name = "domain",
                control = ChannelFormControl.SELECT,
                options = listOf("feishu", "lark"),
                helpRes = R.string.channels_help_domain,
            ),
            ChannelFormFieldSpec("app_id"),
            ChannelFormFieldSpec("app_secret"),
            ChannelFormFieldSpec("encrypt_key"),
            ChannelFormFieldSpec("verification_token"),
            ChannelFormFieldSpec("media_dir"),
            ChannelFormFieldSpec("share_session_in_group"),
        ),
    )

    private fun qq() = ChannelFormSpec(
        channelKey = "qq",
        alerts = listOf(ChannelFormAlert(R.string.channels_alert_qq_setup)),
        qr = ChannelQrSpec(
            pollIntervalMs = 2_000,
            labelRes = R.string.channels_qr_qq_label,
            actionRes = R.string.channels_qr_qq_action,
            hintRes = R.string.channels_qr_qq_hint,
        ),
        fields = listOf(
            ChannelFormFieldSpec("app_id"),
            ChannelFormFieldSpec("client_secret"),
            ChannelFormFieldSpec("ack_message"),
        ),
    )

    private fun wecom() = ChannelFormSpec(
        channelKey = "wecom",
        alerts = listOf(
            ChannelFormAlert(
                R.string.channels_alert_wecom_setup,
                ChannelFormAlertLevel.WARNING,
            ),
        ),
        qr = ChannelQrSpec(
            pollIntervalMs = 3_000,
            labelRes = R.string.channels_qr_wecom_label,
            actionRes = R.string.channels_qr_wecom_action,
            hintRes = R.string.channels_qr_wecom_hint,
        ),
        fields = listOf(
            ChannelFormFieldSpec("bot_id"),
            ChannelFormFieldSpec("secret"),
            ChannelFormFieldSpec("media_dir"),
            ChannelFormFieldSpec("welcome_text"),
            ChannelFormFieldSpec("share_session_in_group"),
        ),
    )

    private fun matrix() = ChannelFormSpec(
        channelKey = "matrix",
        fields = listOf(
            ChannelFormFieldSpec("homeserver"),
            ChannelFormFieldSpec("user_id"),
            ChannelFormFieldSpec(
                name = "auth_method",
                control = ChannelFormControl.SELECT,
                options = listOf("token", "password"),
                syntheticType = ChannelFieldType.SELECT,
                defaultValue = "token",
            ),
            ChannelFormFieldSpec(
                name = "access_token",
                visibleWhen = { it.text["auth_method"].orEmpty().ifBlank { "token" } == "token" },
            ),
            ChannelFormFieldSpec(
                name = "password",
                visibleWhen = { it.text["auth_method"].orEmpty().ifBlank { "token" } == "password" },
            ),
            ChannelFormFieldSpec(
                name = "encryption",
                visibleWhen = { it.text["auth_method"].orEmpty().ifBlank { "token" } == "password" },
            ),
            ChannelFormFieldSpec("device_name"),
            ChannelFormFieldSpec("dm_disabled"),
            ChannelFormFieldSpec("group_disabled"),
            ChannelFormFieldSpec("share_session_in_group"),
        ),
    )

    private fun sip() = ChannelFormSpec(
        channelKey = "sip",
        alerts = listOf(ChannelFormAlert(R.string.channels_alert_sip_setup)),
        fields = listOf(
            ChannelFormFieldSpec(
                name = "sip_mode",
                control = ChannelFormControl.SELECT,
                options = listOf("dev", "livekit"),
                helpRes = R.string.channels_help_sip_mode,
            ),
            ChannelFormFieldSpec("sip_server"),
            ChannelFormFieldSpec("sip_username"),
            ChannelFormFieldSpec("sip_password"),
            ChannelFormFieldSpec("sip_port", validation = ChannelFormValidation.PORT),
            ChannelFormFieldSpec(
                name = "sip_transport",
                control = ChannelFormControl.SELECT,
                options = listOf("UDP", "TCP", "TLS"),
            ),
            ChannelFormFieldSpec("dashscope_api_key"),
            ChannelFormFieldSpec("tts_provider"),
            ChannelFormFieldSpec("tts_voice"),
            ChannelFormFieldSpec("stt_provider"),
            ChannelFormFieldSpec("language"),
            ChannelFormFieldSpec("welcome_greeting", control = ChannelFormControl.TEXTAREA),
            ChannelFormFieldSpec(
                name = "livekit_url",
                visibleWhen = { it.text["sip_mode"] == "livekit" },
            ),
            ChannelFormFieldSpec(
                name = "livekit_api_key",
                visibleWhen = { it.text["sip_mode"] == "livekit" },
            ),
            ChannelFormFieldSpec(
                name = "livekit_api_secret",
                visibleWhen = { it.text["sip_mode"] == "livekit" },
            ),
            ChannelFormFieldSpec(
                name = "livekit_sip_trunk_id",
                visibleWhen = { it.text["sip_mode"] == "livekit" },
            ),
            ChannelFormFieldSpec(
                name = "livekit_room_name",
                visibleWhen = { it.text["sip_mode"] == "livekit" },
            ),
        ),
    )

    private fun mqtt() = ChannelFormSpec(
        channelKey = "mqtt",
        fields = listOf(
            ChannelFormFieldSpec("host"),
            ChannelFormFieldSpec("port", validation = ChannelFormValidation.PORT),
            ChannelFormFieldSpec(
                name = "transport",
                control = ChannelFormControl.SELECT,
                options = listOf("tcp", "websockets"),
            ),
            ChannelFormFieldSpec("clean_session"),
            ChannelFormFieldSpec(
                name = "qos",
                control = ChannelFormControl.SELECT,
                options = listOf("0", "1", "2"),
            ),
            ChannelFormFieldSpec("username"),
            ChannelFormFieldSpec("password"),
            ChannelFormFieldSpec("subscribe_topic"),
            ChannelFormFieldSpec("publish_topic"),
            ChannelFormFieldSpec("tls_enabled"),
            ChannelFormFieldSpec("tls_ca_certs"),
            ChannelFormFieldSpec("tls_certfile"),
            ChannelFormFieldSpec("tls_keyfile"),
        ),
    )

    private fun onebot() = ChannelFormSpec(
        channelKey = "onebot",
        fields = listOf(
            ChannelFormFieldSpec("ws_host"),
            ChannelFormFieldSpec("ws_port", validation = ChannelFormValidation.PORT),
            ChannelFormFieldSpec(
                name = "access_token",
                requiredWhen = { values ->
                    val host = values.text["ws_host"].orEmpty().trim()
                    host.isNotEmpty() && host !in setOf("127.0.0.1", "localhost", "::1")
                },
            ),
            ChannelFormFieldSpec("media_dir"),
            ChannelFormFieldSpec(
                name = "media_download_max_mb",
                validation = ChannelFormValidation.MIN_ONE,
            ),
            ChannelFormFieldSpec("media_base64"),
            ChannelFormFieldSpec(
                name = "media_base64_max_mb",
                visibleWhen = { it.switches["media_base64"] == true },
                validation = ChannelFormValidation.MIN_ONE,
            ),
            ChannelFormFieldSpec("share_session_in_group"),
        ),
    )

    private fun telegram() = ChannelFormSpec(
        channelKey = "telegram",
        fields = listOf(
            ChannelFormFieldSpec("bot_token"),
            ChannelFormFieldSpec("base_url"),
            ChannelFormFieldSpec("http_proxy"),
            ChannelFormFieldSpec("http_proxy_auth"),
            ChannelFormFieldSpec("show_typing"),
        ),
    )

    private fun discord() = ChannelFormSpec(
        channelKey = "discord",
        fields = listOf(
            ChannelFormFieldSpec("bot_token"),
            ChannelFormFieldSpec("http_proxy"),
            ChannelFormFieldSpec("http_proxy_auth"),
            ChannelFormFieldSpec("accept_bot_messages"),
            ChannelFormFieldSpec("media_dir"),
        ),
    )

    private fun slack() = ChannelFormSpec(
        channelKey = "slack",
        fields = listOf(
            ChannelFormFieldSpec("bot_token"),
            ChannelFormFieldSpec("app_token"),
            ChannelFormFieldSpec("proxy"),
        ),
    )

    private fun mattermost() = ChannelFormSpec(
        channelKey = "mattermost",
        fields = listOf(
            ChannelFormFieldSpec("url"),
            ChannelFormFieldSpec("bot_token"),
            ChannelFormFieldSpec("media_dir"),
            ChannelFormFieldSpec("show_typing"),
            ChannelFormFieldSpec("thread_follow_without_mention"),
        ),
    )

    private fun imessage() = ChannelFormSpec(
        channelKey = "imessage",
        fields = listOf(
            ChannelFormFieldSpec("db_path"),
            ChannelFormFieldSpec("poll_sec"),
        ),
    )

    private fun xiaoyi() = ChannelFormSpec(
        channelKey = "xiaoyi",
        alerts = listOf(ChannelFormAlert(R.string.channels_alert_xiaoyi_setup)),
        fields = listOf(
            ChannelFormFieldSpec("ak"),
            ChannelFormFieldSpec("sk"),
            ChannelFormFieldSpec("agent_id"),
        ),
    )

    private fun yuanbao() = ChannelFormSpec(
        channelKey = "yuanbao",
        fields = listOf(
            ChannelFormFieldSpec("app_id"),
            ChannelFormFieldSpec("app_secret"),
            ChannelFormFieldSpec("api_domain"),
            ChannelFormFieldSpec("media_dir"),
            ChannelFormFieldSpec("accept_bot_messages"),
        ),
    )
}
