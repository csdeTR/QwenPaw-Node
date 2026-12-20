package io.qwenpaw.node.ui.terminal

/** 终端重排只依赖的纯数据模型，便于 JVM 单测覆盖。 */
data class ReflowStyle(
    val fgArgb: Int? = null,
    val bgArgb: Int? = null,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Int = 0,
    val blink: Boolean = false,
    val reverse: Boolean = false,
    val strike: Boolean = false,
)

data class ReflowCell(
    val char: Char,
    val combining: String = "",
    val width: Int = 1,
    val style: ReflowStyle = ReflowStyle(),
)

/** 一条终端可视行；[softWrapped] 表示行尾是自动换行而非硬换行。 */
data class ReflowVisualLine(
    val cells: List<ReflowCell>,
    val softWrapped: Boolean,
)

data class ReflowResult(
    val rows: List<List<ReflowCell>>,
    val cursorRow: Int,
    val cursorCol: Int,
    /** 与 [rows] 对应：该行是否由软换行延续到下一行（重绘时不插入硬换行）。 */
    val rowSoftWrapped: List<Boolean> = emptyList(),
)

private data class WrappedRow(
    val cells: List<ReflowCell>,
    val logicalIndex: Int,
    val startOffset: Int,
    val width: Int,
)

/**
 * 把旧宽度下的可视行按 `softWrapped` 合并成逻辑行，再按 [cols] 重排。
 *
 * 硬换行保持行边界；CJK 双宽单元格整格换到下一行，必要时补一个空格对齐；
 * 光标按旧列位置映射到同一逻辑位置在新网格里的行列。
 * [cursorLine] 为包含 scrollback 的绝对可视行下标，[cursorCol] 为旧网格列号。
 */
fun reflowVisualLines(
    oldLines: List<ReflowVisualLine>,
    cursorLine: Int,
    cursorCol: Int,
    cols: Int,
): ReflowResult {
    require(cols > 0) { "cols must be positive" }
    if (oldLines.isEmpty()) return ReflowResult(emptyList(), 0, cursorCol.coerceAtLeast(0))
    val safeCursorLine = cursorLine.coerceIn(0, oldLines.lastIndex)
    // 终端快照包含整屏底部空白行；它们只是占位，写入重绘时会导致内容被顶出屏幕。
    // 保留到光标所在行为止，光标在空白行上时仍能定位光标。
    var lastMeaningful = oldLines.lastIndex
    while (lastMeaningful > safeCursorLine &&
        oldLines[lastMeaningful].cells.all { isBlankCell(it) }
    ) {
        lastMeaningful--
    }
    val effectiveLines = oldLines.subList(0, lastMeaningful + 1)

    val logical = mutableListOf<List<ReflowCell>>()
    var current = mutableListOf<ReflowCell>()
    var cursorLogical = 0
    var cursorOffset = 0

    effectiveLines.forEachIndexed { lineIndex, line ->
        val allCells = line.cells
        if (lineIndex == safeCursorLine) {
            cursorLogical = logical.size
            // 软换行链前面的可视行也属于同一逻辑行，偏移必须累加。
            cursorOffset = current.sumOf { it.width } + offsetAtColumn(allCells, cursorCol)
        }
        var end = allCells.size
        // 软换行行是满宽内容，保留全部；硬换行去掉尾部空白填充，避免重排后多出空行。
        if (!line.softWrapped) {
            while (end > 0 && isBlankCell(allCells[end - 1])) end--
        }
        current.addAll(allCells.subList(0, end))
        if (!line.softWrapped) {
            logical += current.toList()
            current = mutableListOf()
        }
    }
    if (current.isNotEmpty() || logical.isEmpty()) logical += current.toList()

    val wrapped = mutableListOf<WrappedRow>()
    logical.forEachIndexed { logicalIndex, cells ->
        if (cells.isEmpty()) {
            wrapped += WrappedRow(emptyList(), logicalIndex, 0, 0)
            return@forEachIndexed
        }
        var row = mutableListOf<ReflowCell>()
        var rowWidth = 0
        var startOffset = 0
        var consumed = 0
        fun flush() {
            wrapped += WrappedRow(row.toList(), logicalIndex, startOffset, rowWidth)
            row = mutableListOf()
            rowWidth = 0
            startOffset = consumed
        }
        cells.forEach { cell ->
            val width = cell.width.coerceAtLeast(1)
            if (rowWidth + width > cols && row.isNotEmpty()) {
                // 双宽字符放不下剩余一列时补一个空格，再整格换行。
                while (rowWidth < cols) {
                    row += ReflowCell(' ')
                    rowWidth += 1
                    consumed += 1
                }
                flush()
            }
            // 单个字符比当前网格还宽时也占一格，避免死循环。
            if (width > cols) {
                row += cell.copy(width = cols)
                rowWidth += cols
                consumed += cols
                flush()
            } else {
                row += cell
                rowWidth += width
                consumed += width
                if (rowWidth == cols) flush()
            }
        }
        if (row.isNotEmpty()) flush()
    }

    val safeCursorLogical = cursorLogical.coerceIn(0, logical.lastIndex)
    val candidates = wrapped.filter { it.logicalIndex == safeCursorLogical }
    val targetRow = if (cursorOffset > 0) {
        candidates.firstOrNull { cursorOffset < it.startOffset + it.width }
            ?: candidates.last()
    } else {
        candidates.firstOrNull { it.startOffset == 0 } ?: candidates.first()
    }
    val cursorRow = wrapped.indexOf(targetRow).coerceAtLeast(0)
    val cursorColNew = when {
        targetRow.width == 0 -> 0
        cursorOffset >= targetRow.startOffset + targetRow.width -> targetRow.width
        else -> cursorOffset - targetRow.startOffset
    }.coerceIn(0, cols)
    val softFlags = wrapped.mapIndexed { index, row ->
        val next = wrapped.getOrNull(index + 1)
        next != null && next.logicalIndex == row.logicalIndex
    }
    return ReflowResult(
        rows = wrapped.map { it.cells },
        cursorRow = cursorRow,
        cursorCol = cursorColNew,
        rowSoftWrapped = softFlags,
    )
}

private fun isBlankCell(cell: ReflowCell): Boolean =
    (cell.char == ' ' || cell.char == '\u0000') && cell.combining.isEmpty()

/** 光标列之前单元格宽度之和；列号是终端列（宽字符占两列）。 */
private fun offsetAtColumn(cells: List<ReflowCell>, column: Int): Int {
    if (column <= 0) return 0
    var col = 0
    var offset = 0
    for (cell in cells) {
        val width = cell.width.coerceAtLeast(1)
        if (col >= column) break
        if (col + width > column) break
        col += width
        offset += width
    }
    // 光标落在行尾空白之外（旧行被 trim 或 cursorCol 大于内容）时补足偏移。
    if (offset == col && col < column) offset += column - col
    return offset
}

/**
 * 生成重绘脚本：清屏/清 scrollback → 写入重排后的全部行 → 定位光标。
 *
 * 行数超过 [rows] 时由终端自然滚动，旧行进入 scrollback；不额外追加末尾换行。
 */
fun buildReflowAnsi(result: ReflowResult, rows: Int, cols: Int): String {
    require(rows > 0 && cols > 0) { "rows and cols must be positive" }
    val sb = StringBuilder()
    sb.append("\u001b[3J\u001b[2J\u001b[H")
    result.rows.forEachIndexed { index, cells ->
        if (index > 0) {
            val continued = result.rowSoftWrapped.getOrElse(index - 1) { false }
            if (!continued) sb.append("\r\n")
        }
        appendStyledRow(sb, cells)
    }
    val total = result.rows.size
    val screenStart = (total - rows).coerceAtLeast(0)
    val screenRow = (result.cursorRow - screenStart + 1).coerceIn(1, rows)
    val screenCol = result.cursorCol.coerceIn(0, cols - 1) + 1
    sb.append("\u001b[").append(screenRow).append(';').append(screenCol).append('H')
    return sb.toString()
}

private fun appendStyledRow(sb: StringBuilder, cells: List<ReflowCell>) {
    val plain = ReflowStyle()
    var currentStyle: ReflowStyle? = null
    cells.forEach { cell ->
        if (cell.style != plain && cell.style != currentStyle) {
            appendSgr(sb, cell.style)
            currentStyle = cell.style
        }
        when (cell.char) {
            '\u0000' -> sb.append(' ')
            else -> sb.append(cell.char)
        }
        if (cell.combining.isNotEmpty()) sb.append(cell.combining)
    }
    if (currentStyle != null) sb.append("\u001b[0m")
}

private fun appendSgr(sb: StringBuilder, style: ReflowStyle) {
    sb.append("\u001b[0")
    if (style.bold) sb.append(";1")
    if (style.italic) sb.append(";3")
    if (style.underline != 0) sb.append(";4")
    if (style.blink) sb.append(";5")
    if (style.reverse) sb.append(";7")
    if (style.strike) sb.append(";9")
    style.fgArgb?.let { sb.append(";38;2;").append((it shr 16) and 0xff).append(';').append((it shr 8) and 0xff).append(';').append(it and 0xff) }
    style.bgArgb?.let { sb.append(";48;2;").append((it shr 16) and 0xff).append(';').append((it shr 8) and 0xff).append(';').append(it and 0xff) }
    sb.append('m')
}
