package io.qwenpaw.node.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalReflowTest {

    private fun line(text: String, softWrapped: Boolean = false, style: ReflowStyle = ReflowStyle()) =
        ReflowVisualLine(
            cells = text.map { ReflowCell(it, width = 1, style = style) },
            softWrapped = softWrapped,
        )

    private fun textOf(row: List<ReflowCell>): String = row.joinToString("") { it.char.toString() }

    @Test
    fun `soft wrapped rows merge and rewrap at new width`() {
        val old = listOf(
            line("abcd", softWrapped = true),
            line("efgh", softWrapped = true),
            line("ij"),
        )
        val wider = reflowVisualLines(old, cursorLine = 0, cursorCol = 0, cols = 8)
        assertEquals(listOf("abcdefgh", "ij"), wider.rows.map(::textOf))

        val narrower = reflowVisualLines(old, cursorLine = 0, cursorCol = 0, cols = 4)
        assertEquals(listOf("abcd", "efgh", "ij"), narrower.rows.map(::textOf))
    }

    @Test
    fun `hard line breaks are preserved`() {
        val old = listOf(line("abcdef"), line("gh"))
        val result = reflowVisualLines(old, cursorLine = 0, cursorCol = 0, cols = 3)
        assertEquals(listOf("abc", "def", "gh"), result.rows.map(::textOf))
    }

    @Test
    fun `cjk wide cell moves to next row with padding when needed`() {
        val line = ReflowVisualLine(
            cells = listOf(
                ReflowCell('a', width = 1),
                ReflowCell('中', width = 2),
            ),
            softWrapped = false,
        )
        val result = reflowVisualLines(listOf(line), cursorLine = 0, cursorCol = 0, cols = 2)
        assertEquals(listOf("a ", "中"), result.rows.map(::textOf))
        assertEquals(2, result.rows[0].sumOf { it.width })
    }

    @Test
    fun `cursor maps to wrapped row and column`() {
        val old = listOf(
            line("abcdefgh", softWrapped = false),
        )
        val result = reflowVisualLines(old, cursorLine = 0, cursorCol = 6, cols = 4)
        assertEquals(listOf("abcd", "efgh"), result.rows.map(::textOf))
        assertEquals(1, result.cursorRow)
        assertEquals(2, result.cursorCol)
    }

    @Test
    fun `scrollback lines participate in reflow`() {
        val old = listOf(
            line("scroll", softWrapped = true),
            line("back", softWrapped = false),
            line("screen", softWrapped = false),
        )
        val result = reflowVisualLines(old, cursorLine = 2, cursorCol = 6, cols = 6)
        assertTrue(result.rows.map(::textOf).contains("scroll"))
        assertEquals("back", result.rows[1].let(::textOf).take(4))
    }

    @Test
    fun `ansi script clears and positions cursor`() {
        val result = ReflowResult(
            rows = listOf(textOfRow("abc"), textOfRow("def")),
            cursorRow = 1,
            cursorCol = 2,
        )
        val script = buildReflowAnsi(result, rows = 6, cols = 10)
        assertTrue(script.startsWith("\u001b[3J\u001b[2J\u001b[H"))
        assertTrue(script.contains("abc\r\ndef"))
        assertTrue(script.endsWith("\u001b[2;3H"))
        assertFalse(script.contains("\u001b[1;1H"))
    }

    @Test
    fun `styles survive reflow as sgr`() {
        val style = ReflowStyle(fgArgb = 0xff112233.toInt(), bold = true)
        val old = listOf(line("ab", softWrapped = false, style = style))
        val result = reflowVisualLines(old, cursorLine = 0, cursorCol = 0, cols = 10)
        val script = buildReflowAnsi(result, rows = 3, cols = 10)
        assertTrue(script.contains("\u001b[0;1;38;2;17;34;51m"))
        assertEquals(style, result.rows.single().first().style)
    }

    @Test
    fun `cursor on continuation of soft wrapped logical line includes prior rows`() {
        val old = listOf(
            line("abcdefgh", softWrapped = true),
            line("ijkl", softWrapped = false),
        )
        val result = reflowVisualLines(old, cursorLine = 1, cursorCol = 2, cols = 6)
        assertEquals(listOf("abcdef", "ghijkl"), result.rows.map(::textOf))
        assertEquals(1, result.cursorRow)
        assertEquals(4, result.cursorCol)
    }

    @Test
    fun `soft wrapped rows replay without hard breaks and merge back when widened`() {
        val old = listOf(line("abcdefghij"))
        val narrow = reflowVisualLines(old, 0, 0, 4)
        assertEquals(listOf("abcd", "efgh", "ij"), narrow.rows.map(::textOf))
        assertEquals(listOf(true, true, false), narrow.rowSoftWrapped)
        val script = buildReflowAnsi(narrow, rows = 5, cols = 4)
        assertTrue(script.contains("abcdefghij"))
        assertFalse(script.contains("abcd\r\nefgh"))

        val back = reflowVisualLines(
            narrow.rows.mapIndexed { index, row ->
                ReflowVisualLine(row, narrow.rowSoftWrapped[index])
            },
            cursorLine = 0,
            cursorCol = 0,
            cols = 10,
        )
        assertEquals(listOf("abcdefghij"), back.rows.map(::textOf))
    }

    private fun textOfRow(text: String) = text.map { ReflowCell(it) }
}
