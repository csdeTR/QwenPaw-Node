package io.qwenpaw.node.notify

import android.content.Context
import io.qwenpaw.node.data.terminal.SshTunnelState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * 隧道后台闲置提醒。
 *
 * 仅当「应用在后台 + 隧道运行中 + 没有监控中的运行对话」连续满足 300 秒才提醒；
 * 任一条件变化都会取消计时并移除旧提醒。
 */
class TunnelIdleReminder(
    private val context: Context,
    private val scope: CoroutineScope,
    private val tunnelState: StateFlow<SshTunnelState>,
    private val chatMonitoring: StateFlow<Boolean>,
    private val inForeground: StateFlow<Boolean>,
    private val delayMs: Long = IDLE_REMINDER_DELAY_MS,
) {
    private var job: Job? = null

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            combine(inForeground, tunnelState, chatMonitoring) { foreground, tunnel, monitoring ->
                Triple(foreground, tunnel, monitoring)
            }.collectLatest { (foreground, tunnel, monitoring) ->
                val shouldArm = !foreground && tunnel is SshTunnelState.Running && !monitoring
                if (!shouldArm) {
                    SshTunnelNotifier.cancelIdleReminder(context)
                    return@collectLatest
                }
                SshTunnelNotifier.cancelIdleReminder(context)
                delay(delayMs)
                SshTunnelNotifier.showIdleReminder(context)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    companion object {
        const val IDLE_REMINDER_DELAY_MS = 300_000L
    }
}
