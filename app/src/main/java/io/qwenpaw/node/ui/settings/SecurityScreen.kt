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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.common.DestructiveActionDialog
import io.qwenpaw.node.ui.common.TransientNoticeHost
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenChip
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSearchField
import io.qwenpaw.node.ui.design.QwenSectionHeader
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

/** 规则与记录的分页步长；一屏放不下时先给这一段，避免一次性铺开上百行。 */
private const val RULES_PAGE = 40

/**
 * 安全页：工具防护、文件防护、技能扫描器与免认证地址入口。
 *
 * 页面承担四件事：
 * - 工具防护：总开关、受保护与禁止工具的多选、内置与自建规则的分类计数与全文浏览、
 *   Shell 逃逸检测逐项开关；沙箱并入同一张卡片，因为两者的作用对象都是工具调用。
 * - 文件防护：总开关、工作区外文件预览开关、受保护路径的增删。
 * - 技能扫描器：模式、扫描超时，以及可分页查看的告警与白名单。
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
    onSkillScanner: (String) -> Unit,
    onDismissNotice: () -> Unit,
    onClearBlockedHistory: () -> Unit,
    onRemoveBlockedEntry: (Int) -> Unit,
    onAddWhitelist: (SkillScanRecord) -> Unit,
    onRemoveWhitelist: (String) -> Unit,
    /** 需要整份回写的编辑：工具集合、Shell 逃逸检测、预览开关与扫描超时。 */
    onEdit: (SecurityEdit) -> Unit,
    /** 受保护路径的移除；新增走远端目录选择页，结果由上层写回。 */
    onRemoveFileGuardPath: (String) -> Unit,
    onRequestPickFileGuardPath: () -> Unit,
    /** 免认证主机白名单；名单在页内编辑，保存时整份提交。 */
    noAuthHosts: AllowNoAuthHostsUiState = AllowNoAuthHostsUiState(),
    onEnsureHostsLoaded: () -> Unit = {},
    onHostDraftChange: (String) -> Unit = {},
    onAddHost: () -> Unit = {},
    onRemoveHost: (String) -> Unit = {},
    onRequestSaveHosts: () -> Unit = {},
    onConfirmSaveHosts: () -> Unit = {},
    onDismissSaveHosts: () -> Unit = {},
    onDismissHostsNotice: () -> Unit = {},
    initialTab: String = SecurityTab.TOOL.key,
) {
    var pendingDisable by remember { mutableStateOf<GuardKind?>(null) }
    var showRules by remember { mutableStateOf(false) }
    var rulesCategory by remember { mutableStateOf<String?>(null) }
    var rulesAdding by remember { mutableStateOf(false) }
    var scopeKind by remember { mutableStateOf<Boolean?>(null) }
    var addingHost by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(initialTab) }

    LaunchedEffect(Unit) { onEnsureLoaded() }
    LaunchedEffect(tab) {
        if (tab == SecurityTab.AUTH.key) onEnsureHostsLoaded()
    }

    val confirmText = when (pendingDisable) {
        GuardKind.TOOL -> stringResource(R.string.security_confirm_tool_guard)
        GuardKind.FILE -> stringResource(R.string.security_confirm_file_guard)
        GuardKind.SANDBOX -> stringResource(R.string.security_confirm_sandbox)
        null -> ""
    }

    if (showRules) {
        RulesDialog(
            rules = state.rules,
            category = rulesCategory,
            startAdding = rulesAdding,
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
            onDismiss = {
                showRules = false
                rulesCategory = null
                rulesAdding = false
            },
        )
    }
    scopeKind?.let { guarded ->
        ToolScopeDialog(
            guarded = guarded,
            state = state,
            onEdit = onEdit,
            onDismiss = { scopeKind = null },
        )
    }
    if (addingHost) {
        AddHostDialog(
            saving = noAuthHosts.saving,
            onAdd = { value ->
                onHostDraftChange(value)
                onAddHost()
                addingHost = false
            },
            onDismiss = { addingHost = false },
        )
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.security_title),
                onBack = onBack,
                action = if (tab == SecurityTab.AUTH.key && noAuthHosts.loaded) {
                    stringResource(R.string.action_save)
                } else {
                    null
                },
                busy = noAuthHosts.saving,
                onAction = onRequestSaveHosts,
            )
        },
    ) { padding ->
        QwenPage(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            TransientNoticeHost(
                error = state.error,
                notice = state.notice,
                onDismiss = onDismissNotice,
            )
            if (state.loading && !state.loaded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else if (!state.loaded) {
                QwenCard {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = stringResource(R.string.security_not_loaded),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = onEnsureLoaded) {
                            Text(stringResource(R.string.action_retry))
                        }
                    }
                }
            }

            QwenTabs(
                segments = SecurityTab.entries.map {
                    QwenSegment(it.key, stringResource(it.labelRes))
                },
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier.padding(vertical = 2.dp),
            )
            when (tab) {
            SecurityTab.TOOL.key -> {
            QwenCard {
                Column {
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
                }
            }

            QwenSectionHeader(stringResource(R.string.security_section_scope))
            QwenCard {
                Column {
                    ScopeRow(
                        icon = QwenIcons.shieldCheck,
                        title = stringResource(R.string.security_scope_guarded),
                        hint = stringResource(R.string.security_scope_guarded_hint),
                        count = state.guardedTools.size,
                        onClick = { scopeKind = true },
                    )
                    Divider()
                    ScopeRow(
                        icon = QwenIcons.ban,
                        title = stringResource(R.string.security_scope_denied),
                        hint = stringResource(R.string.security_scope_denied_hint),
                        count = state.deniedTools.size,
                        onClick = { scopeKind = false },
                    )
                }
            }

            QwenSectionHeader(stringResource(R.string.security_section_rules)) {
                QwenTextAction(
                    label = stringResource(R.string.security_rules_add),
                    onClick = {
                        rulesCategory = null
                        rulesAdding = true
                        showRules = true
                    },
                )
            }
            QwenCard {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.rules.isEmpty()) {
                        Text(
                            text = stringResource(R.string.security_rules_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        ruleGroups(state.rules).forEach { (category, rules) ->
                            RuleGroupCard(
                                label = ruleCategoryLabel(category),
                                count = rules.size,
                                enabled = rules.any { it.enabled },
                                onClick = {
                                    rulesCategory = category
                                    rulesAdding = false
                                    showRules = true
                                },
                            )
                        }
                    }
                }
            }

            QwenSectionHeader(stringResource(R.string.security_shell_evasion_title))
            QwenCard {
                Column {
                    ShellEvasionSection(state = state, onEdit = onEdit)
                }
            }
            Text(
                text = stringResource(R.string.security_shell_evasion_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            )

            }
            SecurityTab.FILE.key -> {
            QwenCard {
                Column {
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
                }
            }

            QwenSectionHeader(stringResource(R.string.security_protected_paths)) {
                QwenTextAction(
                    label = stringResource(R.string.action_add),
                    onClick = {
                        if (!state.saving) onRequestPickFileGuardPath()
                    },
                )
            }
            QwenCard {
                FileGuardPathsList(
                    paths = state.fileGuard?.paths.orEmpty(),
                    saving = state.saving,
                    onRemove = onRemoveFileGuardPath,
                )
            }
            Text(
                text = stringResource(R.string.security_file_guard_path_add_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            )

            }
            SecurityTab.SCANNER.key -> {
                SecurityScannerSection(
                    state = state,
                    onSkillScanner = onSkillScanner,
                    onSaveTimeout = { onEdit(SecurityEdit.ScanTimeout(it)) },
                    onClearHistory = onClearBlockedHistory,
                    onRemoveEntry = onRemoveBlockedEntry,
                    onAddWhitelist = onAddWhitelist,
                    onRemoveWhitelist = onRemoveWhitelist,
                )
            }
            SecurityTab.AUTH.key -> {
            if (!noAuthHosts.loaded) {
                if (noAuthHosts.loading) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp)) {
                        Text(
                            text = noAuthHosts.error
                                ?: stringResource(R.string.security_hosts_not_loaded),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        TextButton(onClick = onEnsureHostsLoaded) {
                            Text(stringResource(R.string.security_hosts_retry))
                        }
                    }
                }
            } else {
                if (noAuthHosts.authEnabled == false) {
                    Text(
                        text = stringResource(R.string.allow_hosts_auth_disabled),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                }
                TransientNoticeHost(
                    error = noAuthHosts.error,
                    notice = noAuthHosts.notice,
                    onDismiss = onDismissHostsNotice,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(12.dp),
                ) {
                    Icon(
                        imageVector = QwenIcons.alertTriangle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.security_hosts_warning),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                QwenSectionHeader(stringResource(R.string.security_hosts_section_ip)) {
                    QwenTextAction(
                        label = stringResource(R.string.security_hosts_add),
                        onClick = { addingHost = true },
                    )
                }
                QwenCard {
                    if (noAuthHosts.hosts.isEmpty()) {
                        Text(
                            text = stringResource(R.string.security_hosts_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        )
                    } else {
                        Column {
                            noAuthHosts.hosts.forEachIndexed { index, host ->
                                if (index > 0) Divider()
                                HostRow(
                                    host = host,
                                    enabled = !noAuthHosts.saving,
                                    onRemove = { onRemoveHost(host) },
                                )
                            }
                        }
                    }
                }
            }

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

    if (noAuthHosts.confirming) {
        SaveConfirmDialog(
            state = noAuthHosts,
            onConfirm = onConfirmSaveHosts,
            onDismiss = onDismissSaveHosts,
        )
    }
}

@Composable
private fun ScopeRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    hint: String,
    count: Int,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(end = 10.dp)
                .size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = stringResource(R.string.security_scope_count, count),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Icon(
            imageVector = QwenIcons.chevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** 规则分组卡：标题、条数、占比条与「点击查看规则」。 */
@Composable
private fun RuleGroupCard(
    label: String,
    count: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.security_rule_group_count_plain, count),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.outlineVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((count / 10f).coerceIn(0.05f, 1f))
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.secondary),
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(
                    if (enabled) {
                        R.string.security_rule_group_enabled
                    } else {
                        R.string.security_rule_disabled
                    },
                ),
                style = MaterialTheme.typography.labelSmall,
                color = if (enabled) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = stringResource(R.string.security_rule_group_meta),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun ruleGroups(
    rules: List<ToolGuardRuleItem>,
): List<Pair<String, List<ToolGuardRuleItem>>> = rules
    .groupBy { it.rule.category.ifBlank { "other" } }
    .toList()

@Composable
private fun ruleCategoryLabel(category: String): String = when (category) {
    "command_injection" -> stringResource(R.string.security_rule_category_command_injection)
    "resource_abuse" -> stringResource(R.string.security_rule_category_resource_abuse)
    "code_execution" -> stringResource(R.string.security_rule_category_code_execution)
    "network_abuse" -> stringResource(R.string.security_rule_category_network_abuse)
    "sensitive_file_access" -> stringResource(R.string.security_rule_category_sensitive_file_access)
    "privilege_escalation" -> stringResource(R.string.security_rule_category_privilege_escalation)
    "other" -> stringResource(R.string.security_rule_category_other)
    else -> category
}

/** 规则的严重程度标签；未知值原样显示，空值回落到「规则」。 */
@Composable
internal fun severityLabel(raw: String): String = when (raw.lowercase()) {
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
private fun ToolScopeDialog(
    guarded: Boolean,
    state: SecurityUiState,
    onEdit: (SecurityEdit) -> Unit,
    onDismiss: () -> Unit,
) {
    var guardedTab by remember { mutableStateOf(guarded) }
    var custom by remember { mutableStateOf("") }
    val current = if (guardedTab) state.guardedTools else state.deniedTools
    val options = (TOOL_GUARD_TOOL_OPTIONS + current.filterNot { it in TOOL_GUARD_TOOL_OPTIONS }.sorted())
        .distinct()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (guardedTab) {
                        R.string.security_scope_guarded
                    } else {
                        R.string.security_scope_denied
                    },
                ),
            )
        },
        text = {
            Column {
                QwenSegmented(
                    segments = listOf(
                        QwenSegment("guarded", stringResource(R.string.security_tools_tab_guarded)),
                        QwenSegment("denied", stringResource(R.string.security_tools_tab_denied)),
                    ),
                    selected = if (guardedTab) "guarded" else "denied",
                    onSelect = { guardedTab = it == "guarded" },
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    options.forEach { option ->
                        QwenChip(
                            label = option,
                            selected = option in current,
                            onClick = {
                                if (!state.saving) {
                                    val next = if (option in current) {
                                        current - option
                                    } else {
                                        current + option
                                    }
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
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = custom,
                        onValueChange = { custom = it },
                        singleLine = true,
                        enabled = !state.saving,
                        label = { Text(stringResource(R.string.security_scope_custom_label)) },
                        placeholder = {
                            Text(stringResource(R.string.security_scope_custom_placeholder))
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        enabled = custom.isNotBlank() &&
                            custom.trim() !in current &&
                            !state.saving,
                        onClick = {
                            val name = custom.trim()
                            if (name.isNotEmpty()) {
                                onEdit(
                                    if (guardedTab) {
                                        SecurityEdit.GuardedTools(current + name)
                                    } else {
                                        SecurityEdit.DeniedTools(current + name)
                                    },
                                )
                                custom = ""
                            }
                        },
                    ) {
                        Text(stringResource(R.string.action_add))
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
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}

/** Shell 逃逸检测的逐项开关。键名与服务端 `shell_evasion_checks` 一致。 */
@Composable
private fun ShellEvasionSection(state: SecurityUiState, onEdit: (SecurityEdit) -> Unit) {
    SHELL_EVASION_CHECKS.forEachIndexed { index, key ->
        if (index > 0) Divider()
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

/** 受保护路径列表；增删由标题行的「添加」与每行的移除动作完成。 */
@Composable
private fun FileGuardPathsList(
    paths: List<String>,
    saving: Boolean,
    onRemove: (String) -> Unit,
) {
    if (paths.isEmpty()) {
        Text(
            text = stringResource(R.string.security_no_extra_paths),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
        )
        return
    }
    Column {
        paths.forEachIndexed { index, path ->
            if (index > 0) Divider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = QwenIcons.folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(18.dp),
                )
                Text(
                    text = path,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    enabled = !saving,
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
}

@Composable
private fun AddHostDialog(
    saving: Boolean,
    onAdd: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.allow_hosts_section_auth)) },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                singleLine = true,
                enabled = !saving,
                placeholder = { Text(stringResource(R.string.allow_hosts_add_placeholder)) },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                enabled = draft.isNotBlank() && !saving,
                onClick = { onAdd(draft.trim()) },
            ) {
                Text(stringResource(R.string.security_hosts_add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun HostRow(
    host: String,
    enabled: Boolean,
    onRemove: () -> Unit,
) {
    val isLoopback = AllowNoAuthHostsEdit.isLoopback(host)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = QwenIcons.server,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier
                .padding(end = 10.dp)
                .size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = host,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = stringResource(
                    if (isLoopback) {
                        R.string.security_hosts_badge_default
                    } else {
                        R.string.security_hosts_badge_custom
                    },
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!isLoopback) {
            TextButton(enabled = enabled, onClick = onRemove) {
                Text(stringResource(R.string.security_scanner_history_remove))
            }
        }
    }
}


/** 全文规则浏览：搜索规则名称、类别与说明，按固定步长分页。 */
@Composable
private fun RulesDialog(
    rules: List<ToolGuardRuleItem>,
    category: String? = null,
    startAdding: Boolean = false,
    onToggle: (String, Boolean) -> Unit,
    onAdd: (String, String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var limit by remember { mutableStateOf(RULES_PAGE) }
    var adding by remember { mutableStateOf(startAdding) }
    var addId by remember { mutableStateOf("") }
    var addPattern by remember { mutableStateOf("") }
    var addDescription by remember { mutableStateOf("") }
    val scoped = remember(rules, category) {
        if (category == null) rules else rules.filter { it.rule.category == category }
    }
    val filtered = remember(scoped, query) {
        val keyword = query.trim()
        if (keyword.isEmpty()) {
            scoped
        } else {
            scoped.filter { item ->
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
                    title = category?.let { ruleCategoryLabel(it) }
                        ?: stringResource(R.string.security_rules_open),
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

/** 保存前的确认：逐条列出保存后的名单。 */
@Composable
internal fun SaveConfirmDialog(
    state: AllowNoAuthHostsUiState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val lostLoopbacks = state.removedIpLoopbacks
    val lostText = if (lostLoopbacks.isEmpty()) {
        null
    } else {
        stringResource(
            R.string.allow_hosts_confirm_loopback_lost,
            lostLoopbacks.joinToString("、"),
        )
    }
    val impacts = buildList {
        state.hosts.forEach { host ->
            if (AllowNoAuthHostsEdit.isLoopback(host)) {
                add(stringResource(R.string.allow_hosts_impact_loopback, host))
            } else {
                add(stringResource(R.string.allow_hosts_impact_remote, host))
            }
        }
        lostText?.let { add(it) }
    }
    DestructiveActionDialog(
        title = stringResource(R.string.allow_hosts_confirm_title),
        message = stringResource(
            if (state.hosts.isEmpty()) {
                R.string.allow_hosts_confirm_empty
            } else {
                R.string.allow_hosts_confirm_message
            },
        ),
        impacts = impacts,
        confirmLabel = stringResource(R.string.action_save),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}
