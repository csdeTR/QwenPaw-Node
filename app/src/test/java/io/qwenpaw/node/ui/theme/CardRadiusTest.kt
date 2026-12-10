package io.qwenpaw.node.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class CardRadiusTest {

    @Test
    fun constantsStayInExpectedRange() {
        assertEquals(0, CardRadius.MIN_DP)
        assertEquals(28, CardRadius.MAX_DP)
        assertEquals(16, CardRadius.DEFAULT_DP)
    }

    @Test
    fun clampBoundsValues() {
        assertEquals(0, CardRadius.clamp(-1))
        assertEquals(28, CardRadius.clamp(40))
        assertEquals(0, CardRadius.clamp(0))
        assertEquals(28, CardRadius.clamp(28))
        assertEquals(16, CardRadius.clamp(16))
    }
}