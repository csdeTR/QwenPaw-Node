package io.qwenpaw.node.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.data.channel.ChannelField
import io.qwenpaw.node.data.channel.ChannelFieldType
import io.qwenpaw.node.data.channel.ChannelFormValues
import io.qwenpaw.node.preview.fixtures.PreviewFixtures
import io.qwenpaw.node.ui.backup.BackupCreateScreen
import io.qwenpaw.node.ui.backup.BackupScreen
import io.qwenpaw.node.ui.backup.BackupUiState
import io.qwenpaw.node.ui.channels.ChannelConfigScreen
import io.qwenpaw.node.ui.channels.ChannelConfigUiState
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.skills.SkillConfigScreen
import io.qwenpaw.node.ui.skills.SkillConfigUiState
import io.qwenpaw.node.ui.skills.SkillPoolBuiltinScreen
import io.qwenpaw.node.ui.skills.SkillPoolImportScreen
import io.qwenpaw.node.ui.skills.SkillPoolScreen
import io.qwenpaw.node.ui.skills.SkillPoolUiState
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@Composable
private fun Shell(content: @Composable () -> Unit) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT) { content() }
}

@PreviewTest
@Preview(name = "Channel config 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelConfigPreview() {
    Shell { ChannelConfigPreviewBody(channelConfigState()) }
}

/**
 * 保存后的配置应用状态：服务端异步热应用，界面按 `config_apply.state` 分三档。
 * 预览必须各自成图，否则「应用中」与「失败」两种文案在截图核对时看不到。
 */
private fun channelConfigState(
    applyState: String? = null,
    applyError: String? = null,
    rolledBack: Boolean = false,
) = ChannelConfigUiState(
    channelKey = "console",
    label = "控制台",
    fields = listOf(
        ChannelField(
            name = "dm_policy",
            label = "私聊策略",
            type = ChannelFieldType.SELECT,
            options = listOf("open", "allowlist", "closed"),
        ),
        ChannelField(
            name = "group_policy",
            label = "群聊策略",
            type = ChannelFieldType.SELECT,
            options = listOf("open", "allowlist", "closed"),
        ),
    ),
    values = ChannelFormValues(
        text = mapOf(
            "dm_policy" to "open",
            "group_policy" to "allowlist",
        ),
    ),
    loaded = true,
    configApplyState = applyState,
    configApplyError = applyError,
    configApplyRolledBack = rolledBack,
)

@Composable
private fun ChannelConfigPreviewBody(state: ChannelConfigUiState) {
    ChannelConfigScreen(
        state = state,
        onBack = {},
        onRetry = {},
        onSave = {},
        onSetText = { _, _ -> },
        onSetSwitch = { _, _ -> },
        onBeginSecret = {},
        onSetSecret = { _, _ -> },
        onClearSecret = {},
        onCancelSecret = {},
        onRefreshHealth = {},
        onRequestRestart = {},
        onConfirmRestart = {},
        onDismissRestart = {},
        onConfirmConflict = {},
        onDismissConflict = {},
        onDismissNotice = {},
    )
}

@PreviewTest
@Preview(name = "Channel config dingtalk 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelConfigDingtalkPreview() {
    val text = mapOf(
        "client_id" to "dingxxxxxxxx",
        "message_type" to "card",
        "cron_message_type" to "markdown",
        "robot_code" to "dingxxxxxxxx",
        "bot_prefix" to "",
    )
    val switches = mapOf(
        "show_tool_calls" to true,
        "show_tool_results" to false,
        "show_thinking" to false,
        "streaming_enabled" to true,
        "access_control_dm" to false,
        "access_control_group" to false,
        "require_mention" to true,
        "at_sender_on_reply" to false,
        "share_session_in_group" to false,
        "no_text_debounce" to false,
    )
    val values = ChannelFormValues(text = text, switches = switches)
    val state = ChannelConfigUiState(
        channelKey = "dingtalk",
        label = "钉钉",
        fields = listOf(
            ChannelField("client_id", "Client ID", type = ChannelFieldType.TEXT),
            ChannelField("client_secret", "Client Secret", type = ChannelFieldType.PASSWORD),
            ChannelField(
                "message_type",
                "消息类型",
                type = ChannelFieldType.SELECT,
                options = listOf("markdown", "card"),
            ),
            ChannelField(
                "cron_message_type",
                "定时消息类型",
                type = ChannelFieldType.SELECT,
                options = listOf("markdown", "card"),
            ),
            ChannelField("card_template_id", "卡片模板 ID", type = ChannelFieldType.TEXT),
            ChannelField("robot_code", "Robot Code", type = ChannelFieldType.TEXT),
            ChannelField("endpoint", "Endpoint", type = ChannelFieldType.TEXT),
            ChannelField("at_sender_on_reply", "回复时@发送者", type = ChannelFieldType.SWITCH),
            ChannelField("share_session_in_group", "群内共享会话", type = ChannelFieldType.SWITCH),
            ChannelField("bot_prefix", "机器人前缀", type = ChannelFieldType.TEXT),
            ChannelField("show_tool_calls", "显示工具调用", type = ChannelFieldType.SWITCH),
            ChannelField("tool_call_max_length", "工具调用长度", type = ChannelFieldType.NUMBER),
            ChannelField("show_tool_results", "显示工具结果", type = ChannelFieldType.SWITCH),
            ChannelField("tool_result_max_length", "工具结果长度", type = ChannelFieldType.NUMBER),
            ChannelField("show_thinking", "显示思考", type = ChannelFieldType.SWITCH),
            ChannelField("streaming_enabled", "流式输出", type = ChannelFieldType.SWITCH),
            ChannelField("access_control_dm", "私聊访问控制", type = ChannelFieldType.SWITCH),
            ChannelField("access_control_group", "群聊访问控制", type = ChannelFieldType.SWITCH),
            ChannelField("require_mention", "仅响应@", type = ChannelFieldType.SWITCH),
            ChannelField("no_text_debounce", "无文本防抖", type = ChannelFieldType.SWITCH),
        ),
        values = values,
        initialValues = values,
        availability = "running",
        loaded = true,
    )
    Shell { ChannelConfigPreviewBody(state) }
}

@PreviewTest
@Preview(name = "Channel config feishu 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelConfigFeishuPreview() {
    val text = mapOf(
        "domain" to "feishu",
        "app_id" to "cli_xxxxxxxx",
        "encrypt_key" to "",
        "verification_token" to "",
        "media_dir" to "",
    )
    val switches = mapOf(
        "share_session_in_group" to false,
        "show_tool_calls" to true,
        "show_tool_results" to true,
        "show_thinking" to false,
        "streaming_enabled" to true,
        "auto_collapse_thinking" to false,
        "access_control_dm" to false,
        "access_control_group" to false,
        "require_mention" to false,
        "no_text_debounce" to true,
    )
    val values = ChannelFormValues(text = text, switches = switches)
    val state = ChannelConfigUiState(
        channelKey = "feishu",
        label = "飞书",
        fields = listOf(
            ChannelField(
                "domain",
                "地区",
                type = ChannelFieldType.SELECT,
                options = listOf("feishu", "lark"),
            ),
            ChannelField("app_id", "应用 ID", type = ChannelFieldType.TEXT),
            ChannelField("app_secret", "应用密钥", type = ChannelFieldType.PASSWORD),
            ChannelField("encrypt_key", "加密密钥", type = ChannelFieldType.TEXT),
            ChannelField("verification_token", "校验令牌", type = ChannelFieldType.TEXT),
            ChannelField("media_dir", "媒体文件目录", type = ChannelFieldType.TEXT),
            ChannelField("share_session_in_group", "群聊共享上下文", type = ChannelFieldType.SWITCH),
            ChannelField("show_tool_calls", "显示工具调用信息", type = ChannelFieldType.SWITCH),
            ChannelField("tool_call_max_length", "工具调用最大显示长度", type = ChannelFieldType.NUMBER),
            ChannelField("show_tool_results", "显示工具结果信息", type = ChannelFieldType.SWITCH),
            ChannelField("tool_result_max_length", "工具结果最大显示长度", type = ChannelFieldType.NUMBER),
            ChannelField("show_thinking", "显示思考过程", type = ChannelFieldType.SWITCH),
            ChannelField("streaming_enabled", "流式输出", type = ChannelFieldType.SWITCH),
            ChannelField("auto_collapse_thinking", "折叠思考内容", type = ChannelFieldType.SWITCH),
            ChannelField("access_control_dm", "私聊访问控制", type = ChannelFieldType.SWITCH),
            ChannelField("access_control_group", "群聊访问控制", type = ChannelFieldType.SWITCH),
            ChannelField("require_mention", "需要 @提及", type = ChannelFieldType.SWITCH),
            ChannelField("no_text_debounce", "无文本消息防抖", type = ChannelFieldType.SWITCH),
        ),
        values = values,
        initialValues = values,
        availability = "validated",
        qrAvailable = true,
        loaded = true,
    )
    Shell { ChannelConfigPreviewBody(state) }
}

@PreviewTest
@Preview(name = "Channel config azure bot 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelConfigAzureBotPreview() {
    val fields = listOf(
        ChannelField("app_id", "App ID", type = ChannelFieldType.TEXT),
        ChannelField("app_password", "App Password", type = ChannelFieldType.PASSWORD),
        ChannelField("tenant_id", "Tenant ID", type = ChannelFieldType.TEXT),
        ChannelField("http_host", "HTTP Host", type = ChannelFieldType.TEXT),
        ChannelField("http_port", "HTTP Port", type = ChannelFieldType.NUMBER),
        ChannelField("media_dir", "媒体文件目录", type = ChannelFieldType.TEXT),
        ChannelField("share_session_in_group", "群聊共享上下文", type = ChannelFieldType.SWITCH),
        ChannelField("bot_prefix", "机器人前缀", type = ChannelFieldType.TEXT),
        ChannelField("show_tool_calls", "显示工具调用信息", type = ChannelFieldType.SWITCH),
        ChannelField("tool_call_max_length", "工具调用最大显示长度", type = ChannelFieldType.NUMBER),
        ChannelField("show_tool_results", "显示工具结果信息", type = ChannelFieldType.SWITCH),
        ChannelField("tool_result_max_length", "工具结果最大显示长度", type = ChannelFieldType.NUMBER),
        ChannelField("show_thinking", "显示思考过程", type = ChannelFieldType.SWITCH),
        ChannelField("no_text_debounce", "无文本消息防抖", type = ChannelFieldType.SWITCH),
    )
    val values = ChannelFormValues(
        text = mapOf(
            "app_id" to "00000000-0000-0000-0000-000000000000",
            "tenant_id" to "00000000-0000-0000-0000-000000000000",
            "http_host" to "0.0.0.0",
            "http_port" to "3978",
        ),
        switches = mapOf(
            "show_tool_calls" to true,
            "show_tool_results" to true,
            "show_thinking" to false,
            "share_session_in_group" to false,
            "no_text_debounce" to true,
        ),
    )
    Shell {
        ChannelConfigPreviewBody(
            ChannelConfigUiState(
                channelKey = "azure_bot",
                label = "Azure Bot",
                fields = fields,
                values = values,
                initialValues = values,
                availability = "validation_pending",
                loaded = true,
            ),
        )
    }
}

@PreviewTest
@Preview(name = "Channel config wechat 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelConfigWechatPreview() {
    val fields = listOf(
        ChannelField("bot_token", "Bot Token", type = ChannelFieldType.PASSWORD),
        ChannelField("bot_token_file", "Token 文件路径", type = ChannelFieldType.TEXT),
        ChannelField("base_url", "Base URL", type = ChannelFieldType.TEXT),
        ChannelField("media_dir", "媒体文件目录", type = ChannelFieldType.TEXT),
        ChannelField("message_merge_enabled", "消息合并", type = ChannelFieldType.SWITCH),
        ChannelField("message_merge_delay_ms", "合并延迟", type = ChannelFieldType.NUMBER),
        ChannelField("bot_prefix", "机器人前缀", type = ChannelFieldType.TEXT),
        ChannelField("show_tool_calls", "显示工具调用信息", type = ChannelFieldType.SWITCH),
        ChannelField("tool_call_max_length", "工具调用最大显示长度", type = ChannelFieldType.NUMBER),
        ChannelField("show_tool_results", "显示工具结果信息", type = ChannelFieldType.SWITCH),
        ChannelField("tool_result_max_length", "工具结果最大显示长度", type = ChannelFieldType.NUMBER),
        ChannelField("show_thinking", "显示思考过程", type = ChannelFieldType.SWITCH),
        ChannelField("access_control_dm", "私聊访问控制", type = ChannelFieldType.SWITCH),
        ChannelField("access_control_group", "群聊访问控制", type = ChannelFieldType.SWITCH),
        ChannelField("require_mention", "需要 @提及", type = ChannelFieldType.SWITCH),
        ChannelField("no_text_debounce", "无文本消息防抖", type = ChannelFieldType.SWITCH),
    )
    val values = ChannelFormValues(
        switches = mapOf(
            "show_tool_calls" to true,
            "show_tool_results" to true,
            "show_thinking" to false,
            "message_merge_enabled" to true,
            "no_text_debounce" to true,
        ),
        text = mapOf("message_merge_delay_ms" to "500"),
    )
    Shell {
        ChannelConfigPreviewBody(
            ChannelConfigUiState(
                channelKey = "wechat",
                label = "微信",
                fields = fields,
                values = values,
                initialValues = values,
                availability = "validated",
                qrAvailable = true,
                loaded = true,
            ),
        )
    }
}

@PreviewTest
@Preview(name = "Channel config applying 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelConfigApplyingPreview() {
    Shell { ChannelConfigPreviewBody(channelConfigState(applyState = "in_progress")) }
}

@PreviewTest
@Preview(name = "Channel config applied 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelConfigAppliedPreview() {
    Shell { ChannelConfigPreviewBody(channelConfigState(applyState = "applied")) }
}

@PreviewTest
@Preview(name = "Channel config apply failed 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelConfigApplyFailedPreview() {
    Shell {
        ChannelConfigPreviewBody(
            channelConfigState(
                applyState = "failed",
                applyError = "写入配置文件失败：权限不足",
                rolledBack = true,
            ),
        )
    }
}

@PreviewTest
@Preview(name = "Channel config enable 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ChannelConfigEnablePreview() {
    Shell { ChannelConfigPreviewBody(channelConfigState().copy(repairAction = "enable")) }
}

@PreviewTest
@Preview(name = "Skill config 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SkillConfigPreview() {
    Shell {
        SkillConfigScreen(
            state = SkillConfigUiState(
                skillName = "make-skill",
                label = "make-skill",
                loaded = true,
            ),
            onBack = {},
            onRetry = {},
            onSave = {},
            onConfigChange = {},
            onSetPreload = {},
            onTagDraftChange = {},
            onAddTags = {},
            onRemoveTag = {},
            onToggleChannel = {},
            onRequestClear = {},
            onConfirmClear = {},
            onDismissClear = {},
            onFilePathChange = {},
            onReadFile = {},
            onDismissNotice = {},
        )
    }
}

@PreviewTest
@Preview(name = "Skill pool 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SkillPoolPreview() {
    Shell {
        SkillPoolScreen(
            state = SkillPoolUiState(loaded = true),
            onBack = {},
            onRefresh = {},
            onBeginCreate = {},
            onBeginEdit = {},
            onDelete = {},
            onToggleBatch = {},
            onToggleBatchSelected = {},
            onBatchDelete = {},
            onOpenBuiltin = {},
            onOpenDistribute = {},
            onCloseDistribute = {},
            onToggleDistributeTarget = {},
            onSetDistributeAll = {},
            onSetDistributeOverwrite = {},
            onStartDistribute = {},
            onCancelDownload = {},
            onDismissMessage = {},
            onUploadOpen = {},
            onReconcile = {},
            onUploadClose = {},
            onUploadWorkspace = {},
            onUploadSkill = {},
            onUploadOverwrite = {},
            onUploadConfirm = {},
            onImportZip = {},
        )
    }
}

@PreviewTest
@Preview(name = "Skill pool builtin 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SkillPoolBuiltinPreview() {
    Shell {
        SkillPoolBuiltinScreen(
            state = SkillPoolUiState(loaded = true),
            onBack = {},
            onToggle = {},
            onLanguage = { _, _ -> },
            onImport = {},
            onUpdateBuiltin = { _, _ -> },
        )
    }
}

@PreviewTest
@Preview(name = "Skill pool import 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SkillPoolImportPreview() {
    Shell {
        SkillPoolImportScreen(
            state = SkillPoolUiState(loaded = true),
            onBack = {},
            onWorkspace = {},
            onWorkspaceQuery = {},
            onSkillQuery = {},
            onToggleSkill = {},
            onSelectAllSkills = {},
            onClearSkills = {},
            onOverwrite = {},
            onConfirm = {},
        )
    }
}

@PreviewTest
@Preview(name = "Backup 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun BackupPreview() {
    Shell {
        BackupScreen(
            state = BackupUiState(loaded = true),
            actions = PreviewFixtures.backupActions(),
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "Backup create 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun BackupCreatePreview() {
    Shell {
        BackupCreateScreen(
            state = BackupUiState(loaded = true),
            actions = PreviewFixtures.backupActions(),
            onBack = {},
        )
    }
}
