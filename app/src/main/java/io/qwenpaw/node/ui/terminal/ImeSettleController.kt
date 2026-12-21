package io.qwenpaw.node.ui.terminal

import android.os.SystemClock
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** 一次 IME 过渡稳定后的结果。 */
data class ImeSettleState(
    /** 已稳定的 IME 底部高度（px）。键盘动画期间保持旧值。 */
    val bottomPx: Int,
    /** 过渡尚未结束时为 true，调用方应冻结终端行列重排。 */
    val suspended: Boolean,
)

/**
 * 把 IME 底部高度从「逐帧动画值」收敛成「每次过渡只提交一次」。
 *
 * 直接在组合里读 `WindowInsets.ime` 会让终端每帧重组并重排；这里只用一个
 * 收集协程把逐帧值收进合并通道，稳定 120ms 后写一次状态。500ms 兜底避免
 * 某些输入法持续抖动时终端永远冻结。动画期间不再按帧创建/取消定时器。
 */
@Composable
fun rememberImeSettleState(
    debounceMs: Long = 120,
    watchdogMs: Long = 500,
): ImeSettleState {
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    var bottom by remember { mutableIntStateOf(0) }
    var suspended by remember { mutableStateOf(false) }

    LaunchedEffect(density, imeInsets) {
        val updates = Channel<Int>(Channel.CONFLATED)
        val producer = launch {
            snapshotFlow { imeInsets.getBottom(density) }.collect { updates.send(it) }
        }
        try {
            while (true) {
                val first = updates.receive()
                if (first == bottom) continue
                var pending = first
                if (!suspended) suspended = true
                val watchDeadline = SystemClock.uptimeMillis() + watchdogMs
                var settleDeadline = SystemClock.uptimeMillis() + debounceMs
                while (true) {
                    val now = SystemClock.uptimeMillis()
                    // 稳定性从最后一次变化起算，总时长不超过兜底上限。
                    val deadline = minOf(settleDeadline, watchDeadline)
                    if (now >= deadline) break
                    val next = withTimeoutOrNull(deadline - now) { updates.receive() }
                        ?: break
                    pending = next
                    settleDeadline = SystemClock.uptimeMillis() + debounceMs
                }
                bottom = pending
                suspended = false
            }
        } finally {
            producer.cancel()
            updates.close()
        }
    }

    return ImeSettleState(bottomPx = bottom, suspended = suspended)
}
