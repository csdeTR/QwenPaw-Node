package io.qwenpaw.node.ui.mcp

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.McpClientDto
import io.qwenpaw.node.ui.common.ChoiceDialog
import io.qwenpaw.node.ui.common.ConsoleHint
import io.qwenpaw.node.ui.common.DestructiveActionDialog
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSearchField
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenSegmented
import io.qwenpaw.node.ui.navigation.PageOverlay
import io.qwenpaw.node.ui.theme.QwenIcons
import io.qwenpaw.node.ui.theme.qwenSwitchColors

/** 页内层级：列表 → 详情（白名单 / 策略），以及编辑页与 JSON 导入页。 */
private enum class McpPage { LIST, DETAIL, EDIT, IMPORT }

/** 详情里的两段。 */
private enum class McpTab(@StringRes val title: Int) {
    TOOLS(R.string.mcp_tab_tools),
    POLICY(R.string.mcp_tab_policy),
}

/**
 * 页面动作。
 *
 * 原有的散回调一并收进来：接线处只构造一次，编辑与授权后续再加动作也不动函数签名。
 * 默认实现为空，缺项不会让页面崩溃，只是按钮点了没反应。
 */
data class McpActions(
    val onRefresh: () -> Unit = {},
    val onSelect: (String) -> Unit = {},
    val onCloseDetail: () -> Unit = {},
    val onToggle: (String) -> Unit = {},
    val onReconnect: (String) -> Unit = {},
    val onToggleTool: (String) -> Unit = {},
    val onSaveTools: () -> Unit = {},
    val onSetDefaultEffect: (String) -> Unit = {},
    val onSetToolEffect: (String, String) -> Unit = { _, _ -> },
    val onSavePolicy: () -> Unit = {},
    val onRetryDetail: () -> Unit = {},
    val onDismissNotice: () -> Unit = {},
    val onStartCreate: () -> Unit = {},
    val onStartEdit: () -> Unit = {},
    val onStartImport: () -> Unit = {},
    val onUpdateImportText: (String) -> Unit = {},
    val onRunImport: () -> Unit = {},
    val onCloseImport: () -> Unit = {},
    val onUpdateDraft: (McpDraftState) -> Unit = {},
    val onSaveDraft: () -> Unit = {},
    val onCancelEdit: () -> Unit = {},
    val onConfirmDelete: () -> Unit = {},
    val onStartOAuth: () -> Unit = {},
    val onRefreshOAuth: () -> Unit = {},
    val onRevokeOAuth: () -> Unit = {},
    val onConsumeOAuthUrl: () -> Unit = {},
    val onActivatePlugin: () -> Unit = {},
    val onUpdatePlugin: () -> Unit = {},
)

/**
 * MCP：客户端开关、工具白名单与访问策略，以及新增、编辑、删除与 OAuth 授权。
 *
 * 编辑面刻意收窄：白名单只勾选，策略只改默认效果与逐工具默认效果；
 * 按来源与用户的五维规则表在手机上无法审阅，因此只显示条数并让用户去 Web 控制台。
 * 连接参数的表单在编辑页，列表与详情只显示「连到哪个地址」与凭据条数，不打印值。
 */
@Composable
fun McpScreen(
    state: McpUiState,
    actions: McpActions,
    onBack: () -> Unit,
    onOpenConsole: (() -> Unit)? = null,
    onOpenUrl: (String) -> Unit = {},
) {
    // 授权地址只打开一次：交出去之后立刻清掉，否则返回本页或重组时会再弹一次浏览器。
    LaunchedEffect(state.oauth.authUrl) {
        val url = state.oauth.authUrl
        if (!url.isNullOrBlank()) {
            onOpenUrl(url)
            actions.onConsumeOAuthUrl()
        }
    }

    var nav by remember { mutableStateOf(McpPage.LIST) }
    var tab by remember { mutableStateOf(McpTab.TOOLS) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmRevoke by remember { mutableStateOf(false) }

    val selected = state.selected
    val detailOpen = nav == McpPage.DETAIL && selected != null
    val editorOpen = state.editor != null
    val importingOpen = state.importing != null
    var detailOverlayActive by remember { mutableStateOf(false) }
    var lastDetailState by remember { mutableStateOf<McpUiState?>(null) }
    LaunchedEffect(state, detailOpen) {
        if (detailOpen) lastDetailState = state
    }
    var editorOverlayActive by remember { mutableStateOf(false) }
    var lastEditor by remember { mutableStateOf(state.editor) }
    LaunchedEffect(state.editor) {
        if (state.editor != null) lastEditor = state.editor
    }
    var importOverlayActive by remember { mutableStateOf(false) }
    var lastImporting by remember { mutableStateOf(state.importing) }
    LaunchedEffect(state.importing) {
        if (state.importing != null) lastImporting = state.importing
    }

    fun requestExit() {
        when {
            editorOpen || editorOverlayActive -> Unit
            importingOpen -> if (state.importing?.running != true) actions.onCloseImport()
            importOverlayActive -> Unit
            detailOpen -> {
                nav = McpPage.LIST
                actions.onCloseDetail()
            }
            detailOverlayActive -> Unit
            else -> onBack()
        }
    }
    BackHandler { requestExit() }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            io.qwenpaw.node.ui.design.QwenTopBar(
                title = "MCP",
                onBack = ::requestExit,
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            McpList(
                state = state,
                actions = actions,
                onSelect = { key ->
                    actions.onSelect(key)
                    tab = McpTab.TOOLS
                    nav = McpPage.DETAIL
                },
                onOpenConsole = onOpenConsole,
            )
        }
    }

    PageOverlay(
        targetState = if (detailOpen) Unit else null,
        contentKey = { Unit },
        label = "mcp-detail",
        onActiveChange = { detailOverlayActive = it },
    ) {
        val viewState = if (detailOpen) state else lastDetailState ?: return@PageOverlay
        val viewSelected = viewState.selected
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                io.qwenpaw.node.ui.design.QwenTopBar(
                    title = viewSelected?.name?.ifBlank { viewSelected.key } ?: "MCP",
                    onBack = { if (detailOpen) requestExit() },
                )
            },
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                if (viewSelected == null) {
                    CenterBox { CircularProgressIndicator() }
                } else {
                    McpDetail(
                        state = viewState,
                        tab = tab,
                        onTab = { tab = it },
                        actions = actions,
                        onRequestDelete = { confirmDelete = true },
                        onRequestRevoke = { confirmRevoke = true },
                    )
                }
            }
        }
    }

    PageOverlay(
        targetState = if (editorOpen) Unit else null,
        contentKey = { Unit },
        label = "mcp-editor",
        onActiveChange = { editorOverlayActive = it },
    ) {
        val editor = (if (state.editor != null) state.editor else lastEditor)
            ?: return@PageOverlay
        McpEditorScreen(
            editor = editor,
            onDraftChange = actions.onUpdateDraft,
            onSave = actions.onSaveDraft,
            onExit = { if (state.editor != null) actions.onCancelEdit() },
            backEnabled = state.editor != null,
        )
    }

    PageOverlay(
        targetState = if (importingOpen) Unit else null,
        contentKey = { Unit },
        label = "mcp-import",
        onActiveChange = { importOverlayActive = it },
    ) {
        val importing = (if (state.importing != null) state.importing else lastImporting)
            ?: return@PageOverlay
        McpImportScreen(
            importing = importing,
            onTextChange = actions.onUpdateImportText,
            onRun = actions.onRunImport,
            onExit = { if (state.importing != null) actions.onCloseImport() },
        )
    }
    }

    state.notice?.let { text ->
        AlertDialog(
            onDismissRequest = actions.onDismissNotice,
            title = { Text(stringResource(R.string.mcp_notice_title)) },
            text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                Text(
                    text = stringResource(R.string.mcp_action_got_it),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .clickable(onClick = actions.onDismissNotice)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            },
        )
    }

    if (confirmDelete && selected != null) {
        DestructiveActionDialog(
            title = stringResource(R.string.mcp_admin_delete_title),
            message = stringResource(
                R.string.mcp_admin_delete_message,
                selected.name.ifBlank { selected.key },
            ),
            impacts = listOf(
                stringResource(R.string.mcp_admin_delete_impact_client),
                stringResource(R.string.mcp_admin_delete_impact_oauth),
                stringResource(R.string.mcp_admin_delete_impact_rules),
            ),
            confirmLabel = stringResource(R.string.mcp_admin_action_delete),
            onConfirm = {
                confirmDelete = false
                actions.onConfirmDelete()
            },
            onDismiss = { confirmDelete = false },
        )
    }

    if (confirmRevoke) {
        // 撤销只让工具暂时加载不出来，可以重新授权恢复，因此用常规强调色而不是红色。
        DestructiveActionDialog(
            title = stringResource(R.string.mcp_admin_oauth_revoke_title),
            message = stringResource(R.string.mcp_admin_oauth_revoke_message),
            confirmLabel = stringResource(R.string.mcp_admin_oauth_revoke_confirm),
            confirmDanger = false,
            onConfirm = {
                confirmRevoke = false
                actions.onRevokeOAuth()
            },
            onDismiss = { confirmRevoke = false },
        )
    }
}

@Composable
private fun McpList(
    state: McpUiState,
    actions: McpActions,
    onSelect: (String) -> Unit,
    onOpenConsole: (() -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(McpFilter.ALL) }
    // 新建有两条路：整段粘贴 JSON，或进表单逐项填写。两者共用同一个列表入口。
    var createChoice by remember { mutableStateOf(false) }
    val visible = state.clients.filter { client ->
        val hit = query.isBlank() ||
            client.name.contains(query, ignoreCase = true) ||
            client.key.contains(query, ignoreCase = true) ||
            client.description.contains(query, ignoreCase = true)
        hit && when (filter) {
            McpFilter.ALL -> true
            McpFilter.ENABLED -> client.enabled
            McpFilter.DISABLED -> !client.enabled
        }
    }

    QwenPage(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val plugin = state.plugin
        if (plugin != null && (!plugin.available || plugin.status != "active" || plugin.update != null)) {
            CardBox {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (plugin.status == "active" && plugin.available) {
                            stringResource(R.string.mcp_plugin_action_update, plugin.update?.version.orEmpty())
                        } else {
                            stringResource(
                                when {
                                    !plugin.installed -> R.string.mcp_plugin_not_installed
                                    plugin.status == "failed" -> R.string.mcp_plugin_failed
                                    !plugin.enabled -> R.string.mcp_plugin_disabled
                                    else -> R.string.mcp_plugin_inactive
                                },
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    if (plugin.status != "active" || !plugin.available) {
                        Text(
                            text = stringResource(R.string.mcp_plugin_unavailable_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.pluginBusy) {
                        Text(
                            text = stringResource(R.string.mcp_plugin_busy),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (plugin.status != "active" || !plugin.available) {
                            val actionRes = when {
                                !plugin.installed || plugin.status == "failed" -> R.string.mcp_plugin_action_activate
                                !plugin.enabled -> R.string.mcp_plugin_action_enable
                                else -> R.string.mcp_plugin_action_repair
                            }
                            ActionChip(
                                text = stringResource(actionRes),
                                onClick = actions.onActivatePlugin,
                                enabled = !state.pluginBusy,
                            )
                        }
                        plugin.update?.let { update ->
                            ActionChip(
                                text = stringResource(R.string.mcp_plugin_action_update, update.version),
                                onClick = actions.onUpdatePlugin,
                                enabled = !state.pluginBusy,
                            )
                        }
                    }
                    state.pluginError?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = pluralStringResource(
                    R.plurals.mcp_label_clients,
                    state.clients.size,
                    state.clients.size,
                ),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            ActionChip(
                text = stringResource(R.string.mcp_admin_action_new),
                onClick = { createChoice = true },
            )
        }
        if (state.clients.isNotEmpty()) {
            QwenSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(R.string.mcp_filter_search),
            )
            QwenSegmented(
                segments = listOf(
                    QwenSegment(McpFilter.ALL.key, stringResource(R.string.mcp_filter_all)),
                    QwenSegment(McpFilter.ENABLED.key, stringResource(R.string.mcp_filter_enabled)),
                    QwenSegment(McpFilter.DISABLED.key, stringResource(R.string.mcp_filter_disabled)),
                ),
                selected = filter.key,
                onSelect = { key ->
                    McpFilter.entries.firstOrNull { it.key == key }?.let { filter = it }
                },
            )
        }
        ConsoleHint(onOpenConsole = onOpenConsole, modifier = Modifier)
        CardBox {
            when {
                state.clients.isEmpty() -> Text(
                    text = when {
                        state.loading && !state.loaded -> stringResource(R.string.mcp_state_loading)
                        state.error != null ->
                            stringResource(R.string.mcp_state_load_failed, state.error)
                        else -> stringResource(R.string.mcp_state_empty)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.error != null) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = actions.onRefresh)
                        .padding(horizontal = 14.dp, vertical = 16.dp),
                )

                visible.isEmpty() -> Text(
                    text = stringResource(R.string.mcp_filter_no_match),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
                )

                else -> visible.forEachIndexed { index, client ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(client.key) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = QwenIcons.blocks,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = if (client.enabled) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = client.name.ifBlank { client.key },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (client.enabled) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = buildString {
                                        append(McpPolicyEdit.transportLabel(client.transport))
                                        append(" · ")
                                        append(
                                            McpPolicyEdit.endpointLabel(
                                                client.transport, client.url, client.command,
                                            ),
                                        )
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = buildString {
                                        append(stringResource(R.string.mcp_label_default_policy))
                                        append(McpPolicyEdit.effectLabel(client.accessSummary.defaultEffect))
                                        val oauth = client.oauthStatus
                                        if (oauth != null && !oauth.authorized) {
                                            append(stringResource(R.string.mcp_suffix_oauth_required))
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                client.connectionStatus?.takeIf { it != "disabled" && it != "active" }?.let { status ->
                                    Text(
                                        text = connectionStatusLabel(status),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (status == "failed") {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                if (client.enabled && client.connectionError.isNullOrBlank().not()) {
                                    Text(
                                        text = client.connectionError.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                CredentialCounts(client)
                            }
                            Spacer(Modifier.width(8.dp))
                            if (client.enabled && client.connectionStatus in setOf("failed", "inactive")) {
                                TextButton(onClick = { actions.onReconnect(client.key) }) {
                                    Text(
                                        text = stringResource(R.string.action_retry),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary,
                                    )
                                }
                            }
                            Switch(
                                checked = client.enabled,
                                onCheckedChange = { actions.onToggle(client.key) },
                                colors = qwenSwitchColors(),
                            )
                        }
                        state.rowErrors[client.key]?.let { message ->
                            Text(
                                text = message,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(start = 42.dp, end = 14.dp, bottom = 8.dp),
                            )
                        }
                        if (index != visible.lastIndex) {
                            HorizontalDivider(Modifier.padding(horizontal = 14.dp))
                        }
                    }
                }
            }
        }
        if (state.clients.isNotEmpty()) {
            Text(
                text = stringResource(R.string.mcp_admin_hint_list),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (createChoice) {
        ChoiceDialog(
            title = stringResource(R.string.mcp_admin_title_new),
            message = stringResource(R.string.mcp_import_choose_hint),
            choices = listOf(
                stringResource(R.string.mcp_import_action),
                stringResource(R.string.mcp_import_tab_form),
            ),
            onPick = { index ->
                createChoice = false
                if (index == 0) actions.onStartImport() else actions.onStartCreate()
            },
            onDismiss = { createChoice = false },
        )
    }
}

/** 客户端列表的筛选档位。键值只在本文件内使用，不进入界面文案。 */
private enum class McpFilter(val key: String) {
    ALL("all"),
    ENABLED("enabled"),
    DISABLED("disabled"),
}

@Composable
private fun McpDetail(
    state: McpUiState,
    tab: McpTab,
    onTab: (McpTab) -> Unit,
    actions: McpActions,
    onRequestDelete: () -> Unit,
    onRequestRevoke: () -> Unit,
) {
    val client = state.selected ?: return
    QwenPage(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ActionChip(
                text = stringResource(R.string.mcp_admin_action_edit),
                onClick = actions.onStartEdit,
            )
            ActionChip(
                text = stringResource(R.string.mcp_admin_action_delete),
                onClick = onRequestDelete,
                danger = true,
                enabled = !state.deleting,
            )
            if (state.deleting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                )
            }
        }
        state.deleteError?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        DetailSummary(client)
        if (McpEditDraft.isRemote(client.transport)) {
            OAuthSection(
                client = client,
                oauth = state.oauth,
                onStart = actions.onStartOAuth,
                onCheck = actions.onRefreshOAuth,
                onRevoke = onRequestRevoke,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            McpTab.entries.forEach { entry ->
                TabChip(
                    text = stringResource(entry.title),
                    selected = entry == tab,
                    onClick = { onTab(entry) },
                )
            }
        }

        when (tab) {
            McpTab.TOOLS -> ToolsSection(
                state = state,
                clientEnabled = client.enabled,
                onToggleTool = actions.onToggleTool,
                onSave = actions.onSaveTools,
                onRetry = actions.onRetryDetail,
            )

            McpTab.POLICY -> PolicySection(
                state = state,
                onSetDefaultEffect = actions.onSetDefaultEffect,
                onSetToolEffect = actions.onSetToolEffect,
                onSave = actions.onSavePolicy,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ToolsSection(
    state: McpUiState,
    clientEnabled: Boolean,
    onToggleTool: (String) -> Unit,
    onSave: () -> Unit,
    onRetry: () -> Unit,
) {
    if (!clientEnabled) {
        // 禁用时服务端直接回空数组，与「这个 MCP 服务端没有工具」表现相同。
        // 不解释这一点，用户会以为工具列表坏了。
        CardBox {
            Text(
                text = stringResource(R.string.mcp_tools_disabled),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
            )
        }
        return
    }

    CardBox {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.mcp_tools_hint_checked),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            when {
                state.toolsLoading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.mcp_tools_loading),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                state.toolsError != null -> Column {
                    Text(
                        text = state.toolsError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.action_retry),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable(onClick = onRetry),
                    )
                }

                state.tools.isEmpty() -> Text(
                    text = stringResource(R.string.mcp_tools_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                else -> state.tools.forEachIndexed { index, tool ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleTool(tool.name) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tool.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            tool.description.takeIf { it.isNotBlank() }?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Switch(
                            checked = tool.name in state.draftEnabled,
                            onCheckedChange = { onToggleTool(tool.name) },
                            colors = qwenSwitchColors(),
                        )
                    }
                    if (index != state.tools.lastIndex) {
                        HorizontalDivider(Modifier.padding(vertical = 2.dp))
                    }
                }
            }
        }
    }

    if (state.tools.isNotEmpty()) {
        SaveButton(
            label = if (state.savingTools) {
                stringResource(R.string.mcp_action_saving)
            } else {
                stringResource(R.string.mcp_action_save_tools)
            },
            enabled = state.toolsDirty && !state.savingTools,
            onClick = onSave,
        )
        Text(
            text = stringResource(R.string.mcp_tools_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PolicySection(
    state: McpUiState,
    onSetDefaultEffect: (String) -> Unit,
    onSetToolEffect: (String, String) -> Unit,
    onSave: () -> Unit,
) {
    val policy = state.policy
    if (state.policyLoading && policy == null) {
        CenterBox { CircularProgressIndicator() }
        return
    }
    state.policyError?.takeIf { policy == null }?.let { message ->
        CardBox {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
            )
        }
        return
    }
    if (policy == null) return

    CardBox {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.mcp_label_default_effect),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.mcp_hint_default_effect),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                McpPolicyEdit.effects.forEach { effect ->
                    TabChip(
                        text = McpPolicyEdit.effectLabel(effect),
                        selected = policy.defaultEffect == effect,
                        onClick = { onSetDefaultEffect(effect) },
                    )
                }
            }
        }
    }

    if (state.tools.isNotEmpty()) {
        CardBox {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = stringResource(R.string.mcp_label_per_tool),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.mcp_hint_per_tool),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                state.tools.forEach { tool ->
                    val current = McpPolicyEdit.toolEffectOf(policy, tool.name)
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Text(
                            text = tool.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TabChip(
                                text = stringResource(R.string.mcp_action_follow),
                                selected = current.isBlank(),
                                onClick = { onSetToolEffect(tool.name, "") },
                            )
                            McpPolicyEdit.effects.forEach { effect ->
                                TabChip(
                                    text = McpPolicyEdit.effectLabel(effect),
                                    selected = current == effect,
                                    onClick = { onSetToolEffect(tool.name, effect) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val overrideCount = policy.clientOverrides.size + policy.toolOverrides.size
    if (overrideCount > 0 || policy.unmanagedRulesCount > 0) {
        CardBox {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = stringResource(R.string.mcp_label_other_rules),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = buildString {
                        if (overrideCount > 0) {
                            append(
                                stringResource(R.string.mcp_rules_override, overrideCount),
                            )
                        }
                        if (policy.unmanagedRulesCount > 0) {
                            append(
                                stringResource(
                                    R.string.mcp_rules_unmanaged,
                                    policy.unmanagedRulesCount,
                                ),
                            )
                        }
                        append(stringResource(R.string.mcp_rules_kept))
                        append(stringResource(R.string.mcp_rules_edit_hint))
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    state.policyError?.let { message ->
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }

    SaveButton(
        label = if (state.savingPolicy) {
            stringResource(R.string.mcp_action_saving)
        } else {
            stringResource(R.string.mcp_action_save_policy)
        },
        enabled = !state.savingPolicy,
        onClick = onSave,
    )
}

/** 凭据条数。只给数量不打印值：请求头与环境变量里通常是密钥或令牌。 */
@Composable
private fun connectionStatusLabel(status: String): String = when (status) {
    "inactive" -> stringResource(R.string.mcp_connection_status_inactive)
    "connecting" -> stringResource(R.string.mcp_connection_status_connecting)
    "failed" -> stringResource(R.string.mcp_connection_status_failed)
    else -> status
}

@Composable
private fun CredentialCounts(client: McpClientDto) {
    val headerCount = client.headers?.size ?: 0
    val envCount = client.env?.size ?: 0
    if (headerCount == 0 && envCount == 0) return
    Text(
        text = buildString {
            if (headerCount > 0) {
                append(stringResource(R.string.mcp_admin_count_headers, headerCount))
            }
            if (headerCount > 0 && envCount > 0) append(" · ")
            if (envCount > 0) append(stringResource(R.string.mcp_admin_count_env, envCount))
        },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** 详情顶部的连接摘要：传输方式、地址或命令，以及凭据条数。 */
@Composable
private fun DetailSummary(client: McpClientDto) {
    CardBox {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = McpPolicyEdit.transportLabel(client.transport) + " · " +
                    McpPolicyEdit.endpointLabel(client.transport, client.url, client.command),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            CredentialCounts(client)
        }
    }
}

/**
 * OAuth 授权。
 *
 * 只给远端传输方式：本机进程没有可授权的服务端。状态优先用页面刚读到的，
 * 卡片上的 `oauth_status` 是列表快照，轮询拿到新结果前它可能已经过时。
 */
@Composable
private fun OAuthSection(
    client: McpClientDto,
    oauth: McpOAuthUi,
    onStart: () -> Unit,
    onCheck: () -> Unit,
    onRevoke: () -> Unit,
) {
    val status = oauth.status ?: client.oauthStatus
    val authorized = status?.authorized == true
    CardBox {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.mcp_admin_oauth_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.mcp_admin_oauth_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (authorized) {
                    stringResource(R.string.mcp_admin_oauth_state_authorized)
                } else {
                    stringResource(R.string.mcp_admin_oauth_state_unauthorized)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (authorized) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            if (authorized) {
                val expires = status?.expiresAt?.takeIf { it > 0.0 }
                Text(
                    text = expires?.let {
                        stringResource(
                            R.string.mcp_admin_oauth_label_expires,
                            // 时区显式传入，不依赖格式化器的默认值。
                            McpEditDraft.expiryLabel(it, java.time.ZoneId.systemDefault()),
                        )
                    } ?: stringResource(R.string.mcp_admin_oauth_expires_unknown),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val scope = status?.scope.orEmpty()
                if (scope.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.mcp_admin_oauth_label_scope, scope),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val clientId = status?.clientId.orEmpty()
                if (clientId.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.mcp_admin_oauth_label_client_id, clientId),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (oauth.polling) {
                Text(
                    text = stringResource(R.string.mcp_admin_oauth_polling),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            oauth.error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (oauth.starting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    ActionChip(
                        text = stringResource(
                            if (authorized) {
                                R.string.mcp_admin_oauth_action_reauth
                            } else {
                                R.string.mcp_admin_oauth_action_authorize
                            },
                        ),
                        onClick = onStart,
                    )
                }
                if (status != null) {
                    ActionChip(
                        text = stringResource(R.string.mcp_admin_oauth_action_check),
                        onClick = onCheck,
                    )
                }
                if (authorized) {
                    ActionChip(
                        text = stringResource(R.string.mcp_admin_oauth_action_revoke),
                        onClick = onRevoke,
                        danger = true,
                    )
                }
            }
        }
    }
}

/** 小号动作按钮。危险动作用 error 容器色，避免和「编辑」混成一片。 */
@Composable
internal fun ActionChip(
    text: String,
    onClick: () -> Unit,
    danger: Boolean = false,
    enabled: Boolean = true,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(
                when {
                    !enabled -> MaterialTheme.colorScheme.surface
                    danger -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.secondaryContainer
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                danger -> MaterialTheme.colorScheme.onErrorContainer
                else -> MaterialTheme.colorScheme.onSecondaryContainer
            },
        )
    }
}

@Composable
internal fun TabChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surface,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
internal fun SaveButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (enabled) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surface,
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
private fun CardBox(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface),
    ) { content() }
}

@Composable
private fun CenterBox(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}