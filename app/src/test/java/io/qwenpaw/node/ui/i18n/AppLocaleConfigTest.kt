package io.qwenpaw.node.ui.i18n

import android.content.res.Configuration
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.RobolectricTestRunner
import org.junit.runner.RunWith

@RunWith(RobolectricTestRunner::class)
class AppLocaleConfigTest {

    @Test
    fun localeConfigKeepsNightModeAndOnlyChangesLanguage() {
        val base = Configuration().apply {
            uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL
            orientation = Configuration.ORIENTATION_LANDSCAPE
            setLocale(Locale.US)
            setLocales(android.os.LocaleList(Locale.US))
            fontScale = 1.25f
        }
        val wrapped = AppLocale.localeConfig(base, Locale.SIMPLIFIED_CHINESE)

        assertEquals("zh", wrapped.locales[0].language)
        assertEquals(Configuration.UI_MODE_NIGHT_YES, wrapped.uiMode and Configuration.UI_MODE_NIGHT_MASK)
        assertEquals(Configuration.ORIENTATION_LANDSCAPE, wrapped.orientation)
        assertEquals(1.25f, wrapped.fontScale, 0f)
    }
}
