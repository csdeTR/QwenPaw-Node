package io.qwenpaw.node.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.TimeLabels
import io.qwenpaw.node.ui.common.DestructiveActionDialog
import io.qwenpaw.node.ui.design.QwenChip
import io.qwenpaw.node.ui.design.QwenSearchField
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenSegmented
import io.qwenpaw.node.ui.design.QwenTabs
import io.qwenpaw.node.ui.design.QwenTextAction
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.theme.QwenIcons
import io.qwenpaw.node.ui.theme.qwenSwitchColors

/** 安全页的四个开关。确认弹窗只关心「被关闭的是哪一组」。 */
private enum class GuardKind { TOOL, FILE, SANDBOX }

/** 技能扫描器子页的两段：拦截历史与白名单。 */
private enum class SecurityTab(
    val key: String,
    @androidx.annotation.StringRes val labelRes: Int,
) {
    TOOL("tool", R.string.security_section_tool_guard),
    FILE("file", R.string.security_section_file_guard),
    SCANNER("scanner", R.string.security_section_skill_scanner),
    AUTH("auth", R.string.allow_hosts_section_auth),
}

private enum class ScannerTab { HISTORY, WHITELIST }

/** 规则与记录的分页步长；一屏放不下时先给这一段，避免一次性铺开上百行。 */
private const val RULES_PAGE = 40
private const val RECORDS_PAGE = 20

/**
 * 安全页：工具防护、文件防护、技能扫描器与免认证地址入口。
 *
 * 页面承担四件事：
 * - 工具防护：总开关、受保护与禁止工具的多选、内置与自建规则的分类计数与全文浏览、
 *   Shell 逃逸检测逐项开关；沙箱与拒绝路径保护并入同一张卡片的高级分组，
 *   因为三者的作用对象都是工具调用。
 * - 文件防护：总开关、工作区外文件预览开关、受保护路径的增删。
 * - 技能扫描器：模式、扫描超时，以及可搜索、可分页查看的拦截历史与白名单。
 * - 免认证地址：只放入口，名单编辑在独立页面完成。
 *
 * 关闭任一组防护都要二次确认，因为这些开关关闭后不会立刻有可见变化，
 * 用户很容易忘记自己关过什么。其余改动统一交给 [SecurityEdit]：整份回写的
 * 配置由 ViewModel 在最近一次读取的原始 JSON 上改键，文件防护则按字段提交。
 */
@Composable
fun SecurityScreen(
    state: SecurityUiState,
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit,
    onToolGuard: (Boolean) -> Unit,
    onFileGuard: (Boolean) -> Unit,
    onSandbox: (Boolean) -> Unit,
    /** 拒绝路径保护；仅 Windows 服务端可切换。 */
    onDenyPaths: (Boolean) -> Unit = {},
    onSkillScanner: (String) -> Unit,
    onDismissNotice: () -> Unit,
    /** 进入免鉴权地址页；未接线时行仍然显示，点按没有反应。 */
    onOpenAllowNoAuthHosts: () -> Unit = {},
    onClearBlockedHistory: () -> Unit = {},
    onRemoveBlockedEntry: (Int) -> Unit = {},
    onAddWhitelist: (String) -> Unit = {},
    onRemoveWhitelist: (String) -> Unit = {},
    /** 需要整份回写的编辑：工具集合、Shell 逃逸检测、预览开关与扫描超时。 */
    onEdit: (SecurityEdit) -> Unit = {},
    /** 受保护路径的增删；重复与空值由 ViewModel 先行拦下。 */
    onAddFileGuardPath: (String) -> Unit = {},
    onRemoveFileGuardPath: (String) -> Unit = {},
) {
    var pendingDisable by remember { mutableStateOf<GuardKind?>(null) }
    var showRules by remember { mutableStateOf(false) }
    var scannerTab by remember { mutableStateOf(ScannerTab.HISTORY) }
    var scannerQuery by remember { mutableStateOf("") }
    var scannerLimit by remember { mutableStateOf(RECORDS_PAGE) }

    LaunchedEffect(Unit) { onEnsureLoaded() }

    val confirmText = when (pendingDisable) {
        GuardKind.TOOL -> stringResource(R.string.security_confirm_tool_guard)
        GuardKind.FILE -> stringResource(R.string.security_confirm_file_guard)
        GuardKind.SANDBOX -> stringResource(R.string.security_confirm_sandbox)
        null -> ""
    }

    if (showRules) {
        RulesDialog(
            rules = state.rules,
            onToggle = { id, enabled -> onEdit(SecurityEdit.RuleEnabled(id, enabled)) },
            onAdd = { id, pattern, description ->
                onEdit(
                    SecurityEdit.AddCustomRule(
                        id = id,
                        patterns = listOf(pattern),
                        description = description,
                    ),
                )
            },
            onDismiss = { showRules = false },
        )
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { QwenTopBar(title = stringResource(R.string.security_title), onBack = onBack) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            if (state.loading && !state.loaded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            state.error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
            state.notice?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }

            var tab by remember { mutableStateOf(SecurityTab.TOOL.key) }
            QwenTabs(
                segments = SecurityTab.entries.map {
                    QwenSegment(it.key, stringResource(it.labelRes))
                },
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            when (tab) {
            SecurityTab.TOOL.key -> {
            SectionHeader(stringResource(R.string.security_section_tool_guard))
            Card {
                SwitchRow(
                    title = stringResource(R.string.security_tool_guard_title),
                    subtitle = stringResource(R.string.security_tool_guard_hint),
                    checked = state.toolGuardEnabled,
                    enabled = !state.saving,
                    onCheckedChange = { enabled ->
                        if (enabled) onToolGuard(true) else pendingDisable = GuardKind.TOOL
                    },
                )
                Divider()
                RuleSummary(state = state, onOpenRules = { showRules = true })
                Divider()
                ToolScopeSection(state = state, onEdit = onEdit)
                Divider()
                ShellEvasionSection(state = state, onEdit = onEdit)
                Divider()
                // 沙箱与拒绝路径保护也作用在工具调用上，收进同一张卡片的高级分组，
                // 与 Web 控制台的分组一致；enabled 与 effective 仍分开显示。
                SubsectionHeader(stringResource(R.string.security_advanced_title))
                SwitchRow(
                    title = stringResource(R.string.security_sandbox_title),
                    subtitle = stringResource(R.string.security_sandbox_hint),
                    checked = state.sandbox?.enabled == true,
                    enabled = !state.saving,
                    onCheckedChange = { enabled ->
                        if (enabled) onSandbox(true) else pendingDisable = GuardKind.SANDBOX
                    },
                )
                Divider()
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    val sandbox = state.sandbox
                    val effectiveText = when {
                        sandbox == null -> stringResource(R.string.security_sandbox_unread)
                        sandbox.effective -> stringResource(R.string.security_sandbox_effective)
                        else -> stringResource(R.string.security_sandbox_ineffective)
                    }
                    Text(
                        text = effectiveText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (sandbox?.effective == true) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    sandbox?.reason?.takeIf { it.isNotBlank() }?.let { reason ->
                        Text(
                            text = reason,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Divider()
                val deny = state.denyPaths
                if (deny?.platformSupported == true) {
                    SwitchRow(
                        title = stringResource(R.string.security_deny_paths_title),
                        subtitle = if (deny.active) {
                            stringResource(
                                R.string.security_deny_paths_protected,
                                deny.protectedPaths.size,
                            )
                        } else {
                            stringResource(R.string.security_deny_paths_hint)
                        },
                        checked = deny.active,
                        enabled = !state.saving,
                        onCheckedChange = onDenyPaths,
                    )
                } else {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(
                            text = stringResource(R.string.security_deny_paths_title),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = if (deny == null) {
                                stringResource(R.string.security_deny_paths_unread)
                            } else {
                                deny.message?.takeIf { it.isNotBlank() }
                                    ?: stringResource(R.string.security_deny_paths_unsupported)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            }
            SecurityTab.FILE.key -> {
            SectionHeader(stringResource(R.string.security_section_file_guard))
            Card {
                SwitchRow(
                    title = stringResource(R.string.security_file_guard_title),
                    subtitle = stringResource(R.string.security_file_guard_hint),
                    checked = state.fileGuard?.enabled == true,
                    enabled = !state.saving,
                    onCheckedChange = { enabled ->
                        if (enabled) onFileGuard(true) else pendingDisable = GuardKind.FILE
                    },
                )
                Divider()
                SwitchRow(
                    title = stringResource(R.string.security_file_guard_preview_title),
                    subtitle = stringResource(R.string.security_file_guard_preview_hint),
                    checked = state.fileGuard?.allowPreviewOutsideWorkspace == true,
                    enabled = !state.saving,
                    onCheckedChange = { onEdit(SecurityEdit.FileGuardPreview(it)) },
                )
                Divider()
                FileGuardPathsEditor(
                    state = state,
                    onAdd = onAddFileGuardPath,
                    onRemove = onRemoveFileGuardPath,
                )
            }

            }
            SecurityTab.SCANNER.key -> {
            SectionHeader(stringResource(R.string.security_section_skill_scanner))
            Card {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text(
                        text = stringResource(R.string.security_skill_scanner_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    var modeMenu by remember { mutableStateOf(false) }
                    Box {
                        val modeLabel = when (state.skillScannerMode) {
                            SKILL_SCANNER_BLOCK -> stringResource(R.string.security_scanner_block)
                            SKILL_SCANNER_WARN -> stringResource(R.string.security_scanner_warn)
                            else -> stringResource(R.string.security_scanner_off)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { modeMenu = true }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = modeLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = QwenIcons.chevronDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        androidx.compose.material3.DropdownMenu(
                            expanded = modeMenu,
                            onDismissRequest = { modeMenu = false },
                        ) {
                            listOf(
                                SKILL_SCANNER_BLOCK to R.string.security_scanner_block,
                                SKILL_SCANNER_WARN to R.string.security_scanner_warn,
                                SKILL_SCANNER_OFF to R.string.security_scanner_off,
                            ).forEach { (key, label) ->
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text(stringResource(label)) },
                                    onClick = {
                                        modeMenu = false
                                        onSkillScanner(key)
                                    },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    TimeoutEditor(state = state, onSave = { onEdit(SecurityEdit.ScanTimeout(it)) })
                }
            }

            val keyword = scannerQuery.trim()
            val records = remember(state.scanRecords, keyword) {
                if (keyword.isEmpty()) state.scanRecords
                else state.scanRecords.filter { it.skillName.contains(keyword, ignoreCase = true) }
            }
            val whitelist = remember(state.whitelistEntries, keyword) {
                if (keyword.isEmpty()) state.whitelistEntries
                else state.whitelistEntries.filter { it.skillName.contains(keyword, ignoreCase = true) }
            }
            Spacer(Modifier.height(10.dp))
            QwenSegmented(
                segments = listOf(
                    QwenSegment(
                        ScannerTab.HISTORY.name,
                        stringResource(R.string.security_scanner_history_title) +
                            " ${state.scanRecords.size}",
                    ),
                    QwenSegment(
                        ScannerTab.WHITELIST.name,
                        stringResource(R.string.security_scanner_whitelist_title),
                    ),
                ),
                selected = scannerTab.name,
                onSelect = { key ->
                    scannerTab = ScannerTab.entries.firstOrNull { it.name == key } ?: scannerTab
                    scannerLimit = RECORDS_PAGE
                },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(8.dp))
            QwenSearchField(
                value = scannerQuery,
                onValueChange = {
                    scannerQuery = it
                    scannerLimit = RECORDS_PAGE
                },
                placeholder = stringResource(R.string.security_scanner_search_hint),
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(8.dp))
            Card {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (scannerTab) {
                        ScannerTab.HISTORY -> HistorySection(
                            state = state,
                            records = records,
                            limit = scannerLimit,
                            onClearHistory = onClearBlockedHistory,
                            onRemoveEntry = onRemoveBlockedEntry,
                            onAddWhitelist = onAddWhitelist,
                            onMore = { scannerLimit += RECORDS_PAGE },
                        )
                        ScannerTab.WHITELIST -> WhitelistSection(
                            state = state,
                            entries = whitelist,
                            limit = scannerLimit,
                            onRemove = onRemoveWhitelist,
                            onMore = { scannerLimit += RECORDS_PAGE },
                        )
                    }
                }
            }

            }
            SecurityTab.AUTH.key -> {
            SectionHeader(stringResource(R.string.allow_hosts_section_auth))
            Card {
                NavRow(
                    icon = QwenIcons.shieldCheck,
                    title = stringResource(R.string.allow_hosts_title),
                    subtitle = stringResource(R.string.allow_hosts_entry_subtitle),
                    onClick = onOpenAllowNoAuthHosts,
                )
                Divider()
                Text(
                    text = stringResource(R.string.security_allow_hosts_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }

            }
            }
            if (state.notice != null || state.error != null) {
                TextButton(
                    onClick = onDismissNotice,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(stringResource(R.string.security_action_clear_notice))
                }
            }
        }
    }

    pendingDisable?.let { kind ->
        DestructiveActionDialog(
            title = stringResource(R.string.security_disable_title),
            message = confirmText,
            impacts = listOf(
                stringResource(R.string.security_disable_impact_immediate),
                stringResource(R.string.security_disable_impact_reopen),
            ),
            confirmLabel = stringResource(R.string.action_close),
            onConfirm = {
                when (kind) {
                    GuardKind.TOOL -> onToolGuard(false)
                    GuardKind.FILE -> onFileGuard(false)
                    GuardKind.SANDBOX -> onSandbox(false)
                }
                pendingDisable = null
            },
            onDismiss = { pendingDisable = null },
        )
    }
}

/** 卡片内的小节标题，比页面级 [SectionHeader] 低一级，不占据整行缩进。 */
@Composable
private fun SubsectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

/** 规则概览：总数、按严重程度的分组计数，以及打开全文浏览的入口。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleSummary(state: SecurityUiState, onOpenRules: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.security_rules_summary),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(R.string.security_rules_total, state.rules.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            QwenTextAction(
                label = stringResource(R.string.security_rules_open),
                onClick = onOpenRules,
            )
        }
        if (state.rules.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                severityCounts(state.rules).forEach { (severity, count) ->
                    CountPill(
                        stringResource(
                            R.string.security_rule_group_count,
                            severityLabel(severity),
                            count,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun CountPill(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

/**
 * 按严重程度统计规则条数。
 *
 * 未知与空值统一归入「其他」，避免一条 `severity` 拼错的规则在概览里消失；
 * 顺序固定为严重、高危、中危、低危，与规则表里的严重程度定义一致。
 */
private fun severityCounts(rules: List<ToolGuardRuleItem>): List<Pair<String, Int>> {
    val order = listOf("critical", "high", "medium", "low")
    val grouped = rules.groupingBy { it.rule.severity.lowercase() }.eachCount()
    val known = order.mapNotNull { key -> grouped[key]?.takeIf { it > 0 }?.let { key to it } }
    val other = grouped.filterKeys { it !in order }.values.sum()
    return known + if (other > 0) listOf("other" to other) else emptyList()
}

/** 规则的严重程度标签；未知值原样显示，空值回落到「规则」。 */
@Composable
private fun severityLabel(raw: String): String = when (raw.lowercase()) {
    "critical" -> stringResource(R.string.security_rule_severity_critical)
    "high" -> stringResource(R.string.security_rule_severity_high)
    "medium" -> stringResource(R.string.security_rule_severity_medium)
    "low" -> stringResource(R.string.security_rule_severity_low)
    "other" -> stringResource(R.string.security_rule_severity_other)
    else -> raw.ifBlank { stringResource(R.string.security_rule_severity_unknown) }
}

/**
 * 受保护工具与禁止工具的多选。
 *
 * 两个集合互不干扰，分段切换只决定当前编辑哪一个。选项取服务端的能力名而不是
 * `/api/tools` 的清单：防护按能力匹配，与工具页的启停没有对应关系。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolScopeSection(state: SecurityUiState, onEdit: (SecurityEdit) -> Unit) {
    var guardedTab by remember { mutableStateOf(true) }
    val current = if (guardedTab) state.guardedTools else state.deniedTools
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = stringResource(R.string.security_tools_title),
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(8.dp))
        QwenSegmented(
            segments = listOf(
                QwenSegment("guarded", stringResource(R.string.security_tools_tab_guarded)),
                QwenSegment("denied", stringResource(R.string.security_tools_tab_denied)),
            ),
            selected = if (guardedTab) "guarded" else "denied",
            onSelect = { guardedTab = it == "guarded" },
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TOOL_GUARD_TOOL_OPTIONS.forEach { option ->
                QwenChip(
                    label = option,
                    selected = option in current,
                    onClick = {
                        if (!state.saving) {
                            val next = if (option in current) current - option else current + option
                            onEdit(
                                if (guardedTab) {
                                    SecurityEdit.GuardedTools(next)
                                } else {
                                    SecurityEdit.DeniedTools(next)
                                },
                            )
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(
                if (guardedTab) {
                    R.string.security_guarded_tools_hint
                } else {
                    R.string.security_denied_tools_hint
                },
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Shell 逃逸检测的逐项开关。键名与服务端 `shell_evasion_checks` 一致。 */
@Composable
private fun ShellEvasionSection(state: SecurityUiState, onEdit: (SecurityEdit) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = stringResource(R.string.security_shell_evasion_title),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(R.string.security_shell_evasion_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    SHELL_EVASION_CHECKS.forEach { key ->
        CompactSwitchRow(
            title = shellEvasionLabel(key),
            checked = state.shellEvasion[key] == true,
            enabled = !state.saving,
            onCheckedChange = { onEdit(SecurityEdit.ShellEvasion(key, it)) },
        )
    }
}

/** 单行开关，不带副标题；用于逃逸检测这类只需一项说明的分组。 */
@Composable
private fun CompactSwitchRow(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = qwenSwitchColors(),
        )
    }
}

/** 逃逸检测项的中文标签；未知键回落到键名本身，便于对照服务端配置。 */
@Composable
private fun shellEvasionLabel(key: String): String = when (key) {
    "command_substitution" -> stringResource(R.string.security_shell_command_substitution)
    "obfuscated_flags" -> stringResource(R.string.security_shell_obfuscated_flags)
    "backslash_escaped_whitespace" -> stringResource(R.string.security_shell_backslash_whitespace)
    "backslash_escaped_operators" -> stringResource(R.string.security_shell_backslash_operators)
    "newlines" -> stringResource(R.string.security_shell_newlines)
    "comment_quote_desync" -> stringResource(R.string.security_shell_comment_quote_desync)
    "quoted_newline" -> stringResource(R.string.security_shell_quoted_newline)
    else -> key
}

/** 受保护路径的查看与增删。规范化交给服务端，这里只去首尾空白。 */
@Composable
private fun FileGuardPathsEditor(
    state: SecurityUiState,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = stringResource(R.string.security_protected_paths),
            style = MaterialTheme.typography.bodyMedium,
        )
        val paths = state.fileGuard?.paths.orEmpty()
        Spacer(Modifier.height(4.dp))
        if (paths.isEmpty()) {
            Text(
                text = stringResource(R.string.security_no_extra_paths),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            paths.forEach { path ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = path,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        enabled = !state.saving,
                        onClick = { onRemove(path) },
                    ) {
                        Text(
                            text = stringResource(R.string.security_file_guard_path_remove),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                singleLine = true,
                enabled = !state.saving,
                placeholder = {
                    Text(stringResource(R.string.security_file_guard_path_placeholder))
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            TextButton(
                enabled = draft.isNotBlank() && !state.saving,
                onClick = {
                    onAdd(draft.trim())
                    draft = ""
                },
            ) {
                Text(stringResource(R.string.action_add))
            }
        }
        Text(
            text = stringResource(R.string.security_file_guard_path_add_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 扫描超时的编辑行。
 *
 * 服务端约束为 5–300 秒，越界时不发请求：Pydantic 会以 422 拒绝，
 * 返回的错误对用户没有意义。草稿在服务端值变化时重置，保存后立即回到新值。
 */
@Composable
private fun TimeoutEditor(state: SecurityUiState, onSave: (Int) -> Unit) {
    var draft by remember(state.skillScannerTimeout) {
        mutableStateOf(state.skillScannerTimeout.toString())
    }
    val parsed = draft.trim().toIntOrNull()
    val canSave = parsed != null &&
        parsed in SKILL_SCAN_TIMEOUT_MIN..SKILL_SCAN_TIMEOUT_MAX &&
        parsed != state.skillScannerTimeout &&
        !state.saving
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.security_scanner_timeout_title),
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                singleLine = true,
                enabled = !state.saving,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            TextButton(
                enabled = canSave,
                onClick = { parsed?.let(onSave) },
            ) {
                Text(stringResource(R.string.security_scanner_timeout_save))
            }
        }
        Text(
            text = stringResource(R.string.security_scanner_timeout_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 全文规则浏览：搜索规则名称、类别与说明，按固定步长分页。 */
@Composable
private fun RulesDialog(
    rules: List<ToolGuardRuleItem>,
    onToggle: (String, Boolean) -> Unit,
    onAdd: (String, String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var limit by remember { mutableStateOf(RULES_PAGE) }
    var adding by remember { mutableStateOf(false) }
    var addId by remember { mutableStateOf("") }
    var addPattern by remember { mutableStateOf("") }
    var addDescription by remember { mutableStateOf("") }
    val filtered = remember(rules, query) {
        val keyword = query.trim()
        if (keyword.isEmpty()) {
            rules
        } else {
            rules.filter { item ->
                listOf(
                    item.rule.id,
                    item.rule.description,
                    item.rule.category,
                    item.rule.severity,
                    item.rule.remediation,
                ).any { it.contains(keyword, ignoreCase = true) }
            }
        }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .heightIn(max = 620.dp),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DialogHeader(
                    title = stringResource(R.string.security_rules_open),
                    onDismiss = onDismiss,
                )
                QwenSearchField(
                    value = query,
                    onValueChange = {
                        query = it
                        limit = RULES_PAGE
                    },
                    placeholder = stringResource(R.string.security_rules_search_hint),
                )
                if (filtered.isEmpty()) {
                    Text(
                        text = stringResource(R.string.security_rules_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    filtered.take(limit).forEach { item ->
                        RuleRow(
                            item = item,
                            onToggle = { enabled -> onToggle(item.rule.id, enabled) },
                        )
                    }
                    if (filtered.size > limit) {
                        QwenTextAction(
                            label = stringResource(
                                R.string.security_rules_more,
                                filtered.size - limit,
                            ),
                            onClick = { limit += RULES_PAGE },
                        )
                    }
                }
                if (adding) {
                    OutlinedTextField(
                        value = addId,
                        onValueChange = { addId = it },
                        label = { Text(stringResource(R.string.security_rule_id)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = addPattern,
                        onValueChange = { addPattern = it },
                        label = { Text(stringResource(R.string.security_rule_pattern)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = addDescription,
                        onValueChange = { addDescription = it },
                        label = { Text(stringResource(R.string.security_rule_description)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { adding = false }) {
                            Text(stringResource(R.string.action_cancel))
                        }
                        TextButton(
                            enabled = addId.isNotBlank() && addPattern.isNotBlank(),
                            onClick = {
                                onAdd(addId.trim(), addPattern.trim(), addDescription.trim())
                                adding = false
                            },
                        ) { Text(stringResource(R.string.action_save)) }
                    }
                } else {
                    QwenTextAction(
                        label = stringResource(R.string.security_rule_add),
                        onClick = { adding = true },
                    )
                }
            }
        }
    }
}

@Composable
private fun RuleRow(item: ToolGuardRuleItem, onToggle: (Boolean) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = severityLabel(item.rule.severity),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.secondary,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = item.rule.id,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (!item.enabled) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.security_rule_disabled),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (item.autoDeny) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.security_rule_auto_deny),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(4.dp))
            Switch(checked = item.enabled, onCheckedChange = onToggle)
        }
        if (item.rule.category.isNotBlank()) {
            Text(
                text = item.rule.category,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (item.rule.description.isNotBlank()) {
            Text(
                text = item.rule.description,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/**
 * 拦截历史与白名单。
 *
 * 两段各自可搜索、可翻页：历史记录在长时间运行的服务端上可能积累上百条，
 * 一次性铺开会把对话框撑到无法操作。历史按下标删除，页码只影响本地展示。
 */
@Composable
private fun ScannerAdminDialog(
    state: SecurityUiState,
    onClearHistory: () -> Unit,
    onRemoveEntry: (Int) -> Unit,
    onAddWhitelist: (String) -> Unit,
    onRemoveWhitelist: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var tab by remember { mutableStateOf(ScannerTab.HISTORY) }
    var query by remember { mutableStateOf("") }
    var limit by remember { mutableStateOf(RECORDS_PAGE) }
    val keyword = query.trim()
    val records = remember(state.scanRecords, keyword) {
        if (keyword.isEmpty()) {
            state.scanRecords
        } else {
            state.scanRecords.filter { it.skillName.contains(keyword, ignoreCase = true) }
        }
    }
    val whitelist = remember(state.whitelistEntries, keyword) {
        if (keyword.isEmpty()) {
            state.whitelistEntries
        } else {
            state.whitelistEntries.filter { it.skillName.contains(keyword, ignoreCase = true) }
        }
    }
    var draft by remember { mutableStateOf("") }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .heightIn(max = 620.dp),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DialogHeader(
                    title = stringResource(R.string.security_scanner_admin),
                    onDismiss = onDismiss,
                )
                QwenSegmented(
                    segments = listOf(
                        QwenSegment(
                            ScannerTab.HISTORY.name,
                            stringResource(R.string.security_scanner_history_title),
                        ),
                        QwenSegment(
                            ScannerTab.WHITELIST.name,
                            stringResource(R.string.security_scanner_whitelist_title),
                        ),
                    ),
                    selected = tab.name,
                    onSelect = { key ->
                        tab = ScannerTab.entries.firstOrNull { it.name == key } ?: tab
                        limit = RECORDS_PAGE
                    },
                )
                QwenSearchField(
                    value = query,
                    onValueChange = {
                        query = it
                        limit = RECORDS_PAGE
                    },
                    placeholder = stringResource(R.string.security_scanner_search_hint),
                )
                when (tab) {
                    ScannerTab.HISTORY -> HistorySection(
                        state = state,
                        records = records,
                        limit = limit,
                        onClearHistory = onClearHistory,
                        onRemoveEntry = onRemoveEntry,
                        onAddWhitelist = onAddWhitelist,
                        onMore = { limit += RECORDS_PAGE },
                    )
                    ScannerTab.WHITELIST -> WhitelistSection(
                        state = state,
                        entries = whitelist,
                        limit = limit,
                        onRemove = onRemoveWhitelist,
                        onMore = { limit += RECORDS_PAGE },
                    )
                }
            }
        }
    }
}

@Composable
private fun HistorySection(
    state: SecurityUiState,
    records: List<SkillScanRecord>,
    limit: Int,
    onClearHistory: () -> Unit,
    onRemoveEntry: (Int) -> Unit,
    onAddWhitelist: (String) -> Unit,
    onMore: () -> Unit,
) {
    if (state.scanRecords.isEmpty()) {
        Text(
            text = stringResource(R.string.security_scanner_history_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.security_scanner_history_count, state.scanRecords.size),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (!state.saving) {
            QwenTextAction(
                label = stringResource(R.string.security_scanner_history_clear),
                onClick = onClearHistory,
            )
        }
    }
    if (records.isEmpty()) {
        Text(
            text = stringResource(R.string.security_scanner_empty_match),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    records.take(limit).forEach { record ->
        ScanRecordRow(
            record = record,
            enabled = !state.saving,
            onRemove = { onRemoveEntry(record.index) },
            onAddWhitelist = { onAddWhitelist(record.skillName) },
        )
    }
    if (records.size > limit) {
        QwenTextAction(
            label = stringResource(R.string.security_scanner_more, records.size - limit),
            onClick = onMore,
        )
    }
}

@Composable
private fun ScanRecordRow(
    record: SkillScanRecord,
    enabled: Boolean,
    onRemove: () -> Unit,
    onAddWhitelist: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = record.skillName.ifBlank { "-" },
                style = MaterialTheme.typography.bodyMedium,
            )
            Row {
                Text(
                    text = stringResource(
                        if (record.action == "warned") {
                            R.string.security_scanner_action_warned
                        } else {
                            R.string.security_scanner_action_blocked
                        },
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (record.action == "warned") {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
                if (record.maxSeverity.isNotBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = severityLabel(record.maxSeverity),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (record.findingCount > 0) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            R.string.security_scanner_findings,
                            record.findingCount,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TimeLabels.fullStamp(record.blockedAt)?.let { stamp ->
                Text(
                    text = stamp,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        TextButton(
            enabled = enabled && record.skillName.isNotBlank(),
            onClick = onAddWhitelist,
        ) {
            Text(stringResource(R.string.security_scanner_whitelist_add))
        }
        TextButton(enabled = enabled, onClick = onRemove) {
            Text(stringResource(R.string.security_scanner_history_remove))
        }
    }
}

@Composable
private fun WhitelistSection(
    state: SecurityUiState,
    entries: List<SkillWhitelistEntry>,
    limit: Int,
    onRemove: (String) -> Unit,
    onMore: () -> Unit,
) {
    if (state.whitelistEntries.isEmpty()) {
        Text(
            text = stringResource(R.string.security_scanner_whitelist_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else if (entries.isEmpty()) {
        Text(
            text = stringResource(R.string.security_scanner_empty_match),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        entries.take(limit).forEach { entry ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.skillName,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (entry.contentHash.isNotBlank()) {
                        Text(
                            text = entry.contentHash,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TimeLabels.fullStamp(entry.addedAt)?.let { stamp ->
                        Text(
                            text = stamp,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                TextButton(enabled = !state.saving, onClick = { onRemove(entry.skillName) }) {
                    Text(stringResource(R.string.security_scanner_history_remove))
                }
            }
        }
        if (entries.size > limit) {
            QwenTextAction(
                label = stringResource(R.string.security_scanner_more, entries.size - limit),
                onClick = onMore,
            )
        }
    }
    Text(
        text = stringResource(R.string.security_scanner_whitelist_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** 全宽对话框的标题行：左侧标题、右侧关闭按钮，与项目其他全宽弹层一致。 */
@Composable
private fun DialogHeader(title: String, onDismiss: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = QwenIcons.close,
                contentDescription = stringResource(R.string.action_close),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
