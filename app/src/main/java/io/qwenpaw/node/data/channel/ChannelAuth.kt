package io.qwenpaw.node.data.channel

import androidx.annotation.StringRes
import io.qwenpaw.node.R
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * 扫码轮询的一次结论。
 *
 * 服务端的状态词不统一：微信成功时给 `confirmed`，企业微信、钉钉、飞书、QQ 给 `success`。
 * 判定集中在这里，界面与测试用同一套规则。
 */
sealed interface QrOutcome {
    /** 还在等扫码或等确认（`waiting`、微信的 `scanned`）。 */
    data object Pending : QrOutcome

    /** 授权通过，[credentials] 就是写回配置的凭据。 */
    data class Success(val credentials: JsonObject) : QrOutcome

    /** 授权失败；[reason] 来自 `credentials.fail_reason`，可能为空。 */
    data class Failed(val reason: String?) : QrOutcome

    /** 二维码过期，需要重新获取。 */
    data object Expired : QrOutcome
}

/** 成功值取两种写法的并集：`confirmed` 只出现在微信，`success` 出现在其余四个频道。 */
private val SUCCESS_STATUSES = setOf("confirmed", "success")

fun qrOutcome(status: String, credentials: JsonObject): QrOutcome = when (status.trim().lowercase()) {
    in SUCCESS_STATUSES -> QrOutcome.Success(credentials)
    "expired" -> QrOutcome.Expired
    "fail" -> QrOutcome.Failed(
        (credentials["fail_reason"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() },
    )

    // waiting / scanned 以及未来新增的中间态都按未完成处理，避免误判成功。
    else -> QrOutcome.Pending
}

/**
 * 把扫码得到的凭据合并进当前频道配置。
 *
 * 服务端的 `PUT /api/config/channels/{channel}` 是**整段替换**：它用频道配置模型重建对象，
 * 缺省字段回落默认值。只提交凭据会把 `enabled`、`bot_prefix`、`dm_policy` 等全部冲掉。
 * 因此以当前配置为底，覆盖凭据键，并显式启用。
 */
fun mergeChannelCredentials(current: JsonObject, credentials: JsonObject): JsonObject =
    JsonObject(current.toMutableMap().apply {
        putAll(credentials)
        put("enabled", JsonPrimitive(true))
    })

/** 一个频道的能力与状态，来自 `GET /api/config/channels/schemas` 的同一行。 */
data class ChannelCapability(
    /** 服务端是否声明可扫码，由频道插件的能力描述决定。 */
    val qrAvailable: Boolean,
    /** `missing_code` / `disabled` / `validation_pending` / `validated` / `running`；2.2.2 为 null。 */
    val availability: String?,
    /** 服务端给的显示名，插件频道同样有。 */
    val label: String?,
    /** `install` / `enable` / `repair`；没有 repair 块时为 null。 */
    val repairAction: String?,
    /** 插件 id，`enable` 与 `repair` 用它。 */
    val pluginId: String?,
    /** `install` 用的来源，通常是 `bundled:<plugin_id>`。 */
    val repairSource: String?,
    /** 失败诊断原文。 */
    val diagnostic: String?,
    /** 2.3.1 起的频道插件更新信息：已安装版本、目标版本与安装来源。 */
    val updateInstalledVersion: String? = null,
    val updateVersion: String? = null,
    val updateSource: String? = null,
    /** 2.3.1.post1 起的配置应用状态：idle / applied / failed 等。 */
    val configApplyState: String? = null,
    val configApplyError: String? = null,
    val configApplyRolledBack: Boolean = false,
) {
    /** 插件缺失时配置接口不可用，界面要引导安装而不是显示通用错误。 */
    val missingPlugin: Boolean get() = isMissingPlugin(availability, repairAction)

    /** 服务端声明有可安装的新版本插件。 */
    val hasUpdate: Boolean get() = !updateSource.isNullOrBlank() && !updateVersion.isNullOrBlank()
}

/** 解析频道能力；2.3.0.post1 起能否扫码完全由 `qrcode_available` 声明。 */
fun channelCapability(schema: JsonObject?): ChannelCapability {
    val repair = schema?.get("repair") as? JsonObject
    val update = schema?.get("update") as? JsonObject
    val configApply = schema?.get("config_apply") as? JsonObject
    return ChannelCapability(
        qrAvailable = schema?.let { jsonBoolean(it, "qrcode_available") } ?: false,
        availability = schema?.let { jsonString(it, "availability") },
        label = schema?.let { jsonString(it, "label") },
        repairAction = repair?.let { jsonString(it, "action") },
        pluginId = repair?.let { jsonString(it, "plugin_id") },
        repairSource = repair?.let { jsonString(it, "source") },
        diagnostic = schema?.let { jsonString(it, "diagnostic") },
        updateInstalledVersion = update?.let { jsonString(it, "installed_version") },
        updateVersion = update?.let { jsonString(it, "version") },
        updateSource = update?.let { jsonString(it, "source") },
        configApplyState = configApply?.let { jsonString(it, "state") },
        configApplyError = configApply?.let { jsonString(it, "error") },
        configApplyRolledBack = configApply?.let { jsonBoolean(it, "rolled_back") } ?: false,
    )
}

/**
 * 插件没装或运行时缺失。
 *
 * 这两种状态下列表行不能给出「进入配置就能改」的暗示：配置 GET 会 404，
 * 而 404 的通用文案（「会话不存在或已被删除」）在这里完全不成立。
 * `repair.action == install` 同样按缺插件处理，因为安装是唯一的下一步。
 */
fun isMissingPlugin(availability: String?, repairAction: String?): Boolean =
    availability == "missing_code" ||
        availability == "missing_runtime" ||
        repairAction == "install"

/** 取字符串字段；非字符串或空串返回 null。 */
fun jsonString(obj: JsonObject, key: String): String? =
    (obj[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

/**
 * 解析插件描述里的本地化文本。
 *
 * `config_fields` 的 label/help 可能是纯字符串（英文），也可能是
 * `{"zh-CN": "...", "en": "..."}` 这样的对象；中文优先取 `zh-CN`，再 `zh`，再 `en`。
 */
fun localizedText(element: JsonElement?): String? = when (element) {
    is JsonPrimitive -> element.contentOrNull?.takeIf { it.isNotBlank() }
    is JsonObject -> listOf("zh-CN", "zh", "en")
        .firstNotNullOfOrNull { key ->
            (element[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        }
        ?: element.values.firstNotNullOfOrNull {
            (it as? JsonPrimitive)?.contentOrNull?.takeIf { text -> text.isNotBlank() }
        }

    else -> null
}

/** 频道键对应的名称资源。插件频道不在表里，调用方原样显示键名。 */
@StringRes
fun channelDisplayNameRes(key: String): Int? = when (key) {
    "wechat" -> R.string.channels_name_wechat
    "wecom" -> R.string.channels_name_wecom
    "dingtalk" -> R.string.channels_name_dingtalk
    "feishu" -> R.string.channels_name_feishu
    "qq" -> R.string.channels_name_qq
    "telegram" -> R.string.channels_name_telegram
    "discord" -> R.string.channels_name_discord
    "slack" -> R.string.channels_name_slack
    "mattermost" -> R.string.channels_name_mattermost
    "mqtt" -> R.string.channels_name_mqtt
    "console" -> R.string.channels_name_console
    "matrix" -> R.string.channels_name_matrix
    "voice" -> R.string.channels_name_voice
    "sip" -> R.string.channels_name_sip
    "xiaoyi" -> R.string.channels_name_xiaoyi
    "yuanbao" -> R.string.channels_name_yuanbao
    "imessage" -> R.string.channels_name_imessage
    "onebot" -> R.string.channels_name_onebot
    else -> null
}

/**
 * 读取频道列表里的某个布尔字段。
 *
 * 列表里的配置形状随频道而异（未保存过配置时只有 `enabled` 与 `bot_prefix`），
 * 用宽松取值避免为每个频道建一份 DTO。
 */
fun jsonBoolean(obj: JsonObject, key: String, default: Boolean = false): Boolean =
    (obj[key] as? JsonPrimitive)?.booleanOrNull ?: default