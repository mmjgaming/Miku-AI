package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val MikuDarkColorScheme = darkColorScheme(
    primary = MikuTeal,
    onPrimary = Color(0xFF03201F),
    primaryContainer = MikuTealContainerDark,
    onPrimaryContainer = MikuOnTealContainerDark,
    secondary = MikuCoral,
    onSecondary = Color(0xFF31071C),
    secondaryContainer = MikuCoralContainerDark,
    onSecondaryContainer = MikuOnCoralContainerDark,
    tertiary = MikuIce,
    onTertiary = Color(0xFF052030),
    tertiaryContainer = MikuIceContainerDark,
    onTertiaryContainer = Color(0xFFBAE6FD),
    background = ObsidianBg,
    onBackground = ObsidianOnSurface,
    surface = ObsidianSurface,
    onSurface = ObsidianOnSurface,
    surfaceVariant = ObsidianContainer,
    onSurfaceVariant = ObsidianOnSurfaceVariant,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianContainerLow,
    surfaceContainer = ObsidianContainer,
    surfaceContainerHigh = ObsidianContainerHigh,
    surfaceContainerHighest = ObsidianContainerHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = StatusRose,
    onError = Color(0xFF380612),
    errorContainer = StatusRoseContainerDark,
    onErrorContainer = Color(0xFFFECDD3),
)

private val MikuLightColorScheme = lightColorScheme(
    primary = MikuTealDeep,
    onPrimary = Color.White,
    primaryContainer = MikuTealContainerLight,
    onPrimaryContainer = MikuOnTealContainerLight,
    secondary = MikuCoralDeep,
    onSecondary = Color.White,
    secondaryContainer = MikuCoralContainerLight,
    onSecondaryContainer = MikuOnCoralContainerLight,
    tertiary = Color(0xFF0284C7),
    onTertiary = Color.White,
    tertiaryContainer = MikuIceContainerLight,
    onTertiaryContainer = Color(0xFF0C4A6E),
    background = MistBg,
    onBackground = MistOnSurface,
    surface = MistSurface,
    onSurface = MistOnSurface,
    surfaceVariant = MistContainer,
    onSurfaceVariant = MistOnSurfaceVariant,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = MistContainerLow,
    surfaceContainer = MistContainer,
    surfaceContainerHigh = MistContainerHigh,
    surfaceContainerHighest = MistContainerHighest,
    outline = MistOutline,
    outlineVariant = MistOutlineVariant,
    error = Color(0xFFE11D48),
    onError = Color.White,
    errorContainer = StatusRoseContainerLight,
    onErrorContainer = Color(0xFF881337),
)

val MikuShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun MikuTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) MikuDarkColorScheme else MikuLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MikuTypography,
        shapes = MikuShapes,
        content = content
    )
}
