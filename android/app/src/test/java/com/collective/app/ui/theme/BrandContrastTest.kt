package com.collective.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The status pills, category labels and other accent text must be readable:
 * WCAG AA asks for 4.5:1 for text and 3:1 for icons. Checked on white, on
 * the pills' own tinted backgrounds, and on the dark scheme's backgrounds.
 */
class BrandContrastTest {

    private val accents = listOf(CollectiveEmber, CollectiveMint, CollectiveSky, CollectiveCoral, CollectiveViolet, CollectiveOrange)

    private fun channel(c: Float): Double = if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    private fun luminance(color: Color): Double =
        0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    /** [tint] laid over [background] at [alpha], as the pills draw their fill. */
    private fun over(tint: Color, alpha: Float, background: Color) = Color(
        red = tint.red * alpha + background.red * (1 - alpha),
        green = tint.green * alpha + background.green * (1 - alpha),
        blue = tint.blue * alpha + background.blue * (1 - alpha),
    )

    @Test
    fun `the raw accents fail as text on white - which is why the tones exist`() {
        assertThat(contrast(CollectiveEmber, Color.White)).isLessThan(2.0)
        assertThat(contrast(CollectiveMint, Color.White)).isLessThan(4.5)
    }

    @Test
    fun `light-scheme text tones pass 4,5 to 1 on white and on their own tinted pill`() {
        for (accent in accents) {
            val text = lightTextTone(accent)
            assertThat(contrast(text, Color.White)).isAtLeast(4.5)
            for (alpha in listOf(0.08f, 0.16f, 0.18f)) {
                assertThat(contrast(text, over(accent, alpha, Color.White))).isAtLeast(4.5)
            }
        }
    }

    @Test
    fun `dark-scheme text tones pass 4,5 to 1 on the night background and cards`() {
        for (accent in accents) {
            val text = darkTextTone(accent)
            for (background in listOf(NightBackground, NightContainer)) {
                assertThat(contrast(text, background)).isAtLeast(4.5)
                assertThat(contrast(text, over(accent, 0.16f, background))).isAtLeast(4.5)
            }
        }
    }

    @Test
    fun `read ticks stay visible on the violet bubble in both themes`() {
        assertThat(contrast(ReadTickOnBrand, CollectiveViolet)).isAtLeast(3.0)
        assertThat(contrast(ReadTickOnBrand, CollectiveVioletDeep)).isAtLeast(3.0)
    }

    @Test
    fun `the time inside your own bubble passes 4,5 to 1`() {
        assertThat(contrast(Color.White, CollectiveViolet)).isAtLeast(4.5)
        assertThat(contrast(Color.White, CollectiveVioletDeep)).isAtLeast(4.5)
        // Why it isn't dimmed: 90% white on the dark theme's violet falls short.
        assertThat(contrast(over(Color.White, 0.9f, CollectiveViolet), CollectiveViolet)).isLessThan(4.5)
    }
}
