package io.qwenpaw.node.notify

import android.content.Context
import io.qwenpaw.node.data.model.ChatSpecDto
import io.qwenpaw.node.data.remote.ApiException
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 已进入过的运行中对话的持续监控。
 *
 * 状态变更都由界面线程触发；后台轮询使用应用作用域并持有前台服务保活。
 */
class ChatOutputMonitor(
    private val context: Context,
    private val api: QwenPawApi,
    private val scope: CoroutineScope,
    private val pollIntervalMs: Long = 2_500L,
    private val notifyReplyDone: () -> Boolean = {
        context.getSharedPreferences("qwenpaw_ui", Context.MODE_PRIVATE)
            .getBoolean("notify_reply_done", true)
    },
) {
    private val tracker = ChatOutputTracker()
    private var conn: Connection? = null
    private var pollJob: Job? = null

    private val _activeChats = MutableStateFlow<List<ChatOutputEntry>>(emptyList())
    val activeChats: StateFlow<List<ChatOutputEntry>> = _activeChats.asStateFlow()

    private val _monitoring = MutableStateFlow(false)
    val monitoring: StateFlow<Boolean> = _monitoring.asStateFlow()

    fun setConnection(instanceId: String, agentId: String, connection: Connection) {
        val key = "$instanceId|$agentId"
        val delta = tracker.bind(key)
        conn = connection
        apply(delta)
    }

    fun recordEntered(chatId: String, name: String = "") {
        tracker.enter(chatId, name)
    }

    fun markRunning(chatId: String, name: String = "") {
        if (chatId.isBlank()) return
        val delta = tracker.markRunning(chatId, name, explicit = true)
        if (!delta.isEmpty) apply(delta)
    }

    fun onChatsLoaded(chats: List<ChatSpecDto>) {
        var delta = ChatOutputDelta()
        for (chat in chats) {
            if (chat.id.isBlank()) continue
            if (tracker.isActive(chat.id)) {
                // 列表快照可能早于服务端把状态切到 running，不能用它判定完成。
                if (chat.name.isNotBlank()) tracker.enter(chat.id, chat.name)
                continue
            }
            if (!tracker.hasEntered(chat.id)) continue
            delta += tracker.observeStatus(
                chatId = chat.id,
                running = chat.status == "running",
                name = chat.name,
            )
        }
        if (!delta.isEmpty) apply(delta)
    }

    fun onRunCompleted(chatId: String) {
        val delta = tracker.markCompleted(chatId)
        if (!delta.isEmpty) apply(delta)
    }

    fun onRunStopped(chatId: String) {
        val delta = tracker.stopLocal(chatId)
        if (!delta.isEmpty) apply(delta)
    }

    fun onRunFailed(chatId: String) {
        // 断流不等于服务端已经结束；保留监控并交给状态轮询判断。
    }

    fun stopListening(chatId: String) {
        val delta = tracker.stopListening(chatId)
        if (!delta.isEmpty) apply(delta)
    }

    fun removeChat(chatId: String) {
        val delta = tracker.removeChat(chatId)
        if (!delta.isEmpty) apply(delta)
    }

    fun clear() {
        conn = null
        val delta = tracker.clear()
        apply(delta)
    }

    fun shutdown() {
        clear()
    }

    private fun apply(delta: ChatOutputDelta) {
        if (!delta.isEmpty) {
            delta.cancelled.forEach { ChatOutputNotifier.cancel(context, it) }
            delta.started.forEach { ChatOutputNotifier.notifyRunning(context, it.chatId, it.name) }
        }
        _activeChats.value = tracker.activeEntries
        _monitoring.value = tracker.hasActive
        if (tracker.hasActive) {
            ensurePolling()
            ChatMonitorService.start(context)
        } else {
            pollJob?.cancel()
            pollJob = null
            ChatMonitorService.stop(context)
        }
        // 先同步当前活跃对话与前台服务，再移除完成对话的常驻通知并发布完成通知，
        // 避免前台通知把完成通知当成同一条更新而吞掉横幅。
        if (!delta.isEmpty) {
            delta.completed.forEach { entry ->
                if (notifyReplyDone()) {
                    ChatOutputNotifier.notifyDone(context, entry.chatId, entry.name)
                } else {
                    ChatOutputNotifier.cancel(context, entry.chatId)
                }
            }
        }
    }

    private fun ensurePolling() {
        if (pollJob?.isActive == true) return
        pollJob = scope.launch {
            while (isActive && tracker.hasActive) {
                delay(pollIntervalMs)
                val active = tracker.activeEntries
                val current = conn
                if (current != null && active.isNotEmpty()) {
                    val results = withContext(Dispatchers.IO) {
                        active.map { entry ->
                            entry.chatId to try {
                                Result.success(api.chatStatus(current, entry.chatId))
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Result.failure(e)
                            }
                        }
                    }
                    var delta = ChatOutputDelta()
                    for ((chatId, result) in results) {
                        result.onSuccess { status ->
                            val value = status.status?.trim()?.lowercase()
                            if (value != null) {
                                delta += tracker.observeStatus(
                                    chatId = chatId,
                                    running = value == "running",
                                    confirmIdle = true,
                                )
                            }
                        }.onFailure { error ->
                            if (error is ApiException && error.code == 404) {
                                delta += tracker.removeChat(chatId)
                            }
                        }
                    }
                    if (!delta.isEmpty) apply(delta)
                }
            }
        }
    }
}
