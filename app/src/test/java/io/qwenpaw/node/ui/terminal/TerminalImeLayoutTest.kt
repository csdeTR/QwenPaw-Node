package io.qwenpaw.node.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

class TerminalImeLayoutTest {

    @Test
    fun `bottom inset follows keyboard when visible and keeps navigation baseline when hidden`() {
        assertEquals(48, terminalBottomInset(0, 48))
        assertEquals(900, terminalBottomInset(900, 48))
        assertEquals(0, terminalBottomInset(0, 0))
        assertEquals(48, terminalBottomInset(10, 48))
    }

    @Test
    fun `key bar follows live ime during open and close`() {
        // 展开：稳定值仍为导航栏 48，实时键盘 600、900 时键栏从导航栏基线上移。
        assertEquals(-552, terminalKeyBarOffset(600, 0, 48))
        assertEquals(-852, terminalKeyBarOffset(900, 0, 48))
        // 收起：稳定值为键盘高度 900，实时高度 600 → 48 时键栏下移。
        assertEquals(300, terminalKeyBarOffset(600, 900, 48))
        assertEquals(852, terminalKeyBarOffset(0, 900, 48))
        assertEquals(900, terminalKeyBarOffset(0, 900, 0))
    }

    @Test
    fun `stage extra inset keeps black area above navigation baseline`() {
        assertEquals(0, terminalStageExtraInset(0, 48))
        assertEquals(852, terminalStageExtraInset(900, 48))
        assertEquals(900, terminalStageExtraInset(900, 0))
        assertEquals(0, terminalStageExtraInset(0, 0))
    }

    @Test
    fun `invalid negative values clamp safely`() {
        assertEquals(0, terminalBottomInset(-10, -5))
        assertEquals(0, terminalKeyBarOffset(-100, -100, -1))
        assertEquals(0, terminalStageExtraInset(-30, -1))
    }
}
