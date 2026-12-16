package io.qwenpaw.node.notify

/** 正在监控的一条对话。 */
data class ChatOutputEntry(
    val chatId: String,
    val name: String,
)

/** 一次状态变化引起通知与轮询需要处理的增量。 */
data class ChatOutputDelta(
    val started: List<ChatOutputEntry> = emptyList(),
    val completed: List<ChatOutputEntry> = emptyList(),
    val cancelled: List<String> = emptyList(),
) {
    operator fun plus(other: ChatOutputDelta): ChatOutputDelta =
        ChatOutputDelta(
            started = started + other.started,
            completed = completed + other.completed,
            cancelled = cancelled + other.cancelled,
        )

    val isEmpty: Boolean
        get() = started.isEmpty() && completed.isEmpty() && cancelled.isEmpty()
}

/**
 * 对话输出监控的纯状态机。
 *
 * 只对「进入过」的对话生效；用户点过「停止监听」后把对话放进抑制集合，
 * 直到观察到空闲或用户再次进入并触发运行，避免同一轮被重新拉起通知。
 */
class ChatOutputTracker {
    private var key: String? = null
    private val entered = LinkedHashMap<String, String>()
    private val active = LinkedHashMap<String, String>()
    private val suppressed = mutableSetOf<String>()
    private val idleSeen = mutableSetOf<String>()

    val activeEntries: List<ChatOutputEntry>
        get() = active.map { ChatOutputEntry(it.key, it.value) }

    val hasActive: Boolean
        get() = active.isNotEmpty()

    fun hasEntered(chatId: String): Boolean = chatId in entered

    fun isActive(chatId: String): Boolean = chatId in active

    fun isSuppressed(chatId: String): Boolean = chatId in suppressed

    fun bind(nextKey: String): ChatOutputDelta {
        if (nextKey == key) return ChatOutputDelta()
        val cancelled = active.keys.toList()
        entered.clear()
        active.clear()
        suppressed.clear()
        idleSeen.clear()
        key = nextKey
        return ChatOutputDelta(cancelled = cancelled)
    }

    fun clear(): ChatOutputDelta {
        val cancelled = active.keys.toList()
        entered.clear()
        active.clear()
        suppressed.clear()
        idleSeen.clear()
        key = null
        return ChatOutputDelta(cancelled = cancelled)
    }

    fun enter(chatId: String, name: String) {
        if (chatId.isBlank()) return
        val display = name.trim().ifBlank { entered[chatId].orEmpty() }
        entered[chatId] = display
        if (chatId in active && display.isNotBlank()) active[chatId] = display
    }

    fun markRunning(chatId: String, name: String, explicit: Boolean): ChatOutputDelta {
        if (chatId.isBlank()) return ChatOutputDelta()
        val display = name.trim().ifBlank { entered[chatId].orEmpty() }
        if (explicit) {
            entered[chatId] = display
            suppressed.remove(chatId)
        } else {
            if (chatId !in entered || chatId in suppressed) return ChatOutputDelta()
            if (display.isNotBlank()) entered[chatId] = display
        }
        if (chatId in active) {
            if (display.isNotBlank()) active[chatId] = display
            idleSeen.remove(chatId)
            return ChatOutputDelta()
        }
        active[chatId] = entered[chatId].orEmpty()
        idleSeen.remove(chatId)
        return ChatOutputDelta(
            started = listOf(ChatOutputEntry(chatId, active.getValue(chatId))),
        )
    }

    fun observeStatus(
        chatId: String,
        running: Boolean,
        name: String? = null,
        confirmIdle: Boolean = false,
    ): ChatOutputDelta {
        if (chatId.isBlank()) return ChatOutputDelta()
        if (chatId in active) {
            if (!name.isNullOrBlank()) {
                entered[chatId] = name
                active[chatId] = name
            }
            if (running) {
                idleSeen.remove(chatId)
                return ChatOutputDelta()
            }
            if (confirmIdle && idleSeen.add(chatId)) return ChatOutputDelta()
            idleSeen.remove(chatId)
            active.remove(chatId)
            suppressed.remove(chatId)
            return ChatOutputDelta(
                completed = listOf(ChatOutputEntry(chatId, entered[chatId].orEmpty())),
            )
        }
        idleSeen.remove(chatId)
        if (!running) {
            suppressed.remove(chatId)
            return ChatOutputDelta()
        }
        return markRunning(chatId, name.orEmpty(), explicit = false)
    }

    fun markCompleted(chatId: String): ChatOutputDelta {
        if (chatId !in active) return ChatOutputDelta()
        active.remove(chatId)
        suppressed.remove(chatId)
        idleSeen.remove(chatId)
        return ChatOutputDelta(
            completed = listOf(ChatOutputEntry(chatId, entered[chatId].orEmpty())),
        )
    }

    fun stopLocal(chatId: String): ChatOutputDelta {
        if (chatId !in active) return ChatOutputDelta()
        active.remove(chatId)
        suppressed.add(chatId)
        idleSeen.remove(chatId)
        return ChatOutputDelta(cancelled = listOf(chatId))
    }

    fun stopListening(chatId: String): ChatOutputDelta {
        if (chatId !in active) return ChatOutputDelta()
        active.remove(chatId)
        suppressed.add(chatId)
        idleSeen.remove(chatId)
        return ChatOutputDelta(cancelled = listOf(chatId))
    }

    fun removeChat(chatId: String): ChatOutputDelta {
        entered.remove(chatId)
        suppressed.remove(chatId)
        idleSeen.remove(chatId)
        val wasActive = active.remove(chatId) != null
        return if (wasActive) ChatOutputDelta(cancelled = listOf(chatId)) else ChatOutputDelta()
    }
}
