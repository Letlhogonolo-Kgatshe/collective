package com.collective.app.ui.theme

import androidx.compose.ui.graphics.Color

// Collective's palette. The violet comes from the Part 1 mockups; the amber
// "Ember" accent and "Mint" are the brand's second and third voices - stars,
// points and badges are Ember, anything completed or confirmed is Mint. The
// dark neutrals are tinted violet rather than Material's plain greys, so even
// empty surfaces read as Collective. res/values/colors.xml mirrors the
// window background for the XML theme.

// Brand
val CollectiveViolet = Color(0xFF7C4DFF)
val CollectiveVioletDeep = Color(0xFF5B2EE0)
val CollectiveIndigo = Color(0xFF2E1A8F)
val CollectiveEmber = Color(0xFFFFB020)
val CollectiveMint = Color(0xFF2EC4A6)
val CollectiveCoral = Color(0xFFFF6B6B)
val CollectiveSky = Color(0xFF4DA3FF)
/** Read ticks on your own (violet) chat bubbles. */
val ReadTickOnBrand = Color(0xFF9FE3FF)
/** The "creative" category accent. */
val CollectiveOrange = Color(0xFFFF7A59)

// Dark neutrals
val NightBackground = Color(0xFF0F0B1E)
val NightSurface = Color(0xFF140F26)
val NightContainerLowest = Color(0xFF110C21)
val NightContainerLow = Color(0xFF19132D)
val NightContainer = Color(0xFF1E1735)
val NightContainerHigh = Color(0xFF261E41)
val NightContainerHighest = Color(0xFF2F264E)
val NightOnSurface = Color(0xFFF5F3FA)
val NightOnSurfaceVariant = Color(0xFFB3ABC9)
val NightOutline = Color(0xFF5B5078)
val NightOutlineVariant = Color(0xFF2F2748)

// Light neutrals
val DayBackground = Color(0xFFF7F5FC)
val DaySurface = Color(0xFFFFFFFF)
val DayContainerLowest = Color(0xFFFFFFFF)
val DayContainerLow = Color(0xFFF4F1FB)
val DayContainer = Color(0xFFEFEBF9)
val DayContainerHigh = Color(0xFFE9E4F6)
val DayContainerHighest = Color(0xFFE2DCF1)
val DayOnSurface = Color(0xFF1A1625)
val DayOnSurfaceVariant = Color(0xFF5E5773)
val DayOutline = Color(0xFF8D86A3)
val DayOutlineVariant = Color(0xFFDCD6EA)

/**
 * Avatar fills - solid brand colours (no gradients), picked per person so the
 * same student always gets the same colour.
 */
val AvatarColors: List<Color> = listOf(
    CollectiveViolet,
    Color(0xFFE5486B),
    Color(0xFF168A9E),
    Color(0xFF3A6FD8),
    Color(0xFFD9822B),
)
