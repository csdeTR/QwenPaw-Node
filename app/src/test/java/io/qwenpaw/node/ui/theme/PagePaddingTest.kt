package io.qwenpaw.node.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class PagePaddingTest {

    @Test
    fun constantsStayInExpectedRange() {
        assertEquals(0, PagePadding.MIN_DP)
        assertEquals(32, PagePadding.MAX_DP)
        assertEquals(16, PagePadding.DEFAULT_DP)
    }

    @Test
    fun clampBoundsValues() {
        assertEquals(0, PagePadding.clamp(-1))
        assertEquals(32, PagePadding.clamp(40))
        assertEquals(0, PagePadding.clamp(0))
        assertEquals(32, PagePadding.clamp(32))
        assertEquals(16, PagePadding.clamp(16))
    }
}
