package io.qwenpaw.node.ui.chat

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Canvas
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.theme.QwenIcons

/** 聊天页顶栏：标题、状态行、上下文胶囊、更多菜单。 */
@Composable
fun ChatTopBar(
    title: String,
    running: Boolean,
    contextUsage: Double,
    pinned: Boolean = false,
    groups: List<io.qwenpaw.node.data.model.ChatGroupDto> = emptyList(),
    /**
     * 与服务端的链路状态。
     *
     * 与 [running] 是两件不同的事：断网时 [running] 同样是 false，
     * 所以「已就绪」这种说法会和真实的连通性矛盾。
     */
    link: LinkState = LinkState.UNKNOWN,
    /** 当前实际绑定的地址，用于说清「连的是哪里」。 */
    boundUrl: String = "",
    /** 该地址的显示名：有别名用别名，否则与 [boundUrl] 相同。 */
    boundLabel: String = "",
    /** 实例显示名。为空时状态行末尾仍写 QwenPaw。 */
    serverName: String = "",
    /** 返回主页面：聊天页是主页面，这里的按钮改成打开对话列表。 */
    onBack: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onTogglePin: () -> Unit = {},
    onArchive: () -> Unit = {},
    onExport: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onOpenChatFontPreview: (() -> Unit)? = null,
    onOpenMessageDisplay: (() -> Unit)? = null,
    onContextClick: () -> Unit = {},
    onSetGroup: (String?) -> Unit = {},
    /** 打开「移动到分组」对话框。 */
    onOpenGroupDialog: () -> Unit = {},
    /**
     * 只读模式：顶栏仍按聊天页排布，但标题不可点改名，
     * 「更多」里只保留「刷新对话」，改写类入口全部隐藏。
     */
    readOnly: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            // targetSdk 35 起系统强制边到边，系统栏浮在内容之上。Scaffold 只在
            // 顶栏槽位为空时才把状态栏留白算进内容区；这里顶栏是自定义的，
            // 必须自己让开状态栏，否则标题会被通知栏压住。
            // 放在 background 之后：底色仍铺满状态栏区域，只有内容下移。
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = QwenIcons.arrowLeft,
                    contentDescription = stringResource(R.string.action_back),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
            ) {
                Text(
                    text = title.ifBlank { stringResource(R.string.chattop_new_chat) },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (readOnly) Modifier else Modifier.clickable(onClick = onRename),
                )
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // 四种状态互斥，优先级：正在生成 > 连接中断 > 正在连接 > 已连接。
                        // 少一档就会把 UNKNOWN 落进「已连接」，而那正是「关掉网络仍显示
                        // 已连接」的来源：没有请求失败，状态就一直停在上一轮的 ONLINE。
                        val offline = !running && link == LinkState.OFFLINE
                        val dotColor = when {
                            running -> Color(0xFFFAAD14)
                            offline -> MaterialTheme.colorScheme.error
                            link == LinkState.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> MaterialTheme.colorScheme.secondary
                        }
                        val label = when {
                            running -> stringResource(R.string.chattop_generating)
                            offline -> stringResource(R.string.chattop_link_offline)
                            link == LinkState.UNKNOWN -> stringResource(R.string.chattop_link_connecting)
                            else -> stringResource(R.string.chattop_connected)
                        }
                        Row(
                            // 「已通过 192.168.1.10:8088 连接至 QwenPaw」比原来的「已连接」
                            // 长得多，给它限一行并允许省略，否则会把右侧的上下文胶囊挤出去。
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .then(
                                    // 只有断线时这一行可点：此时点击就是「立刻重连」，
                                    // 比让用户自己去菜单里找刷新更直接。
                                    if (offline) {
                                        Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(onClick = onRefresh)
                                            .padding(horizontal = 2.dp)
                                    } else {
                                        Modifier
                                    },
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(dotColor),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (offline) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                    if (contextUsage > 0) {
                        ContextPill(ratio = contextUsage, onClick = onContextClick)
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable { menu = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = QwenIcons.moreVertical,
                    contentDescription = stringResource(R.string.chattop_more),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
                if (menu) {
                    io.qwenpaw.node.ui.design.QwenActionSheet(
                        title = title.ifBlank { stringResource(R.string.chattop_new_chat) },
                        actions = buildList {
                            add(
                                io.qwenpaw.node.ui.design.QwenSheetAction(
                                    label = stringResource(R.string.chattop_refresh),
                                    icon = MenuIcons.of(MenuAction.REFRESH),
                                    onClick = onRefresh,
                                ),
                            )
                            if (!readOnly) {
                                onOpenChatFontPreview?.let { open ->
                                    add(
                                        io.qwenpaw.node.ui.design.QwenSheetAction(
                                            label = stringResource(R.string.chattop_local_chat_font),
                                            icon = MenuIcons.of(MenuAction.CHAT_FONT),
                                            onClick = {
                                                menu = false
                                                open()
                                            },
                                        ),
                                    )
                                }
                                onOpenMessageDisplay?.let { open ->
                                    add(
                                        io.qwenpaw.node.ui.design.QwenSheetAction(
                                            label = stringResource(R.string.chattop_local_message_display),
                                            icon = MenuIcons.of(MenuAction.MESSAGE_DISPLAY),
                                            onClick = {
                                                menu = false
                                                open()
                                            },
                                        ),
                                    )
                                }
                                add(
                                    io.qwenpaw.node.ui.design.QwenSheetAction(
                                        label = stringResource(R.string.chattop_rename),
                                        icon = MenuIcons.of(MenuAction.RENAME),
                                        onClick = onRename,
                                    ),
                                )
                                add(
                                    io.qwenpaw.node.ui.design.QwenSheetAction(
                                        label = if (pinned) {
                                            stringResource(R.string.chattop_unpin)
                                        } else {
                                            stringResource(R.string.chattop_pin)
                                        },
                                        icon = MenuIcons.of(
                                            if (pinned) MenuAction.UNPIN else MenuAction.PIN,
                                        ),
                                        onClick = onTogglePin,
                                    ),
                                )
                                if (groups.isNotEmpty()) {
                                    add(
                                        io.qwenpaw.node.ui.design.QwenSheetAction(
                                            label = stringResource(
                                                R.string.chattop_move_to_group,
                                            ),
                                            icon = MenuIcons.of(MenuAction.GROUP),
                                            onClick = onOpenGroupDialog,
                                        ),
                                    )
                                }
                                add(
                                    io.qwenpaw.node.ui.design.QwenSheetAction(
                                        label = stringResource(R.string.chattop_export),
                                        icon = MenuIcons.of(MenuAction.EXPORT),
                                        onClick = onExport,
                                    ),
                                )
                                add(
                                    io.qwenpaw.node.ui.design.QwenSheetAction(
                                        label = stringResource(R.string.chattop_archive),
                                        icon = MenuIcons.of(MenuAction.ARCHIVE),
                                        onClick = onArchive,
                                    ),
                                )
                                add(
                                    io.qwenpaw.node.ui.design.QwenSheetAction(
                                        label = stringResource(R.string.chattop_delete),
                                        icon = MenuIcons.of(MenuAction.DELETE),
                                        danger = true,
                                        onClick = onDelete,
                                    ),
                                )
                            }
                        },
                        onDismiss = { menu = false },
                    )
                }
                // 模型 / 审批 / 分组 / 思考强度四项的二级选择都改由外层渲染成居中对话框：
                // 下拉菜单贴着这个小图标展开，长列表会顶到屏幕边缘且不好滚；
                // 思考强度是一条滑块，本来也放不进菜单项。
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
    }
}

/** 上下文占用胶囊，带一圈细进度环；点击查看明细。 */
@Composable
private fun ContextPill(ratio: Double, onClick: () -> Unit = {}) {
    val accent = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(modifier = Modifier.size(10.dp)) {
            val stroke = 2.dp.toPx()
            val inset = stroke / 2
            drawArc(
                color = track,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke),
            )
            drawArc(
                color = accent,
                startAngle = -90f,
                sweepAngle = (360f * ratio.coerceIn(0.0, 1.0)).toFloat(),
                useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke),
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = "${(ratio * 100).toInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 「已连接」时的完整描述。
 *
 * 只说「已连接」看不出连的是哪条路：一台机器可能同时存着局域网地址与
 * 隧道地址，用户需要一眼确认走的是哪条。别名与地址不同时用「别名」包起来，
 * 相同时直接写地址——不会出现「「192.168.1.10:8088」」这种双重引号。
 *
 * 末尾的服务器名取自实例的「服务器名称」：设置过就用「名称」包起来，
 * 没设置时仍写产品名 QwenPaw，避免出现「连接至「」」这种空引号。
 *
 * 传进来的 [serverName] 应当已经排除了「名称只是回落出来的地址」这一种情况，
 * 见 `InstanceConfig.serverDisplayName`。
 */
internal fun connectedLabel(
    boundUrl: String,
    boundLabel: String,
    serverName: String = "",
): String {
    val url = boundUrl.trim()
    val label = boundLabel.trim()
    val server = serverName.trim()
    // 地址按「只说主机与端口」的写法显示：协议与默认端口对「连的是哪台机器」
    // 没有信息量，而这一行右边还有上下文胶囊，宽度很紧。
    // 比较 `label == url` 仍用原串：别名与地址相同是配置里的事实，
    // 不能因为展示形式变了就误判成「有别名」。
    val shownUrl = io.qwenpaw.node.data.displayAddress(url)
    // 空名字回落到产品名。调用方（AppViewModel）已经用
    // InstanceConfig.serverDisplayName 过滤掉「名字其实就是地址」的情况，
    // 这里只处理「没起名字」这一种。
    val named = server.isNotEmpty()
    // 「连接至」接中文引号时不留空格、接拉丁产品名时留一个空格，两种写法的差别
    // 已经分别落在两条资源里：命名实例用带引号的那条，未命名用带空格的那条。
    return when {
        // 地址与别名都缺失时只剩一句话，此时若设过名称仍应说清连的是哪台。
        label.isEmpty() && url.isEmpty() ->
            if (named) {
                Texts.get(R.string.chattop_connected_to_named, server)
            } else {
                Texts.get(R.string.chattop_connected)
            }

        label.isEmpty() || label == url ->
            if (named) {
                Texts.get(R.string.chattop_connected_via_named, shownUrl, server)
            } else {
                Texts.get(R.string.chattop_connected_via_default, shownUrl)
            }

        else ->
            if (named) {
                Texts.get(R.string.chattop_connected_via_alias_named, label, server)
            } else {
                Texts.get(R.string.chattop_connected_via_alias_default, label)
            }
    }
}

/** 思考档位的中文标签。措辞与官方 Web 端一致。 */
internal fun thinkingLevelLabel(level: String?): String = when (level) {
    null, "", "inherit" -> Texts.get(R.string.chattop_thinking_inherit)
    "off" -> Texts.get(R.string.chattop_thinking_off)
    "minimal" -> Texts.get(R.string.chattop_thinking_minimal)
    "low" -> Texts.get(R.string.chattop_thinking_low)
    "medium" -> Texts.get(R.string.chattop_thinking_medium)
    "high" -> Texts.get(R.string.chattop_thinking_high)
    "xhigh" -> Texts.get(R.string.chattop_thinking_xhigh)
    "max" -> Texts.get(R.string.chattop_thinking_max)
    "budget" -> Texts.get(R.string.chattop_thinking_budget)
    else -> level
}

/**
 * 审批模式的五个档位。
 *
 * 取值与 qwenpaw web 页一致（`approval_level`），这是**智能体级**配置，
 * 改动会影响该智能体的全部对话。
 */
internal data class ApprovalOption(
    val code: String,
    @StringRes val labelRes: Int,
    @StringRes val hintRes: Int,
    /** JEV 依赖决策模型；未配置时只能展示、不能选择。 */
    val requiresDecision: Boolean = false,
) {
    val label: String get() = Texts.get(labelRes)
    val hint: String get() = Texts.get(hintRes)
}

internal val APPROVAL_OPTIONS = listOf(
    ApprovalOption(
        code = "STRICT",
        labelRes = R.string.chattop_approval_strict,
        hintRes = R.string.chattop_approval_strict_hint,
    ),
    ApprovalOption(
        code = "SMART",
        labelRes = R.string.chattop_approval_smart,
        hintRes = R.string.chattop_approval_smart_hint,
    ),
    ApprovalOption(
        code = "JEV",
        labelRes = R.string.chattop_approval_jev,
        hintRes = R.string.chattop_approval_jev_hint,
        requiresDecision = true,
    ),
    ApprovalOption(
        code = "AUTO",
        labelRes = R.string.chattop_approval_auto,
        hintRes = R.string.chattop_approval_auto_hint,
    ),
    ApprovalOption(
        code = "OFF",
        labelRes = R.string.chattop_approval_off,
        hintRes = R.string.chattop_approval_off_hint,
    ),
)

/** 审批模式的中文标签。 */
internal fun approvalLabel(level: String?): String =
    APPROVAL_OPTIONS.firstOrNull { it.code == level }?.label
        ?: Texts.get(R.string.chattop_approval_unknown)
