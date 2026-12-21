package io.qwenpaw.node.ui.terminal

import android.os.SystemClock
import kotlinx.coroutines.delay
import org.connectbot.terminal.TerminalEmulator

/**
 * 字号变化前后的终端重排控制器。
 *
 * termlib 0.3.15 的 native resize 在列数变小时丢弃尾部行、放大时不合并软换行。
 * 这里不改依赖：在字号变更前抓一份快照（经 Java 读取器绕过 internal 元数据），
 * 待 Terminal 完成新布局的 resize 后，用纯 Kotlin 重排并借助终端转义序列重绘内容。
 * 备用屏幕交给应用自行重绘。
 */
class TerminalReflowController {

    private data class Pending(
        val data: TerminalReflowReader.SnapshotData,
        val oldRows: Int,
        val oldCols: Int,
    )

    private var pending: Pending? = null

    /** 当前是否还有尚未应用的重排；连续缩放时用它串行化字号变更。 */
    fun hasPending(): Boolean = pending != null

    /** 必须在字号状态更新前调用；读不到快照时静默放弃，不影响原有行为。 */
    fun capture(emulator: TerminalEmulator) {
        val snapshot = TerminalReflowReader.capture(emulator) ?: return
        val dims = emulator.dimensions
        pending = Pending(snapshot, dims.rows, dims.columns)
    }

    /**
     * 等新尺寸稳定并留出 shell 在 SIGWINCH 后重绘提示符的时间，再按新列数重绘。
     * 重绘前直接覆盖会与 readline 的重绘行数冲突，留下重复的提示符前缀。
     * [pending] 保留到真正应用，这样字号连续变化时取消旧协程也不会丢掉快照。
     */
    suspend fun applyPending(emulator: TerminalEmulator) {
        val request = pending ?: return
        if (request.data.alternateScreen) {
            if (pending === request) pending = null
            return
        }
        var dims = emulator.dimensions
        var settledAt = SystemClock.uptimeMillis()
        val deadline = settledAt + SETTLE_MAX_MS
        while (true) {
            delay(POLL_MS)
            val next = emulator.dimensions
            val now = SystemClock.uptimeMillis()
            if (next.rows != dims.rows || next.columns != dims.columns) {
                dims = next
                settledAt = now
            } else if (now - settledAt >= SETTLE_MS || now >= deadline) {
                break
            }
        }
        if (pending !== request) return
        dims = emulator.dimensions
        if (dims.rows <= 0 || dims.columns <= 0 || request.data.lines.isEmpty()) {
            if (pending === request) pending = null
            return
        }
        val result = reflowVisualLines(
            oldLines = request.data.lines,
            cursorLine = request.data.cursorLine,
            cursorCol = request.data.cursorCol,
            cols = dims.columns,
        )
        val script = buildReflowAnsi(result, dims.rows, dims.columns)
        runCatching { emulator.writeInput(script.toByteArray(Charsets.UTF_8)) }
        if (pending === request) pending = null
    }

    private companion object {
        const val POLL_MS = 32L
        const val SETTLE_MS = 450L
        const val SETTLE_MAX_MS = 4000L
    }
}
