package io.qwenpaw.node.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import org.junit.Assert.assertEquals
import org.junit.Test

/** 界面字号必须覆盖整套 15 个排版样式。 */
class TypographyScaleTest {

    private fun styles(t: Typography): List<Pair<String, TextStyle>> = listOf(
        "displayLarge" to t.displayLarge,
        "displayMedium" to t.displayMedium,
        "displaySmall" to t.displaySmall,
        "headlineLarge" to t.headlineLarge,
        "headlineMedium" to t.headlineMedium,
        "headlineSmall" to t.headlineSmall,
        "titleLarge" to t.titleLarge,
        "titleMedium" to t.titleMedium,
        "titleSmall" to t.titleSmall,
        "bodyLarge" to t.bodyLarge,
        "bodyMedium" to t.bodyMedium,
        "bodySmall" to t.bodySmall,
        "labelLarge" to t.labelLarge,
        "labelMedium" to t.labelMedium,
        "labelSmall" to t.labelSmall,
    )

    @Test
    fun `all fifteen styles scale together`() {
        val base = Typography()
        val scaled = scaledTypography(1.6f)
        styles(base).zip(styles(scaled)).forEach { (before, after) ->
            assertEquals("${before.first} fontSize", before.second.fontSize.value * 1.6f, after.second.fontSize.value, 0.01f)
            assertEquals("${before.first} lineHeight", before.second.lineHeight.value * 1.6f, after.second.lineHeight.value, 0.01f)
        }
    }

    @Test
    fun `scale one keeps the base typography`() {
        val base = Typography()
        val scaled = scaledTypography(1f)
        styles(base).zip(styles(scaled)).forEach { (before, after) ->
            assertEquals(before.second.fontSize.value, after.second.fontSize.value, 0.01f)
            assertEquals(before.second.lineHeight.value, after.second.lineHeight.value, 0.01f)
        }
    }
}
