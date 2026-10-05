package com.hefner.pillo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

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
 */
@Composable
fun PilloTheme(themeMode: String = "system", content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        content = content,
    )
}
