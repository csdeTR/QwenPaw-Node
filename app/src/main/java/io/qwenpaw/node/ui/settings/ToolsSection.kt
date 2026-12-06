package io.qwenpaw.node.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.ToolConfigFieldDto
import io.qwenpaw.node.data.model.ToolDto
import io.qwenpaw.node.ui.ToolCopy
import io.qwenpaw.node.ui.common.DestructiveActionDialog
import io.qwenpaw.node.ui.design.QwenChip
import io.qwenpaw.node.ui.design.QwenSearchField
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.design.QwenSegmented
import io.qwenpaw.node.ui.theme.qwenSwitchColors

/**
 * 工具开关。
 *
 * 每个工具占一行：左侧是名称与描述，右侧是「同步 / 异步」两段圆片再加启用开关。
 *
 * 先前是两行开关（启用一行、异步一行），两个开关外观相同、上下相邻，
 * 看起来像同一个设置被重复了一次。改成分段圆片后，两种状态的差别一眼可辨，
 * 也不必再让用户从位置推断哪个开关管的是什么。
 *
 * 圆片只在工具启用时出现：关掉的工具不会被执行，给它留着异步选项
 * 只会让人以为设置没生效。
 *
 * 工具多到几十个时逐个翻找太慢，因此顶部有搜索框与「全部工具 / 已启用 / 未启用」
 * 三档筛选，并显示「已启用 N / 共 M」。批量启停的进度与结果来自上层：
 * 每个请求都要先读服务端状态，组件自己发不了请求。
 */
@Composable
internal fun ToolsSection(
    tools: List<ToolDto>,
    loading: Boolean,
    error: String?,
    onToggle: (String) -> Unit,
    onAsync: (String, Boolean) -> Unit,
    /** 保存工具配置。参数是工具名与已填好的字段值。 */
    onSaveConfig: (String, Map<String, String>) -> Unit = { _, _ -> },
    /** 批量启停的进度与结果，由持有连接的一方推进；默认按「未开始」渲染。 */
    bulk: ToolsBulkState = ToolsBulkState(),
    /**
     * 全部启用 / 全部禁用。
     *
     * 为空时不渲染这两个入口：批量动作要逐个读服务端状态再发请求，
     * 组件自己发不了，宁可不显示也不能留一个点了没有反应的按钮。
     */
    onBulkToggle: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(ToolsFilter.ALL) }
    var confirmDisableAll by remember { mutableStateOf(false) }
    // 筛完再分组；按官方控制台的分组表分组，服务端下发的 `category` 对内置工具为空，不能直接用。
    val visible = remember(tools, query, filter) {
        tools.filter { tool ->
            matchesQuery(tool, query) && when (filter) {
                ToolsFilter.ALL -> true
                ToolsFilter.ENABLED -> tool.enabled
                ToolsFilter.DISABLED -> !tool.enabled
            }
        }
    }
    val grouped = remember(visible) { groupTools(visible) }
    val enabledCount = tools.count { it.enabled }
    // 正在编辑配置的工具。`requires_config` 为真但没有字段定义的工具不进这里：
    // 那是服务端声明了配置却没有下发规格，客户端没有可填的东西。
    var configuring by remember { mutableStateOf<ToolDto?>(null) }
    val configurable = remember(tools) {
        tools.associateBy { it.name }.filterValues { it.requiresConfig && !it.configFields.isNullOrEmpty() }
    }

    Column(
        modifier = modifier
            .fillMaxWidth(),
    ) {
        if (tools.isEmpty()) {
            QwenSectionHeader(stringResource(R.string.tools_header))
            QwenCard {
                Text(
                    text = when {
                        loading -> stringResource(R.string.action_loading)
                        // 空列表 + 错误时要说「加载失败」而不是「没有工具」：
                        // 后者会让用户以为服务端确实一个工具都没装。
                        error != null -> stringResource(R.string.tools_load_failed, error)
                        else -> stringResource(R.string.tools_empty)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (error != null) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
                )
            }
        } else {
            QwenSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(R.string.tools_filter_search),
                modifier = Modifier.padding(0.dp),
            )
            Spacer(Modifier.height(10.dp))
            QwenSegmented(
                segments = listOf(
                    QwenSegment(ToolsFilter.ALL.key, stringResource(R.string.tools_filter_all)),
                    QwenSegment(ToolsFilter.ENABLED.key, stringResource(R.string.tools_filter_enabled)),
                    QwenSegment(ToolsFilter.DISABLED.key, stringResource(R.string.tools_filter_disabled)),
                ),
                selected = filter.key,
                onSelect = { key ->
                    ToolsFilter.entries.firstOrNull { it.key == key }?.let { filter = it }
                },
                modifier = Modifier.padding(0.dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 计数按全部工具算，不受搜索与筛选影响：它的用途是代替用户数一遍。
                Text(
                    text = stringResource(R.string.tools_filter_count, enabledCount, tools.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (bulk.running) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.tools_bulk_progress, bulk.done, bulk.total),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                } else if (onBulkToggle != null) {
                    QwenChip(
                        label = stringResource(R.string.tools_bulk_enable_all),
                        selected = false,
                        onClick = { onBulkToggle?.invoke(true) },
                    )
                    Spacer(Modifier.width(8.dp))
                    QwenChip(
                        label = stringResource(R.string.tools_bulk_disable_all),
                        selected = false,
                        onClick = { confirmDisableAll = true },
                    )
                }
            }
            bulkSummary(bulk)?.let { summary ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = summary.first,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (summary.second) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(0.dp),
                )
            }
            if (visible.isEmpty()) {
                QwenSectionHeader(stringResource(R.string.tools_header))
                QwenCard {
                    Text(
                        text = stringResource(R.string.tools_filter_no_match),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
                    )
                }
            } else {
                grouped.forEach { (category, list) ->
                    QwenSectionHeader(
                        ToolCopy.category(category),
                        trailingText = pluralStringResource(R.plurals.tools_count, list.size, list.size),
                    )
                    QwenCard {
                        list.forEachIndexed { index, tool ->
                            ToolRow(
                                tool = tool,
                                onToggle = { onToggle(tool.name) },
                                onAsync = { onAsync(tool.name, it) },
                            )
                            if (configurable.containsKey(tool.name)) {
                                Divider()
                                val fieldCount = configurable[tool.name]!!.configFields!!.size
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { configuring = tool }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.tools_config),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = pluralStringResource(
                                                R.plurals.tools_config_hint,
                                                fieldCount,
                                                fieldCount,
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.tools_fill),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary,
                                    )
                                }
                            }
                            if (index != list.lastIndex) Divider()
                        }
                    }
                }
            }
        }
        error?.let {
            Spacer(Modifier.height(12.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(0.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
    }

    if (confirmDisableAll) {
        DestructiveActionDialog(
            title = stringResource(R.string.tools_bulk_disable_title),
            message = stringResource(R.string.tools_bulk_disable_message, enabledCount),
            confirmLabel = stringResource(R.string.tools_bulk_disable_confirm),
            onConfirm = {
                confirmDisableAll = false
                onBulkToggle?.invoke(false)
            },
            onDismiss = { confirmDisableAll = false },
        )
    }

    configuring?.let { tool ->
        ToolConfigDialog(
            tool = tool,
            onDismiss = { configuring = null },
            onSave = { values ->
                onSaveConfig(tool.name, values)
                configuring = null
            },
        )
    }
}

/** 工具列表的筛选档位。键值只在本文件内使用，不进入界面文案。 */
private enum class ToolsFilter(val key: String) {
    ALL("all"),
    ENABLED("enabled"),
    DISABLED("disabled"),
}

/** 搜索命中标题、说明与服务端原名中的任意一处。 */
private fun matchesQuery(tool: ToolDto, query: String): Boolean {
    if (query.isBlank()) return true
    val copy = ToolCopy.of(tool.name)
    val title = copy?.first ?: tool.name
    val subtitle = copy?.second ?: tool.description
    return title.contains(query, ignoreCase = true) ||
        subtitle.contains(query, ignoreCase = true) ||
        tool.name.contains(query, ignoreCase = true)
}

/** 批量结果的一行文案；第二项为真表示用错误色。没有结果时返回 null。 */
@Composable
private fun bulkSummary(bulk: ToolsBulkState): Pair<String, Boolean>? {
    if (!bulk.finished) return null
    // 目标状态没有需要切换的工具：这是一次空操作，说清楚比什么都不显示好。
    if (bulk.total == 0) {
        val text = if (bulk.target) {
            stringResource(R.string.tools_bulk_nothing_enable)
        } else {
            stringResource(R.string.tools_bulk_nothing_disable)
        }
        return text to false
    }
    val hasFailure = bulk.failed > 0
    return stringResource(R.string.tools_bulk_result, bulk.succeeded, bulk.failed) to hasFailure
}

/**
 * 一个工具一行。
 *
 * 整行**不加** `clickable`：行内已有圆片与开关两个可点区域，再给整行挂点击，
 * 点圆片时事件会同时落到两处，异步设置会被启用开关顺手改掉。
 * 关闭态的点击区域靠开关本身，与其它设置页的开关行一致。
 */
@Composable
private fun ToolRow(
    tool: ToolDto,
    onToggle: () -> Unit,
    onAsync: (Boolean) -> Unit,
) {
    val copy = ToolCopy.of(tool.name)
    val title = copy?.first ?: tool.name
    val subtitle = copy?.second ?: tool.description

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val titleColor = if (tool.enabled) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
        Icon(
            imageVector = toolIcon(tool),
            contentDescription = null,
            tint = titleColor,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (tool.enabled) {
            SyncAsyncChip(async = tool.asyncExecution, onChange = onAsync)
            Spacer(Modifier.width(10.dp))
        }
        Switch(
            checked = tool.enabled,
            onCheckedChange = { onToggle() },
            colors = qwenSwitchColors(),
        )
    }
}

/**
 * 「同步 / 异步」两段圆片。
 *
 * 服务端的 `async_execution` 是布尔值，没有第三态，因此只做两段。
 * 用圆片而非第二个开关：开关之间外观完全相同，并排时看不出区别；
 * 圆片本身就是一排选项，选中段有底色，扫一眼就知道当前是哪一种。
 */
@Composable
private fun SyncAsyncChip(async: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp)),
    ) {
        SyncAsyncSegment(
            stringResource(R.string.tools_sync),
            selected = !async,
            onClick = { onChange(false) },
        )
        SyncAsyncSegment(
            stringResource(R.string.tools_async),
            selected = async,
            onClick = { onChange(true) },
        )
    }
}

@Composable
private fun SyncAsyncSegment(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer
                else androidx.compose.ui.graphics.Color.Transparent,
            )
            // 用 selectable 而不是 clickable：圆片是一组单选，选中态要能报给无障碍服务，
            // 否则读屏只能念出「同步 / 异步」两个词，听不出当前选的是哪个。
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

/**
 * 工具配置表单。
 *
 * 按 `config_fields.type` 渲染，密码字段默认遮罩。提交时把值转成字符串交给上层，
 * 上层负责按类型序列化——表单本身不关心服务端要的是数字还是布尔。
 */
@Composable
private fun ToolConfigDialog(
    tool: ToolDto,
    onDismiss: () -> Unit,
    onSave: (Map<String, String>) -> Unit,
) {
    val fields = tool.configFields.orEmpty()
    val initial = remember(tool.name) {
        fields.associate { field ->
            field.name to initialValue(field, tool.configValues?.get(field.name))
        }
    }
    var values by remember(tool.name) { mutableStateOf(initial) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tool.name, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                fields.forEach { field ->
                    OutlinedTextField(
                        value = values[field.name].orEmpty(),
                        onValueChange = { values = values + (field.name to it) },
                        label = { Text(field.label.ifBlank { field.name }) },
                        singleLine = true,
                        // 服务端把密码字段打成 `***`，原样回显等于把占位符写回去。
                        placeholder = if (field.placeholder.isNullOrBlank()) null else {
                            { Text(field.placeholder) }
                        },
                        isError = field.required && values[field.name].isNullOrBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                    )
                    if (!field.help.isNullOrBlank()) {
                        Text(
                            text = field.help,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                        )
                    }
                }
                if (fields.isEmpty()) {
                    Text(
                        text = stringResource(R.string.tools_config_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Text(
                text = stringResource(R.string.action_save),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .clickable { onSave(values) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        },
        dismissButton = {
            Text(
                text = stringResource(R.string.action_cancel),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        },
    )
}

/**
 * 配置项的初始值。
 *
 * 服务端把敏感字段换成 `***`，那是个占位符而不是真实值：原样提交会把密钥写成三个星号，
 * 因此遇到它一律当作空。其余字段取已有的值，没有则用默认值。
 */
internal fun initialValue(field: ToolConfigFieldDto, current: kotlinx.serialization.json.JsonElement?): String {
    val text = when (val v = current) {
        null -> ""
        is kotlinx.serialization.json.JsonPrimitive -> v.content
        else -> v.toString()
    }
    if (text == "***") return ""
    if (text.isNotEmpty()) return text
    return (field.default as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
}