package com.collective.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Theme-aware tokens that Material's colour roles don't cover. Every screen
 * goes through these rather than raw hex, so light and dark both stay
 * readable - see the audit notes in README ("Design audit").
 *
 * Reference: https://www.w3.org/TR/WCAG21/#contrast-minimum
 */

/** True on the light scheme (decided from the background, so it follows Settings -> Theme too). */
@Composable
@ReadOnlyComposable
fun isLightTheme(): Boolean = MaterialTheme.colorScheme.background.luminance() > 0.5f

// Brand accents are bright, which reads well on the dark scheme but fails
// text contrast on white (Ember 1.8:1, Mint 2.2:1, Sky 2.6:1, Coral 2.8:1).
// On the light scheme, text and small icons use a deeper tone of the same
// hue instead - each one at least 4.5:1 on white and on its own 8-16% tint.
private val LightTextTones: Map<Color, Color> = mapOf(
    CollectiveEmber to Color(0xFF9A5B00),
    CollectiveMint to Color(0xFF00796B),
    CollectiveSky to Color(0xFF1565C0),
    CollectiveCoral to Color(0xFFC62828),
    CollectiveViolet to CollectiveVioletDeep,
    CollectiveOrange to Color(0xFFB23C17),
)

/** The deeper, readable tone of a brand accent for text and small icons on the light scheme. */
fun lightTextTone(accent: Color): Color = LightTextTones[accent] ?: accent

/** On the dark scheme the accents read well as they are - except violet (4.0:1 on the night background), which gets a lighter tint. */
fun darkTextTone(accent: Color): Color = if (accent == CollectiveViolet) Color(0xFFB39DFF) else accent

/** A brand accent used as text or a small icon: its readable tone for the current scheme. */
@Composable
@ReadOnlyComposable
fun Color.asText(): Color = if (isLightTheme()) lightTextTone(this) else darkTextTone(this)

/**
 * Background for cards that sit on the screen background. On the dark
 * scheme the lowest container (#110C21) is the same as the background
 * (#0F0B1E), so cards lost their edges; there they step up one level.
 */
@Composable
@ReadOnlyComposable
fun cardSurface(): Color =
    if (isLightTheme()) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainer

/** The Home "Your plan" blocks: pastel on light, deep tones of the same hues on dark. */
data class HomeBlockColors(
    val bookings: Color,
    val transport: Color,
    val actions: Color,
    /** Text and icons on the blocks. */
    val content: Color,
    /** The small label pill and the round action buttons. */
    val chip: Color,
)

@Composable
@ReadOnlyComposable
fun homeBlockColors(): HomeBlockColors = if (isLightTheme()) {
    HomeBlockColors(
        bookings = Color(0xFFFFC56B),
        transport = Color(0xFFA9CCFF),
        actions = Color(0xFFF2B8E6),
        content = Color(0xFF1A1625),
        chip = Color.White.copy(alpha = 0.6f),
    )
} else {
    HomeBlockColors(
        bookings = Color(0xFF4A3410),
        transport = Color(0xFF1B3354),
        actions = Color(0xFF45213F),
        content = Color(0xFFF5F3FA),
        chip = Color.White.copy(alpha = 0.12f),
    )
}
