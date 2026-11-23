package io.qwenpaw.node.ui.theme

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeModeTest {

    @Test
    fun systemFollowsDeviceDarkness() {
        assertTrue(ThemeMode.SYSTEM.resolveDark(systemDark = true))
        assertFalse(ThemeMode.SYSTEM.resolveDark(systemDark = false))
    }

    @Test
    fun forcedModesIgnoreDeviceDarkness() {
        assertFalse(ThemeMode.LIGHT.resolveDark(systemDark = true))
        assertFalse(ThemeMode.LIGHT.resolveDark(systemDark = false))
        assertTrue(ThemeMode.DARK.resolveDark(systemDark = true))
        assertTrue(ThemeMode.DARK.resolveDark(systemDark = false))
    }
}
