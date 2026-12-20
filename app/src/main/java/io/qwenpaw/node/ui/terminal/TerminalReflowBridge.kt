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

    /** 必须在字号状态更新前调用；读不到快照时静默放弃，不影响原有行为。 */
    fun capture(emulator: TerminalEmulator) {
        val snapshot = TerminalReflowReader.capture(emulator) ?: return
        val dims = emulator.dimensions
        pending = Pending(snapshot, dims.rows, dims.columns)
    }

    /**
     * 等待 Terminal 的新尺寸落地后重绘。[pending] 保留到真正应用或超时，
     * 这样 Compose 在字号连续变化时取消旧协程也不会丢掉快照。
     */
    suspend fun applyPending(emulator: TerminalEmulator) {
        val request = pending ?: return
        if (request.data.alternateScreen) {
            pending = null
            return
        }
        val deadline = SystemClock.uptimeMillis() + RESIZE_WAIT_MS
        while (true) {
            val dims = emulator.dimensions
            if (dims.rows != request.oldRows || dims.columns != request.oldCols) break
            if (SystemClock.uptimeMillis() >= deadline) {
                // 字号变化但网格没变（或窗口尚未布局），无需重排。
                pending = null
                return
            }
            delay(16)
        }
        val dims = emulator.dimensions
        if (dims.rows <= 0 || dims.columns <= 0 ||
            (dims.rows == request.oldRows && dims.columns == request.oldCols)
        ) {
            pending = null
            return
        }
        if (request.data.lines.isEmpty()) {
            pending = null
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
        pending = null
    }

    private companion object {
        const val RESIZE_WAIT_MS = 800L
    }
}
