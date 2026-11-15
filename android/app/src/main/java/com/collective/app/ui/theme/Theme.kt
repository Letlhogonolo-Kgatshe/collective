package com.collective.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Collective is designed dark-first (per the mockups), with a matching light
 * scheme. Which one shows is the user's choice in Settings -> Theme
 * (system / light / dark); see MainActivity.
 *
 * Every colour role is set explicitly - containers, outlines, tertiary -
 * so no component falls back to Material's stock lavender.
 */
private val CollectiveDarkColorScheme = darkColorScheme(
    primary = CollectiveViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A2380),
    onPrimaryContainer = Color(0xFFE6DDFF),
    secondary = CollectiveEmber,
    onSecondary = Color(0xFF2A1B00),
    secondaryContainer = Color(0xFF3D2F12),
    onSecondaryContainer = Color(0xFFFFDDA6),
    tertiary = CollectiveMint,
    onTertiary = Color(0xFF00281F),
    tertiaryContainer = Color(0xFF12443B),
    onTertiaryContainer = Color(0xFFB4F5E6),
    background = NightBackground,
    onBackground = NightOnSurface,
    surface = NightSurface,
    onSurface = NightOnSurface,
    surfaceVariant = NightContainerHigh,
    onSurfaceVariant = NightOnSurfaceVariant,
    surfaceContainerLowest = NightContainerLowest,
    surfaceContainerLow = NightContainerLow,
    surfaceContainer = NightContainer,
    surfaceContainerHigh = NightContainerHigh,
    surfaceContainerHighest = NightContainerHighest,
    outline = NightOutline,
    outlineVariant = NightOutlineVariant,
    error = CollectiveCoral,
    onError = Color(0xFF3B0A0A),
    errorContainer = Color(0xFF5C1E22),
    onErrorContainer = Color(0xFFFFDAD8),
)

private val CollectiveLightColorScheme = lightColorScheme(
    primary = CollectiveVioletDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8DEFF),
    onPrimaryContainer = Color(0xFF22105E),
    // Deep enough to be text on white (5.1:1), e.g. "You rated 5 stars".
    secondary = Color(0xFF996300),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE7B8),
    onSecondaryContainer = Color(0xFF3D2800),
    tertiary = Color(0xFF00796B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC6F3EA),
    onTertiaryContainer = Color(0xFF00382F),
    background = DayBackground,
    onBackground = DayOnSurface,
    surface = DaySurface,
    onSurface = DayOnSurface,
    surfaceVariant = DayContainerHigh,
    onSurfaceVariant = DayOnSurfaceVariant,
    surfaceContainerLowest = DayContainerLowest,
    surfaceContainerLow = DayContainerLow,
    surfaceContainer = DayContainer,
    surfaceContainerHigh = DayContainerHigh,
    surfaceContainerHighest = DayContainerHighest,
    outline = DayOutline,
    outlineVariant = DayOutlineVariant,
    error = Color(0xFFD93A3F),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD8),
    onErrorContainer = Color(0xFF410006),
)

/** Softer, rounder corners than Material's defaults - cards and sheets feel like tiles, not forms. */
val CollectiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun CollectiveTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) CollectiveDarkColorScheme else CollectiveLightColorScheme,
        typography = CollectiveTypography,
        shapes = CollectiveShapes,
        content = content
    )
}
