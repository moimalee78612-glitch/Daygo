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

private val DaygoLightColorScheme = lightColorScheme(
    primary = DaygoBlue,
    onPrimary = Color.White,
    primaryContainer = DaygoBlueSoft,
    onPrimaryContainer = DaygoCobaltDeep,
    secondary = DaygoGreen,
    onSecondary = Color.White,
    secondaryContainer = DaygoGreenSoft,
    onSecondaryContainer = DaygoGreen,
    tertiary = DaygoAmber,
    onTertiary = Color.White,
    tertiaryContainer = DaygoAmberSoft,
    onTertiaryContainer = Color(0xFF9A3412),
    background = DaygoBackgroundLight,
    onBackground = DaygoSlateDark,
    surface = DaygoSurfaceLight,
    onSurface = DaygoSlateDark,
    surfaceVariant = DaygoSurfaceVariantLight,
    onSurfaceVariant = DaygoSlateMuted,
    outline = DaygoSlateOutline,
    outlineVariant = Color(0xFFE2ECEA),
    error = DaygoRed,
    onError = Color.White,
    errorContainer = DaygoRedSoft,
    onErrorContainer = DaygoRed
)

private val DaygoDarkColorScheme = darkColorScheme(
    primary = DaygoBlueBright,
    onPrimary = Color(0xFF042623),
    primaryContainer = DaygoBlueSoftDark,
    onPrimaryContainer = Color(0xFF99F6E4),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF062116),
    secondaryContainer = DaygoGreenSoftDark,
    onSecondaryContainer = Color(0xFF6EE7B7),
    tertiary = Color(0xFFFB923C),
    onTertiary = Color(0xFF2B1204),
    tertiaryContainer = DaygoAmberSoftDark,
    onTertiaryContainer = Color(0xFFFED7AA),
    background = DaygoBackgroundDark,
    onBackground = Color(0xFFEBF4F2),
    surface = DaygoSurfaceDark,
    onSurface = Color(0xFFEBF4F2),
    surfaceVariant = DaygoSurfaceVariantDark,
    onSurfaceVariant = Color(0xFF92B0AA),
    outline = DaygoOutlineDark,
    outlineVariant = Color(0xFF1F3430),
    error = Color(0xFFF16A6A),
    onError = Color(0xFF2B090B),
    errorContainer = DaygoRedSoftDark,
    onErrorContainer = Color(0xFFFFB3B3)
)

val DaygoShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun DaygoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DaygoDarkColorScheme else DaygoLightColorScheme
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
        typography = DaygoTypography,
        shapes = DaygoShapes,
        content = content
    )
}
