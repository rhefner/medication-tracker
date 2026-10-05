package com.hefner.pillo.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

val primaryDark = Color(0xFF7FDB6F)
val errorContainerDark = Color(0xFF93000A)
val backgroundDark = Color(0xFF0F1115)
val surfaceDark = Color(0xFF171A1F)
val surfaceVariantDark = Color(0xFF252A31)
val primaryContainerDark = Color(0xFF005300)
val onSurfaceDark = Color(0xFFE2E2E9)
val onSurfaceVariantDark = Color(0xFFC0C7CE)

private val DarkColors = darkColorScheme(
    primary = primaryDark,
    onPrimary = Color(0xFF003909),
    primaryContainer = primaryContainerDark,
    onPrimaryContainer = Color(0xFF97F799),
    errorContainer = errorContainerDark,
    onErrorContainer = Color(0xFFFFB4AB),
    background = backgroundDark,
    onBackground = onSurfaceDark,
    surface = surfaceDark,
    onSurface = onSurfaceDark,
    surfaceVariant = surfaceVariantDark,
    onSurfaceVariant = onSurfaceVariantDark,
    outline = Color(0xFF8A9189),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F6D33),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB7F0B4),
    onPrimaryContainer = Color(0xFF00210A),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFFBFDF8),
    onBackground = Color(0xFF191C1A),
    surface = Color(0xFFFBFDF8),
    onSurface = Color(0xFF191C1A),
    surfaceVariant = Color(0xFFDDE5DA),
    onSurfaceVariant = Color(0xFF414941),
    outline = Color(0xFF717970),
)

/**
 * Theme with explicit mode: "system" follows the OS, "dark"/"light" force.
 *
 * ux22 W1: when [dynamicColor] is on (and the device is Android 12+), the wallpaper-based
 * Material You scheme replaces the hardcoded green palette; the brand scheme stays the
 * fallback for every other case, so the toggle defaults to off and can never strand a
 * pre-S device without a scheme.
 */
@Composable
fun PilloTheme(
    themeMode: String = "system",
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val useDynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = when {
        useDynamic && dark -> dynamicDarkColorScheme(context)
        useDynamic && !dark -> dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}
