package io.qwenpaw.node.data.stream

import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.ChatHistoryDto
import io.qwenpaw.node.data.model.ChatSteerReceiptDto
import io.qwenpaw.node.data.model.ContentBlockDto
import io.qwenpaw.node.data.model.MessageDto
import io.qwenpaw.node.data.model.TurnStateDto
import io.qwenpaw.node.ui.i18n.Texts
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** UI 层的消息角色。 */
enum class Role { USER, ASSISTANT, SYSTEM }

/** 工具调用的展示卡片。 */
data class ToolCard(
    val callId: String,
    val name: String,
    val arguments: String,
    val output: String? = null,
    val done: Boolean = false,
    /**
     * `send_file_to_user` 交付给用户的文件。
     *
     * 这类工具的输出是几十 MB 的 base64，解析成文件后 [output] 会被清空：
     * 界面上要的是文件卡片，不是那一串字节。
     */
    val delivered: List<DeliveredFile> = emptyList(),
    /**
     * `view_image` 等工具读入的图片。
     *
     * 图片字节内联在工具输出里，解析成缩略图后 [output] 只剩文字说明，
     * 与 [delivered] 同理：几十 MB 的 base64 不该留在界面状态里。
     */
    val images: List<ToolImage> = emptyList(),
    /** Shell 工具参数里的展示标题；缺失时为 null。 */
    val title: String? = null,
)

/** 服务端 shell 工具名；2.3.1 起参数里带展示用 `title`。 */
const val SHELL_TOOL_NAME = "execute_shell_command"

private fun shellArgs(name: String, arguments: String): kotlinx.serialization.json.JsonObject? {
    if (name != SHELL_TOOL_NAME) return null
    return runCatching {
        kotlinx.serialization.json.Json.parseToJsonElement(arguments).jsonObject
    }.getOrNull()
}

/** 取 shell 工具参数中的 `title`；缺失或解析失败返回 null。 */
fun shellToolTitle(name: String, arguments: String): String? =
    (shellArgs(name, arguments)?.get("title") as? kotlinx.serialization.json.JsonPrimitive)
        ?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }

/** 取 shell 工具参数中的 `command`；用于标题缺失时的回退。 */
fun shellToolCommand(name: String, arguments: String): String? =
    (shellArgs(name, arguments)?.get("command") as? kotlinx.serialization.json.JsonPrimitive)
        ?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }

/** 渲染用的消息单元。 */
data class ChatMessage(
    val id: String,
    val role: Role,
    val kind: Kind,
    val text: String = "",
    val tool: ToolCard? = null,
    val streaming: Boolean = false,
    /** 错误说明；历史持久化常为空，只保留 [errorCode]。 */
    val error: String? = null,
    /** 服务端错误码（如 MODEL_EXECUTION_ERROR）；缺失时回退到本地化标题。 */
    val errorCode: String? = null,
    /** 发送失败时保留的原始输入，用于「重试」；非失败消息为 null。 */
    val retryText: String? = null,
    /**
     * 图片资源地址。可能是 `data:image/...;base64,...`（历史接口内联）、
     * `http(s)://...` 外链，或服务端本地绝对路径（走 `/api/files/preview/`）。
     * 仅在 [Kind.IMAGE] 时有值。
     */
    val imageUrl: String? = null,
    /** 图片附件的原始文件名，仅用于展示。 */
    val imageName: String? = null,
    /** 用户消息携带的附件（图片缩略图与非图片文件卡片）。 */
    val attachments: List<ChatAttachment> = emptyList(),
    /** 发送失败时保留的附件，用于「重试」。 */
    val retryAttachments: List<ChatAttachment> = emptyList(),
    /** 消息创建时间，ISO 8601（UTC）。用户侧的时间标签用它。 */
    val timestamp: String? = null,
    /** 消息完成时间，ISO 8601（UTC）。智能体侧优先用它。 */
    val finishedAt: String? = null,
    /** 发送者名称。`metadata.original_name`：用户侧多为 `user`，助手侧是智能体名。 */
    val senderName: String? = null,
    /**
     * 服务端消息的稳定标识，取自 `metadata.original_id`，与 `history.db` 的
     * `dedup_key` 相同。
     *
     * 不能拿 [id] 当稳定标识：历史接口每次请求都会重新生成 `id`，同一段内容两次
     * 请求的 `id` 不同。全文检索的 `msg_id` 就是这个字段，据此可以滚动定位。
     */
    val originalId: String? = null,
    /** 本轮用量统计，只在该轮最后一条 assistant 消息上有值。 */
    val stats: TurnStats? = null,
    /**
     * 本条消息是否为本轮的收尾消息。
     *
     * 服务端把整轮用量挂在收尾消息上，界面也只在它下面显示一次统计与操作按钮，
     * 否则每一段正文都会重复一遍同样的数字。
     */
    val turnEnd: Boolean = false,
    /** 服务端 transcript 位置里的 turn_id，用于回合分支（fork）。 */
    val turnId: String? = null,
    /** 客户端幂等标识；运行中修正（steer）消息据此与回执对齐。 */
    val clientMessageId: String? = null,
    /** `steer` 表示运行中追加的修正消息。 */
    val inputKind: String? = null,
    /** 回合顺序（`qwenpaw_transcript_position.turn_seq`），跨轮唯一。 */
    val turnSeq: Int? = null,
    /** 同一轮内的消息顺序（`qwenpaw_transcript_position.ordinal`），每轮从 0 开始。 */
    val ordinal: Int? = null,
    /** 修正消息所属的用户消息 id；助手分段按此归组。 */
    val afterUserMessageId: String? = null,
    /** 本地修正回执状态（submitting/accepted/applied/failed/unknown），已落库消息为空。 */
    val steerStatus: String? = null,
    /** 修正未应用时服务端给出的原因，例如 `cancelled`。 */
    val steerReason: String? = null,
    /** 明确未离开设备、等待网络恢复后确认发送的本地气泡。 */
    val offlinePending: Boolean = false,
) {
    val hasError: Boolean get() = error != null || errorCode != null

    enum class Kind { TEXT, REASONING, TOOL, IMAGE }
}

private data class FailedTurn(
    val turnId: String?,
    val finishedAt: String?,
    val timestamp: String?,
    val senderName: String?,
    val originalId: String?,
    val errorCode: String,
    val errorMessage: String?,
)

/**
 * 把服务端返回的消息列表（历史接口）转换成渲染单元。
 *
 * 规则与 Console 一致：
 * - `type=message` 且 role=user → 用户气泡
 * - `type=message` 且 role=assistant → 正文
 * - `type=reasoning` → 可折叠的思考过程
 * - `type=plugin_call` / `plugin_call_output` → 工具卡片，按 call_id 配对
 */
object HistoryMapper {

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    /** 映射完整历史，并把未写入 messages 的修正回执补回所属回合。 */
    fun map(history: ChatHistoryDto): List<ChatMessage> {
        val base = map(history.messages)
        val merged = mergeSteerReceipts(base, history)
        return uniqueIds(markTurnEnd(merged))
    }

    fun map(messages: List<MessageDto>): List<ChatMessage> {
        val out = mutableListOf<ChatMessage>()
        val toolIndex = mutableMapOf<String, Int>()
        // 交付文件的路径在 plugin_call 的 arguments 里，输出帧只有字节，
        // 因此要记住每个 call_id 的参数，配对时才取得到文件名。
        val argsByCallId = mutableMapOf<String, String>()
        val outputIdsByKey = mutableMapOf<String, MutableList<String>>()
        val failedTurns = LinkedHashMap<String, FailedTurn>()

        val ordered = orderByTranscriptPosition(messages)
        ordered.forEachIndexed { index, dto ->
            // 这一条 dto 可能拆成多个渲染单元（文字 + 图片），
            // 记住起点，处理完再统一把 metadata 盖上去。
            val firstOfDto = out.size
            val role = when (dto.role) {
                "user" -> Role.USER
                "system" -> Role.SYSTEM
                else -> Role.ASSISTANT
            }
            when (dto.type) {
                "plugin_call" -> {
                    val data = firstData(dto) ?: return@forEachIndexed
                    val callId = data.string("call_id").orEmpty()
                    val toolName = data.string("name").orEmpty()
                    val toolArgs = data.string("arguments").orEmpty()
                    val card = ToolCard(
                        callId = callId,
                        name = toolName,
                        arguments = toolArgs,
                        title = shellToolTitle(toolName, toolArgs),
                    )
                    toolIndex[callId] = out.size
                    argsByCallId[callId] = card.arguments
                    out += ChatMessage(
                        id = dto.id ?: "tool-$index-$callId",
                        role = Role.ASSISTANT,
                        kind = ChatMessage.Kind.TOOL,
                        tool = card,
                    )
                }

                "plugin_call_output" -> {
                    val data = firstData(dto) ?: return@forEachIndexed
                    val callId = data.string("call_id").orEmpty()
                    val name = data.string("name").orEmpty()
                    val raw = data.string("output").orEmpty()
                    // 交付文件的输出是 base64，先用参数换出文件列表；
                    // 拿到了就把原始输出丢掉，否则这串字节会一直留在界面状态里。
                    val delivered = if (name == DeliveredFiles.TOOL_NAME) {
                        DeliveredFiles.parse(argsByCallId[callId].orEmpty(), raw)
                    } else {
                        emptyList()
                    }
                    // 交付文件已把输出吃干净；其余工具里只有 view_image 这类
                    // 会把图片内联在输出数组里，摘出来供工具卡画缩略图。
                    val (images, restOutput) = if (delivered.isEmpty()) {
                        ToolOutputImages.split(raw)
                    } else {
                        emptyList<ToolImage>() to raw
                    }
                    val output = if (delivered.isEmpty()) restOutput else null
                    val at = toolIndex[callId]
                    if (at != null) {
                        val existing = out[at]
                        out[at] = existing.copy(
                            tool = existing.tool?.copy(
                                output = output,
                                done = true,
                                delivered = delivered,
                                images = images,
                            ),
                        )
                    } else {
                        out += ChatMessage(
                            id = dto.id ?: "toolout-$index-$callId",
                            role = Role.ASSISTANT,
                            kind = ChatMessage.Kind.TOOL,
                            tool = ToolCard(
                                callId = callId,
                                name = name,
                                arguments = argsByCallId[callId].orEmpty(),
                                output = output,
                                done = true,
                                delivered = delivered,
                                images = images,
                                title = shellToolTitle(name, argsByCallId[callId].orEmpty()),
                            ),
                        )
                    }
                }

                "reasoning" -> {
                    val text = dto.content.filter { it.type == "text" }
                        .joinToString("") { it.text.orEmpty() }
                    if (text.isNotBlank()) {
                        out += ChatMessage(
                            id = dto.id ?: "reason-$index",
                            role = Role.ASSISTANT,
                            kind = ChatMessage.Kind.REASONING,
                            text = text,
                        )
                    }
                }

                else -> {
                    if (role == Role.USER) {
                        val text = dto.content.filter { it.type == "text" }
                            .joinToString("") { it.text.orEmpty() }
                        val base = dto.id ?: "msg-$index"
                        val attachments = dto.content.mapIndexedNotNull { blockIndex, block ->
                            if (block.type !in setOf("image", "file", "video")) return@mapIndexedNotNull null
                            val url = mediaUrlOf(block)?.takeIf { it.isNotBlank() }
                                ?: return@mapIndexedNotNull null
                            val explicitName = block.fileName?.takeIf { it.isNotBlank() }
                            val legacyName = block.filename?.takeIf { it.isNotBlank() }
                            val name = explicitName
                                ?: legacyName?.let { normalizeAttachmentName(it, url) }
                                ?: stripStoredFilePrefix(storedAttachmentName(url))
                            ChatAttachment(
                                id = "$base-att$blockIndex",
                                url = url,
                                fileName = name,
                                sizeBytes = block.fileSize,
                                mimeType = block.source?.mediaType,
                                isImage = block.type == "image" || inferImageAttachment(name, block.source?.mediaType),
                            )
                        }
                        if (text.isNotBlank() || attachments.isNotEmpty()) {
                            out += ChatMessage(
                                id = base,
                                role = role,
                                kind = ChatMessage.Kind.TEXT,
                                text = text,
                                attachments = attachments,
                            )
                        }
                    } else {
                    // 一条 message 里可能同时有文字和图片，按内容块顺序拆成多个渲染单元，
                    // 这样用户发的「文字 + 图片」能保持原始顺序。
                    var textBuffer = StringBuilder()
                    var part = 0
                    fun flushText() {
                        val text = textBuffer.toString()
                        textBuffer = StringBuilder()
                        if (text.isNotBlank()) {
                            out += ChatMessage(
                                id = if (part == 0) dto.id ?: "msg-$index" else (dto.id ?: "msg-$index") + "-t$part",
                                role = role,
                                kind = ChatMessage.Kind.TEXT,
                                text = text,
                            )
                        }
                    }
                    dto.content.forEach { block ->
                        when (block.type) {
                            "text" -> {
                                val text = block.text.orEmpty()
                                if (text.isNotBlank()) {
                                    if (textBuffer.isNotEmpty()) {
                                        flushText()
                                        part++
                                    }
                                    textBuffer.append(text)
                                }
                            }

                            "image" -> {
                                val url = mediaUrlOf(block)
                                if (!url.isNullOrBlank()) {
                                    flushText()
                                    part++
                                    out += ChatMessage(
                                        id = (dto.id ?: "msg-$index") + "-img$part",
                                        role = role,
                                        kind = ChatMessage.Kind.IMAGE,
                                        imageUrl = url,
                                        imageName = block.filename,
                                    )
                                }
                            }

                            "video" -> {
                                val url = mediaUrlOf(block)
                                if (!url.isNullOrBlank()) {
                                    if (textBuffer.isNotEmpty()) {
                                        flushText()
                                        part++
                                    }
                                    textBuffer.append(
                                        Texts.get(
                                            R.string.drest_history_video_label,
                                            block.filename ?: url,
                                        ),
                                    )
                                }
                            }

                            "file" -> {
                                val url = mediaUrlOf(block)
                                if (!url.isNullOrBlank()) {
                                    if (textBuffer.isNotEmpty()) {
                                        flushText()
                                        part++
                                    }
                                    textBuffer.append(
                                        Texts.get(
                                            R.string.drest_history_file_label,
                                            block.filename ?: url,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    flushText()
                    }
                }
            }

            // 把这条 dto 的元信息盖到它产生的每个渲染单元上。
            //
            // 为什么不只盖第一个：同一条消息拆成文字与图片后，图片块的时间与发送者
            // 同样需要显示；漏掉会让图片气泡上方缺一行。
            val meta = dto.metadata
            val position = meta?.transcriptPosition
            val turnId = position?.turnId?.takeIf { it.isNotBlank() }
            val turnKey = turnId?.let { "turn:$it" } ?: "dto:$index"
            val producedIds = out.subList(firstOfDto, out.size).map { it.id }
            if (producedIds.isNotEmpty()) {
                outputIdsByKey.getOrPut(turnKey) { mutableListOf() }.addAll(producedIds)
            }
            val turnState = turnStateOf(dto)
            if (turnState?.status.equals("failed", ignoreCase = true)) {
                failedTurns.getOrPut(turnKey) {
                    FailedTurn(
                        turnId = turnId,
                        finishedAt = turnState?.finishedAt ?: meta?.finishedAt,
                        timestamp = meta?.timestamp,
                        senderName = meta?.originalName,
                        originalId = meta?.originalId,
                        errorCode = turnState?.error?.code?.trim().orEmpty(),
                        errorMessage = turnState?.error?.message?.trim()?.takeIf { it.isNotEmpty() },
                    )
                }
            }
            if (out.size > firstOfDto) {
                val stats = turnStatsOf(dto)
                for (i in firstOfDto until out.size) {
                    out[i] = out[i].copy(
                        timestamp = meta?.timestamp,
                        finishedAt = meta?.finishedAt,
                        senderName = meta?.originalName,
                        originalId = meta?.originalId,
                        stats = stats,
                        turnId = turnId,
                        turnSeq = position?.turnSeq,
                        ordinal = position?.ordinal,
                        clientMessageId = meta?.clientMessageId,
                        inputKind = meta?.inputKind,
                        afterUserMessageId = meta?.afterUserMessageId,
                    )
                }
            }
        }
        applyTurnFailures(out, outputIdsByKey, failedTurns)
        return uniqueIds(markTurnEnd(out))
    }

    private fun turnStateOf(dto: MessageDto): TurnStateDto? =
        dto.metadata?.metadata?.turnState ?: dto.metadata?.turnState

    /** 失败轮次没有正文时合成错误气泡；已有正文则把错误挂到最后一条正文上。 */
    private fun applyTurnFailures(
        out: MutableList<ChatMessage>,
        outputIdsByKey: Map<String, List<String>>,
        failedTurns: Map<String, FailedTurn>,
    ) {
        for ((key, failed) in failedTurns) {
            val ids = outputIdsByKey[key]?.toSet() ?: continue
            val indices = out.indices.filter { out[it].id in ids }
            if (indices.isEmpty()) continue
            val target = indices.lastOrNull {
                val message = out[it]
                message.role == Role.ASSISTANT &&
                    message.kind == ChatMessage.Kind.TEXT &&
                    !message.hasError
            }
            if (target != null) {
                out[target] = out[target].copy(
                    error = failed.errorMessage,
                    errorCode = failed.errorCode,
                )
            } else {
                val at = (indices.maxOrNull() ?: continue) + 1
                out.add(
                    at,
                    ChatMessage(
                        id = "turn-error-${failed.turnId ?: key.removePrefix("dto:")}",
                        role = Role.ASSISTANT,
                        kind = ChatMessage.Kind.TEXT,
                        error = failed.errorMessage,
                        errorCode = failed.errorCode,
                        timestamp = failed.finishedAt ?: failed.timestamp,
                        finishedAt = failed.finishedAt,
                        senderName = failed.senderName,
                        originalId = failed.originalId,
                        turnId = failed.turnId,
                    ),
                )
            }
        }
    }

    /**
     * 按 `(turn_seq, ordinal)` 排序。
     *
     * `ordinal` 只是轮内序号，每轮都会归零；拿它全局排序会把每轮的用户消息堆到最前。
     * 位置信息不完整的老消息保持服务端原始顺序。
     */
    private fun orderByTranscriptPosition(messages: List<MessageDto>): List<MessageDto> {
        val positions = messages.map { it.metadata?.transcriptPosition }
        if (positions.any { it == null }) return messages
        return messages.sortedWith(
            compareBy<MessageDto>(
                { it.metadata!!.transcriptPosition!!.turnSeq },
                { it.metadata!!.transcriptPosition!!.ordinal },
            ),
        )
    }

    /**
     * 每轮只保留一条带统计的消息。
     *
     * 实测发现服务端把整轮的 `qwenpaw_turn_usage` 挂在**该轮每一条** assistant 消息上，
     * 而不是只挂在收尾那条。若原样渲染，一个多步回合里每一段正文下面都会重复
     * 一遍完全相同的 token 数字，看起来像每段话都花了那么多。
     *
     * 因此这里按「连续的非用户消息」切成回合，只让该轮**最后一条正文**带上统计并标
     * [ChatMessage.turnEnd]；其余消息的 `stats` 清空，数字仍然保留在那一条上。
     */
    internal fun markTurnEnd(messages: List<ChatMessage>): List<ChatMessage> {
        val out = messages.toMutableList()
        var i = 0
        while (i < out.size) {
            if (isTurnBoundary(out[i])) {
                i++
                continue
            }
            var end = i
            while (end < out.size && !isTurnBoundary(out[end])) end++
            // 该轮里最后一条带统计的正文才是收尾消息。
            var closing = -1
            for (k in end - 1 downTo i) {
                if (out[k].role == Role.ASSISTANT &&
                    out[k].kind == ChatMessage.Kind.TEXT &&
                    out[k].stats != null
                ) {
                    closing = k
                    break
                }
            }
            for (k in i until end) {
                if (out[k].role != Role.ASSISTANT) {
                    out[k] = out[k].copy(turnEnd = false, stats = null)
                } else {
                    out[k] = out[k].copy(
                        turnEnd = k == closing,
                        stats = if (k == closing) out[k].stats else null,
                    )
                }
            }
            i = end
        }
        return out
    }

    /** 回合边界：普通用户消息与系统消息；steer 是同一轮内的修正，不切回合。 */
    private fun isTurnBoundary(message: ChatMessage): Boolean =
        message.role == Role.SYSTEM ||
            (message.role == Role.USER && message.inputKind != "steer")

    /**
     * 把 `steer.receipts_by_turn` 中未写入 transcript 的修正补回时间线。
     *
     * 服务端只把 `applied` 的修正写进 messages；失败或取消的修正只在回执里，
     * 需要客户端按回执内容重建用户气泡并附上状态与原因。
     */
    private fun mergeSteerReceipts(
        messages: List<ChatMessage>,
        history: ChatHistoryDto,
    ): List<ChatMessage> {
        val receiptsByTurn = history.steer?.receiptsByTurn.orEmpty()
        if (receiptsByTurn.isEmpty()) return messages
        val merged = messages.toMutableList()
        val knownClientIds = messages.mapNotNull { it.clientMessageId }.toMutableSet()
        val knownIds = messages.flatMap { listOfNotNull(it.id, it.originalId) }.toMutableSet()
        for ((turnKey, receipts) in receiptsByTurn) {
            for (receipt in receipts.sortedBy { it.appendSeq }) {
                val clientId = receipt.clientMessageId
                val userId = receipt.userMessageId
                if (clientId.isNotBlank() && clientId in knownClientIds) continue
                if (userId.isNotBlank() && userId in knownIds) continue
                val restored = restoreSteer(receipt, turnKey)
                val turnId = receipt.turnId.ifBlank { turnKey }
                val at = merged.indexOfLast { it.turnId == turnId }.let {
                    if (it >= 0) it + 1 else merged.size
                }
                merged.addAll(at, restored)
                restored.forEach { item ->
                    knownIds += item.id
                    item.originalId?.let { knownIds += it }
                    item.clientMessageId?.let { knownClientIds += it }
                }
            }
        }
        return merged
    }

    private fun restoreSteer(receipt: ChatSteerReceiptDto, turnKey: String): List<ChatMessage> {
        val turnId = receipt.turnId.ifBlank { turnKey }.takeIf { it.isNotBlank() }
        val status = receipt.status.ifBlank { "unknown" }
        val reason = receipt.reason?.takeIf { it.isNotBlank() }
        val parsed = receipt.message?.let { element ->
            runCatching {
                lenientJson.decodeFromJsonElement(MessageDto.serializer(), element)
            }.getOrNull()?.let { dto ->
                map(listOf(dto)).takeIf { it.isNotEmpty() }
            }
        }
        val restored = parsed ?: listOf(
            ChatMessage(
                id = receipt.userMessageId.ifBlank {
                    "steer-${receipt.clientMessageId.ifBlank { "${turnKey}-${receipt.appendSeq}" }}"
                },
                role = Role.USER,
                kind = ChatMessage.Kind.TEXT,
                text = receiptText(receipt),
                timestamp = receipt.createdAt?.let {
                    java.time.Instant.ofEpochMilli((it * 1000).toLong()).toString()
                },
            ),
        )
        return restored.map { message ->
            message.copy(
                role = Role.USER,
                turnId = turnId ?: message.turnId,
                clientMessageId = receipt.clientMessageId.takeIf { it.isNotBlank() }
                    ?: message.clientMessageId,
                inputKind = "steer",
                steerStatus = status,
                steerReason = reason,
            )
        }
    }

    private fun receiptText(receipt: ChatSteerReceiptDto): String {
        val blocks = receipt.content.mapNotNull { element ->
            runCatching {
                lenientJson.decodeFromJsonElement(ContentBlockDto.serializer(), element)
            }.getOrNull()
        }
        val fromBlocks = blocks
            .filter { it.type == "text" }
            .joinToString("") { it.text.orEmpty() }
        if (fromBlocks.isNotBlank()) return fromBlocks
        return receipt.content.mapNotNull { element ->
            runCatching {
                element.jsonObject["text"]?.jsonPrimitive?.contentOrNull
            }.getOrNull()
        }.joinToString("")
    }

    /**
     * 取这条消息携带的本轮用量。
     *
     * 服务端只在该轮最后一条 assistant 消息上写 `qwenpaw_turn_usage`，
     * 其余消息这一层为空——所以「没有统计」是常态，不需要任何告警。
     */
    private fun turnStatsOf(dto: MessageDto): TurnStats? {
        val usage = dto.metadata?.metadata?.turnUsage?.usage ?: return null
        val stats = TurnStats(
            promptTokens = usage.promptTokens,
            completionTokens = usage.completionTokens,
            cacheReadTokens = usage.cacheReadTokens,
            // 服务端给百分数（实测 74.99 表示 75%），折成 0..1 小数。
            // null 表示该轮没有可观测的缓存命中，按 0 显示。
            cacheHitRate = (usage.cacheHitRate ?: 0.0) / 100.0,
            model = usage.modelName,
            providerId = usage.providerId,
        )
        return stats.takeIf { it.hasAny }
    }

    /**
     * 服务端历史里同一个 msg_id 会出现多次（同一 assistant 消息被拆成多条记录，
     * 或 reasoning 与正文共用 msg_id）。LazyColumn 的 key 必须唯一，否则直接崩溃，
     * 因此对重复 id 追加序号。
     */
    internal fun uniqueIds(messages: List<ChatMessage>): List<ChatMessage> {
        val seen = mutableMapOf<String, Int>()
        return messages.map { message ->
            val count = seen.getOrElse(message.id) { 0 }
            seen[message.id] = count + 1
            if (count == 0) message else message.copy(id = "${message.id}#$count")
        }
    }

    private fun firstData(dto: MessageDto): kotlinx.serialization.json.JsonObject? {
        val block: ContentBlockDto = dto.content.firstOrNull { it.type == "data" } ?: return null
        val element: JsonElement = block.data ?: return null
        return runCatching { element.jsonObject }.getOrNull()
    }

    /**
     * 取媒体块的可渲染 URL。
     *
     * 历史接口把本地图片内联成 data URI（放在 `image_url`）；新协议用扁平字段，
     * 老协议用 `source.url`。三者都兜住。
     */
    private fun mediaUrlOf(block: ContentBlockDto): String? =
        block.imageUrl
            ?: block.videoUrl
            ?: block.fileUrl
            ?: block.source?.url

    /**
     * 取 `data` 对象里的字符串字段。
     *
     * 用 `JsonPrimitive.content` 而不是 `toString().trim('"')`：后者对字符串值会保留
     * JSON 转义，`arguments` 里内嵌的 JSON 于是变成 `{\"file_path\": ...}`，
     * 再解析一次就失败——交付文件正是卡在这里。
     */
    private fun kotlinx.serialization.json.JsonObject.string(key: String): String? {
        val element = this[key] ?: return null
        val primitive = element as? kotlinx.serialization.json.JsonPrimitive
        return primitive?.content ?: element.toString()
    }
}
