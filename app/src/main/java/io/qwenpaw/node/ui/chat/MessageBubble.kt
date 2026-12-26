package io.qwenpaw.node.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.os.SystemClock
import android.widget.Toast
import io.qwenpaw.node.R
import io.qwenpaw.node.data.stream.ChatAttachment
import io.qwenpaw.node.data.stream.ChatMessage
import io.qwenpaw.node.data.stream.Role
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.theme.CodeTextStyle
import io.qwenpaw.node.ui.theme.LocalChatFontScale
import io.qwenpaw.node.ui.theme.MessageMaxWidth
import io.qwenpaw.node.ui.theme.QwenIcons
import kotlinx.coroutines.delay
import kotlinx.serialization.json.jsonPrimitive

/**
 * 一个回合折叠起来的「N 步」：中间正文、思考与工具调用并成一组。
 *
 * 折叠态只有一行「处理完成 · N 步」，进行中自动展开、结束后自动收起，
 * 与官方 Console 的 `autoCollapseThinking` 行为一致。
 */
@Composable
fun StepsGroup(
    steps: List<ChatMessage>,
    modifier: Modifier = Modifier,
    /** 标题里的步数；结果档按整轮消息数计，过程档只计思考与工具。 */
    titleCount: Int = countSteps(steps),
    /** 全部展开档默认摊开，点标题仍可收起。 */
    defaultExpanded: Boolean = false,
    /** 工具卡片的展示方式：卡片视图只看输出，原始参数连输入一起给。 */
    toolDisplay: ToolDisplay = ToolDisplay.CARD,
    /** 是否按 Markdown / LaTeX 渲染组内的中间正文。 */
    renderMarkdown: Boolean = true,
    /** 组内 TEXT 的完整消息渲染；为空时退回无头像的紧凑正文行。 */
    renderText: (@Composable (ChatMessage) -> Unit)? = null,
    /** 服务端登记的工具调用，key 为 `tool_call_id`。缺项表示不可控制。 */
    toolCalls: Map<String, io.qwenpaw.node.data.model.ToolCallInfoDto> = emptyMap(),
    /** 实时输出，key 为 `tool_call_id`。 */
    toolLive: Map<String, String> = emptyMap(),
    onCancelTool: (String) -> Unit = {},
    onOffloadTool: (String) -> Unit = {},
    onExtendOffload: (String) -> Unit = {},
    onExtendKill: (String) -> Unit = {},
    /** 展开卡片时重取状态并订阅实时输出。 */
    onToolOpen: (String) -> Unit = {},
    /** 收起卡片时断开实时输出。 */
    onToolClose: () -> Unit = {},
    /** 倒计时归零后重取一次真实状态。 */
    onToolDeadline: () -> Unit = {},
    /** 工具读入图片的解码与预览；预览不联网时传 null。 */
    imageLoader: ChatImageLoader? = null,
    connection: io.qwenpaw.node.data.remote.Connection? = null,
    onImageClick: (String) -> Unit = {},
) {
    if (steps.isEmpty()) return
    // 用首条 id 记住手动展开状态：步骤追加进来时不会丢失用户的展开/收起选择。
    var override by remember(steps.first().id, defaultExpanded, toolDisplay) {
        mutableStateOf<Boolean?>(null)
    }
    val running = steps.any { step ->
        step.streaming || (step.tool != null && !step.tool.done)
    }
    val expanded = override ?: (running || defaultExpanded)
    StepColumn(
        steps = steps,
        stepCount = titleCount,
        running = running,
        expanded = expanded,
        onToggle = { override = !expanded },
        modifier = modifier,
        toolDisplay = toolDisplay,
        renderMarkdown = renderMarkdown,
        renderText = renderText,
        toolCalls = toolCalls,
        toolLive = toolLive,
        onCancelTool = onCancelTool,
        onOffloadTool = onOffloadTool,
        onExtendOffload = onExtendOffload,
        onExtendKill = onExtendKill,
        onToolOpen = onToolOpen,
        onToolClose = onToolClose,
        onToolDeadline = onToolDeadline,
        imageLoader = imageLoader,
        connection = connection,
        onImageClick = onImageClick,
    )
}

/** 步骤组的主体；抽出来让预览与聊天列表共用同一套标题与行。 */
@Composable
private fun StepColumn(
    steps: List<ChatMessage>,
    stepCount: Int,
    running: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier,
    toolDisplay: ToolDisplay,
    renderMarkdown: Boolean,
    renderText: (@Composable (ChatMessage) -> Unit)?,
    toolCalls: Map<String, io.qwenpaw.node.data.model.ToolCallInfoDto>,
    toolLive: Map<String, String>,
    onCancelTool: (String) -> Unit,
    onOffloadTool: (String) -> Unit,
    onExtendOffload: (String) -> Unit,
    onExtendKill: (String) -> Unit,
    onToolOpen: (String) -> Unit,
    onToolClose: () -> Unit,
    onToolDeadline: () -> Unit,
    imageLoader: ChatImageLoader?,
    connection: io.qwenpaw.node.data.remote.Connection?,
    onImageClick: (String) -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        StepsHeader(
            steps = steps,
            stepCount = stepCount,
            running = running,
            expanded = expanded,
            onToggle = onToggle,
        )
        if (expanded) {
            steps.forEach { step ->
                StepRow(
                    step = step,
                    defaultOpen = false,
                    toolDisplay = toolDisplay,
                    renderMarkdown = renderMarkdown,
                    renderText = renderText,
                    toolCalls = toolCalls,
                    toolLive = toolLive,
                    onCancelTool = onCancelTool,
                    onOffloadTool = onOffloadTool,
                    onExtendOffload = onExtendOffload,
                    onExtendKill = onExtendKill,
                    onToolOpen = onToolOpen,
                    onToolClose = onToolClose,
                    onToolDeadline = onToolDeadline,
                    imageLoader = imageLoader,
                    connection = connection,
                    onImageClick = onImageClick,
                )
            }
        }
    }
}

/** 工具卡片的展示方式，对齐 Console 通用页的两档。 */
enum class ToolDisplay {
    /** 卡片视图：只看输出。 */
    CARD,

    /** 原始参数：输入与输出都给，默认展开。 */
    RAW,
}

/**
 * 过程里的单条内容。
 *
 * 组内展开、以及「全部展开」档下的独立步骤，都走这里，保证同一个步骤
 * 在两种位置下的样子一致。
 */
@Composable
internal fun StepRow(
    step: ChatMessage,
    defaultOpen: Boolean = false,
    toolDisplay: ToolDisplay = ToolDisplay.CARD,
    /** 是否按 Markdown / LaTeX 渲染中间正文。跟随智能体消息的渲染开关。 */
    renderMarkdown: Boolean = true,
    /** 组内 TEXT 的完整消息渲染；为空时退回紧凑正文行。 */
    renderText: (@Composable (ChatMessage) -> Unit)? = null,
    toolCalls: Map<String, io.qwenpaw.node.data.model.ToolCallInfoDto> = emptyMap(),
    toolLive: Map<String, String> = emptyMap(),
    onCancelTool: (String) -> Unit = {},
    onOffloadTool: (String) -> Unit = {},
    onExtendOffload: (String) -> Unit = {},
    onExtendKill: (String) -> Unit = {},
    onToolOpen: (String) -> Unit = {},
    onToolClose: () -> Unit = {},
    onToolDeadline: () -> Unit = {},
    imageLoader: ChatImageLoader? = null,
    connection: io.qwenpaw.node.data.remote.Connection? = null,
    onImageClick: (String) -> Unit = {},
) {
    when (step.kind) {
        ChatMessage.Kind.REASONING -> ProcessReasoningRow(step, defaultOpen)
        ChatMessage.Kind.TOOL -> ProcessToolRow(
            step = step,
            defaultOpen = defaultOpen,
            toolDisplay = toolDisplay,
            toolCalls = toolCalls,
            toolLive = toolLive,
            onCancelTool = onCancelTool,
            onOffloadTool = onOffloadTool,
            onExtendOffload = onExtendOffload,
            onExtendKill = onExtendKill,
            onToolOpen = onToolOpen,
            onToolClose = onToolClose,
            onToolDeadline = onToolDeadline,
            imageLoader = imageLoader,
            connection = connection,
            onImageClick = onImageClick,
        )
        // 中间正文折进组里也要能展开看到；有完整气泡时按 Single 的样式渲染，
        // 头像、操作行与聊天页保持一致。
        ChatMessage.Kind.TEXT -> if (renderText != null) {
            renderText(step)
        } else {
            FoldedTextRow(step, renderMarkdown)
        }
        else -> Unit
    }
}

/** 折叠态的一行摘要：状态点 + 「处理完成 · N 步」+ 最近一步在干什么。 */
@Composable
private fun StepsHeader(
    steps: List<ChatMessage>,
    stepCount: Int,
    running: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val reasoningLabel = stringResource(R.string.msg_reasoning)
    val latest = steps.lastOrNull()?.let { step ->
        step.tool?.let { tool ->
            tool.title?.takeIf { it.isNotBlank() }
                ?: io.qwenpaw.node.data.stream.shellToolTitle(tool.name, tool.arguments)
                ?: io.qwenpaw.node.data.stream.shellToolCommand(tool.name, tool.arguments)
                    ?.lineSequence()?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() }
                ?: tool.name.takeIf { it.isNotBlank() }
        }
            ?: when (step.kind) {
                ChatMessage.Kind.REASONING -> reasoningLabel
                ChatMessage.Kind.TEXT -> step.text.lineSequence()
                    .firstOrNull { it.isNotBlank() }?.trim()?.take(24)
                else -> null
            }
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 进行中用主色小点呼吸，结束后退成中性色，避免长列表里一堆高亮点。
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(
                    if (running) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline,
                ),
        )
        Spacer(Modifier.width(7.dp))
        // 措辞对齐官方：进行中 / 已完成 / N 步。
        val statusText = when {
            running -> stringResource(R.string.msg_steps_running)
            stepCount > 0 -> pluralStringResource(R.plurals.msg_steps_done_count, stepCount, stepCount)
            else -> stringResource(R.string.msg_steps_done)
        }
        Text(
            text = if (!expanded && latest != null) {
                stringResource(R.string.msg_steps_with_latest, statusText, latest)
            } else {
                statusText
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = if (expanded) QwenIcons.chevronUp else QwenIcons.chevronDown,
            contentDescription = if (expanded) {
                stringResource(R.string.msg_steps_collapse)
            } else {
                stringResource(R.string.msg_steps_expand)
            },
            modifier = Modifier.size(15.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 折进步骤组的中间正文：展开后按正文样式显示，不加气泡底色。 */
@Composable
private fun FoldedTextRow(step: ChatMessage, renderMarkdown: Boolean) {
    SelectionContainer {
        if (renderMarkdown) {
            MarkdownText(
                markdown = step.text,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                text = step.text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 过程里的思考片段。
 *
 * 不套卡片、不加边框，只用左侧一条细线区分层级，尽量不占视觉重量。
 */
@Composable
private fun ProcessReasoningRow(step: ChatMessage, defaultOpen: Boolean = false) {
    var open by remember(step.id) { mutableStateOf(defaultOpen) }
    val preview = step.text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().trim()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 13.dp)
            .border(
                width = 2.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(2.dp),
            )
            .clickable { open = !open }
            .padding(start = 9.dp, top = 1.dp, bottom = 1.dp, end = 4.dp),
    ) {
        Text(
            text = if (open) {
                stringResource(R.string.msg_reasoning_title)
            } else {
                stringResource(R.string.msg_reasoning_preview, preview)
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (open) {
            Spacer(Modifier.height(3.dp))
            SelectionContainer {
                Text(
                    text = step.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * 过程里的工具调用。
 *
 * 折叠态压缩成一行，展开才给参数与输出。整体用低饱和底色、无描边，
 * 让它在长对话里「退到背景」而不是每条都抢眼。
 */
@Composable
private fun ProcessToolRow(
    step: ChatMessage,
    defaultOpen: Boolean = false,
    toolDisplay: ToolDisplay = ToolDisplay.CARD,
    toolCalls: Map<String, io.qwenpaw.node.data.model.ToolCallInfoDto> = emptyMap(),
    toolLive: Map<String, String> = emptyMap(),
    onCancelTool: (String) -> Unit = {},
    onOffloadTool: (String) -> Unit = {},
    onExtendOffload: (String) -> Unit = {},
    onExtendKill: (String) -> Unit = {},
    onToolOpen: (String) -> Unit = {},
    onToolClose: () -> Unit = {},
    onToolDeadline: () -> Unit = {},
    imageLoader: ChatImageLoader? = null,
    connection: io.qwenpaw.node.data.remote.Connection? = null,
    onImageClick: (String) -> Unit = {},
) {
    val tool = step.tool ?: return
    val chatScaleForCode = LocalChatFontScale.current
    val toolCodeStyle = CodeTextStyle.copy(
        fontSize = 13.sp * chatScaleForCode,
        lineHeight = 19.sp * chatScaleForCode,
    )
    val fallbackToolLabel = stringResource(R.string.msg_tool_fallback)
    val toolLabel = tool.title?.takeIf { it.isNotBlank() }
        ?: io.qwenpaw.node.data.stream.shellToolTitle(tool.name, tool.arguments)
        ?: io.qwenpaw.node.data.stream.shellToolCommand(tool.name, tool.arguments)
            ?.lineSequence()?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() }
        ?: tool.name.ifBlank { fallbackToolLabel }
    var open by remember(step.id, toolDisplay) {
        mutableStateOf(defaultOpen || toolDisplay == ToolDisplay.RAW)
    }
    // 用户手动收/展开过就按他的选择来，不再自动动。
    var userToggled by remember(step.id) { mutableStateOf(false) }
    val argHint = tool.arguments.replace('\n', ' ').trim()
    // 只有服务端登记过这一条时才给操作区：否则点了必然 404。
    val info = toolCalls[tool.callId]
    // 只有服务端登记过、且尚未结束时才可控制：结束的条目会被服务端清出缓存，点了必然 404。
    val controllableNow = if (tool.done) null else info
    var pendingCancel by remember(step.id) { mutableStateOf(false) }
    // 倒计时从「取回那一刻」起算，快照本身不会随请求自动刷新。
    val fetchedAt = remember(info) { SystemClock.elapsedRealtime() }
    val live = toolLive[tool.callId]
    val rawOutput = live ?: tool.output
    val output = if (toolDisplay == ToolDisplay.CARD && live == null) {
        toolOutputForCards(rawOutput)
    } else {
        rawOutput
    }

    // 运行超过 7.5 秒仍未结束就主动展开，与官方网页的行为一致。
    // 只动还没被用户手动切换过的卡片：用户刚收起来又被自动弹开会很烦。
    LaunchedEffect(tool.done, step.id) {
        if (tool.done || userToggled || open) return@LaunchedEffect
        val startedAt = SystemClock.elapsedRealtime()
        while (!autoExpandDue(SystemClock.elapsedRealtime() - startedAt)) {
            delay(250)
        }
        if (!userToggled && !open) {
            open = true
            onToolOpen(tool.callId)
        }
    }

    // 归零后重取一次真实状态；只在还有操作区时做，避免结束后反复打请求。
    LaunchedEffect(controllableNow) {
        val active = controllableNow ?: return@LaunchedEffect
        val wait = shorterRemaining(active.offloadRemaining, active.killRemaining)
        if (wait == null || wait <= 0.0) return@LaunchedEffect
        while (true) {
            val elapsed = SystemClock.elapsedRealtime() - fetchedAt
            if (remainingSeconds(shorterRemaining(active.offloadRemaining, active.killRemaining), elapsed) == 0.0) {
                onToolDeadline()
                break
            }
            delay(500)
        }
    }

    // 每秒重算一次倒计时：只有这一行小字会重组，不牵动参数与输出。
    var tick by remember(info) { mutableStateOf(0) }
    LaunchedEffect(info) {
        if (info == null) return@LaunchedEffect
        while (true) {
            delay(1000)
            tick++
        }
    }
    val autoOffload = LocalAutoOffload.current
    val deadline = remember(info, tick, autoOffload) {
        info?.let {
            toolDeadlineLabel(
                it.offloadRemaining,
                it.killRemaining,
                SystemClock.elapsedRealtime() - fetchedAt,
                autoOffload = autoOffload,
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .clickable {
                open = !open
                userToggled = true
                if (open) onToolOpen(tool.callId) else onToolClose()
            }
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = QwenIcons.wrench,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                // 运行中的工具用主色，结束后同样退成中性色。
                tint = if (tool.done) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = toolLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            toolStateBadge(tool, info)?.let { badge ->
                Spacer(Modifier.width(6.dp))
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            Spacer(Modifier.weight(1f))
            // 原始参数档在折叠时露出一小段参数，扫一眼就知道在操作什么。
            if (!open && toolDisplay == ToolDisplay.RAW && argHint.isNotBlank()) {
                Text(
                    text = argHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(0.8f),
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = if (open) QwenIcons.chevronUp else QwenIcons.chevronDown,
                contentDescription = if (open) {
                    stringResource(R.string.msg_tool_collapse)
                } else {
                    stringResource(R.string.msg_tool_expand)
                },
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // 读入的图片在折叠时也要露出缩略图：用户要确认的正是「模型看到了什么」，
        // 藏进展开区等于没给。点击打开聊天页共用的大图预览。
        ToolImageStrip(
            images = tool.images,
            imageLoader = imageLoader,
            connection = connection,
            onImageClick = onImageClick,
        )
        if (open) {
            if (toolDisplay == ToolDisplay.RAW && tool.arguments.isNotBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(stringResource(R.string.msg_tool_params), style = MaterialTheme.typography.labelSmall)
                SelectionContainer { Text(tool.arguments, style = toolCodeStyle) }
            }
            if (!output.isNullOrBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = if (live != null) {
                        stringResource(R.string.msg_tool_output_live)
                    } else {
                        stringResource(R.string.msg_tool_output)
                    },
                    style = MaterialTheme.typography.labelSmall,
                )
                SelectionContainer {
                    Text(text = output.take(MAX_TOOL_OUTPUT_CHARS), style = toolCodeStyle)
                }
                if (output.length > MAX_TOOL_OUTPUT_CHARS) {
                    Text(
                        text = stringResource(R.string.msg_tool_output_truncated),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (controllableNow != null) {
                Spacer(Modifier.height(6.dp))
                ToolControlRow(
                    info = controllableNow,
                    onCancel = { pendingCancel = true },
                    onOffload = { onOffloadTool(tool.callId) },
                    onExtendOffload = { onExtendOffload(tool.callId) },
                    onExtendKill = { onExtendKill(tool.callId) },
                )
                deadline?.let {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
                    )
                }
            }
        }
    }

    if (pendingCancel) {
        io.qwenpaw.node.ui.common.DestructiveActionDialog(
            title = stringResource(R.string.msg_cancel_tool_title),
            message = stringResource(R.string.msg_cancel_tool_message, toolLabel),
            impacts = listOf(stringResource(R.string.msg_cancel_tool_impact)),
            confirmLabel = stringResource(R.string.msg_cancel_tool_title),
            undoable = false,
            onConfirm = {
                onCancelTool(tool.callId)
                pendingCancel = false
            },
            onDismiss = { pendingCancel = false },
        )
    }
}

/** 状态徽标：运行中 / 已转后台 / 已完成 / 已取消。 */
private fun toolStateBadge(
    tool: io.qwenpaw.node.data.stream.ToolCard,
    info: io.qwenpaw.node.data.model.ToolCallInfoDto?,
): String? = when {
    info?.endState == "interrupted" || info?.forceCancelled == true -> Texts.get(R.string.msg_tool_state_cancelled)
    info?.status == "offloaded" -> Texts.get(R.string.msg_tool_state_offloaded)
    tool.done -> Texts.get(R.string.msg_tool_state_done)
    else -> Texts.get(R.string.msg_tool_state_running)
}

/** 展开后的操作行：取消执行 / 转入后台 / 推迟转后台 / 延长执行超时。 */
@Composable
private fun ToolControlRow(
    info: io.qwenpaw.node.data.model.ToolCallInfoDto,
    onCancel: () -> Unit,
    onOffload: () -> Unit,
    onExtendOffload: () -> Unit,
    onExtendKill: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 两个延长按钮只在与字段对应时限存在时才有意义：没有时限就无从延长。
        ToolAction(stringResource(R.string.msg_cancel_tool_title), onCancel)
        if (info.status == "running") {
            ToolAction(stringResource(R.string.msg_tool_action_offload), onOffload)
            if (info.offloadRemaining != null) {
                ToolAction(stringResource(R.string.msg_tool_action_postpone), onExtendOffload)
            }
        }
        if (info.killRemaining != null || info.status == "offloaded") {
            ToolAction(stringResource(R.string.msg_tool_action_extend), onExtendKill)
        }
    }
}

@Composable
private fun ToolAction(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 3.dp),
    )
}

/** 单条消息气泡。 */
@Composable
fun MessageBubble(
    message: ChatMessage,
    modifier: Modifier = Modifier,
    imageLoader: ChatImageLoader? = null,
    connection: io.qwenpaw.node.data.remote.Connection? = null,
    onImageClick: (String) -> Unit = {},
    /** 点击非图片附件卡片：打开附件预览子页。 */
    onAttachmentClick: (ChatAttachment) -> Unit = {},
    /** 重试入口。为 null 时不渲染「重试」按钮，供只读页面复用。 */
    onRetry: ((ChatMessage) -> Unit)? = null,
    /** 消息外观参数：头像、显示名、时间与统计开关。 */
    appearance: MessageAppearance = MessageAppearance(),
    /** 是否按 Markdown / LaTeX 渲染正文。关闭后按原文显示。 */
    renderMarkdown: Boolean = true,
    /** 点「选择文本」对话框里选「显示」时，把这条消息的原始 Markdown 交给上层打开原文页。 */
    onOpenSource: (String) -> Unit = {},
    /** 从此轮创建分支会话；仅对已完成且带 turnId 的助手消息显示。 */
    onFork: ((ChatMessage) -> Unit)? = null,
) {
    when (message.kind) {
        // 正常路径下这几种已在 ChatTimeline 里并成 StepsGroup；
        // 这里兜住单独出现的情况（如「全部展开」档），默认把内容摊开。
        ChatMessage.Kind.REASONING,
        ChatMessage.Kind.TOOL,
        -> Box(modifier) {
            StepRow(message, defaultOpen = true, toolDisplay = appearance.toolDisplay, renderMarkdown = renderMarkdown)
        }

        ChatMessage.Kind.IMAGE -> ImageBubble(
            message = message,
            modifier = modifier,
            imageLoader = imageLoader,
            connection = connection,
            onImageClick = onImageClick,
            appearance = appearance,
        )

        ChatMessage.Kind.TEXT -> TextBubble(
            message = message,
            modifier = modifier,
            onRetry = onRetry,
            appearance = appearance,
            renderMarkdown = renderMarkdown,
            onOpenSource = onOpenSource,
            onFork = onFork,
            imageLoader = imageLoader,
            connection = connection,
            onImageClick = onImageClick,
            onAttachmentClick = onAttachmentClick,
        )
    }
}

/**
 * 消息下方操作行的呈现方式。
 *
 * 默认文字：三项操作里有两项（复制、复制为 Markdown）只有文字才说得清，
 * 换成图标后「复制」与「复制为 Markdown」的图形几乎无法区分。
 */
enum class ActionStyle {
    TEXT,
    ICON,
}

/**
 * 消息外观参数。
 *
 * 头像与显示名来自设置，统计开关也在这里；打包成一个对象是为了让
 * `ChatScreen` 只多一个参数，而不是每加一项就要改三处签名。
 */
data class MessageAppearance(
    /** 头像存储。为 null 时只显示首字回落，用于预览或测试。 */
    val avatarStore: io.qwenpaw.node.avatar.AvatarStore? = null,
    /** 头像文件版本，变化时重新读取图片。 */
    val avatarVersion: Long = 0L,
    /** 用户侧显示名。默认「我」。 */
    val userName: String = Texts.get(R.string.user_default_name),
    /** 智能体显示名。来自实例选择的智能体，消息自带 `original_name` 时优先用后者。 */
    val agentName: String = Texts.get(R.string.main_agent_default_name),
    /** 是否在回复末尾显示用量。 */
    val showStats: Boolean = false,
    /**
     * 服务端头像的本地缓存文件，只作用于用户侧。
     *
     * 服务端的 `avatar_owner()` 固定 `"console"`，没有按智能体区分的头像端点，
     * 因此智能体侧恒为 null。
     */
    val serverUserAvatar: java.io.File? = null,
    /** 服务端头像开关。关掉后回落到本机头像或首字。 */
    val useServerAvatar: Boolean = false,
    /** 底部操作行用文字还是图标。 */
    val actionStyle: ActionStyle = ActionStyle.ICON,
    /** 当前智能体的独立头像；为空时 ChatAvatar 会回落到资料页默认头像。 */
    val agentAvatarFile: java.io.File? = null,
    /** 工具卡片的展示方式。 */
    val toolDisplay: ToolDisplay = ToolDisplay.CARD,
)

/** 图片气泡：用户图靠右、助手图靠左，点击可全屏查看。 */
@Composable
private fun ImageBubble(
    message: ChatMessage,
    modifier: Modifier,
    imageLoader: ChatImageLoader?,
    connection: io.qwenpaw.node.data.remote.Connection?,
    onImageClick: (String) -> Unit,
    appearance: MessageAppearance,
) {
    val isUser = message.role == Role.USER
    val url = message.imageUrl.orEmpty()
    MessageFrame(
        message = message,
        modifier = modifier,
        appearance = appearance,
        isUser = isUser,
        // 图片没有可复制文本，不显示复制按钮。
        copyable = false,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = MessageMaxWidth)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .padding(3.dp),
        ) {
            RemoteImage(
                loader = imageLoader,
                conn = connection,
                url = url,
                onClick = { onImageClick(url) },
            )
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun TextBubble(
    message: ChatMessage,
    modifier: Modifier,
    onRetry: ((ChatMessage) -> Unit)?,
    appearance: MessageAppearance,
    renderMarkdown: Boolean = true,
    onOpenSource: (String) -> Unit = {},
    onFork: ((ChatMessage) -> Unit)? = null,
    imageLoader: ChatImageLoader? = null,
    connection: io.qwenpaw.node.data.remote.Connection? = null,
    onImageClick: (String) -> Unit = {},
    onAttachmentClick: (ChatAttachment) -> Unit = {},
) {
    val isUser = message.role == Role.USER
    val container = when {
        message.hasError -> MaterialTheme.colorScheme.errorContainer
        isUser -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surface
    }
    val contentColor = when {
        message.hasError -> MaterialTheme.colorScheme.onErrorContainer
        isUser -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    // 用户发的长消息默认折起来，避免一条长日志把整屏占满；
    // 助手回复不折叠——那是想看的内容，且 Markdown 折叠会破坏排版。
    val collapsible = isUser && isLongUserMessage(message.text)
    var expanded by remember(message.id) { mutableStateOf(false) }
    // 长按弹菜单，不直接复制；选文本是按需开启的第二态。
    // 两者不能同时生效：`SelectionContainer` 也要用长按手势，叠在一起就互相抢。
    var menuOpen by remember(message.id) { mutableStateOf(false) }
    var selectionMode by remember(message.id) { mutableStateOf(false) }
    // 「选择文本」前先问是否改看原文。三个答案：
    // 显示 → 交给上层打开原文页；不显示 → 进原有的选择态；取消 → 什么都不做。
    var askSource by remember(message.id) { mutableStateOf(false) }
    var askFork by remember(message.id) { mutableStateOf(false) }
    val canFork = canForkFromMessage(message, isUser, onFork != null)
    val shownText = if (collapsible && !expanded) {
        collapsedUserPreview(message.text)
    } else {
        message.text
    }

    fun copy(text: String) {
        if (text.isBlank()) return
        clipboard.setText(AnnotatedString(text))
    }

    if (askSource) {
        io.qwenpaw.node.ui.common.ChoiceDialog(
            title = stringResource(R.string.msg_source_dialog_title),
            message = stringResource(R.string.msg_source_dialog_body),
            choices = listOf(
                stringResource(R.string.msg_source_show),
                stringResource(R.string.msg_source_hide),
            ),
            dismissLabel = stringResource(R.string.action_cancel),
            onPick = { index ->
                askSource = false
                if (index == 0) {
                    onOpenSource(message.text)
                } else {
                    selectionMode = true
                    Toast.makeText(
                        context,
                        context.getString(R.string.msg_selection_entered),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
            onDismiss = { askSource = false },
        )
    }

    if (askFork) {
        io.qwenpaw.node.ui.common.ChoiceDialog(
            title = stringResource(R.string.chatmsg_fork_dialog_title),
            message = stringResource(R.string.chatmsg_fork_dialog_body),
            choices = listOf(stringResource(R.string.chatmsg_fork_confirm)),
            dismissLabel = stringResource(R.string.action_cancel),
            onPick = {
                askFork = false
                onFork?.invoke(message)
            },
            onDismiss = { askFork = false },
        )
    }

    MessageFrame(
        message = message,
        modifier = modifier,
        appearance = appearance,
        isUser = isUser,
        // 流式期间内容还在变，露出复制按钮会每帧抖动，也会复制到半句话。
        copyable = !message.streaming && message.text.isNotBlank(),
        onCopy = { copy(MarkdownPlainText.strip(message.text)) },
        onCopyMarkdown = { copy(message.text) },
        selectionMode = selectionMode,
        onToggleSelection = {
            selectionMode = !selectionMode
            menuOpen = false
        },
        onRequestSelect = {
            menuOpen = false
            askSource = true
        },
        canFork = canFork,
        onRequestFork = { askFork = true },
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = MessageMaxWidth)
                .clip(
                    RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = if (isUser) 14.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 14.dp,
                    ),
                )
                .background(container)
                .then(
                    if (isUser) Modifier
                    else Modifier.border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(
                            topStart = 14.dp,
                            topEnd = 14.dp,
                            bottomStart = 4.dp,
                            bottomEnd = 14.dp,
                        ),
                    ),
                )
                // 选择态下不挂点击手势，把手势让给 SelectionContainer。
                .then(
                    if (selectionMode || message.streaming) {
                        Modifier
                    } else {
                        Modifier.combinedClickable(
                            onLongClick = { menuOpen = true },
                            onClick = {},
                        )
                    },
                )
                .padding(horizontal = 13.dp, vertical = 10.dp),
        ) {
            Column {
                if (message.hasError) {
                    // 错误文案是纯文本，不经过 Markdown 解析，避免异常内容被当作标记吞掉。
                    // 与 Web 控制台一致：有 code 时以 code 作标题，message 非空才显示说明行。
                    val code = message.errorCode?.trim().orEmpty()
                    val detail = message.error?.trim().orEmpty()
                    val title = when {
                        code.isNotEmpty() -> code
                        detail.isEmpty() -> stringResource(R.string.chat_error_stopped)
                        else -> null
                    }
                    if (title != null) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = contentColor,
                        )
                    }
                    if (detail.isNotEmpty() && detail != title) {
                        if (title != null) Spacer(Modifier.height(4.dp))
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = contentColor,
                        )
                    }
                } else {
                    val body: @Composable () -> Unit = {
                        // 关掉渲染时按原文显示：LaTeX 与 Markdown 标记原样露出，
                        // 适合只需要一侧排版、另一侧看原始输入的场景。
                        if (!renderMarkdown) {
                            Text(
                                text = if (message.streaming && message.text.isEmpty()) {
                                    "…"
                                } else {
                                    shownText
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = contentColor,
                            )
                        } else {
                            MarkdownText(
                                markdown = if (message.streaming && message.text.isEmpty()) {
                                    "…"
                                } else {
                                    shownText
                                },
                                color = contentColor,
                                streaming = message.streaming,
                                messageId = message.originalId ?: message.id,
                            )
                        }
                    }
                    if (message.text.isNotBlank() || message.streaming || message.attachments.isEmpty()) {
                        if (selectionMode) {
                            SelectionContainer { body() }
                        } else {
                            body()
                        }
                    }
                    if (message.attachments.isNotEmpty()) {
                        if (message.text.isNotBlank() || message.streaming) {
                            Spacer(Modifier.height(6.dp))
                        }
                        UserMessageAttachments(
                            attachments = message.attachments,
                            imageLoader = imageLoader,
                            connection = connection,
                            onImageClick = onImageClick,
                            onAttachmentClick = onAttachmentClick,
                        )
                    }
                }
                if (message.offlinePending) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.chat_offline_waiting),
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.8f),
                    )
                }
                if (message.steerStatus != null) {
                    Spacer(Modifier.height(4.dp))
                    val labelRes = when (message.steerStatus) {
                        "submitting" -> R.string.chatmsg_steer_submitting
                        "accepted" -> R.string.chatmsg_steer_accepted
                        "applied" -> R.string.chatmsg_steer_applied
                        "failed" -> R.string.chatmsg_steer_failed
                        else -> R.string.chatmsg_steer_unknown
                    }
                    val reason = message.steerReason?.trim()?.takeIf { it.isNotBlank() }
                    val label = if (message.steerStatus == "failed" && reason != null) {
                        val reasonText = if (reason == "cancelled") {
                            stringResource(R.string.chatmsg_steer_stopped)
                        } else {
                            reason
                        }
                        stringResource(R.string.chatmsg_steer_failed_reason, reasonText)
                    } else {
                        stringResource(labelRes)
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.8f),
                    )
                }
                // 长消息折叠时的展开/收起入口。
                if (collapsible && !message.hasError) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (expanded) {
                            stringResource(R.string.msg_tool_collapse)
                        } else {
                            stringResource(R.string.msg_expand_full)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.75f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { expanded = !expanded }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                // 发送失败的提示只做「重试」入口，不做自动补发。
                if (message.hasError && message.retryText != null && onRetry != null) {
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        onClick = { onRetry?.invoke(message) },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    ) {
                        Text(stringResource(R.string.action_retry), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if (menuOpen) {
                io.qwenpaw.node.ui.design.QwenActionSheet(
                    title = stringResource(R.string.msg_actions_title),
                    actions = listOfNotNull(
                        io.qwenpaw.node.ui.design.QwenSheetAction(
                            label = stringResource(R.string.action_copy),
                            icon = MenuIcons.of(MenuAction.COPY),
                            onClick = {
                                copy(MarkdownPlainText.strip(message.text))
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.msg_copied),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                        ),
                        io.qwenpaw.node.ui.design.QwenSheetAction(
                            label = stringResource(R.string.msg_action_copy_markdown),
                            icon = MenuIcons.of(MenuAction.COPY_MARKDOWN),
                            onClick = {
                                copy(message.text)
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.msg_copied_markdown),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                        ),
                        io.qwenpaw.node.ui.design.QwenSheetAction(
                            label = stringResource(R.string.msg_action_select_text),
                            icon = MenuIcons.of(MenuAction.SELECT_TEXT),
                            onClick = { askSource = true },
                        ),
                    ),
                    onDismiss = { menuOpen = false },
                )
            }
        }
    }
}

/**
 * 消息的三段式外框：头部（昵称 + 时间）、气泡、底部操作行。
 *
 * 左右由 [isUser] 决定：用户消息整体靠右、头像在最右侧；智能体消息靠左、头像在最左侧。
 * 抽成公用组件是因为文字气泡与图片气泡都要这套结构，两份实现迟早会走偏。
 */
@Composable
private fun MessageFrame(
    message: ChatMessage,
    modifier: Modifier,
    appearance: MessageAppearance,
    isUser: Boolean,
    copyable: Boolean,
    onCopy: () -> Unit = {},
    onCopyMarkdown: () -> Unit = {},
    /** 是否处于「选文本」态。为真时底部操作行换成「完成选择」。 */
    selectionMode: Boolean = false,
    onToggleSelection: () -> Unit = {},
    /**
     * 请求进入选择态前的询问。
     *
     * 触摸选中的只是屏幕上渲染出来的文字：公式被排版成二维结构、图片与表格也各有排版，
     * 拖动选到的字符与原文未必一一对应。因此先问一次「要不要看原文」，
     * 由调用方弹对话框决定，气泡本身不持有这份状态。
     */
    onRequestSelect: () -> Unit = onToggleSelection,
    canFork: Boolean = false,
    onRequestFork: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    // 智能体侧优先用它自带的发送者名，缺失时退回配置里的智能体名。
    val displayName = if (isUser) {
        appearance.userName
    } else {
        message.senderName?.takeIf { it.isNotBlank() } ?: appearance.agentName
    }
    // 智能体侧用完成时间，用户侧用创建时间。流式期间不显示时间：
    // 那时 `finishedAt` 还没到，显示创建时间会让人以为回复已经结束。
    val stamp = if (isUser) {
        io.qwenpaw.node.ui.TimeLabels.fullStamp(message.timestamp)
    } else {
        io.qwenpaw.node.ui.TimeLabels.fullStamp(message.finishedAt ?: message.timestamp)
    }
    val showHeader = !message.streaming && stamp != null
    val avatarKind = if (isUser) {
        io.qwenpaw.node.avatar.AvatarStore.KIND_USER
    } else {
        io.qwenpaw.node.avatar.AvatarStore.KIND_AGENT
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // 头部行：头像 + 昵称 + 时刻。
        //
        // 头像此前与**内容**同处一行，内容列必须让出「8dp + 头像宽」的横向空间，
        // 于是用户气泡右侧、智能体气泡左侧各留一条空白，两端都不齐。
        // 头像挪进头部行之后，内容与操作行都能用满整宽。
        // 流式期间头部只留头像：那时还没有完成时间，显示创建时间会让人以为回复已结束。
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!isUser) {
                ChatAvatar(
                    store = appearance.avatarStore,
                    kind = avatarKind,
                    name = displayName,
                    version = appearance.avatarVersion,
                    localOverride = appearance.agentAvatarFile,
                )
                Spacer(Modifier.width(8.dp))
            }
            if (showHeader) {
                // 两行：昵称在上、完整时刻在下。合成一行时两者会互相挤，
                // 昵称长一点就只剩时间，或者时间被截掉；分开后各自完整。
                Column(horizontalAlignment = if (isUser) Alignment.End else Alignment.Start) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stamp!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
                        maxLines = 1,
                    )
                }
            }
            if (isUser) {
                Spacer(Modifier.width(8.dp))
                ChatAvatar(
                    store = appearance.avatarStore,
                    kind = avatarKind,
                    name = displayName,
                    version = appearance.avatarVersion,
                    serverImage = appearance.serverUserAvatar,
                    useServerAvatar = appearance.useServerAvatar,
                )
            }
        }
        Spacer(Modifier.height(4.dp))

        // 内容与操作行独立成一层，宽度不再被头像占去。
        // 气泡仍按自身内容占位（`widthIn(max = MessageMaxWidth)`），
        // 只在内容很长时才会铺满，短消息各自贴向自己的那一侧。
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
        ) {
            content()
            // 底部操作行：只在消息收尾后出现，流式期间留空。
            // 选择态下换成「完成选择」——那是退出该态的唯一入口，
            // 不加的话用户选出选区后没有明显办法回到普通态。
            if (selectionMode) {
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
                ) {
                    MessageAction(
                        stringResource(R.string.msg_action_done_selecting),
                        MenuAction.DONE_SELECTING,
                        appearance.actionStyle,
                        onToggleSelection,
                    )
                }
            } else if (copyable || canFork) {
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
                ) {
                    if (copyable) {
                        MessageAction(
                            stringResource(R.string.action_copy),
                            MenuAction.COPY,
                            appearance.actionStyle,
                        ) {
                            onCopy()
                            Toast.makeText(
                                context,
                                context.getString(R.string.msg_copied),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                        MessageAction(
                            stringResource(R.string.msg_action_copy_markdown),
                            MenuAction.COPY_MARKDOWN,
                            appearance.actionStyle,
                        ) {
                            onCopyMarkdown()
                            Toast.makeText(
                                context,
                                context.getString(R.string.msg_copied_markdown),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                        // 与长按菜单里的「选择文本」是同一个入口，两处都要先询问一次。
                        // 进入选择态后这条消息下方的按钮会换成「完成选择」，
                        // 用户未必知道往哪找，所以进态的就近提示由调用方在确认之后给出。
                        MessageAction(
                            stringResource(R.string.msg_action_select_text),
                            MenuAction.SELECT_TEXT,
                            appearance.actionStyle,
                        ) {
                            onRequestSelect()
                        }
                    }
                    if (canFork) {
                        MessageAction(
                            stringResource(R.string.chatmsg_action_fork),
                            MenuAction.FORK,
                            appearance.actionStyle,
                        ) {
                            onRequestFork()
                        }
                    }
                }
            }
            // 本轮用量只挂在该轮收尾消息上，且受设置开关控制。
            if (appearance.showStats && message.turnEnd) {
                message.stats?.let { stats ->
                    Spacer(Modifier.height(4.dp))
                    MessageStatsLine(stats)
                }
            }
        }
    }
}

/**
 * 气泡下方的操作项。
 *
 * 文字档用 labelSmall 压小字号，避免操作行比正文更抢眼；
 * 图标档只画图标，`contentDescription` 仍取同一段文字——
 * 无障碍朗读与自动化测试都靠它，不能因为换成图标就把文字丢掉。
 */
@Composable
private fun MessageAction(
    text: String,
    action: MenuAction,
    style: ActionStyle,
    onClick: () -> Unit,
) {
    val modifier = Modifier
        .clip(RoundedCornerShape(8.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
        .clickable(onClick = onClick)
    if (style == ActionStyle.ICON) {
        Icon(
            imageVector = MenuIcons.of(action) ?: QwenIcons.moreVertical,
            contentDescription = text,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier
                .padding(horizontal = 9.dp, vertical = 7.dp)
                .size(18.dp),
        )
    } else {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

/**
 * 单轮用量。
 *
 * 只显示普通读者能理解的三个量：输入、输出、模型。缓存命中率与技术 id
 * 属于诊断信息，需要时去设置里的用量页看，不塞进聊天气泡。
 */
@Composable
private fun MessageStatsLine(stats: io.qwenpaw.node.data.stream.TurnStats) {
    val model = stats.model?.takeIf { it.isNotBlank() }
    val usage = if (model == null) {
        stringResource(R.string.msg_stats_usage, stats.promptTokens, stats.completionTokens)
    } else {
        stringResource(
            R.string.msg_stats_usage_model,
            stats.promptTokens,
            stats.completionTokens,
            model,
        )
    }
    Text(
        text = usage + " tokens",
        style = MaterialTheme.typography.labelSmall,
        color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
    )
}

/** 大输出截断阈值，避免超长工具输出拖慢渲染。 */
private const val MAX_TOOL_OUTPUT_CHARS = 4000

/**
 * 卡片视图的输出：工具结果若是 `[{ "type": "text", "text": ... }]`，
 * 只取其中的正文，和 Console 的卡片视图一致；解析不了就原样显示。
 */
internal fun toolOutputForCards(raw: String?): String? {
    if (raw.isNullOrBlank()) return raw
    val array = runCatching {
        kotlinx.serialization.json.Json.parseToJsonElement(raw)
    }.getOrNull() as? kotlinx.serialization.json.JsonArray ?: return raw
    val texts = array.mapNotNull { element ->
        (element as? kotlinx.serialization.json.JsonObject)
            ?.get("text")
            ?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
    }
    return if (texts.isEmpty()) raw else texts.joinToString("\n\n")
}

/** 分支入口只看「已完成的助手消息是否带回合标识」，不依赖统计落在哪条消息上。 */
internal fun canForkFromMessage(
    message: ChatMessage,
    isUser: Boolean,
    hasForkAction: Boolean,
): Boolean = !isUser && hasForkAction && !message.streaming && !message.turnId.isNullOrBlank()
