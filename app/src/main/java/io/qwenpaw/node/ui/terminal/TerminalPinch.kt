package io.qwenpaw.node.ui.terminal

import io.qwenpaw.node.data.terminal.TerminalStore
import kotlin.math.roundToInt

/**
 * 双指缩放的目标字号：以开始缩放时的字号与两指间距按比例换算，
 * 再限制到终端持久字号的取值范围。
 */
internal fun pinchFontSize(
    startSizeSp: Int,
    startSpan: Float,
    currentSpan: Float,
): Int {
    if (startSpan <= 0f || currentSpan <= 0f ||
        !startSpan.isFinite() || !currentSpan.isFinite()
    ) {
        return startSizeSp.coerceIn(TerminalStore.MIN_FONT_SIZE, TerminalStore.MAX_FONT_SIZE)
    }
    return (startSizeSp * (currentSpan / startSpan))
        .roundToInt()
        .coerceIn(TerminalStore.MIN_FONT_SIZE, TerminalStore.MAX_FONT_SIZE)
}
