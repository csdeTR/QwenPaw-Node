package io.qwenpaw.node.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.data.model.FileGuardDto
import io.qwenpaw.node.data.model.SandboxStatusDto
import io.qwenpaw.node.data.model.ToolGuardRuleDto
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

private fun previewRule(
    id: String,
    category: String,
    severity: String,
    description: String,
) = ToolGuardRuleItem(
    rule = ToolGuardRuleDto(
        id = id,
        category = category,
        severity = severity,
        description = description,
    ),
    builtin = true,
    enabled = true,
    autoDeny = false,
)

private val previewSecurityState = SecurityUiState(
    toolGuardEnabled = true,
    rules = listOf(
        previewRule("TOOL_CMD_DANGEROUS_RM", "command_injection", "HIGH", "检测可能导致数据丢失的 rm 命令"),
        previewRule("TOOL_CMD_CHAIN", "command_injection", "HIGH", "检测串联的危险命令"),
        previewRule("TOOL_RES_FORK_BOMB", "resource_abuse", "CRITICAL", "检测 fork bomb 与资源耗尽写法"),
        previewRule("TOOL_EXEC_SHELL", "code_execution", "HIGH", "检测未经审批的 shell 执行"),
        previewRule("TOOL_EXEC_PYTHON", "code_execution", "MEDIUM", "检测 Python 动态执行"),
        previewRule("TOOL_NET_CURL", "network_abuse", "HIGH", "检测向未知地址下载并执行"),
        previewRule("TOOL_FILE_SSH", "sensitive_file_access", "CRITICAL", "检测对私钥目录的访问"),
    ),
    guardedTools = setOf("execute_shell_command", "write_file"),
    deniedTools = setOf("browser"),
    shellEvasion = mapOf(
        "command_substitution" to true,
        "obfuscated_flags" to true,
        "newlines" to false,
    ),
    fileGuard = FileGuardDto(
        enabled = true,
        paths = listOf("/etc", "/root/.ssh"),
        allowPreviewOutsideWorkspace = true,
    ),
    sandbox = SandboxStatusDto(enabled = true, effective = true),
    skillScannerMode = SKILL_SCANNER_WARN,
    skillScannerTimeout = 30,
    scanRecords = listOf(
        SkillScanRecord(
            index = 0,
            skillName = "make-skill",
            action = "blocked",
            blockedAt = "2026-11-01T09:11:18Z",
            maxSeverity = "HIGH",
            contentHash = "9f2a7c4e1b8d3a6f5c0e2a7d4b8f1c3e",
            findings = listOf(
                SkillScanFinding(
                    severity = "HIGH",
                    title = "动态生成并执行脚本",
                    description = "技能会在运行时拼接并执行 shell 命令，需确认来源。",
                    filePath = "scripts/validate_skill.py",
                    lineNumber = 432,
                    ruleId = "COMMAND_INJECTION_EVAL",
                ),
            ),
        ),
        SkillScanRecord(
            index = 1,
            skillName = "fetch-news",
            action = "warned",
            blockedAt = "2026-11-02T13:20:00Z",
            maxSeverity = "MEDIUM",
            contentHash = "b31e8d2a5c9f4701a2d6c8e0f4b7a9d1",
            findings = emptyList(),
        ),
    ),
    whitelistEntries = listOf(
        SkillWhitelistEntry(
            skillName = "trusted-skill",
            contentHash = "b31e8d2a5c9f4701",
            addedAt = "2026-11-03T08:00:00Z",
        ),
    ),
    loaded = true,
)

private val previewHostsState = AllowNoAuthHostsUiState(
    hosts = listOf("127.0.0.1", "::1", "10.10.0.50"),
    authEnabled = true,
    loaded = true,
)

@Composable
private fun PreviewSecurity(initialTab: String) {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        SecurityScreen(
            state = previewSecurityState,
            onBack = {},
            onEnsureLoaded = {},
            onToolGuard = {},
            onFileGuard = {},
            onSandbox = {},
            onSkillScanner = {},
            onDismissNotice = {},
            onClearBlockedHistory = {},
            onRemoveBlockedEntry = {},
            onAddWhitelist = {},
            onRemoveWhitelist = {},
            onEdit = {},
            onRemoveFileGuardPath = {},
            onRequestPickFileGuardPath = {},
            noAuthHosts = previewHostsState,
            initialTab = initialTab,
        )
    }
}

@PreviewTest
@Preview(name = "Security tools 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SecurityToolsPreview() {
    PreviewSecurity("tool")
}

@PreviewTest
@Preview(name = "Security files 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SecurityFilesPreview() {
    PreviewSecurity("file")
}

@PreviewTest
@Preview(name = "Security scanner 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SecurityScannerPreview() {
    PreviewSecurity("scanner")
}

@PreviewTest
@Preview(name = "Security hosts 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SecurityHostsPreview() {
    PreviewSecurity("auth")
}
