package io.qwenpaw.node.ui.chat

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import io.qwenpaw.node.R
import io.qwenpaw.node.data.local.AppDatabase
import io.qwenpaw.node.data.local.CachedMessageEntity
import io.qwenpaw.node.data.local.DraftEntity
import io.qwenpaw.node.data.local.PendingSendEntity
import io.qwenpaw.node.data.remote.SendPhase
import io.qwenpaw.node.data.remote.classifySendFailure
import io.qwenpaw.node.data.model.ApprovalDto
import io.qwenpaw.node.data.model.ChatGroupDto
import io.qwenpaw.node.data.model.ChatHistoryDto
import io.qwenpaw.node.data.model.ChatSpecDto
import io.qwenpaw.node.data.model.ContextUsageDto
import io.qwenpaw.node.data.model.ProjectDirDto
import io.qwenpaw.node.data.model.ThinkingViewDto
import io.qwenpaw.node.data.remote.ApiException
import io.qwenpaw.node.data.remote.ChatStreamClient
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.ErrorText
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.data.stream.ChatAttachment
import io.qwenpaw.node.data.stream.ChatEvent
import io.qwenpaw.node.data.stream.inferImageAttachment
import io.qwenpaw.node.data.stream.ChatMessage
import io.qwenpaw.node.data.stream.HistoryMapper
import io.qwenpaw.node.data.stream.Role
import io.qwenpaw.node.data.stream.StreamAccumulator
import io.qwenpaw.node.notify.ChatNotifier
import io.qwenpaw.node.ui.i18n.Texts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.UUID
import kotlinx.coroutines.cancel

private class StreamResyncRequired : Exception()

private const val WORKSPACE_DIR_LIMIT = 10
private const val OFFLINE_PENDING_MESSAGE_ID = "offline-pending"

/** 工作区选择弹层里的一个目录。 */
data class ChatWorkspaceDir(
    val path: String,
    val label: String? = null,
) {
    val name: String get() = path.substringAfterLast('/').ifBlank { path }
}

/** 「工作区项目」列表项。 */
data class ChatWorkspaceProject(
    val name: String,
    val path: String,
)

/** 当前对话里等待网络恢复后确认发送的纯文本消息。 */
data class PendingOfflineSend(
    val chatId: String,
    val text: String,
    val createdAt: Long,
)

/** 聊天页的可变状态。 */
data class ChatUiState(
    val loading: Boolean = true,
    val messages: List<ChatMessage> = emptyList(),
    val running: Boolean = false,
    val error: String? = null,
    val draft: String = "",
    /** 输入框光标与选区。折叠、展开或切到全屏输入时据此恢复原位。 */
    val draftSelection: TextRange = TextRange.Zero,
    /** 本次会话中刚创建、还没有任何内容的对话 id；退出时据此提示删除。 */
    val pendingEmptyChatId: String? = null,
    val attachments: List<ChatAttachment> = emptyList(),
    val contextUsage: Double = 0.0,
    /** 本轮上下文的已用 token 估算值，来自 `turn_usage`。 */
    val contextTokens: Long = 0,
    /** 当前模型的最大输入长度，来自 `turn_usage` / thinking 视图。 */
    val contextMax: Long = 0,
    val pendingApprovals: List<ApprovalDto> = emptyList(),
    val chats: List<ChatSpecDto> = emptyList(),
    /** 已归档对话，单独一页展示。 */
    val archivedChats: List<ChatSpecDto> = emptyList(),
    val groups: List<ChatGroupDto> = emptyList(),
    /** 每个对话的最新消息预览，key 为 chatId。 */
    val previews: Map<String, String> = emptyMap(),
    val currentChatId: String? = null,
    val currentChatName: String = "",
    val currentChatPinned: Boolean = false,
    val currentChatGroupId: String? = null,
    /** 当前对话的思考模式视图；null 表示尚未拉取。 */
    val thinking: ThinkingViewDto? = null,
    /** 可供当前对话切换的模型；已合并三个数组并过滤掉未启用的供应商。 */
    val modelChoices: List<ModelChoice> = emptyList(),
    /** 输入框上方胶囊显示的模型名，取自 thinking 视图。 */
    val currentModelLabel: String? = null,
    /** 智能体名称，用于说明审批模式的作用范围。 */
    val agentName: String = "",
    /** 智能体后端；非 qwenpaw 时模型选择写入 backend-settings。 */
    val agentBackend: String = "qwenpaw",
    /** 智能体审批模式：STRICT / SMART / AUTO / OFF。null 表示尚未拉取。 */
    val approvalLevel: String? = null,
    /** 是否已配置决策模型；JEV 审批档依赖它。 */
    val decisionModelConfigured: Boolean = false,
    /** 智能体的工作区目录；null 表示尚未拉取。 */
    val projectDir: ProjectDirDto? = null,
    /** 当前对话是否设置了独立项目目录；true 时界面显示「仅本会话」。 */
    val sessionProjectDirOverride: Boolean = false,
    /** 当前会话的项目目录列表；空表示跟随智能体默认。 */
    val sessionProjectDirs: List<ChatWorkspaceDir> = emptyList(),
    /** 智能体默认项目目录列表。 */
    val agentProjectDirs: List<ChatWorkspaceDir> = emptyList(),
    /** 还没有 chat id 时暂存的项目目录；创建首个对话后写入会话。 */
    val pendingProjectDirs: List<ChatWorkspaceDir> = emptyList(),
    /** `/project-directory/list` 返回的可选项目。 */
    val workspaceProjects: List<ChatWorkspaceProject> = emptyList(),
    val workspacePickerLoading: Boolean = false,
    val workspacePickerLoaded: Boolean = false,
    val workspacePickerBusy: Boolean = false,
    val workspacePickerError: String? = null,
    /** 全屏工作区页的目录草稿；跨远端子页返回时保留。 */
    val workspacePickerDraft: List<ChatWorkspaceDir> = emptyList(),
    val workspacePickerDraftSync: Boolean = false,
    val workspacePickerDraftPrepared: Boolean = false,
    /**
     * 与服务端之间的链路状态。
     *
     * 与 [running] 是两件不同的事：[running] 只表示「当前有没有生成流在跑」，
     * 断网时它同样是 false，所以不能用它推断连接是否可用。
     */
    val link: LinkState = LinkState.UNKNOWN,
    /** 当前实际绑定的服务器地址，用于顶栏显示「已通过 … 连接至 QwenPaw」。 */
    val boundUrl: String = "",
    /** 该地址的显示名：有别名用别名，否则是地址本身。 */
    val boundLabel: String = "",
    /** 可补全的斜杠命令。空列表表示未拉到或服务端没有命令，界面不显示候选。 */
    val slashCommands: List<io.qwenpaw.node.data.model.SlashCommandDto> = emptyList(),
    /**
     * 实例显示名（设置里的「服务器名称」）。
     *
     * 只用于顶栏「已通过 … 连接至「名称」」的末尾。为空时末尾仍写 QwenPaw。
     * 与 [boundLabel] 是两件事：那个描述「走哪条地址」，这个描述「连的是哪台」。
     */
    val boundServerName: String = "",
    /** 会话内工具调用，key 为 `tool_call_id`（即 `ToolCard.callId`）。 */
    val toolCalls: Map<String, io.qwenpaw.node.data.model.ToolCallInfoDto> = emptyMap(),
    /** 实时输出片段，key 为 `tool_call_id`；收到 `done` 后改用 `/output` 的权威结果。 */
    val toolLive: Map<String, String> = emptyMap(),
    /**
     * 服务端后台策略，取值 `keep_foreground` 或 `offload`。null 表示尚未读取。
     *
     * 工具卡片的倒计时文案据此措辞：只有策略为 `offload` 时，到期才会自动转入后台。
     */
    val offloadAction: String? = null,
    /**
     * 待滚动定位的消息 `original_id`。
     *
     * 全文检索点进某条命中时写入，聊天页滚到对应气泡后调 `clearPendingScroll()` 清空。
     * 用 `original_id` 而不是消息 `id`：后者每次请求历史都会变。
     */
    val pendingScrollMessageId: String? = null,
    /** 当前对话等待网络的待发文本；仅纯文本进入，附件不入队。 */
    val pendingOffline: PendingOfflineSend? = null,
    /** 网络恢复或回到在线前台时提示确认发送/丢弃。 */
    val offlineRecoveryPrompt: Boolean = false,
) {
    /**
     * 当前对话的 session_id，工具调用控制按它定位。
     *
     * 派生而不是单独存字段：对话列表刷新或切换对话时它会跟着变，
     * 不需要在多处状态更新里各补一次同步。
     */
    val currentSessionId: String
        get() = currentChatId?.takeIf { it.isNotBlank() }?.let { id ->
            chats.firstOrNull { it.id == id }?.sessionId ?: id
        }.orEmpty()
}

/**
 * 全文检索的界面状态，与对话页的 [ChatUiState] 独立。
 *
 * 单独一条状态流：检索页可以从会话列表进入，此时对话页可能根本没打开过；
 * 塞进 [ChatUiState] 会让检索结果随切换对话一起被重置。
 */
data class SearchUiState(
    val query: String = "",
    val items: List<io.qwenpaw.node.data.model.SearchHitDto> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    /** 下一页游标；`null` 表示没有更多。 */
    val nextCursor: Int? = null,
    /** 同条件命中总数。 */
    val total: Int = 0,
)

/**
 * 链路状态。
 *
 * [UNKNOWN] 是「还没验证过」：冷启动到第一次请求返回之间，或断网恢复后
 * 尚未有请求证实时。界面显示「正在连接…」——不能当成「已连接」，
 * 那正是「关掉网络仍显示已连接」的来源。
 *
 * 只有真实请求成功才转 [ONLINE]，真实失败或系统报告断网才转 [OFFLINE]。
 */
enum class LinkState { UNKNOWN, ONLINE, OFFLINE }

/**
 * 绑定新连接时是否要清空当前对话。
 *
 * 只有「从一台服务器换到另一台」才清空：旧对话 id 在新服务器上不存在。
 * 同一实例重连（顶栏重连、网络恢复、改地址）必须保留，否则下一次发送
 * 会因为 `currentChatId` 为空而新建对话——这正是「在所选对话里发消息，
 * 它却新建了一个对话」的根因。冷启动首次绑定（[current] 为空串）也不清空，
 * 那时本来就没有对话。
 */
internal fun shouldClearOnBind(current: String, next: String): Boolean =
    current.isNotBlank() && next.isNotBlank() && current != next

/**
 * 同一实例内换了智能体，是否要清空当前对话。
 *
 * 多智能体实例下，每个智能体有各自的对话空间，`GET /api/chats` 只返回
 * 当前 `X-Agent-Id` 名下那个智能体的对话。若只按实例判断，
 * 在设置页把智能体从 A 改到 B 后，界面仍留着 A 的对话与历史消息，
 * 而新请求全部带 B 的 `X-Agent-Id`——用户看到的是一个已经不存在的对话。
 *
 * 判据与 [shouldClearOnBind] 一致：任一方为空表示「还不知道」，
 * 这种情况下不清空，免得把正在看的对话误抹掉。
 */
internal fun shouldClearOnAgentChange(current: String, next: String): Boolean =
    current.isNotBlank() && next.isNotBlank() && current != next

/**
 * 对话名还是占位名时，说明服务端尚未把自动生成的标题写回来。
 *
 * 服务端在首轮结束后用 `asyncio.create_task` 起一个后台任务向模型要标题，
 * 30 秒超时；`finishRun` 里那一次刷新往往早于它完成。因此需要按这个判据
 * 决定要不要再刷一次，而不是无条件轮询。
 *
 * [placeholder] 为空表示这个对话不是客户端建的（例如别的端建好后同步过来），
 * 此时不重试：客户端不知道它的占位名是什么，继续刷只会白跑请求。
 */
internal fun needsTitleRefresh(currentName: String, placeholder: String): Boolean =
    placeholder.isNotBlank() && currentName == placeholder

/**
 * 把「本轮之前的历史」与「本轮流式内容」拼成界面上的消息列表。
 *
 * 两者必须分开存放：历史来自服务端或本地缓存，是只读的；本轮内容由
 * [StreamAccumulator] 逐帧追加。此前界面直接写 `accumulator.snapshot()`，
 * 每来一帧就把历史整体丢掉，于是「发完消息之前的记录全都不见了」。
 *
 * 这里不做去重：历史与本地回显的 id 体系不同（服务端 id vs `local-user-N`），
 * 强行合并反而会把合法的重复内容吞掉。真正的对齐在回复结束后由
 * `reconcileWithServer` 用服务端历史整体替换一次。
 */
internal fun mergeHistory(
    history: List<ChatMessage>,
    live: List<ChatMessage>,
): List<ChatMessage> = when {
    history.isEmpty() -> live
    live.isEmpty() -> history
    else -> history + live
}

/**
 * 把检查点侧的会话标识换成对话 id。
 *
 * 检查点的 `session_key` / `session_id` 来自 `history.db`，对话列表里的 `id` 是对话 id，
 * 两者不同；一个会话可能对应多个对话，取列表顺序里第一个匹配的。
 * 两者都不命中时原样返回，交给 `openChat` 走「找不到就空着」的路径。
 */
internal fun resolveChatId(chats: List<io.qwenpaw.node.data.model.ChatSpecDto>, sessionId: String): String =
    chats.firstOrNull { it.id == sessionId }?.id
        ?: chats.firstOrNull { it.sessionId == sessionId }?.id
        ?: sessionId

/** 发消息时服务端按 `session_id + user_id + channel` 认会话，三者都必须取自所选会话。 */
internal data class ChatSendIdentity(
    val sessionId: String,
    val userId: String,
    val channel: String,
)

/**
 * console 建立的会话记录的是 console 侧的 `user_id`（实测有 default / tester /
 * mobile-user），Node 若固定用实例用户名发送，服务端找不到会话就会新建一个。
 * 因此已有会话必须沿用其自身的 `user_id` 与 `channel`。
 */
internal fun chatSendIdentity(
    chats: List<io.qwenpaw.node.data.model.ChatSpecDto>,
    chatId: String?,
    fallbackUserId: String,
): ChatSendIdentity {
    val chat = chatId?.takeIf { it.isNotBlank() }?.let { id ->
        chats.firstOrNull { it.id == id }
    }
    return ChatSendIdentity(
        sessionId = chat?.sessionId?.takeIf { it.isNotBlank() } ?: chatId.orEmpty(),
        userId = chat?.userId?.takeIf { it.isNotBlank() } ?: fallbackUserId,
        channel = chat?.channel?.takeIf { it.isNotBlank() } ?: "console",
    )
}

/** 从 `/project-directory/dirs` 或 `/chats/{id}/project-dirs` 的响应里取目录列表。 */
internal fun parseWorkspaceDirs(obj: JsonObject?): List<ChatWorkspaceDir> {
    val items = obj?.get("project_dirs") as? JsonArray ?: return emptyList()
    return items.mapNotNull { element ->
        val item = element as? JsonObject ?: return@mapNotNull null
        val path = (item["path"] as? kotlinx.serialization.json.JsonPrimitive)
            ?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val label = (item["label"] as? kotlinx.serialization.json.JsonPrimitive)
            ?.contentOrNull?.takeIf { it.isNotBlank() }
        ChatWorkspaceDir(path, label)
    }
}

/** 从 `/project-directory/list` 的裸数组里取项目列表。 */
internal fun parseWorkspaceProjects(items: JsonArray): List<ChatWorkspaceProject> =
    items.mapNotNull { element ->
        val item = element as? JsonObject ?: return@mapNotNull null
        val path = (item["path"] as? kotlinx.serialization.json.JsonPrimitive)
            ?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val name = (item["name"] as? kotlinx.serialization.json.JsonPrimitive)
            ?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: path.substringAfterLast('/')
        ChatWorkspaceProject(name = name, path = path)
    }

/**
 * 重新进入对话时用哪一份历史。
 *
 * 服务端在对话运行期间只返回已经落库的那几轮，本轮的用户消息与正在生成的
 * 正文都还不在历史里。这时只取服务端历史，用户刚发的那条消息就会消失，
 * 于是「退出重进、切走再回来、刷新」都会滑到顶也看不到自己发的内容。
 *
 * 因此运行中把本地视图中超出服务端历史的那一段接回去，但只保留到最近一条
 * 用户消息为止：之后的半截回复由重连流重新发送，留着旧副本会变成两份。
 */
internal fun historyOnReopen(
    server: List<ChatMessage>,
    local: List<ChatMessage>,
    cached: List<ChatMessage>,
    running: Boolean,
): List<ChatMessage> {
    val localView = local.ifEmpty { cached }
    if (server.isEmpty()) return trimPartial(localView, running)
    // 对话已结束：服务端历史就是权威版本。
    if (!running) return server
    val tail = tailAfterServer(server, localView)
    return server + trimPartial(tail, running = true)
}

/**
 * 切换对话时交给 [historyOnReopen] 的本地视图。
 *
 * 只有重新进入**同一个**对话才用当前视图；切到别的对话时它属于上一个对话，
 * 带进去会被当成新对话的历史。手动新建对话时必须让 `previousId` 保持旧对话，
 * 否则界面会把上一个对话的内容当作新对话的本地视图显示出来。
 */
internal fun localViewForSwitch(
    previousId: String?,
    chatId: String,
    previous: List<ChatMessage>,
): List<ChatMessage> = if (previousId == chatId) previous else emptyList()

/**
 * 运行中只保留到最近一条用户消息为止。
 *
 * 重连流会从头重发当前这条回复，因此本地留着的半截正文是重复内容；
 * 没有用户消息的尾部则整段丢弃，避免把上一轮残留的片段拼进来。
 */
internal fun trimPartial(messages: List<ChatMessage>, running: Boolean): List<ChatMessage> {
    if (!running) return messages
    val lastUser = messages.indexOfLast { it.role == Role.USER }
    return if (lastUser < 0) emptyList() else messages.take(lastUser + 1)
}

/**
 * [local] 中超出 [server] 的那一段。
 *
 * 运行期间服务端历史是本地视图的前缀，按位置切即可。只要有一处对不上，
 * 就说明两份数据不同源，此时宁可不追加，也不要拼出重复气泡。
 */
private fun tailAfterServer(
    server: List<ChatMessage>,
    local: List<ChatMessage>,
): List<ChatMessage> {
    if (local.size <= server.size) return emptyList()
    for (index in server.indices) {
        val a = server[index]
        val b = local[index]
        if (a.role != b.role || a.kind != b.kind || a.text != b.text) return emptyList()
    }
    return local.drop(server.size)
}

/**
 * 把 [incoming] 覆盖到 [base] 上，同 id 以 [incoming] 为准，位置沿用 [base]。
 *
 * 两个约束：
 * - **顺序必须保持 [base] 的顺序**。流式增量按消息建立先后到达，直接拼在末尾会让
 *   「思考 → 正文 → 工具」的先后被打乱，同一条历史消息还会跳位置。
 * - **同 id 取新值**。历史是打开会话那一刻的快照，流式是之后的内容；反过来取旧值
 *   会让正文冻结（见 [ChatViewModel.attachRunningStream] 的注释）。
 *
 * 只出现在 [base] 里没有的 id（本轮新产生的消息）才追加到末尾。
 */
internal fun overlayById(
    base: List<ChatMessage>,
    incoming: List<ChatMessage>,
): List<ChatMessage> {
    if (incoming.isEmpty()) return base
    val fresh = incoming.associateBy { it.id }
    val out = ArrayList<ChatMessage>(base.size + fresh.size)
    base.forEach { message -> out += fresh[message.id] ?: message }
    val known = base.mapTo(HashSet()) { it.id }
    incoming.forEach { if (!known.contains(it.id)) out += it }
    return out
}

/**
 * 一个可切换的模型。
 *
 * 服务端把模型拆在三个数组里（配置 / 额外 / 探测），这里扁平化成一层，
 * 菜单只需按顺序铺开，不必关心来源。
 */
data class ModelChoice(
    val providerId: String,
    val providerName: String,
    val modelId: String,
    val modelName: String,
    /** harness 提供的默认模型标记；qwenpaw 的模型列表不使用。 */
    val isDefault: Boolean = false,
    /** 服务端 model_type：chat / decision。 */
    val modelType: String = "chat",
) {
    /** 稳定 key，用于菜单与去重。 */
    val key: String get() = "$providerId:$modelId"
}

/** 把 `GET /api/harnesses/{id}/models` 的 `models` 数组转成菜单项。 */
internal fun harnessModelChoices(
    view: kotlinx.serialization.json.JsonObject,
): List<ModelChoice> {
    val models = view["models"] as? kotlinx.serialization.json.JsonArray ?: return emptyList()
    return models.mapNotNull { element ->
        val id: String?
        val name: String?
        val isDefault: Boolean
        when (element) {
            is kotlinx.serialization.json.JsonPrimitive -> {
                id = element.contentOrNull
                name = id
                isDefault = false
            }
            is kotlinx.serialization.json.JsonObject -> {
                id = (element["id"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                name = (element["name"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                    ?: (element["display_name"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                isDefault = (element["is_default"] as? kotlinx.serialization.json.JsonPrimitive)?.booleanOrNull
                    ?: (element["default"] as? kotlinx.serialization.json.JsonPrimitive)?.booleanOrNull
                    ?: false
            }
            else -> {
                id = null
                name = null
                isDefault = false
            }
        }
        id?.takeIf { it.isNotBlank() }?.let {
            ModelChoice(
                providerId = "backend",
                providerName = "",
                modelId = it,
                modelName = name?.takeIf { value -> value.isNotBlank() } ?: it,
                isDefault = isDefault,
            )
        }
    }
}

/** 第三方 backend 的胶囊默认标签：保留用户已选，否则默认模型，再否则第一项。 */
internal fun backendDefaultLabel(
    choices: List<ModelChoice>,
    current: String?,
): String? = current?.takeIf { label -> choices.any { it.modelName == label } }
    ?: choices.firstOrNull { it.isDefault }?.modelName
    ?: choices.firstOrNull()?.modelName

/**
 * 对话与聊天状态管理。
 *
 * 关键约束（服务端行为）：
 * - 同一 chat 并发发送返回 409，因此发送前必须串行化；
 * - 客户端断线不影响服务端继续执行，重连用 `reconnect: true`；
 * - 审批没有推送通道，只能轮询 `push-messages`。
 */
class ChatViewModel(
    private val api: QwenPawApi,
    private val streamClient: ChatStreamClient,
    /** 工具调用实时输出。测试可传入默认构造的实例。 */
    private val toolStreamClient: io.qwenpaw.node.data.stream.ToolStreamClient = io.qwenpaw.node.data.stream.ToolStreamClient(
        api,
        QwenPawApi.defaultClient(),
    ),
    private val db: AppDatabase,
    private val appContext: android.content.Context,
    /** 由 Activity 维护的「是否在前台」判断，用于决定要不要发本地通知。 */
    private val isAppVisible: () -> Boolean = { false },
    /**
     * 对话图标存储。为 null 时删除对话不清理图标（测试环境）。
     *
     * 对话删掉后图标文件与预设 key 都没有归属了，留着只会在
     * 「新建了同 id 的对话」时显示上一次的图标。
     */
    private val chatIconStore: io.qwenpaw.node.avatar.ChatIconStore? = null,
    /** 应用级对话输出监控；测试与预览可为 null。 */
    private val outputMonitor: io.qwenpaw.node.notify.ChatOutputMonitor? = null,
) : io.qwenpaw.node.ui.common.ScopedComponent {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var streamJob: Job? = null
    private var pollJob: Job? = null
    private var openJob: Job? = null
    private var currentConnection: Connection? = null
    private var networkOnline: Boolean = true
    /** 待发状态每次由用户发送/确认/丢弃改变时递增，避免旧读库结果回写。 */
    private var pendingOfflineRevision = 0
    private var instanceId: String = ""
    /** 当前绑定的智能体 id，用于判断同一实例内是否换了智能体。 */
    private var agentId: String = ""
    private var userId: String = ""
    private var accumulator = StreamAccumulator()

    /**
     * 本轮之前的历史。
     *
     * [accumulator] 只承载「从打开对话那一刻起新增的内容」，历史**不进** accumulator：
     * 它的 id 来自服务端或者上一轮的本地拼接，把两者混在一个可变的折叠器里，
     * 每来一个 token 都要整体重排一遍。
     *
     * 界面上的消息永远是「历史 + 本轮增量」。此前两处直接写
     * `messages = accumulator.snapshot()`，而 accumulator 在 `openChat` 时刚被清空，
     * 于是每发一条消息，之前的所有消息都被整屏冲掉；要等流式内容陆续到达才重新有东西，
     * 并且看起来像「新建了一个对话」。这就是「发送后页面空荡荡」「回复完毕才看到历史」的同
     * 一个根因。
     */
    private var historyPrefix: List<ChatMessage> = emptyList()

    /**
     * 客户端创建对话时用的占位名，key 为 chatId。
     *
     * 只用于判断「服务端是否已经生成标题」，不参与显示。写入时机是
     * `createChat` 成功之后，读出时机是 `finishRun`。不落盘：
     * 进程重启后这个值丢失，代价只是那次对话不再补刷新，
     * 而不同步落盘换来的是不必为一个纯展示细节引入新的表。
     */
    private val placeholderNames = mutableMapOf<String, String>()

    private var saveDebounce: Job? = null

    /** 绑定代次。切换实例/智能体后自增，旧请求的迟到响应据此丢弃。 */
    private var bindGeneration = 0

    private fun chatNameOf(chatId: String): String =
        _state.value.chats.firstOrNull { it.id == chatId }?.name?.takeIf { it.isNotBlank() }
            ?: _state.value.archivedChats.firstOrNull { it.id == chatId }?.name?.takeIf { it.isNotBlank() }
            ?: _state.value.currentChatName.takeIf {
                _state.value.currentChatId == chatId && it.isNotBlank()
            }.orEmpty()

    /** 历史前缀与本轮流式内容拼成界面上要显示的全部消息。 */
    private fun mergedMessages(): List<ChatMessage> {
        val base = mergeHistory(historyPrefix, accumulator.snapshot())
        val pending = _state.value.pendingOffline ?: return base
        if (pending.chatId != _state.value.currentChatId.orEmpty()) return base
        return base + ChatMessage(
            id = OFFLINE_PENDING_MESSAGE_ID,
            role = Role.USER,
            kind = ChatMessage.Kind.TEXT,
            text = pending.text,
            timestamp = java.time.Instant.ofEpochMilli(pending.createdAt).toString(),
            offlinePending = true,
        )
    }

    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private val _search = MutableStateFlow(SearchUiState())
    val search: StateFlow<SearchUiState> = _search.asStateFlow()
    private var searchJob: Job? = null

    /** 预览缓存的刷新戳，key 为 chatId，值为生成预览时的 `updated_at`。 */
    private val _previewStamps = mutableMapOf<String, String?>()

    private val _notifications = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val notifications: SharedFlow<String> = _notifications.asSharedFlow()

    /**
     * 发一条轻提示。
     *
     * 供 AppViewModel 复用同一条通道：Nav 层已经在订阅 [notifications] 并转成 Toast，
     * 再开一条只为一个调用方服务会多出一处需要维护的订阅。
     */
    fun notify(message: String) {
        _notifications.tryEmit(message)
    }

    /**
     * 可撤销操作的提示。
     *
     * 只在服务端确实提供撤销端点时发出——当前仅归档（`POST /chats/{id}/unarchive`）。
     * 删除是 `DELETE` 立即生效，服务端没有回收站，因此不得走这条通道。
     */
    private val _undoOffers = MutableSharedFlow<io.qwenpaw.node.ui.common.UndoOffer>(
        extraBufferCapacity = 8,
    )
    val undoOffers: SharedFlow<io.qwenpaw.node.ui.common.UndoOffer> = _undoOffers.asSharedFlow()

    /**
     * 更新链路状态。
     *
     * 只在真的变化时写 state，避免每次轮询成功都触发一次整页重组。
     */
    private fun updateLink(next: LinkState) {
        if (_state.value.link == next) return
        _state.update { it.copy(link = next) }
    }

    /**
     * 交给系统网络状态覆盖链路状态。
     *
     * 顶栏的「已连接」此前只由请求成败推断，而请求在无网时也会走缓存、
     * 界面上仍留着上一次的 ONLINE。关掉网络后没有任何请求立刻失败，
     * 那一行就会继续显示「已连接」，与实际相反。
     *
     * 断网直接置 OFFLINE；恢复时不能直接置 ONLINE——那只是「可能连上了」，
     * 真正是否通要由随后的请求来证明，因此置 UNKNOWN（显示「正在连接…」）。
     */
    fun setNetworkState(online: Boolean) {
        val recovered = online && !networkOnline
        networkOnline = online
        if (!online) {
            updateLink(LinkState.OFFLINE)
            return
        }
        if (_state.value.link == LinkState.OFFLINE && !_state.value.running) {
            updateLink(LinkState.UNKNOWN)
        }
        if (recovered && _state.value.pendingOffline != null && !_state.value.running) {
            _state.update { it.copy(offlineRecoveryPrompt = true) }
        }
    }

    /** 回到应用前台时，如果在线且有待发文本，给出恢复提示。 */
    fun onAppForeground() {
        if (networkOnline && _state.value.pendingOffline != null && !_state.value.running) {
            _state.update { it.copy(offlineRecoveryPrompt = true) }
        }
    }

    /**
     * 只替换连接地址，不动对话状态。
     *
     * 与 [bind] 的区别：换实例要清空当前对话（旧 id 属于另一台服务器），
     * 而同一个实例换地址只是换了条路到同一台服务器，对话应当保留。
     */
    fun rebindConnection(conn: Connection) {
        this.currentConnection = conn
    }

    /**
     * 重新载入当前对话。
     *
     * 这是断网恢复后的主要入口：`openChat` 会重拉历史、用服务端的 status
     * 校对 running、必要时重挂 SSE，并刷新 thinking / 模型与轮询。
     * 若当前没有对话，则退化为刷新对话列表。
     */
    fun refreshCurrent() {
        val chatId = _state.value.currentChatId
        if (chatId.isNullOrBlank()) {
            refreshChats()
        } else {
            openChat(chatId)
        }
    }

    /**
     * 绑定连接。
     *
     * **只有真正换到另一台服务器时才清空当前对话。**
     *
     * 此前是无条件清空（只判 `currentChatId != null`），而 [AppViewModel.refreshAll]
     * 也用这个方法做「重连 / 网络恢复 / 改地址」，于是同一实例重连一次就把
     * `currentChatId` 置成 null，用户接着发消息时 `send()` 看到对话为空便新建一个，
     * 表现为「我明明在这个对话里发消息，它却新建了对话」。
     *
     * 冷启动首次绑定（[instanceId] 为空串）同样不清空：那时本来就没有对话可清。
     */
    fun bind(
        instanceId: String,
        conn: Connection,
        userId: String,
        /** 实例显示名，用于顶栏「已通过 … 连接至 QwenPaw」。 */
        instanceLabel: String = "",
        /** 服务器名称，用于顶栏末尾的归属名；为空时仍写 QwenPaw。 */
        instanceName: String = "",
    ) {
        val switching = shouldClearOnBind(this.instanceId, instanceId) ||
            shouldClearOnAgentChange(this.agentId, conn.agentId)
        bindGeneration++
        // 每次绑定都停掉旧任务：旧实例的流、轮询与工具输出不能继续写进新状态。
        streamJob?.cancel()
        streamJob = null
        pollJob?.cancel()
        pollJob = null
        openJob?.cancel()
        openJob = null
        saveDebounce?.cancel()
        saveDebounce = null
        searchJob?.cancel()
        searchJob = null
        closeToolStream()
        this.instanceId = instanceId
        this.agentId = conn.agentId
        this.currentConnection = conn
        this.userId = userId
        _state.update {
            it.copy(
                boundUrl = conn.baseUrl,
                boundLabel = instanceLabel.ifBlank { conn.baseUrl },
                boundServerName = instanceName,
            )
        }
        if (switching) {
            // 换实例或换智能体：旧对话 id 在新区名下不存在，历史前缀必须一起清掉，
            // 否则发第一条消息时会看到上一个服务器或上一个智能体的残留。
            accumulator = StreamAccumulator()
            historyPrefix = emptyList()
            placeholderNames.clear()
            _previewStamps.clear()
            _state.update {
                it.copy(
                    loading = true,
                    currentChatId = null,
                    currentChatName = "",
                    currentChatPinned = false,
                    currentChatGroupId = null,
                    messages = emptyList(),
                    draft = "",
                    draftSelection = TextRange.Zero,
                    attachments = emptyList(),
                    pendingApprovals = emptyList(),
                    running = false,
                    link = LinkState.UNKNOWN,
                    chats = emptyList(),
                    archivedChats = emptyList(),
                    groups = emptyList(),
                    previews = emptyMap(),
                    thinking = null,
                    modelChoices = emptyList(),
                    currentModelLabel = null,
                    agentName = "",
                    approvalLevel = null,
                    decisionModelConfigured = false,
                    projectDir = null,
                    slashCommands = emptyList(),
                    toolCalls = emptyMap(),
                    toolLive = emptyMap(),
                    contextUsage = 0.0,
                    contextTokens = 0,
                    contextMax = 0,
                    pendingScrollMessageId = null,
                    error = null,
                    pendingOffline = null,
                    offlineRecoveryPrompt = false,
                )
            }
        }
        // 审批模式与工作区目录都挂在智能体上，换实例就要重新读一遍。
        refreshAgent(conn.agentId)
        refreshProjectDir()
        refreshCommands()
    }

    /**
     * 拉取可补全的斜杠命令。
     *
     * **失败时静默，不写 error。** 补全缺失不影响用户手打命令，弹一条错误只会
     * 打断正在输入的人；这是本类里唯一不向 `state.error` 记录失败的路径。
     * 空列表与「没有命令」等价，界面据此不显示候选。
     */
    fun refreshCommands() {
        val conn = currentConnection ?: return
        val generation = bindGeneration
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.availableCommands(conn) } }
                .onSuccess { list ->
                    if (generation != bindGeneration) return@onSuccess
                    _state.update { it.copy(slashCommands = list) }
                }
        }
    }

    // ---------------- 列表 ----------------

    /**
     * 拉取对话列表。
     *
     * [selectChatId] 是明确的跳转目标（用户点了某个对话）；
     * [restoreChatId] 是冷启动时想恢复的对话，找不到就退回最近活跃的那个。
     * 两者都没有时自动打开列表里的第一个——主页面是聊天页，不能停在空列表上。
     */
    fun refreshChats(selectChatId: String? = null, restoreChatId: String? = null) {
        val conn = currentConnection ?: return
        val generation = bindGeneration
        refreshGroups()
        refreshArchivedChats()
        // 下拉刷新的转圈由 loading 驱动，所以这里也要先置位；
        // 只有列表为空时才会铺满整页，非空列表只是顶部转一圈。
        _state.update { it.copy(loading = true) }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.chats(conn) } }
                .onSuccess { chats ->
                    if (generation != bindGeneration) return@onSuccess
                    val ordered = orderChats(chats)
                    val live = ordered.map { it.id }.toSet()
                    val target = selectChatId?.takeIf { it in live }
                        ?: _state.value.currentChatId?.takeIf { it in live }
                        ?: restoreChatId?.takeIf { it in live }
                        ?: ordered.firstOrNull()?.id
                    _state.update { it.copy(chats = ordered, loading = false) }
                    outputMonitor?.onChatsLoaded(ordered)
                    if (target != null) {
                        openChat(target, reloadHistory = false)
                    } else {
                        // 一个对话都没有：留在聊天页的空态，发消息时会自动建新对话。
                        _state.update {
                            it.copy(loading = false, messages = emptyList(), currentChatId = null)
                        }
                        // 没有会话时思考胶囊显示智能体默认值，而不是停在上一台实例的值上。
                        refreshThinking()
                    }
                    loadPreviews(conn, ordered, generation)
                }
                .onFailure { e ->
                    if (generation != bindGeneration) return@onFailure
                    _state.update { it.copy(loading = false, error = friendly(e)) }
                }
        }
    }

    /**
     * 服务端不保证顺序，客户端自己排：
     * 置顶优先 → 运行中 → 最近活跃。
     */
    private fun orderChats(chats: List<ChatSpecDto>): List<ChatSpecDto> =
        chats.sortedWith(
            compareByDescending<ChatSpecDto> { it.pinned }
                .thenByDescending { it.status == "running" }
                .thenByDescending { it.updatedAt ?: "" },
        )

    /**
     * 为列表生成消息预览。
     *
     * 服务端没有 summary 字段，只能对最近的对话各取一次详情，摘出最后一条
     * 有内容的消息。只做最近 [PREVIEW_LIMIT] 个，且已缓存且 `updated_at` 未变
     * 的对话会跳过，避免每次刷新都打一堆请求。
     */
    private suspend fun loadPreviews(conn: Connection, chats: List<ChatSpecDto>, generation: Int) {
        if (generation != bindGeneration) return
        val previous = _state.value.previews
        val stampKey = _previewStamps
        val targets = chats.take(PREVIEW_LIMIT).filter { chat ->
            stampKey[chat.id] != chat.updatedAt ||
                (chat.id !in previous && chat.updatedAt != null) ||
                (chat.id !in previous && stampKey[chat.id] == null)
        }
        if (targets.isEmpty()) return
        val fresh = mutableMapOf<String, String>()
        val freshStamps = mutableMapOf<String, String?>()
        for (chat in targets) {
            val text = runCatching {
                withContext(Dispatchers.IO) { api.chat(conn, chat.id) }
            }.getOrNull()?.let { history ->
                previewOf(withContext(Dispatchers.Default) { HistoryMapper.map(history) })
            }
            if (text != null) fresh[chat.id] = text
            freshStamps[chat.id] = chat.updatedAt
        }
        if (fresh.isEmpty() && freshStamps.isEmpty()) return
        if (generation != bindGeneration) return
        _previewStamps.putAll(freshStamps)
        // 清掉已被删除对话的缓存，避免 map 无限增长。
        val liveIds = chats.map { it.id }.toSet()
        _previewStamps.keys.retainAll(liveIds)
        _state.update { s ->
            val merged = (s.previews + fresh).filterKeys { it in liveIds }
            // 内容没变就不要换引用，否则每次刷新都会让整个列表重组一次。
            if (merged == s.previews) s else s.copy(previews = merged)
        }
    }

    /** 从映射后的消息里摘出一句预览文案。 */
    private fun previewOf(messages: List<ChatMessage>): String? {
        for (message in messages.asReversed()) {
            when (message.kind) {
                ChatMessage.Kind.TEXT -> {
                    val line = message.text.lineSequence()
                        .firstOrNull { it.isNotBlank() }
                        ?.trim()
                    if (line.isNullOrBlank()) continue
                    // 服务端会给带附件的消息注入「用户上传文件，已经下载到 <路径>」，
                    // 这既不是用户原话也不是助手回复，出现在预览里只是一串路径噪声。
                    if (line.startsWith(UPLOAD_NOTICE_PREFIX)) continue
                    val text = if (message.role == Role.USER) {
                        Texts.get(R.string.chatvm_preview_you, line)
                    } else {
                        line
                    }
                    return text.take(60)
                }

                ChatMessage.Kind.IMAGE -> return Texts.get(R.string.chatvm_preview_image)
                ChatMessage.Kind.TOOL -> {
                    val name = message.tool?.name
                    if (!name.isNullOrBlank()) return Texts.get(R.string.chatvm_preview_tool, name)
                }

                ChatMessage.Kind.REASONING -> Unit
            }
        }
        return null
    }

    // ---------------- 归档 ----------------

    fun refreshArchivedChats() {
        val conn = currentConnection ?: return
        val generation = bindGeneration
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.chats(conn, archived = true) } }
                .onSuccess { archived ->
                    if (generation != bindGeneration) return@onSuccess
                    _state.update { it.copy(archivedChats = orderChats(archived)) }
                }
                .onFailure { e ->
                    if (generation != bindGeneration) return@onFailure
                    _state.update { it.copy(error = friendly(e)) }
                }
        }
    }

    fun archiveChat(chatId: String) {
        val conn = currentConnection ?: return
        // 名字必须在过滤之前取：onSuccess 里先把这条从 chats 移除，
        // 之后再按 id 去 chats 里查就永远查不到，提示会固定退化成「对话」。
        val name = _state.value.chats.firstOrNull { it.id == chatId }?.name
            ?: _state.value.archivedChats.firstOrNull { it.id == chatId }?.name
            ?: Texts.get(R.string.chatvm_chat_fallback)
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.archiveChat(conn, chatId) } }
                .onSuccess {
                    val wasCurrent = _state.value.currentChatId == chatId
                    if (wasCurrent) {
                        // 当前对话被归档：界面消息清空，历史前缀也得一起清，
                        // 否则之后在这个空对话里发消息，会先把已归档的内容重新拼回来。
                        accumulator = StreamAccumulator()
                        historyPrefix = emptyList()
                    }
                    _state.update { s ->
                        val chat = s.chats.firstOrNull { it.id == chatId }
                        s.copy(
                            chats = s.chats.filterNot { it.id == chatId },
                            archivedChats = orderChats(
                                (listOfNotNull(chat?.copy(archived = true)) + s.archivedChats)
                                    .distinctBy { it.id },
                            ),
                            currentChatId = if (s.currentChatId == chatId) null else s.currentChatId,
                            messages = if (s.currentChatId == chatId) emptyList() else s.messages,
                        )
                    }
                    val archivedHint = Texts.get(R.string.chatvm_archived_name, name)
                    _notifications.tryEmit(archivedHint)
                    // 归档是少数几个服务端提供撤销的动作，给出一次撤销机会。
                    // unarchiveChat 幂等，重复点不会出错。
                    _undoOffers.tryEmit(
                        io.qwenpaw.node.ui.common.UndoOffer(archivedHint) {
                            unarchiveChat(chatId)
                        },
                    )
                }
                .onFailure { e ->
                    // 运行中的对话服务端会拒绝归档（409），这里给一句更直白的提示。
                    val msg = if (e is ApiException && e.code == 409) {
                        Texts.get(R.string.chatvm_archive_running)
                    } else {
                        friendly(e)
                    }
                    _state.update { it.copy(error = msg) }
                }
        }
    }

    fun unarchiveChat(chatId: String) {
        val conn = currentConnection ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.unarchiveChat(conn, chatId) } }
                .onSuccess { restored ->
                    _state.update { s ->
                        s.copy(
                            archivedChats = s.archivedChats.filterNot { it.id == chatId },
                            chats = orderChats(
                                (listOf(restored) + s.chats.filterNot { it.id == chatId })
                                    .distinctBy { it.id },
                            ),
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(error = friendly(e)) } }
        }
    }

    // ---------------- 批量操作 ----------------

    /** 批量归档。运行中的对话会被服务端跳过，结果里体现为 failed。 */
    fun batchArchive(chatIds: List<String>) {
        val conn = currentConnection ?: return
        if (chatIds.isEmpty()) return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.batchArchiveChats(conn, chatIds) } }
                .onSuccess { result ->
                    val okIds = result.succeeded.toSet()
                    if (_state.value.currentChatId in okIds) {
                        accumulator = StreamAccumulator()
                        historyPrefix = emptyList()
                    }
                    _state.update { s ->
                        val moved = s.chats.filter { it.id in okIds }
                        s.copy(
                            chats = s.chats.filterNot { it.id in okIds },
                            archivedChats = orderChats(
                                (moved.map { it.copy(archived = true) } + s.archivedChats)
                                    .distinctBy { it.id },
                            ),
                        )
                    }
                    val skipped = result.failed.size
                    val msg = if (skipped > 0) {
                        Texts.quantity(
                            R.plurals.chatvm_batch_archived_skipped,
                            okIds.size,
                            okIds.size,
                            skipped,
                        )
                    } else {
                        Texts.quantity(R.plurals.chatvm_batch_archived, okIds.size, okIds.size)
                    }
                    _notifications.tryEmit(msg)
                }
                .onFailure { e ->
                    val msg = if (e is ApiException && e.code == 409) {
                        Texts.get(R.string.chatvm_batch_archive_running)
                    } else {
                        friendly(e)
                    }
                    _state.update { it.copy(error = msg) }
                }
        }
    }

    /**
     * 批量恢复已归档对话。
     *
     * 服务端会跳过运行中的会话并回填 `failed`，因此提示按实际成功数量写，
     * 而不是「已恢复 N 个」——那样在部分失败时是在说假话。
     *
     * 成功后提供一次撤销：反向批量归档。归档是服务端少有的可撤销动作，
     * 恢复同样可以撤回，两边的不对称会让用户不敢用多选。
     */
    fun batchUnarchive(chatIds: List<String>) {
        val conn = currentConnection ?: return
        if (chatIds.isEmpty()) return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.batchUnarchiveChats(conn, chatIds) } }
                .onSuccess { result ->
                    val okIds = result.succeeded.toSet()
                    val restored = _state.value.archivedChats.filter { it.id in okIds }
                    _state.update { s ->
                        s.copy(
                            archivedChats = s.archivedChats.filterNot { it.id in okIds },
                            chats = orderChats(
                                (restored.map { it.copy(archived = false) } + s.chats)
                                    .distinctBy { it.id },
                            ),
                        )
                    }
                    val skipped = result.failed.size
                    val msg = if (skipped > 0) {
                        Texts.quantity(
                            R.plurals.chatvm_batch_restored_skipped,
                            okIds.size,
                            okIds.size,
                            skipped,
                        )
                    } else {
                        Texts.quantity(R.plurals.chatvm_batch_restored, okIds.size, okIds.size)
                    }
                    _notifications.tryEmit(msg)
                    if (okIds.isNotEmpty()) {
                        _undoOffers.tryEmit(
                            io.qwenpaw.node.ui.common.UndoOffer(
                                Texts.quantity(R.plurals.chatvm_batch_restored, okIds.size, okIds.size),
                            ) { batchArchive(okIds.toList()) },
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(error = friendly(e)) } }
        }
    }

    /** 批量删除。 */
    fun batchDelete(chatIds: List<String>) {
        val conn = currentConnection ?: return
        if (chatIds.isEmpty()) return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.batchDeleteChats(conn, chatIds) } }
                .onSuccess {
                    val removed = chatIds.toSet()
                    if (_state.value.currentChatId in removed) {
                        accumulator = StreamAccumulator()
                        historyPrefix = emptyList()
                    }
                    _state.update { s ->
                        s.copy(
                            chats = s.chats.filterNot { it.id in removed },
                            // 归档页也走这条路径批量删除，因此两份列表都要清。
                            archivedChats = s.archivedChats.filterNot { it.id in removed },
                            // 当前对话在被删之列就一起清空。
                            currentChatId = s.currentChatId?.takeUnless { it in removed },
                            messages = if (s.currentChatId in removed) emptyList() else s.messages,
                        )
                    }
                    runCatching {
                        withContext(Dispatchers.IO) {
                            chatIds.forEach { db.chatDao().clearMessages(instanceId, it) }
                        }
                    }.onFailure { handleCacheFailure(it) }
                    // 图标属于本机数据，服务端不知道它的存在，必须在这里清。
                    runCatching { chatIds.forEach { chatIconStore?.clear(instanceId, it) } }
                    _notifications.tryEmit(
                        Texts.quantity(R.plurals.chatvm_batch_deleted, chatIds.size, chatIds.size),
                    )
                }
                .onFailure { e -> _state.update { it.copy(error = friendly(e)) } }
        }
    }

    // ---------------- 置顶 ----------------

    fun togglePin(chatId: String) {
        val conn = currentConnection ?: return
        val current = _state.value.chats.firstOrNull { it.id == chatId }
            ?: _state.value.archivedChats.firstOrNull { it.id == chatId }
            ?: return
        val next = !current.pinned
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.setPinned(conn, chatId, next) } }
                .onSuccess { updated ->
                    _state.update { s ->
                        s.copy(
                            chats = orderChats(s.chats.map { if (it.id == updated.id) updated else it }),
                            archivedChats = orderChats(
                                s.archivedChats.map { if (it.id == updated.id) updated else it },
                            ),
                            currentChatPinned =
                            if (s.currentChatId == updated.id) updated.pinned else s.currentChatPinned,
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(error = friendly(e)) } }
        }
    }

    // ---------------- 分组 ----------------

    fun refreshGroups() {
        val conn = currentConnection ?: return
        val generation = bindGeneration
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.chatGroups(conn) } }
                .onSuccess { groups ->
                    if (generation != bindGeneration) return@onSuccess
                    _state.update { it.copy(groups = groups) }
                }
                .onFailure { e ->
                    // 失败也记一条：顶栏「移动到分组」的入口依赖 groups 非空，
                    // 这里静默失败会让那个菜单项凭空消失，排查时无从下手。
                    io.qwenpaw.node.log.RunLog.e(
                        io.qwenpaw.node.log.LogKind.NETWORK,
                        "ChatVM",
                        e,
                        Texts.get(R.string.chattail_group_load_failed),
                    )
                }
        }
    }

    fun setChatGroup(chatId: String, groupId: String?) {
        val conn = currentConnection ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.setChatGroup(conn, chatId, groupId) } }
                .onSuccess { updated ->
                    _state.update { s ->
                        s.copy(
                            chats = s.chats.map { if (it.id == updated.id) updated else it },
                            currentChatGroupId =
                            if (s.currentChatId == updated.id) updated.groupId else s.currentChatGroupId,
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(error = friendly(e)) } }
        }
    }

    /**
     * 新建分组。
     *
     * 成功后重新拉一次列表而不是本地追加：`order` 由服务端排，
     * 自己插一条会与真实顺序不一致，下次刷新又跳位置。
     */
    fun createGroup(name: String, onDone: (Boolean) -> Unit = {}) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val conn = currentConnection ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.createChatGroup(conn, trimmed) } }
                .onSuccess { created ->
                    _state.update { s ->
                        s.copy(
                            groups = s.groups + created,
                            error = Texts.get(
                                R.string.chatvm_group_created,
                                created.name.ifBlank { created.id },
                            ),
                        )
                    }
                    refreshGroups()
                    onDone(true)
                }
                .onFailure { e ->
                    _state.update { it.copy(error = friendly(e)) }
                    onDone(false)
                }
        }
    }

    /**
     * 重命名分组。
     *
     * 内置分组（`default` / `cron` / `subagents`）由服务端保护，客户端先拦一次：
     * 服务端会报错，但报错文案不会解释「这是内置分组」。
     */
    fun renameGroup(groupId: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        if (!isCustomGroup(groupId)) {
            _state.update { it.copy(error = Texts.get(R.string.chatvm_group_builtin_rename)) }
            return
        }
        val conn = currentConnection ?: return
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.updateChatGroup(conn, groupId, name = trimmed) }
            }
                .onSuccess { refreshGroups() }
                .onFailure { e -> _state.update { it.copy(error = friendly(e)) } }
        }
    }

    /**
     * 删除分组。组内对话由服务端重新归位到默认分组，因此删除后要重拉对话列表。
     */
    fun deleteGroup(groupId: String) {
        if (!isCustomGroup(groupId)) {
            _state.update { it.copy(error = Texts.get(R.string.chatvm_group_builtin_delete)) }
            return
        }
        val conn = currentConnection ?: return
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.deleteChatGroup(conn, groupId) }
            }
                .onSuccess {
                    refreshGroups()
                    refreshChats()
                }
                .onFailure { e -> _state.update { it.copy(error = friendly(e)) } }
        }
    }

    /**
     * 调整分组顺序：`delta` 为 -1 上移、+1 下移。
     *
     * 只在同权重的相邻分组之间交换，规则见 [ChatGrouping.moveGroup]。
     * 先乐观更新再发请求：分组表头只有几行，等一次往返再动会让人以为没点上；
     * 失败时按服务端列表回滚并提示。
     */
    fun moveGroup(groupId: String, delta: Int) {
        val conn = currentConnection ?: return
        val before = _state.value.groups
        val order = ChatGrouping.moveGroup(before, groupId, delta)
        if (order == before.map { it.id }) return
        // 乐观更新：按新顺序重排本地列表，order 字段先按新下标填，
        // 返回后会用服务端的真实值覆盖。
        val byId = before.associateBy { it.id }
        val optimistic = order.mapIndexedNotNull { index, id ->
            byId[id]?.copy(order = index)
        }
        _state.update { it.copy(groups = optimistic) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.reorderChatGroups(conn, order) }
            }
                .onSuccess { fresh -> _state.update { it.copy(groups = fresh) } }
                .onFailure { e ->
                    _state.update { it.copy(groups = before, error = friendly(e)) }
                }
        }
    }

    /** 是否为可编辑的自定义分组。 */
    private fun isCustomGroup(groupId: String): Boolean {
        val group = _state.value.groups.firstOrNull { it.id == groupId }
        // 查不到时按自定义处理：宁可让服务端报错，也不要错误地拦住用户的新分组。
        return group == null || group.kind == null || group.kind == CUSTOM_KIND
    }

    // ---------------- 思考模式 / 模型 ----------------

    fun refreshThinking() {
        val conn = currentConnection ?: return
        val chatId = _state.value.currentChatId
        scope.launch {
            val view = runCatching {
                withContext(Dispatchers.IO) {
                    if (chatId != null) {
                        api.chatThinking(conn, chatId)
                    } else {
                        // 尚未创建会话时取智能体默认，输入区的思考胶囊才有可显示的值。
                        api.chatThinkingDefault(conn)
                    }
                }
            }.getOrNull() ?: return@launch
            // 请求期间切了对话：这份视图属于上一个会话，不能写进新状态。
            if (_state.value.currentChatId != chatId) return@launch
            _state.update { s ->
                s.copy(
                    thinking = view,
                    contextMax = view.effectiveMaxInputLength ?: s.contextMax,
                    decisionModelConfigured = view.decisionModelConfigured,
                    // 第三方 backend 的模型标签由 harness 列表决定；
                    // qwenpaw 的对话 thinking 视图不能把它覆盖回 null。
                    currentModelLabel = if (s.agentBackend == "qwenpaw") {
                        view.modelName ?: view.model
                    } else {
                        s.currentModelLabel
                    },
                )
            }
        }
    }

    /**
     * 拉取可切换的模型列表。
     *
     * 只用 `GET /api/models` 的 `models` / `extra_models` / `discovered_models`
     * 三个数组，不调 `/api/models/{id}/pool`——本地部署下它返回空数组。
     * 未启用的供应商直接跳过：它们的模型即便列出来也用不了。
     */
    fun refreshModels() {
        val conn = currentConnection ?: return
        val backend = _state.value.agentBackend
        val generation = bindGeneration
        scope.launch {
            if (backend != "qwenpaw") {
                runCatching {
                    withContext(Dispatchers.IO) { api.harnessModels(conn, backend) }
                }.onSuccess { view ->
                    if (generation != bindGeneration) return@onSuccess
                    val choices = harnessModelChoices(view)
                    _state.update {
                        it.copy(
                            modelChoices = choices,
                            currentModelLabel = backendDefaultLabel(
                                choices,
                                it.currentModelLabel,
                            ),
                        )
                    }
                }.onFailure { e ->
                    if (generation != bindGeneration) return@onFailure
                    // 不静默回落到全局模型：那些模型在第三方后端上不可用。
                    _state.update { it.copy(modelChoices = emptyList(), error = friendly(e)) }
                }
                return@launch
            }
            runCatching { withContext(Dispatchers.IO) { api.providers(conn) } }
                .onSuccess { providers ->
                    if (generation != bindGeneration) return@onSuccess
                    // 合并规则与「设置 → 模型与提供商」同源，见 modelChoicesOf 的注释。
                    val choices = io.qwenpaw.node.ui.settings.modelChoicesOf(providers)
                    _state.update { it.copy(modelChoices = choices) }
                }
                .onFailure { e ->
                    if (generation != bindGeneration) return@onFailure
                    _state.update { it.copy(error = friendly(e)) }
                }
        }
    }

    /**
     * 为当前对话切换模型。
     *
     * 传 null 表示「跟随智能体默认」。**实测服务端不接受 null**：
     * `PUT /model` 带 `provider_id: null` 会返回 400（`Input should be a valid string`），
     * 带空串则报 `Model provider is unavailable`。因此恢复默认的做法是先读
     * `GET /api/models/active` 拿到全局默认，再显式 `PUT` 回去。
     */
    fun setModel(providerId: String?, model: String?) {
        val conn = currentConnection ?: return
        val chatId = _state.value.currentChatId ?: return
        val backend = _state.value.agentBackend
        val generation = bindGeneration
        fun stillOwner() =
            generation == bindGeneration && _state.value.currentChatId == chatId
        if (backend != "qwenpaw") {
            val target = model?.takeIf { it.isNotBlank() }
                ?: providerId?.takeIf { it.isNotBlank() }
                ?: return
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        api.setAgentBackendSettings(conn, agentId, target, null)
                    }
                }.onSuccess {
                    if (!stillOwner()) return@onSuccess
                    val label = _state.value.modelChoices
                        .firstOrNull { it.modelId == target }
                        ?.modelName
                        ?: target
                    _state.update { it.copy(currentModelLabel = label, error = null) }
                }.onFailure { e ->
                    if (!stillOwner()) return@onFailure
                    _state.update { it.copy(error = friendly(e)) }
                }
            }
            return
        }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val (p, m) = if (providerId.isNullOrBlank() || model.isNullOrBlank()) {
                        val active = api.activeModel(conn).activeLlm
                        active?.providerId to active?.model
                    } else {
                        providerId to model
                    }
                    if (p.isNullOrBlank() || m.isNullOrBlank()) {
                        throw IllegalStateException(Texts.get(R.string.chatvm_no_default_model))
                    }
                    api.setChatModel(conn, chatId, p, m)
                }
            }.onSuccess { view ->
                if (!stillOwner()) return@onSuccess
                _state.update {
                    it.copy(
                        thinking = view,
                        contextMax = view.effectiveMaxInputLength ?: it.contextMax,
                        decisionModelConfigured = view.decisionModelConfigured,
                        currentModelLabel = view.modelName ?: view.model,
                        error = null,
                    )
                }
            }.onFailure { e ->
                if (!stillOwner()) return@onFailure
                _state.update { it.copy(error = friendly(e)) }
            }
        }
    }

    // ---------------- 智能体配置 / 工作区 ----------------

    /** 读取智能体信息（名称与审批模式）。`approvalLevel` 是智能体级配置。 */
    fun refreshAgent(agentId: String) {
        val conn = currentConnection ?: return
        val generation = bindGeneration
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.agent(conn, agentId) } }
                .onSuccess { profile ->
                    if (generation != bindGeneration) return@onSuccess
                    _state.update {
                        it.copy(
                            agentName = profile.name,
                            approvalLevel = profile.approvalLevel,
                            agentBackend = profile.backend,
                        )
                    }
                    // 第三方后端的模型来自 harness，不是全局供应商列表。
                    if (profile.backend != "qwenpaw") refreshModels()
                }
        }
    }

    /**
     * 修改智能体审批模式。
     *
     * 影响**该智能体的全部对话**，不只是当前对话，因此界面上的说明要讲清楚范围。
     */
    fun setApprovalLevel(agentId: String, level: String) {
        val conn = currentConnection ?: return
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.setApprovalLevel(conn, agentId, level) }
            }.onSuccess { profile ->
                _state.update { it.copy(approvalLevel = profile.approvalLevel, error = null) }
            }.onFailure { e ->
                _state.update { it.copy(error = friendly(e)) }
            }
        }
    }

    /**
     * 读取当前会话生效的项目目录。
     *
     * 会话有覆盖时以 `project-dirs` 的首项为准，否则回落到智能体默认；
     * `source` 是服务端给出的来源标记，界面据此显示「仅本会话」。
     */
    fun refreshProjectDir() {
        val conn = currentConnection ?: return
        val chatId = _state.value.currentChatId
        val generation = bindGeneration
        scope.launch {
            if (chatId.isNullOrBlank()) {
                val pending = _state.value.pendingProjectDirs.firstOrNull()
                if (pending != null) {
                    if (generation != bindGeneration) return@launch
                    _state.update {
                        it.copy(
                            projectDir = ProjectDirDto(
                                path = pending.path,
                                name = pending.name,
                                exists = true,
                            ),
                            sessionProjectDirOverride = true,
                        )
                    }
                    return@launch
                }
            }
            val session = if (!chatId.isNullOrBlank()) {
                withContext(Dispatchers.IO) {
                    runCatching { api.chatProjectDirs(conn, chatId) }.getOrNull()
                }
            } else {
                null
            }
            val sessionDirs = if (
                session?.get("source")?.jsonPrimitive?.contentOrNull == "session"
            ) {
                parseWorkspaceDirs(session)
            } else {
                emptyList()
            }
            val primary = sessionDirs.firstOrNull()?.path
            val dir = if (primary != null) {
                ProjectDirDto(
                    path = primary,
                    name = primary.substringAfterLast('/'),
                    exists = true,
                )
            } else {
                withContext(Dispatchers.IO) {
                    runCatching { api.projectDirectory(conn) }.getOrNull()
                }
            }
            if (generation != bindGeneration) return@launch
            if (!chatId.isNullOrBlank() && _state.value.currentChatId != chatId) return@launch
            _state.update {
                it.copy(
                    projectDir = dir,
                    sessionProjectDirOverride = sessionDirs.isNotEmpty(),
                    sessionProjectDirs = sessionDirs,
                )
            }
        }
    }


    /** 每次从文件页打开工作区页前重置草稿，避免上次选择残留。 */
    fun resetWorkspacePickerDraft() {
        _state.update {
            it.copy(
                workspacePickerDraft = emptyList(),
                workspacePickerDraftSync = false,
                workspacePickerDraftPrepared = false,
                workspacePickerError = null,
            )
        }
    }

    /** 目录数据加载完成后初始化草稿；远端子页返回时不会覆盖已改内容。 */
    fun ensureWorkspacePickerDraft() {
        if (_state.value.workspacePickerDraftPrepared) return
        _state.update {
            it.copy(
                workspacePickerDraft = it.sessionProjectDirs.ifEmpty {
                    it.pendingProjectDirs.ifEmpty { it.agentProjectDirs }
                },
                workspacePickerDraftPrepared = true,
            )
        }
    }

    fun setWorkspaceDraftDirs(dirs: List<ChatWorkspaceDir>) {
        _state.update {
            it.copy(workspacePickerDraft = dirs.distinctBy { d -> d.path }.take(WORKSPACE_DIR_LIMIT))
        }
    }

    fun addWorkspaceDraftDir(path: String, label: String? = null, primary: Boolean = false) {
        val clean = path.trim()
        if (clean.isBlank()) return
        val next = _state.value.workspacePickerDraft
            .filterNot { it.path == clean }
            .toMutableList()
        val entry = ChatWorkspaceDir(clean, label)
        if (primary) next.add(0, entry) else next.add(entry)
        _state.update { it.copy(workspacePickerDraft = next.take(WORKSPACE_DIR_LIMIT)) }
    }

    fun setWorkspaceDraftSync(sync: Boolean) {
        _state.update { it.copy(workspacePickerDraftSync = sync) }
    }

    /** 清空草稿来源，避免应用/返回后下次打开仍显示旧值。 */
    fun clearWorkspacePickerDraft() {
        _state.update {
            it.copy(
                workspacePickerDraft = emptyList(),
                workspacePickerDraftSync = false,
                workspacePickerDraftPrepared = false,
            )
        }
    }

    /** 打开工作区选择弹层时读取会话、智能体目录与可选项目。 */
    suspend fun loadWorkspacePicker() {
        val conn = currentConnection ?: return
        _state.update {
            it.copy(
                workspacePickerLoading = true,
                workspacePickerLoaded = false,
                workspacePickerError = null,
            )
        }
        val chatId = _state.value.currentChatId
        val result = runCatching {
            withContext(Dispatchers.IO) {
                val agent = runCatching {
                    parseWorkspaceDirs(api.projectDirs(conn))
                }.getOrDefault(emptyList())
                val projects = runCatching {
                    parseWorkspaceProjects(api.listProjects(conn))
                }.getOrDefault(emptyList())
                val session = if (!chatId.isNullOrBlank()) {
                    runCatching { api.chatProjectDirs(conn, chatId) }.getOrNull()
                } else {
                    null
                }
                Triple(agent, projects, session)
            }
        }
        result.onSuccess { (agent, projects, session) ->
            val sessionDirs = if (
                session?.get("source")?.jsonPrimitive?.contentOrNull == "session"
            ) {
                parseWorkspaceDirs(session)
            } else {
                emptyList()
            }
            _state.update {
                it.copy(
                    agentProjectDirs = agent,
                    workspaceProjects = projects,
                    sessionProjectDirs = sessionDirs,
                    sessionProjectDirOverride = sessionDirs.isNotEmpty(),
                    workspacePickerLoading = false,
                    workspacePickerLoaded = true,
                )
            }
        }.onFailure { e ->
            _state.update {
                it.copy(
                    workspacePickerLoading = false,
                    workspacePickerLoaded = true,
                    workspacePickerError = friendly(e),
                )
            }
        }
    }

    /**
     * 保存工作区选择。
     *
     * 勾选同步时先写智能体默认，再写会话；第二步失败不回滚第一步，
     * 与 console 一致，错误文案会明确说明是部分成功。
     */
    suspend fun applyWorkspaceSelection(
        dirs: List<ChatWorkspaceDir>,
        syncToAgent: Boolean,
    ): Boolean {
        val conn = currentConnection ?: return false
        val normalized = dirs
            .filter { it.path.isNotBlank() }
            .distinctBy { it.path }
            .take(WORKSPACE_DIR_LIMIT)
        val chatId = _state.value.currentChatId
        _state.update { it.copy(workspacePickerBusy = true, workspacePickerError = null) }
        var agentSynced = false
        return try {
            // 两步写入一旦开始就完成，避免页面退出把会话覆盖留在半写状态。
            withContext(Dispatchers.IO + NonCancellable) {
                if (syncToAgent) {
                    if (normalized.isEmpty()) {
                        api.resetProjectDirs(conn)
                    } else {
                        api.setProjectDirs(conn, normalized.map { it.path to it.label })
                    }
                    agentSynced = true
                }
                if (chatId.isNullOrBlank()) {
                    _state.update {
                        it.copy(
                            pendingProjectDirs = normalized,
                            sessionProjectDirs = emptyList(),
                            sessionProjectDirOverride = normalized.isNotEmpty(),
                        )
                    }
                } else if (normalized.isEmpty()) {
                    api.clearChatProjectDirs(conn, chatId)
                    _state.update {
                        it.copy(
                            sessionProjectDirs = emptyList(),
                            sessionProjectDirOverride = false,
                            pendingProjectDirs = emptyList(),
                        )
                    }
                } else {
                    api.setChatProjectDirs(conn, chatId, normalized.map { it.path to it.label })
                    _state.update {
                        it.copy(
                            sessionProjectDirs = normalized,
                            sessionProjectDirOverride = true,
                            pendingProjectDirs = emptyList(),
                        )
                    }
                }
            }
            if (agentSynced) {
                _state.update { it.copy(agentProjectDirs = normalized) }
            }
            _state.update { it.copy(workspacePickerBusy = false) }
            refreshProjectDir()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    agentProjectDirs = if (agentSynced) normalized else it.agentProjectDirs,
                    workspacePickerBusy = false,
                    workspacePickerError = if (agentSynced) {
                        Texts.get(R.string.chatdir_partial_sync_error)
                    } else {
                        friendly(e)
                    },
                )
            }
            false
        } finally {
            _state.update { it.copy(workspacePickerBusy = false) }
        }
    }

    /** 清除会话覆盖，恢复跟随智能体默认；不修改智能体默认目录。 */
    suspend fun clearWorkspaceOverride(): Boolean {
        val conn = currentConnection ?: return false
        val chatId = _state.value.currentChatId
        _state.update { it.copy(workspacePickerBusy = true, workspacePickerError = null) }
        return try {
            withContext(Dispatchers.IO + NonCancellable) {
                if (!chatId.isNullOrBlank()) api.clearChatProjectDirs(conn, chatId)
            }
            _state.update {
                it.copy(
                    sessionProjectDirs = emptyList(),
                    sessionProjectDirOverride = false,
                    pendingProjectDirs = emptyList(),
                    workspacePickerBusy = false,
                )
            }
            refreshProjectDir()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update {
                it.copy(workspacePickerBusy = false, workspacePickerError = friendly(e))
            }
            false
        } finally {
            _state.update { it.copy(workspacePickerBusy = false) }
        }
    }

    /** 新建对话时把暂存目录写入该对话；失败时保留暂存，不阻塞发消息。 */
    private suspend fun flushPendingWorkspace(conn: Connection, chatId: String): Boolean {
        val pending = _state.value.pendingProjectDirs
        if (pending.isEmpty()) return true
        return runCatching {
            withContext(Dispatchers.IO) {
                api.setChatProjectDirs(conn, chatId, pending.map { it.path to it.label })
            }
        }.onSuccess {
            val primary = pending.first()
            _state.update {
                it.copy(
                    sessionProjectDirs = pending,
                    sessionProjectDirOverride = true,
                    pendingProjectDirs = emptyList(),
                    projectDir = ProjectDirDto(
                        path = primary.path,
                        name = primary.name,
                        exists = true,
                    ),
                )
            }
        }.onFailure { e ->
            _state.update { it.copy(workspacePickerError = friendly(e)) }
        }.isSuccess
    }

    /** 为当前会话单独指定项目目录；传 null 恢复跟随智能体默认。 */
    fun setSessionProjectDir(path: String?) {
        val conn = currentConnection ?: return
        val chatId = _state.value.currentChatId ?: return
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    if (path == null) {
                        api.clearChatProjectDirs(conn, chatId)
                    } else {
                        api.setChatProjectDirs(conn, chatId, listOf(path to null))
                    }
                }
            }.onSuccess {
                refreshProjectDir()
            }.onFailure { e ->
                val msg = if (e is ApiException && e.code == 400) {
                    Texts.get(R.string.chatvm_project_dir_invalid)
                } else {
                    friendly(e)
                }
                _state.update { it.copy(error = msg) }
            }
        }
    }

    /**
     * 浏览服务端上的目录。
     *
     * 失败返回 null 而不是写全局错误：这里的调用发生在弹窗里，
     * 提示放在弹窗内更合适，也不该把输入条上方的错误条拉出来。
     */
    suspend fun browseProjectDirs(
        path: String,
        showHidden: Boolean = true,
    ): io.qwenpaw.node.data.model.BrowseDirsDto? {
        val conn = currentConnection ?: return null
        return runCatching {
            withContext(Dispatchers.IO) { api.browseDirs(conn, path, showHidden) }
        }.getOrNull()
    }

    /** 远端选择页的文件列表；root 取 project/workspace，文件路径为相对路径。 */
    suspend fun browseWorkspaceTree(
        root: String,
        path: String?,
        scope: io.qwenpaw.node.data.remote.WorkspaceRequestScope?,
    ): io.qwenpaw.node.data.model.WorkspaceTreeDto? {
        val conn = currentConnection ?: return null
        return runCatching {
            withContext(Dispatchers.IO) {
                api.workspaceTree(conn, root, path, null, 200, scope)
            }
        }.getOrNull()
    }

    /** 在浏览中的目录下新建子目录；成功返回 true。 */
    suspend fun createBrowsedDir(parent: String, name: String): Boolean {
        val conn = currentConnection ?: return false
        return runCatching {
            withContext(Dispatchers.IO) { api.createBrowsedDir(conn, parent, name) }
        }.isSuccess
    }

    /** 切换工作区目录。`path` 为 null 时恢复工作区默认目录。 */
    fun setProjectDir(path: String?) {
        val conn = currentConnection ?: return
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.setProjectDirectory(conn, path) }
            }.onSuccess { dir ->
                _state.update { it.copy(projectDir = dir, error = null) }
            }.onFailure { e ->
                // 服务端对不存在的路径返回 400，原文是英文，这里给出更直白的说明。
                val msg = if (e is ApiException && e.code == 400) {
                    Texts.get(R.string.chatvm_project_dir_invalid)
                } else {
                    friendly(e)
                }
                _state.update { it.copy(error = msg) }
            }
        }
    }

    fun setThinking(level: String, budgetTokens: Long? = null) {
        val conn = currentConnection ?: return
        val chatId = _state.value.currentChatId ?: return
        val generation = bindGeneration
        fun stillOwner() =
            generation == bindGeneration && _state.value.currentChatId == chatId
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.setChatThinking(conn, chatId, level, budgetTokens) }
            }.onSuccess { view ->
                if (!stillOwner()) return@onSuccess
                _state.update { it.copy(thinking = view, error = null) }
            }.onFailure { e ->
                if (!stillOwner()) return@onFailure
                val msg = if (e is ApiException && e.code == 422) {
                    Texts.get(R.string.chatvm_thinking_unsupported)
                } else {
                    friendly(e)
                }
                _state.update { it.copy(error = msg) }
            }
        }
    }

    // ---------------- 导出 / 复制 ----------------

    /** 把整段对话拼成 Markdown 文本，供复制或导出。 */
    fun exportMarkdown(): String =
        markdownOf(_state.value.currentChatName, _state.value.messages)

    /** 把给定标题与消息列表拼成 Markdown（列表页复制全部也复用）。 */
    fun markdownOf(title: String, messages: List<ChatMessage>): String = buildString {
        append(
            Texts.get(
                R.string.chattail_export_title,
                title.ifBlank { Texts.get(R.string.chattail_export_default_title) },
            ),
        )
        messages.forEach { message ->
            when (message.kind) {
                ChatMessage.Kind.TEXT -> {
                    append(
                        if (message.role == Role.USER) {
                            Texts.get(R.string.chattail_export_user)
                        } else {
                            Texts.get(R.string.chattail_export_assistant)
                        },
                    )
                    append("\n\n").append(message.text).append("\n\n")
                }

                ChatMessage.Kind.IMAGE -> append(
                    Texts.get(R.string.chattail_export_image, message.imageUrl.orEmpty()),
                )

                ChatMessage.Kind.TOOL -> {
                    append(Texts.get(R.string.chattail_export_tool, message.tool?.name.orEmpty()))
                    append(
                        if (message.tool?.done == true) {
                            Texts.get(R.string.chattail_export_done)
                        } else {
                            Texts.get(R.string.chattail_export_running)
                        },
                    )
                    append("\n\n")
                }

                ChatMessage.Kind.REASONING -> {
                    append(Texts.get(R.string.chattail_export_reasoning))
                    append(message.text).append("\n\n</details>\n\n")
                }
            }
        }
    }

    // ---------------- 工具函数 ----------------

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    /**
     * 读取服务端后台策略。
     *
     * 只影响工具卡片的措辞，不需要覆盖错误：读不到时保持 null，
     * 界面按「不会自动转后台」的说法展示，这比断言一个未确认的行为安全。
     */
    private fun refreshOffloadPolicy() {
        val conn = currentConnection ?: return
        val generation = bindGeneration
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.offloadPolicy(conn) } }
                .onSuccess { policy ->
                    if (generation != bindGeneration) return@onSuccess
                    _state.update { it.copy(offloadAction = policy.defaultAction) }
                }
        }
    }

    /**
     * 发起一次全文检索，从第一页开始。
     *
     * 空白关键词直接清空结果，不请求服务端：插件对空 `q` 返回 400，
     * 那不是用户需要看到的错误。
     */
    fun search(q: String) {
        val keyword = q.trim()
        searchJob?.cancel()
        if (keyword.isEmpty()) {
            _search.value = SearchUiState()
            return
        }
        _search.value = SearchUiState(query = keyword, loading = true, nextCursor = 0)
        searchJob = scope.launch { runSearch(keyword, 0, append = false) }
    }

    /** 追加下一页。游标为 `null` 或正在加载时不重复请求。 */
    fun loadMoreSearch() {
        val current = _search.value
        val cursor = current.nextCursor ?: return
        if (current.loading || current.query.isEmpty()) return
        searchJob?.cancel()
        _search.update { it.copy(loading = true, error = null) }
        searchJob = scope.launch { runSearch(current.query, cursor, append = true) }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _search.value = SearchUiState()
    }

    private suspend fun runSearch(keyword: String, cursor: Int, append: Boolean) {
        val conn = currentConnection
        if (conn == null) {
            _search.update { it.copy(loading = false, error = Texts.get(R.string.chatvm_search_not_connected)) }
            return
        }
        val result = runCatching {
            withContext(Dispatchers.IO) { api.pluginSearch(conn, keyword, SEARCH_PAGE_SIZE, cursor) }
        }
        result.onSuccess { page ->
            _search.update { state ->
                state.copy(
                    loading = false,
                    error = null,
                    items = if (append) state.items + page.items else page.items,
                    nextCursor = page.nextCursor,
                    total = page.total,
                )
            }
        }.onFailure { failure ->
            _search.update {
                it.copy(
                    loading = false,
                    error = Texts.get(
                        R.string.chatvm_search_failed,
                        failure.message ?: failure.javaClass.simpleName,
                    ),
                )
            }
        }
    }

    /**
     * 从检索结果打开对话，并要求滚动到命中的那条消息。
     *
     * [sessionId] 是插件返回的 `history.db` 会话标识，不是对话 `id`，先在这里换成
     * 对话 `id`。一个 `session_id` 可能对应多个对话（Web 端历史），此时取列表里
     * 最新的那个：`history.db` 本身不含对话分支信息，无法再细分。
     *
     * [msgId] 是 `original_id`，不是消息 `id`。定位由聊天页在历史加载完成后执行，
     * 定位完调 [clearPendingScroll]。
     */
    fun openChatAtMessage(sessionId: String, msgId: String) {
        val chats = _state.value.chats + _state.value.archivedChats
        val chatId = resolveChatId(chats, sessionId)
        _state.update { it.copy(pendingScrollMessageId = msgId) }
        openChat(chatId)
    }

    fun clearPendingScroll() {
        if (_state.value.pendingScrollMessageId == null) return
        _state.update { it.copy(pendingScrollMessageId = null) }
    }

    /**
     * 打开对话。
     *
     * [reloadHistory] 为 false 时只同步标题与运行状态，不再重复拉历史，
     * 避免刷新列表时把消息列表清空重建。
     */
    fun openChat(
        chatId: String,
        reloadHistory: Boolean = true,
        preservePending: Boolean = false,
    ) {
        val conn = currentConnection ?: return
        if (chatId.isNotBlank()) {
            outputMonitor?.recordEntered(chatId, chatNameOf(chatId))
        }
        if (!preservePending) {
            _state.update { it.copy(pendingProjectDirs = emptyList()) }
        }
        if (!reloadHistory && chatId == _state.value.currentChatId) {
            _state.update {
                val chat = it.chats.firstOrNull { c -> c.id == chatId }
                it.copy(
                    currentChatName = chat?.name ?: it.currentChatName,
                    currentChatPinned = chat?.pinned ?: it.currentChatPinned,
                    currentChatGroupId = chat?.groupId ?: it.currentChatGroupId,
                )
            }
            // 列表刷新会走这条捷径；bind 已停掉轮询与流，这里必须补回，
            // 否则同一个对话看起来仍在生成却不再更新。
            if (_state.value.running) attachRunningStream(chatId)
            startPolling()
            return
        }
        streamJob?.cancel()
        openJob?.cancel()
        closeToolStream()
        val generation = bindGeneration
        val ownerChatId = chatId
        fun stillCurrent(): Boolean =
            generation == bindGeneration && _state.value.currentChatId == ownerChatId
        // 重新进入前先把当前视图落一次盘。运行中的对话在服务端历史里是空的，
        // 只靠 finishRun 写缓存的话，切到别的对话再返回就只剩服务端那份空历史。
        //
        // 写入放在下面的协程里、且在读缓存之前完成：两处都用 scope.launch 的话，
        // 「写上一个对话」与「读这一对话」会竞争，切走再回来仍可能读到旧缓存。
        val previousId = _state.value.currentChatId
        val previousMessages = _state.value.messages
        val ownerInstanceId = instanceId
        val known = _state.value.chats.firstOrNull { it.id == chatId }
            ?: _state.value.archivedChats.firstOrNull { it.id == chatId }
        val switchingChat = previousId != chatId
        _state.update {
            it.copy(
                currentChatId = chatId,
                loading = true,
                error = null,
                currentChatPinned = known?.pinned ?: false,
                currentChatGroupId = known?.groupId,
                thinking = null,
                contextUsage = if (switchingChat) 0.0 else it.contextUsage,
                contextTokens = if (switchingChat) 0L else it.contextTokens,
                contextMax = if (switchingChat) 0L else it.contextMax,
                pendingOffline = if (switchingChat) null else it.pendingOffline,
                offlineRecoveryPrompt = if (switchingChat) false else it.offlineRecoveryPrompt,
            )
        }

        openJob = scope.launch {
            if (!previousId.isNullOrBlank() && previousMessages.isNotEmpty()) {
                persistMessages(ownerInstanceId, previousId, previousMessages)
            }
            if (!stillCurrent()) return@launch
            if (chatId.isEmpty()) {
                // 新对话：不请求历史，直接进入可输入状态。
                if (!stillCurrent()) return@launch
                accumulator = StreamAccumulator()
                historyPrefix = emptyList()
                _state.update {
                    it.copy(
                        loading = false,
                        messages = emptyList(),
                        running = false,
                        currentChatName = "",
                        pendingApprovals = emptyList(),
                    )
                }
                restorePendingSend(chatId)
                startPolling()
                return@launch
            }

            val history = runCatching { withContext(Dispatchers.IO) { api.chat(conn, chatId) } }
            if (!stillCurrent()) return@launch
            val mapped = history.getOrNull()?.let {
                withContext(Dispatchers.Default) { HistoryMapper.map(it) }
            }
            val status = history.getOrNull()?.status
            val name = known?.name.orEmpty()
            val cachedMessages = withContext(Dispatchers.IO) {
                db.chatDao().messagesOnce(instanceId, chatId).map { entity ->
                    val cachedAttachments = entity.payload
                        ?.takeIf { it.startsWith(ATTACHMENT_CACHE_PREFIX) }
                        ?.let { raw ->
                            runCatching {
                                Json.parseToJsonElement(raw.removePrefix(ATTACHMENT_CACHE_PREFIX)).jsonArray.map { item ->
                                    val obj = item.jsonObject
                                    ChatAttachment(
                                        id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                                        url = obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                                        fileName = io.qwenpaw.node.data.stream.normalizeAttachmentName(
                                            obj["fileName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                                            obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                                        ),
                                        sizeBytes = obj["sizeBytes"]?.jsonPrimitive?.contentOrNull?.toLongOrNull(),
                                        mimeType = obj["mimeType"]?.jsonPrimitive?.contentOrNull,
                                        isImage = obj["isImage"]?.jsonPrimitive?.booleanOrNull == true,
                                    )
                                }
                            }.getOrDefault(emptyList())
                        }.orEmpty()
                    val cachedError = entity.payload
                        ?.takeIf { it.startsWith(ERROR_CACHE_PREFIX) }
                        ?.let { raw ->
                            runCatching {
                                Json.parseToJsonElement(raw.removePrefix(ERROR_CACHE_PREFIX)).jsonObject
                            }.getOrNull()
                        }
                    val cachedRetryAttachments = cachedError?.get("retryAttachments")
                        ?.let { element -> runCatching { element.jsonArray }.getOrNull() }
                        ?.mapNotNull { item ->
                            runCatching {
                                val obj = item.jsonObject
                                ChatAttachment(
                                    id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                                    url = obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                                    fileName = io.qwenpaw.node.data.stream.normalizeAttachmentName(
                                        obj["fileName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                                        obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                                    ),
                                    sizeBytes = obj["sizeBytes"]?.jsonPrimitive?.contentOrNull?.toLongOrNull(),
                                    mimeType = obj["mimeType"]?.jsonPrimitive?.contentOrNull,
                                    isImage = obj["isImage"]?.jsonPrimitive?.booleanOrNull == true,
                                )
                            }.getOrNull()
                        }
                        .orEmpty()
                    ChatMessage(
                        id = entity.id,
                        role = io.qwenpaw.node.data.stream.Role.valueOf(entity.role),
                        kind = ChatMessage.Kind.valueOf(entity.kind),
                        text = entity.text,
                        attachments = cachedAttachments,
                        error = cachedError?.get("message")?.jsonPrimitive?.contentOrNull,
                        errorCode = cachedError?.get("code")?.jsonPrimitive?.contentOrNull,
                        retryText = cachedError?.get("retryText")?.jsonPrimitive?.contentOrNull,
                        retryAttachments = cachedRetryAttachments,
                        imageUrl = entity.payload?.takeIf {
                            ChatMessage.Kind.valueOf(entity.kind) == ChatMessage.Kind.IMAGE
                        },
                    )
                    }
                }

            if (!stillCurrent()) return@launch

            if (mapped != null) {
                // 服务端在对话运行期间不返回历史消息，此时不能把本地视图当成空会话。
                // 否则刷新、切换对话再返回、进程被杀后重开，都只能看到后续增量，
                // 用户自己发的那条消息与已经生成的内容会全部消失。
                val localView = localViewForSwitch(previousId, chatId, previousMessages)
                val initial = historyOnReopen(
                    server = mapped,
                    local = localView,
                    cached = cachedMessages,
                    running = status == "running",
                )
                accumulator = StreamAccumulator()
                // 历史留在独立的前缀里，后续流式增量只追在它后面。
                historyPrefix = initial
                updateLink(LinkState.ONLINE)
                _state.update {
                    it.copy(
                        loading = false,
                        messages = initial,
                        currentChatName = name,
                        running = status == "running",
                    )
                }
                history.getOrNull()?.let(::restoreContextUsage)
                // 空历史不要写缓存：那是「服务端还没落库」，不是「用户删光了消息」。
                if (initial.isNotEmpty()) cacheMessages(chatId, initial)
                loadDraft(chatId)
                refreshOffloadPolicy()
                if (status == "running") {
                    outputMonitor?.markRunning(chatId, name.ifBlank { chatNameOf(chatId) })
                    attachRunningStream(chatId)
                }
            } else {
                // 离线：回退到本地缓存。
                val failure = history.exceptionOrNull()
                // 解析失败不等于连不上。服务端返回了 200，只是响应形状与本端不一致；
                // 把它当成「无法连接服务器」会把排查方向引到网络上。
                val decodeFailure = failure is SerializationException
                failure?.let {
                    io.qwenpaw.node.log.RunLog.e(
                        io.qwenpaw.node.log.LogKind.NETWORK,
                        "ChatVM",
                        it,
                        if (decodeFailure) {
                            Texts.get(R.string.chattail_log_history_parse_failed, chatId)
                        } else {
                            Texts.get(R.string.chattail_log_history_fetch_failed, chatId)
                        },
                    )
                }
                if (!decodeFailure) updateLink(LinkState.OFFLINE)
                // 缓存同样是「已有历史」，之后发消息不能把它冲掉。
                // 进入新对话前必须重置流式累加器，否则 restorePendingSend 会把
                // 上一个对话的增量拼进当前视图，造成重复 id 或串台。
                accumulator = StreamAccumulator()
                historyPrefix = cachedMessages
                _state.update {
                    it.copy(
                        loading = false,
                        messages = cachedMessages,
                        currentChatName = name,
                        error = if (decodeFailure) {
                            Texts.get(R.string.chatvm_history_decode_failed)
                        } else {
                            Texts.get(R.string.chatvm_history_offline)
                        },
                    )
                }
                loadDraft(chatId)
            }
            restorePendingSend(chatId)
            refreshProjectDir()
            refreshThinking()
            refreshModels()
            startPolling()
        }
    }

    fun createChat() {
        val conn = currentConnection ?: return
        scope.launch {
            val sessionId = "mobile-" + UUID.randomUUID().toString().take(8)
            // 手动新建同样写入占位名：首条消息发出后服务端才会生成标题，
            // 而它的判断起点正是这个占位名。
            val chat = runCatching {
                withContext(Dispatchers.IO) {
                    api.createChat(conn, NEW_CHAT_NAME, sessionId, userId, placeholder = true)
                }
            }.getOrElse { e ->
                _state.update { it.copy(error = friendly(e)) }
                return@launch
            }
            // 暂存工作区必须在对话对用户可见前写入，否则文件页会用旧目录。
            flushPendingWorkspace(conn, chat.id)
            placeholderNames[chat.id] = NEW_CHAT_NAME
            // 不要在这里先把 currentChatId 改成新 id：openChat 靠它判断
            // 「上一份视图属于哪个对话」。提前改掉会让上一个对话的内容
            // 被当成新对话的本地视图，界面停在原对话上，缓存也被写脏。
            _state.update {
                it.copy(chats = listOf(chat) + it.chats, pendingEmptyChatId = chat.id)
            }
            openChat(chat.id, preservePending = true)
        }
    }

    fun renameChat(chatId: String, name: String) {
        val conn = currentConnection ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.renameChat(conn, chatId, name) } }
                .onSuccess { updated ->
                    _state.update { s ->
                        s.copy(
                            chats = s.chats.map { if (it.id == updated.id) updated else it },
                            currentChatName = if (s.currentChatId == updated.id) updated.name else s.currentChatName,
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(error = friendly(e)) } }
        }
    }

    fun deleteChat(chatId: String) {
        val conn = currentConnection ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.deleteChat(conn, chatId) } }
                .onSuccess {
                    _state.update { s ->
                        val remaining = s.chats.filterNot { it.id == chatId }
                        s.copy(
                            chats = remaining,
                            pendingEmptyChatId = s.pendingEmptyChatId?.takeUnless { it == chatId },
                        )
                    }
                    runCatching {
                        withContext(Dispatchers.IO) {
                            db.chatDao().clearMessages(instanceId, chatId)
                            db.chatDao().deletePendingSend(instanceId, agentId, chatId)
                        }
                    }.onFailure { handleCacheFailure(it) }
                    runCatching { chatIconStore?.clear(instanceId, chatId) }
                    outputMonitor?.removeChat(chatId)
                    val next = _state.value.chats.firstOrNull()
                    if (next != null) openChat(next.id) else {
                        accumulator = StreamAccumulator()
                        historyPrefix = emptyList()
                        _state.update { it.copy(currentChatId = null, messages = emptyList()) }
                    }
                }
                .onFailure { e -> _state.update { it.copy(error = friendly(e)) } }
        }
    }

    /**
     * 退出时删除一个本次创建、没有任何内容的对话。
     *
     * 与 [deleteChat] 不同：不自动切换到下一个对话——调用方紧接着会离开聊天页。
     */
    fun deleteChatOnExit(chatId: String) {
        val conn = currentConnection ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.deleteChat(conn, chatId) } }
                .onSuccess {
                    _state.update { s ->
                        s.copy(
                            chats = s.chats.filterNot { it.id == chatId },
                            pendingEmptyChatId = null,
                        )
                    }
                    runCatching {
                        withContext(Dispatchers.IO) {
                            db.chatDao().clearMessages(instanceId, chatId)
                            db.chatDao().deletePendingSend(instanceId, agentId, chatId)
                        }
                    }.onFailure { handleCacheFailure(it) }
                    runCatching { chatIconStore?.clear(instanceId, chatId) }
                    outputMonitor?.removeChat(chatId)
                }
                .onFailure { e -> _state.update { it.copy(error = friendly(e)) } }
        }
    }

    fun updateDraft(text: String) {
        _state.update { it.copy(draft = text, draftSelection = TextRange(text.length)) }
        persistDraft(text)
    }

    /** 输入框逐键回调：文本与选区一起写回，折叠或展开后能恢复原位。 */
    fun updateDraftValue(value: TextFieldValue) {
        _state.update { it.copy(draft = value.text, draftSelection = value.selection) }
        persistDraft(value.text)
    }

    private fun persistDraft(text: String) {
        val chatId = _state.value.currentChatId ?: return
        saveDebounce?.cancel()
        saveDebounce = scope.launch {
            runCatching {
            delay(400)
            withContext(Dispatchers.IO) {
                if (text.isBlank()) {
                    db.chatDao().deleteDraft(instanceId, chatId)
                } else {
                    db.chatDao().saveDraft(
                        DraftEntity(
                            key = "$instanceId:$chatId",
                            instanceId = instanceId,
                            chatId = chatId,
                            text = text,
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                }
            }
            }.onFailure { handleCacheFailure(it) }
        }
    }

    private fun loadDraft(chatId: String) {
        if (chatId.isBlank()) {
            _state.update { it.copy(draft = "", draftSelection = TextRange.Zero) }
            return
        }
        scope.launch {
            val generation = bindGeneration
            val draft = withContext(Dispatchers.IO) { db.chatDao().draft(instanceId, chatId) }
            if (generation != bindGeneration || _state.value.currentChatId != chatId) return@launch
            val text = draft?.text.orEmpty()
            _state.update { it.copy(draft = text, draftSelection = TextRange(text.length)) }
        }
    }

    // ---------------- 发送 ----------------

    fun addAttachment(attachment: ChatAttachment) {
        _state.update { it.copy(attachments = it.attachments + attachment) }
    }

    fun removeAttachment(url: String) {
        _state.update { it.copy(attachments = it.attachments.filterNot { item -> item.url == url }) }
    }

    fun send(text: String = _state.value.draft) {
        val trimmed = text.trim()
        val attachments = _state.value.attachments
        if (trimmed.isEmpty() && attachments.isEmpty()) return
        if (_state.value.pendingOffline != null) {
            _notifications.tryEmit(Texts.get(R.string.chat_offline_pending_block))
            return
        }
        if (_state.value.running) {
            sendSteer(trimmed)
            return
        }
        val conn = currentConnection ?: return
        if (!networkOnline && attachments.isEmpty() && trimmed.isNotBlank()) {
            queueOfflineSend(_state.value.currentChatId.orEmpty(), trimmed)
            return
        }
        beginSend(conn, trimmed, attachments)
    }

    private fun beginSend(conn: Connection, trimmed: String, attachments: List<ChatAttachment>) {
        var chatId = _state.value.currentChatId
        val generation = bindGeneration
        // 先把用户自己要发的内容画到界面上，再去请求网络。
        //
        // 此前这一步发生在 `startRun` 内部，而 `startRun` 之前还要先等 `createChat`
        // 往返一次；没有当前对话时，这段时间界面完全不响应，看起来像发送失败。
        // 回显放在这里，点下「发送」的同一帧就能看到自己的消息。
        val echoed = echoUser(text = trimmed, attachments = attachments)

        scope.launch {
            if (chatId.isNullOrBlank()) {
                val sessionId = "mobile-" + UUID.randomUUID().toString().take(8)
                val placeholder = trimmed.take(20).ifBlank {
                    attachments.firstOrNull()?.displayName?.take(20)?.takeIf { it.isNotBlank() }
                        ?: Texts.get(R.string.chat_attachment_placeholder)
                }
                val created = runCatching {
                    // placeholder = true 才会让服务端在首轮结束后生成标题，
                    // 详见 QwenPawApi.createChat 的注释。
                    withContext(Dispatchers.IO) {
                        api.createChat(conn, placeholder, sessionId, userId, placeholder = true)
                    }
                }.getOrElse { e ->
                    if (generation != bindGeneration) return@launch
                    // 纯文本且请求明确未写出（DNS/连接拒绝等）：撤下回显，改为待发送气泡，
                    // 网络恢复后再确认发送，不产生服务端重复消息。
                    if (attachments.isEmpty() && trimmed.isNotBlank() &&
                        classifySendFailure(e) == SendPhase.NEVER_SENT
                    ) {
                        accumulator.rollback(echoed)
                        queueOfflineSend(chatId.orEmpty(), trimmed)
                        return@launch
                    }
                    // 建对话失败：请求从未离开设备，撤回刚才的回显，改用错误气泡承载原文，
                    // 由它提供「重试」。留着回显会让用户以为消息已送达。
                    accumulator.rollback(echoed)
                    accumulator.appendError(friendly(e), retryText = trimmed, retryAttachments = attachments)
                    _state.update {
                        it.copy(messages = mergedMessages(), error = friendly(e), running = false)
                    }
                    return@launch
                }
                if (generation != bindGeneration) return@launch
                chatId = created.id
                placeholderNames[created.id] = placeholder
                outputMonitor?.recordEntered(created.id, placeholder)
                flushPendingWorkspace(conn, created.id)
                _state.update { it.copy(chats = listOf(created) + it.chats, currentChatId = created.id) }
                io.qwenpaw.node.log.RunLog.d(
                    io.qwenpaw.node.log.LogKind.STREAM,
                    "ChatVM",
                    Texts.get(R.string.chattail_log_new_chat, created.id),
                )
            } else {
                // 复用路径也记一条：这条日志是判断「发消息为何新建对话」现场的直接依据。
                io.qwenpaw.node.log.RunLog.d(
                    io.qwenpaw.node.log.LogKind.STREAM,
                    "ChatVM",
                    Texts.get(R.string.chattail_log_reuse_chat, chatId),
                )
            }
            startRun(conn, chatId, trimmed, attachments, echoed)
        }
    }

    /** 保存一条纯文本待发记录并显示唯一「等待网络」用户气泡。 */
    private fun queueOfflineSend(chatIdKey: String, text: String) {
        if (text.isBlank() || _state.value.pendingOffline != null) return
        val ownerInstance = instanceId
        val ownerAgent = agentId
        val generation = bindGeneration
        val now = System.currentTimeMillis()
        val pending = PendingOfflineSend(chatId = chatIdKey, text = text, createdAt = now)
        pendingOfflineRevision++
        // 待发记录会清空输入框；必须先停掉仍在防抖中的草稿写入，否则它稍后会把
        // 刚清空的草稿重新写回本地，下次进入对话又看到已发送的文字。
        saveDebounce?.cancel()
        saveDebounce = null
        _state.update {
            it.copy(
                pendingOffline = pending,
                offlineRecoveryPrompt = false,
                draft = "",
                draftSelection = TextRange.Zero,
                attachments = emptyList(),
                pendingEmptyChatId = null,
                running = false,
                error = null,
            )
        }
        _state.update { it.copy(messages = mergedMessages()) }
        scope.launch {
            runCatching { withContext(Dispatchers.IO) {
                db.chatDao().savePendingSend(
                    PendingSendEntity(
                        instanceId = ownerInstance,
                        agentId = ownerAgent,
                        chatId = chatIdKey,
                        text = text,
                        createdAt = now,
                    ),
                )
                if (chatIdKey.isNotBlank()) {
                    db.chatDao().deleteDraft(ownerInstance, chatIdKey)
                }
            } }.onFailure { handleCacheFailure(it) }
            if (generation != bindGeneration) return@launch
        }
    }

    private suspend fun restorePendingSend(chatIdKey: String) {
        val ownerInstance = instanceId
        val ownerAgent = agentId
        val generation = bindGeneration
        val revision = pendingOfflineRevision
        val entity = withContext(Dispatchers.IO) {
            db.chatDao().pendingSend(ownerInstance, ownerAgent, chatIdKey)
        }
        if (generation != bindGeneration || revision != pendingOfflineRevision) return
        if (_state.value.currentChatId.orEmpty() != chatIdKey) return
        // 读库期间用户可能已经发了新的待发消息；不能用旧查询结果覆盖它，
        // 但重开对话已替换 messages，需要把待发气泡重新拼回视图。
        if (_state.value.pendingOffline != null) {
            _state.update { it.copy(messages = mergedMessages()) }
            return
        }
        val pending = entity?.let {
            PendingOfflineSend(chatId = it.chatId, text = it.text, createdAt = it.createdAt)
        }
        _state.update {
            it.copy(
                pendingOffline = pending,
                offlineRecoveryPrompt = pending != null && networkOnline && !it.running,
            )
        }
        _state.update { it.copy(messages = mergedMessages()) }
    }

    /** 网络恢复提示里确认发送：删除待发记录，复用同一个气泡只发送一次。 */
    fun confirmPendingOfflineSend() {
        val pending = _state.value.pendingOffline ?: return
        if (_state.value.running) {
            _state.update { it.copy(error = Texts.get(R.string.chatvm_busy)) }
            return
        }
        if (!networkOnline) return
        val conn = currentConnection ?: return
        if (pending.chatId != _state.value.currentChatId.orEmpty()) return
        pendingOfflineRevision++
        _state.update { it.copy(pendingOffline = null, offlineRecoveryPrompt = false) }
        _state.update { it.copy(messages = mergedMessages()) }
        val ownerInstance = instanceId
        val ownerAgent = agentId
        val generation = bindGeneration
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    db.chatDao().deletePendingSend(ownerInstance, ownerAgent, pending.chatId)
                }
            }.onFailure { handleCacheFailure(it) }
            if (generation != bindGeneration) return@launch
            if (_state.value.currentChatId.orEmpty() != pending.chatId) return@launch
            beginSend(conn, pending.text, emptyList())
        }
    }

    /** 丢弃待发送文本，清理气泡与持久化记录。 */
    fun discardPendingOfflineSend() {
        val pending = _state.value.pendingOffline ?: return
        pendingOfflineRevision++
        _state.update { it.copy(pendingOffline = null, offlineRecoveryPrompt = false) }
        _state.update { it.copy(messages = mergedMessages()) }
        val ownerInstance = instanceId
        val ownerAgent = agentId
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    db.chatDao().deletePendingSend(ownerInstance, ownerAgent, pending.chatId)
                }
            }.onFailure { handleCacheFailure(it) }
        }
    }

    /** 关闭提示但保留待发记录；下次恢复网络或回到应用前台会再次提示。 */
    fun dismissOfflineRecoveryPrompt() {
        _state.update { it.copy(offlineRecoveryPrompt = false) }
    }

    /** 运行中发送：向当前 turn 追加一条修正消息（steer）。 */
    private fun sendSteer(text: String) {
        val conn = currentConnection ?: return
        val chatId = _state.value.currentChatId ?: return
        if (text.isBlank()) {
            _state.update { it.copy(error = Texts.get(R.string.chatvm_busy)) }
            return
        }
        val generation = bindGeneration
        fun stillOwner() =
            generation == bindGeneration && _state.value.currentChatId == chatId
        scope.launch {
            val status = runCatching {
                withContext(Dispatchers.IO) { api.chatSteerStatus(conn, chatId) }
            }.getOrNull()
            if (!stillOwner()) return@launch
            val turnId = status?.turnId
            if (status == null || !status.canSteer || turnId.isNullOrBlank()) {
                _state.update { it.copy(error = Texts.get(R.string.chatvm_steer_unavailable)) }
                return@launch
            }
            val clientId = "mobile-steer-" + UUID.randomUUID().toString().take(12)
            val content = buildJsonArray {
                addJsonObject {
                    put("type", "text")
                    put("text", text)
                }
            }
            if (!stillOwner()) return@launch
            accumulator.appendSteer(text, clientId, "submitting")
            _state.update {
                it.copy(
                    messages = mergedMessages(),
                    draft = "",
                    draftSelection = TextRange.Zero,
                    error = null,
                )
            }
            runCatching {
                withContext(Dispatchers.IO) {
                    api.sendChatSteer(conn, chatId, turnId, clientId, content)
                }
            }.onSuccess { receipt ->
                if (!stillOwner()) return@onSuccess
                accumulator.updateSteerStatus(
                    clientId,
                    receipt.status.ifBlank { "accepted" },
                    receipt.reason,
                )
                _state.update { it.copy(messages = mergedMessages()) }
            }.onFailure { e ->
                if (!stillOwner()) return@onFailure
                val rejected = (e as? ApiException)?.code?.let { it in 400..499 } == true
                accumulator.updateSteerStatus(clientId, if (rejected) "failed" else "unknown")
                _state.update {
                    it.copy(messages = mergedMessages(), error = friendly(e))
                }
            }
        }
    }

    /** 某轮是否可创建分支；结果通过回调返回，不落界面错误条。 */
    fun checkForkCapability(
        chatId: String,
        turnId: String,
        onResult: (Boolean, String?) -> Unit,
    ) {
        val conn = currentConnection ?: return
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.chatForkCapability(conn, chatId, turnId) }
            }.onSuccess { result ->
                onResult(result.canFork, result.reason)
            }.onFailure { e ->
                onResult(false, friendly(e))
            }
        }
    }

    /** 从某一轮创建分支会话；成功后打开新会话。 */
    fun forkFromTurn(chatId: String, turnId: String) {
        val conn = currentConnection ?: return
        scope.launch {
            val capability = runCatching {
                withContext(Dispatchers.IO) { api.chatForkCapability(conn, chatId, turnId) }
            }.getOrNull()
            if (capability == null || !capability.canFork) {
                _notifications.tryEmit(
                    capability?.reason?.takeIf { it.isNotBlank() }
                        ?: Texts.get(R.string.chatvm_fork_unavailable),
                )
                return@launch
            }
            val created = runCatching {
                withContext(Dispatchers.IO) { api.forkChat(conn, chatId, turnId) }
            }.getOrElse { e ->
                _notifications.tryEmit(friendly(e))
                return@launch
            }
            _notifications.tryEmit(Texts.get(R.string.chatvm_fork_created))
            refreshChats(selectChatId = created.id)
        }
    }

    /**
     * 重试一条发送失败的消息。
     *
     * 失败气泡里保存了原始输入；重试时先移除这条错误，再用同样的文本重发。
     * 服务端没收到过这条消息（连接失败）或已落库（任务中断）两种情况都适用：
     * 前者是全新一轮，后者会作为新一轮继续对话。
     */
    fun retry(message: ChatMessage) {
        val text = message.retryText.orEmpty()
        if (text.isBlank() && message.retryAttachments.isEmpty()) return
        if (_state.value.running) {
            _state.update { it.copy(error = Texts.get(R.string.chatvm_busy)) }
            return
        }
        // 发送失败时错误气泡前面通常还留着同一段用户回显；重试前一起撤掉，
        // 否则 send() 会再回显一次，界面上出现两条一模一样的用户消息。
        val messages = _state.value.messages
        val at = messages.indexOfFirst { it.id == message.id }
        if (at > 0) {
            val previous = messages[at - 1]
            if (previous.role == io.qwenpaw.node.data.stream.Role.USER &&
                previous.text == text &&
                previous.attachments == message.retryAttachments
            ) {
                accumulator.rollback(listOf(previous.id))
            }
        }
        accumulator.removeError(message.id)
        _state.update {
            it.copy(
                messages = mergedMessages(),
                error = null,
                attachments = message.retryAttachments,
            )
        }
        send(text)
    }

    /**
     * 把用户刚发出的内容画到界面上，并立刻清空输入框。
     *
     * 与 `startRun` 分开的原因是时序：`send()` 可能要先建对话，那是一次网络往返。
     * 回显若留到 `startRun` 里，这段往返期间界面不会有任何变化，
     * 用户看到的是「点了发送没反应」。
     *
     * 返回这次回显产生的 id，建对话失败时按它们撤回。
     */
    private fun echoUser(text: String, attachments: List<ChatAttachment>): List<String> {
        val message = accumulator.appendUserMessage(text, attachments)
        _state.update {
            it.copy(
                messages = mergedMessages(),
                draft = "",
                draftSelection = TextRange.Zero,
                // 一旦有内容发出，「空对话」就不再成立。
                pendingEmptyChatId = null,
                attachments = emptyList(),
                // 立即置 running：等待行与「停止」按钮都靠它出现。
                // 首个 token 到达前界面上要一直有「正在生成」，不能等到请求回来才变。
                running = true,
                error = null,
            )
        }
        return listOf(message.id)
    }

    private fun startRun(
        conn: Connection,
        chatId: String,
        text: String,
        attachments: List<ChatAttachment>,
        echoed: List<String>,
    ) {
        val generation = bindGeneration
        if (_state.value.currentChatId != chatId) return
        val parts = buildList {
            if (text.isNotBlank()) add(api.textPart(text))
            attachments.forEach { attachment ->
                val kind = if (attachment.isImage) "image" else "file"
                add(api.mediaPart(kind, attachment.url, attachment.displayName))
            }
        }
        val identity = _sendIdentityOf(chatId)
        val body = api.buildChatBody(
            sessionId = identity.sessionId,
            userId = identity.userId,
            channel = identity.channel,
            parts = parts,
        )

        // 用户消息已在 send() 里回显，这里不再重复追加。
        _state.update {
            it.copy(
                // 历史 + 本轮新增。不能只写 accumulator 快照，那会把历史整屏冲掉。
                messages = mergedMessages(),
                draft = "",
                draftSelection = TextRange.Zero,
                attachments = emptyList(),
                running = true,
                error = null,
            )
        }
        // 立即清掉持久化草稿：updateDraft 带 400ms 防抖，
        // 若只靠它更新状态，发送成功后再次进入对话会看到过期草稿。
        outputMonitor?.markRunning(chatId, chatNameOf(chatId))
        saveDebounce?.cancel()
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { db.chatDao().deleteDraft(instanceId, chatId) } }
                .onFailure { handleCacheFailure(it) }
        }
        // 运行中的对话在服务端不返回历史，这里必须先把含用户消息的视图落盘，
        // 否则退出应用再回来时，服务端那份空历史会把这条消息冲掉。
        cacheMessages(chatId, _state.value.messages)
        // 本轮开始后拉一次工具调用列表：卡片操作区只在服务端登记过时才出现。
        refreshToolCalls()

        streamJob?.cancel()
        streamJob = scope.launch {
            var failureMessage: String? = null
            var failureCode: String? = null
            var failurePhase: SendPhase? = null
            try {
                streamClient.open(conn, body).collect { event ->
                    if (generation != bindGeneration || _state.value.currentChatId != chatId) {
                        return@collect
                    }
                    when (event) {
                        is ChatEvent.TextDelta -> {
                            accumulator.onDelta(event)
                            pushSnapshot()
                        }

                        is ChatEvent.MessageBlock -> {
                            accumulator.onMessageBlock(event)
                            pushSnapshot()
                        }

                        is ChatEvent.ToolCall -> {
                            accumulator.onToolCall(event)
                            pushSnapshot()
                        }

                        is ChatEvent.ToolOutput -> {
                            accumulator.onToolOutput(event)
                            pushSnapshot()
                        }

                        is ChatEvent.TurnUsage -> {
                            event.stats?.let { accumulator.applyTurnStats(it) }
                            _state.update {
                                it.copy(
                                    contextUsage = event.ratio,
                                    contextTokens = event.estimatedTokens,
                                    contextMax = event.maxInputLength,
                                )
                            }
                        }

                        is ChatEvent.ResponseStatus -> {
                            if (event.output.isNotEmpty()) {
                                accumulator.seed(withContext(Dispatchers.Default) { HistoryMapper.map(event.output) })
                                pushSnapshot()
                            }
                            if (event.status == "completed" || event.status == "failed") {
                                accumulator.finish()
                                pushSnapshot()
                            }
                        }

                        is ChatEvent.RateLimited -> {
                            failureMessage = if (event.alternatives.isEmpty()) {
                                Texts.get(R.string.chatvm_rate_limited, event.message)
                            } else {
                                Texts.get(
                                    R.string.chatvm_rate_limited_alternatives,
                                    event.message,
                                    event.alternatives.joinToString("、"),
                                )
                            }
                        }

                        is ChatEvent.Failure -> {
                            failureMessage = event.message.takeIf { it.isNotBlank() }
                            failureCode = event.code?.takeIf { it.isNotBlank() }
                        }

                        ChatEvent.ReplayEnd -> Unit

                        is ChatEvent.ReconnectRequired -> {
                            failureMessage = Texts.get(R.string.chatvm_reconnect_resync)
                        }

                        ChatEvent.Ignored -> Unit
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                // 业务错误也是断流的一种现场，记下来才分得清是网络问题还是服务端拒绝。
                io.qwenpaw.node.log.RunLog.e(
                    io.qwenpaw.node.log.LogKind.STREAM,
                    "ChatVM",
                    e,
                    Texts.get(R.string.chattail_log_send_failed, chatId),
                )
                failurePhase = SendPhase.AMBIGUOUS
                failureMessage = friendly(e)
            } catch (e: Exception) {
                io.qwenpaw.node.log.RunLog.e(
                    io.qwenpaw.node.log.LogKind.STREAM,
                    "ChatVM",
                    e,
                    Texts.get(R.string.chattail_log_send_error, chatId),
                )
                failurePhase = classifySendFailure(e)
                failureMessage = friendly(e)
            }

            val hasFailure = failureMessage != null || failureCode != null
            // 切走对话后，本轮的错误/完成状态不能写进新对话。
            if (generation != bindGeneration || _state.value.currentChatId != chatId) return@launch
            val queueOffline = hasFailure &&
                failurePhase == SendPhase.NEVER_SENT &&
                failureCode == null &&
                attachments.isEmpty() &&
                text.isNotBlank()
            val reason: String? = failureMessage ?: failureCode
            if (queueOffline) {
                // 请求明确未离开设备：撤掉普通回显，改成一个等待网络的气泡。
                accumulator.rollback(echoed)
                queueOfflineSend(chatId, text)
                updateLink(LinkState.OFFLINE)
                return@launch
            }
            if (hasFailure) {
                accumulator.appendError(failureMessage, retryText = text, code = failureCode, retryAttachments = attachments)
                // 这里是「请求真的失败了」的第一现场。此前只写错误文案，
                // 顶栏的链路状态不变，于是断网时错误条与「已连接」同时出现。
                updateLink(LinkState.OFFLINE)
            }
            accumulator.finish()
            _state.update { it.copy(running = false, error = reason) }
            pushSnapshot()
            // 流结束（含断流）后都与服务端对齐一次，避免界面残留未落库的内容。
            reconcileWithServer(conn, chatId)
            finishRun(conn, chatId)
            if (!hasFailure) {
                outputMonitor?.onRunCompleted(chatId)
            } else {
                outputMonitor?.onRunFailed(chatId)
            }
        }
    }

    /**
     * 收尾：缓存消息、刷新列表。
     *
     * 完成通知由 [ChatOutputMonitor] 统一处理，这里不再重复发送。
     */
    private fun finishRun(conn: Connection, chatId: String) {
        val generation = bindGeneration
        // 流结束时可能已经切到别的对话；此时 state.messages 属于新对话，
        // 不能拿它覆盖旧对话的缓存。
        if (_state.value.currentChatId == chatId) {
            cacheMessages(chatId, _state.value.messages)
        }
        // 服务端会在首轮结束后自动生成对话标题，结束后刷新一次列表。
        //
        // 但它的标题生成是 `asyncio.create_task` 起的后台任务，向模型要标题
        // 需要一次额外的模型调用（30 秒超时），这一次刷新通常赶不上。
        // 因此按「名字是否仍等于占位名」决定要不要再补一次；
        // 补刷新只做一轮，不做轮询，避免为一个展示细节持续打请求。
        scope.launch {
            if (generation != bindGeneration || _state.value.currentChatId != chatId) return@launch
            val placeholder = placeholderNames[chatId].orEmpty()
            // 列表里查不到这个名字就不作判断：请求失败时「名字没变」是假象，
            // 据此补刷只会白跑一次请求。用户下次打开对话时列表本身还是会刷新。
            var name = chatNameInList(conn, chatId) ?: return@launch
            if (needsTitleRefresh(name, placeholder)) {
                delay(TITLE_RETRY_DELAY_MS)
                if (generation != bindGeneration || _state.value.currentChatId != chatId) return@launch
                name = chatNameInList(conn, chatId) ?: return@launch
            }
            if (!needsTitleRefresh(name, placeholder)) placeholderNames.remove(chatId)
        }
    }

    /**
     * 刷新对话列表，并返回 [chatId] 在列表里的名称。
     *
     * 返回 null 表示这次没拿到结果（请求失败或列表里没有该对话），
     * 与「名字为空」是两件事，调用方据此决定是否继续判断。
     */
    private suspend fun chatNameInList(conn: Connection, chatId: String): String? {
        val generation = bindGeneration
        return runCatching { withContext(Dispatchers.IO) { api.chats(conn) } }
            .onSuccess { chats ->
                if (generation != bindGeneration) return@onSuccess
                outputMonitor?.onChatsLoaded(chats)
                _state.update { s ->
                    s.copy(
                        chats = orderChats(chats),
                        currentChatName = if (s.currentChatId == chatId) {
                            chats.firstOrNull { it.id == chatId }?.name ?: s.currentChatName
                        } else {
                            s.currentChatName
                        },
                    )
                }
            }
            .getOrNull()
            ?.firstOrNull { it.id == chatId }
            ?.name
    }

    /**
     * 用服务端历史覆盖本地视图。
     *
     * 用于「停止生成」「断线重连」之后：服务端会保存用户消息与已生成的部分内容，
     * 本地折叠结果可能缺帧或与落库版本不同，必须对齐一次避免消息丢失。
     */
    private suspend fun reconcileWithServer(conn: Connection, chatId: String) {
        val generation = bindGeneration
        val history = runCatching { withContext(Dispatchers.IO) { api.chat(conn, chatId) } }
            .getOrNull() ?: return
        if (generation != bindGeneration || _state.value.currentChatId != chatId) return
        restoreContextUsage(history)
        val mapped = withContext(Dispatchers.Default) { HistoryMapper.map(history) }
        if (mapped.isNotEmpty()) {
            accumulator = StreamAccumulator()
            // 服务端历史成为新的前缀，本轮的流式增量已被它覆盖。
            historyPrefix = mapped
            _state.update { it.copy(messages = mapped) }
            cacheMessages(chatId, mapped)
        }
    }

    /** 从历史响应恢复当前上下文用量；优先 `context_state`，缺失时回退最后一条消息的用量快照。 */
    private fun restoreContextUsage(history: ChatHistoryDto) {
        val ctx = contextUsageOf(history) ?: return
        _state.update {
            it.copy(
                contextUsage = contextRatioOf(ctx),
                contextTokens = ctx.estimatedTokens,
                contextMax = ctx.maxInputLength,
            )
        }
    }

    /**
     * 断线或离开页面后重新挂回同一 chat 的运行流。
     *
     * 这里有一处容易漏掉的状态：服务端在这一轮跑完之后会关掉 SSE，
     * 客户端看到的只是「流结束了」，而 `collect` 正常返回时并不会有人替我们
     * 把 `running` 复位成 false。若只依赖增量帧，界面就会永远停在
     * 「处理中 / 运行中」——用户只能退出重进。因此流一旦结束，先复位状态，
     * 再用服务端历史覆盖一次本地视图，把流式标记和最终正文一起对齐。
     */
    private fun attachRunningStream(chatId: String) {
        val conn = currentConnection ?: return
        val identity = _sendIdentityOf(chatId)
        val body = api.buildChatBody(
            identity.sessionId,
            identity.userId,
            emptyList(),
            reconnect = true,
            channel = identity.channel,
        )
        accumulator = StreamAccumulator()
        // 历史消息已渲染在界面上，重连只接收后续增量。
        val generation = bindGeneration
        streamJob?.cancel()
        streamJob = scope.launch {
            io.qwenpaw.node.log.RunLog.d(
                io.qwenpaw.node.log.LogKind.STREAM,
                "ChatVM",
                Texts.get(R.string.chattail_log_reconnect_stream, chatId),
            )
            var reconnectRequired = false
            val collected = runCatching {
                streamClient.open(conn, body).collect { event ->
                    if (generation != bindGeneration || _state.value.currentChatId != chatId) {
                        return@collect
                    }
                    when (event) {
                        is ChatEvent.TextDelta -> accumulator.onDelta(event)
                        is ChatEvent.MessageBlock -> accumulator.onMessageBlock(event)
                        is ChatEvent.ToolCall -> accumulator.onToolCall(event)
                        is ChatEvent.ToolOutput -> accumulator.onToolOutput(event)
                        is ChatEvent.TurnUsage -> _state.update {
                            it.copy(
                                contextUsage = event.ratio,
                                contextTokens = event.estimatedTokens,
                                contextMax = event.maxInputLength,
                            )
                        }
                        is ChatEvent.ResponseStatus -> {
                            if (event.output.isNotEmpty()) {
                                accumulator.seed(withContext(Dispatchers.Default) { HistoryMapper.map(event.output) })
                            }
                            if (event.status == "completed") accumulator.finish()
                        }
                        is ChatEvent.ReconnectRequired -> {
                            reconnectRequired = true
                            throw StreamResyncRequired()
                        }
                        else -> Unit
                    }
                    val appended = accumulator.snapshot()
                    if (appended.isNotEmpty()) {
                        // 按 id 合并且**新值优先**。
                        //
                        // 此前是 `(s.messages + appended).distinctBy { it.id }`：历史在前，
                        // distinctBy 保留先出现的那个，于是同 msg_id 时永远留下历史里的旧副本，
                        // 流式正文冻结在打开会话那一刻的内容上，后续增量全部被丢弃。
                        // 界面表现为「重连后能收到少量更新，然后就不动了」。
                        _state.update { s ->
                            s.copy(messages = HistoryMapper.uniqueIds(overlayById(s.messages, appended)))
                        }
                    }
                }
            }
            // 重连本身失败等于链路断了：不写这一笔，顶栏会一直停在上一状态。
            // 正常结束（服务端已完成、流自然收尾）不算断线，因此只在异常时置 OFFLINE。
            // 主动停止会让 `stop()` 取消这个协程，那时抛的是 CancellationException，
            // 它不是网络故障，必须排除，否则点一次「停止」顶栏就显示断线。
            collected.exceptionOrNull()
                ?.takeIf { it !is CancellationException && !reconnectRequired }
                ?.let { e ->
                    io.qwenpaw.node.log.RunLog.e(
                        io.qwenpaw.node.log.LogKind.STREAM,
                        "ChatVM",
                        e,
                        Texts.get(R.string.chattail_log_reconnect_failed, chatId),
                    )
                    updateLink(LinkState.OFFLINE)
                }
            // 无论正常结束还是中途断开，都要把界面从「进行中」拉回来。
            // 先清掉 state 里的流式标记：reconcileWithServer 在离线时会失败，
            // 那时界面仍用本地合并结果，若不清标记就还停在「运行中」。
            accumulator.finish()
            val finalized = accumulator.snapshot()
            _state.update { s ->
                // 收尾快照里带着统计与 turnEnd 标记，必须并回界面，
                // 否则重连路径下这一轮的数字永远不显示。
                // 合并方式与流内一致：同 id 取收尾快照，顺序沿用界面现有的。
                s.copy(
                    running = false,
                    error = if (reconnectRequired) {
                        Texts.get(R.string.chatvm_reconnect_resync)
                    } else {
                        s.error
                    },
                    messages = HistoryMapper.uniqueIds(
                        overlayById(s.messages.map { it.copy(streaming = false) }, finalized),
                    ),
                )
            }
            reconcileWithServer(conn, chatId)
            finishRun(conn, chatId)
            val error = collected.exceptionOrNull()
            when {
                error == null || reconnectRequired -> outputMonitor?.onRunCompleted(chatId)
                error is CancellationException -> Unit
                else -> outputMonitor?.onRunFailed(chatId)
            }
        }
    }

    fun stop() {
        val conn = currentConnection ?: return
        val chatId = _state.value.currentChatId ?: return
        val generation = bindGeneration

        // 先在本地立刻断开流并复位 UI，避免用户等待网络往返。
        // 取消 streamJob 会抛 CancellationException，因此收尾必须放在
        // 新的协程里，不能继续沿用被取消的那个。
        streamJob?.cancel()
        accumulator.finish()
        outputMonitor?.onRunStopped(chatId)
        _state.update { it.copy(running = false, messages = mergedMessages()) }

        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.stopChat(conn, chatId) } }
                .onFailure { e ->
                    if (generation == bindGeneration && _state.value.currentChatId == chatId) {
                        // 服务端已经很可能是 idle（任务自然结束），提示出来即可，
                        // 不要因此把界面重新标记为运行中。
                        _state.update { s -> s.copy(error = friendly(e)) }
                    }
                }
            if (generation != bindGeneration || _state.value.currentChatId != chatId) return@launch
            reconcileWithServer(conn, chatId)
            // 主动停止不是「服务端把回复跑完」，不再发完成提醒。
            finishRun(conn, chatId)
        }
    }

    // ---------------- 审批 ----------------

    fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = scope.launch {
            // 轮询每 2.5 秒一次，断网期间会持续失败。只每满 10 次记一条，
            // 否则一分钟就能刷出二十多条相同内容，把真正有用的现场挤掉。
            var failures = 0
            while (true) {
                val conn = currentConnection
                val chatId = _state.value.currentChatId
                if (conn != null) {
                    runCatching {
                        withContext(Dispatchers.IO) { api.pendingApprovals(conn, _sendIdentityOf(chatId).sessionId) }
                    }.onSuccess { approvals ->
                        if (failures >= 10) {
                            io.qwenpaw.node.log.RunLog.d(
                                io.qwenpaw.node.log.LogKind.NETWORK,
                                "Poll",
                                Texts.get(R.string.chattail_log_poll_recovered, failures),
                            )
                        }
                        failures = 0
                        updateLink(LinkState.ONLINE)
                        val previous = _state.value.pendingApprovals
                        // 审批列表通常没变化，避免每次轮询都产生新状态导致整页重组。
                        if (approvals == previous) return@onSuccess
                        val previousIds = previous.map { it.requestId }.toSet()
                        val fresh = approvals.filterNot { it.requestId in previousIds }
                        if (fresh.isNotEmpty()) {
                            _notifications.tryEmit(
                                Texts.quantity(R.plurals.chatvm_approvals_pending, fresh.size, fresh.size),
                            )
                            val prefs = appContext.getSharedPreferences(
                                "qwenpaw_ui",
                                android.content.Context.MODE_PRIVATE,
                            )
                            if (!isAppVisible() && prefs.getBoolean("notify_approval", true)) {
                                io.qwenpaw.node.notify.ChatNotifier.notifyApproval(
                                    appContext,
                                    fresh.size,
                                )
                            }
                        }
                        _state.update { it.copy(pendingApprovals = approvals) }
                    }.onFailure { e ->
                        failures++
                        // 轮询是唯一持续进行的请求，它的成败最能反映链路状态。
                        updateLink(LinkState.OFFLINE)
                        if (failures == 1 || failures % 10 == 0) {
                            io.qwenpaw.node.log.RunLog.e(
                                io.qwenpaw.node.log.LogKind.NETWORK,
                                "Poll",
                                e,
                                Texts.get(R.string.chattail_log_poll_failed, failures),
                            )
                        }
                    }
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    fun approve(approval: ApprovalDto) {
        val conn = currentConnection ?: return
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.approve(conn, approval.requestId, approval.sessionId, userId)
                }
            }.onSuccess {
                _state.update { s ->
                    s.copy(pendingApprovals = s.pendingApprovals.filterNot { it.requestId == approval.requestId })
                }
            }.onFailure { e -> _state.update { it.copy(error = friendly(e)) } }
        }
    }

    fun deny(approval: ApprovalDto) {
        val conn = currentConnection ?: return
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.deny(conn, approval.requestId, approval.sessionId, Texts.get(R.string.chattail_deny_reason))
                }
            }.onSuccess {
                _state.update { s ->
                    s.copy(pendingApprovals = s.pendingApprovals.filterNot { it.requestId == approval.requestId })
                }
            }.onFailure { e -> _state.update { it.copy(error = friendly(e)) } }
        }
    }

    // ---------------- 工具调用控制 ----------------

    /** 工具调用实时流的订阅任务，同一时刻只保留一个。 */
    private var toolStreamJob: Job? = null

    /** 拉取会话内工具调用。单条失败不影响整页。 */
    fun refreshToolCalls() {
        val conn = currentConnection ?: return
        val sessionId = _state.value.currentSessionId
        if (sessionId.isBlank()) return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.toolCalls(conn, sessionId) } }
                .onSuccess { list ->
                    _state.update { s ->
                        s.copy(toolCalls = list.items.associateBy { it.toolCallId })
                    }
                }
        }
    }

    /** 取消执行。成功后单条重取状态；404/409 分别给一句能落地的话。 */
    fun cancelTool(toolCallId: String, force: Boolean = false) {
        val conn = currentConnection ?: return
        val sessionId = _state.value.currentSessionId
        if (sessionId.isBlank()) return
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.cancelToolCall(conn, sessionId, toolCallId, force) }
            }.onSuccess {
                _state.update { s -> s.copy(error = null) }
                refreshToolCall(toolCallId)
            }.onFailure { e ->
                _state.update { it.copy(error = toolActionError(e, Texts.get(R.string.action_cancel))) }
            }
        }
    }

    /** 转入后台。成功后单条重取状态。 */
    fun offloadTool(toolCallId: String) {
        val conn = currentConnection ?: return
        val sessionId = _state.value.currentSessionId
        if (sessionId.isBlank()) return
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.offloadToolCall(conn, sessionId, toolCallId) }
            }.onSuccess {
                _state.update { s -> s.copy(error = null) }
                refreshToolCall(toolCallId)
            }.onFailure { e ->
                _state.update { it.copy(error = toolActionError(e, Texts.get(R.string.chatvm_tool_action_offload))) }
            }
        }
    }

    /**
     * 延长时限。[seconds] 为 null 表示不再设限（[noDeadline] 为真）。
     * 服务端对 `kill` 的上限另有校验，超限返回 409。
     */
    fun extendTool(toolCallId: String, seconds: Double?, target: String) {
        val conn = currentConnection ?: return
        val sessionId = _state.value.currentSessionId
        if (sessionId.isBlank()) return
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.extendToolDeadline(
                        conn,
                        sessionId,
                        toolCallId,
                        seconds = seconds,
                        noDeadline = seconds == null,
                        target = target,
                    )
                }
            }.onSuccess {
                _state.update { s -> s.copy(error = null) }
                refreshToolCall(toolCallId)
            }.onFailure { e ->
                _state.update { it.copy(error = toolActionError(e, Texts.get(R.string.chatvm_tool_action_extend))) }
            }
        }
    }

    /** 单条重取。取不到就保留旧值，不把卡片打成错误态。 */
    private fun refreshToolCall(toolCallId: String) {
        val conn = currentConnection ?: return
        val sessionId = _state.value.currentSessionId
        if (sessionId.isBlank()) return
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.toolCall(conn, sessionId, toolCallId) }
            }.onSuccess { info ->
                _state.update { s -> s.copy(toolCalls = s.toolCalls + (toolCallId to info)) }
            }
        }
    }

    /** 订阅某条工具调用的实时输出。服务端不重放，晚订阅只会立刻收到结束帧。 */
    fun openToolStream(toolCallId: String) {
        val conn = currentConnection ?: return
        val sessionId = _state.value.currentSessionId
        if (sessionId.isBlank()) return
        closeToolStream()
        val generation = bindGeneration
        val ownerChatId = _state.value.currentChatId
        fun stillCurrent() =
            generation == bindGeneration && _state.value.currentChatId == ownerChatId
        toolStreamJob = scope.launch {
            runCatching {
                toolStreamClient.open(conn, sessionId, toolCallId).collect { event ->
                    if (!stillCurrent()) throw CancellationException("stale tool stream")
                    when (event) {
                        is io.qwenpaw.node.data.stream.ToolStreamEvent.Chunk ->
                            _state.update { s ->
                                val text = (s.toolLive[toolCallId].orEmpty() + event.text)
                                s.copy(toolLive = s.toolLive + (toolCallId to text))
                            }

                        io.qwenpaw.node.data.stream.ToolStreamEvent.Done -> Unit
                    }
                }
            }
            if (!stillCurrent()) return@launch
            // 结束（含断流）后用 /output 拉权威结果替换实时内容。
            runCatching {
                withContext(Dispatchers.IO) { api.toolCallOutput(conn, sessionId, toolCallId) }
            }.onSuccess { output ->
                if (!stillCurrent()) return@onSuccess
                val text = output.content.mapNotNull { block: kotlinx.serialization.json.JsonElement ->
                    runCatching {
                        (block as? kotlinx.serialization.json.JsonObject)
                            ?.get("text")?.let { it as? kotlinx.serialization.json.JsonPrimitive }
                            ?.content
                    }.getOrNull()
                }.joinToString("")
                if (text.isNotBlank()) {
                    _state.update { s -> s.copy(toolLive = s.toolLive + (toolCallId to text)) }
                }
            }
        }
    }

    fun closeToolStream() {
        toolStreamJob?.cancel()
        toolStreamJob = null
    }

    /** 404 表示已经结束并过了缓存期；409 表示状态已变化。 */
    private fun toolActionError(e: Throwable, action: String): String {
        val failure = e as? ApiException
        return when (failure?.code) {
            404 -> Texts.get(R.string.chatvm_tool_already_ended, action)
            409 -> Texts.get(R.string.chatvm_tool_state_changed)
            else -> friendly(e)
        }
    }

    /** 删除实例时清掉该实例的草稿、消息缓存与会话图标，不触碰其它实例。 */
    fun purgeLocalData(instanceId: String) {
        if (instanceId.isBlank()) return
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { db.chatDao().deleteInstanceData(instanceId) }
            }
            runCatching { chatIconStore?.removeInstance(instanceId) }
        }
    }

    fun detach() {
        streamJob?.cancel()
        pollJob?.cancel()
        pollJob = null
        closeToolStream()
    }

    /** 宿主销毁：取消全部长任务与作用域，不再重绑。 */
    override fun close() {
        streamJob?.cancel()
        streamJob = null
        pollJob?.cancel()
        pollJob = null
        openJob?.cancel()
        openJob = null
        saveDebounce?.cancel()
        saveDebounce = null
        searchJob?.cancel()
        searchJob = null
        closeToolStream()
        scope.cancel()
    }

    private fun pushSnapshot() {
        _state.update { it.copy(messages = mergedMessages()) }
    }

    /** 缓存写入是尽力而为；取消要继续向上抛，真正的失败只记日志。 */
    private fun handleCacheFailure(e: Throwable) {
        if (e is CancellationException) throw e
        io.qwenpaw.node.log.RunLog.e(
            io.qwenpaw.node.log.LogKind.STORAGE,
            "CACHE",
            e,
            Texts.get(R.string.chatvm_cache_write_failed),
        )
    }

    private fun cacheMessages(chatId: String, messages: List<ChatMessage>) {
        if (chatId.isBlank()) return
        val owner = instanceId
        if (owner.isBlank()) return
        scope.launch {
            runCatching { persistMessages(owner, chatId, messages) }
                .onFailure { handleCacheFailure(it) }
        }
    }

    /** 把一份消息整体写入缓存。调用方需要等待写入完成时直接调它。 */
    private suspend fun persistMessages(
        instanceId: String,
        chatId: String,
        messages: List<ChatMessage>,
    ) {
        if (chatId.isBlank() || instanceId.isBlank()) return
        val cacheable = messages.filterNot { it.offlinePending }
        withContext(Dispatchers.IO) {
            db.chatDao().replaceMessages(
                instanceId,
                chatId,
                cacheable.mapIndexed { index, message ->
                    CachedMessageEntity(
                        id = message.id,
                        chatId = chatId,
                        instanceId = instanceId,
                        role = message.role.name,
                        kind = message.kind.name,
                        text = message.text,
                        // 错误与图片共用 payload；错误使用带前缀的 JSON，旧行保持可读。
                        payload = when {
                            message.attachments.isNotEmpty() -> ATTACHMENT_CACHE_PREFIX + buildJsonArray {
                                message.attachments.forEach { attachment ->
                                    addJsonObject {
                                        put("id", attachment.id)
                                        put("url", attachment.url)
                                        put("fileName", attachment.fileName)
                                        attachment.sizeBytes?.let { put("sizeBytes", it) }
                                        attachment.mimeType?.let { put("mimeType", it) }
                                        put("isImage", attachment.isImage)
                                    }
                                }
                            }.toString()
                            message.hasError -> ERROR_CACHE_PREFIX + buildJsonObject {
                                put("code", message.errorCode)
                                put("message", message.error)
                                put("retryText", message.retryText)
                                if (message.retryAttachments.isNotEmpty()) {
                                    put("retryAttachments", buildJsonArray {
                                        message.retryAttachments.forEach { attachment ->
                                            addJsonObject {
                                                put("id", attachment.id)
                                                put("url", attachment.url)
                                                put("fileName", attachment.fileName)
                                                attachment.sizeBytes?.let { put("sizeBytes", it) }
                                                attachment.mimeType?.let { put("mimeType", it) }
                                                put("isImage", attachment.isImage)
                                            }
                                        }
                                    })
                                }
                            }.toString()
                            message.kind == ChatMessage.Kind.IMAGE -> message.imageUrl
                            else -> message.tool?.let {
                                "${it.name}\u0000${it.arguments}\u0000${it.output.orEmpty()}"
                            }
                        },
                        createdAt = System.currentTimeMillis(),
                        position = index,
                    )
                },
            )
        }
    }

    private fun isImageName(name: String): Boolean {
        val lower = name.lowercase()
        return IMAGE_EXTENSIONS.any { lower.endsWith(it) }
    }

    private fun _sendIdentityOf(chatId: String?): ChatSendIdentity =
        chatSendIdentity(_state.value.chats + _state.value.archivedChats, chatId, userId)

    private fun friendly(e: Throwable): String = ErrorText.of(e)

    companion object {
        private const val ERROR_CACHE_PREFIX = "err1:"
        private const val ATTACHMENT_CACHE_PREFIX = "att1:"
        private const val POLL_INTERVAL_MS = 2500L

        /** 一页检索结果的条数。插件侧上限 50，这里取 20 配合「加载更多」。 */
        internal const val SEARCH_PAGE_SIZE = 20

        /**
         * 手动新建对话时的占位名。
         *
         * 与服务端 `console.py::_extract_placeholder_name` 的默认值不同：
         * 服务端在媒体消息时用 `Media Message`，这里统一用中文，
         * 因为它会短暂显示在顶栏与列表里。
         */
        internal val NEW_CHAT_NAME: String get() = Texts.get(R.string.chattail_new_chat_name)

        /** 标题生成是后台任务，30 秒超时；这里只补一次，避免持续轮询。 */
        private const val TITLE_RETRY_DELAY_MS = 4000L

        /** 只为最近的这么多个对话生成列表预览，避免刷新时打太多详情请求。 */
        private const val PREVIEW_LIMIT = 20

        private val IMAGE_EXTENSIONS = listOf(".png", ".jpg", ".jpeg", ".webp", ".gif", ".bmp")

        /** 服务端为附件消息注入的提示前缀，预览时要跳过。 */
        // 服务端注入的固定前缀，不随界面语言变化，因此放在 translatable="false" 的资源里。
        private val UPLOAD_NOTICE_PREFIX: String
            get() = Texts.get(R.string.chattail_upload_notice_prefix)
    }
}

/** 历史快照里的上下文用量：优先 `context_state`，缺失时回退最后一条消息携带的快照。 */
internal fun contextUsageOf(history: ChatHistoryDto): ContextUsageDto? =
    history.contextState?.usage?.contextUsage
        ?: history.messages.asReversed()
            .firstNotNullOfOrNull { it.metadata?.metadata?.turnUsage?.contextUsage }

/** 计算上下文占比（0..1）；优先 tokens/max，缺失时按百分数折算。 */
internal fun contextRatioOf(ctx: ContextUsageDto): Double = when {
    ctx.maxInputLength > 0 ->
        ctx.estimatedTokens.toDouble() / ctx.maxInputLength.toDouble()

    else -> ctx.contextUsageRatio / 100.0
}
