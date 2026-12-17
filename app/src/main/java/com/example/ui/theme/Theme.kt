package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class ThemeMode { DARK, LIGHT, SYSTEM }

private val DarkColorScheme = darkColorScheme(
    primary = ApkadeViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF282052),
    onPrimaryContainer = Color(0xFFE6DEFF),
    secondary = ApkadeCyan,
    onSecondary = Color(0xFF042028),
    secondaryContainer = Color(0xFF0E3545),
    onSecondaryContainer = Color(0xFFCFF8FF),
    tertiary = ApkadeSuccess,
    onTertiary = Color(0xFF04261B),
    background = ApkadeBgDark,
    onBackground = ApkadeTextPrimaryDark,
    surface = ApkadeBgDark,
    onSurface = ApkadeTextPrimaryDark,
    surfaceVariant = ApkadeCardDark,
    onSurfaceVariant = ApkadeTextSecondaryDark,
    surfaceContainerLowest = Color(0xFF080A12),
    surfaceContainerLow = ApkadeNavDark,
    surfaceContainer = ApkadeCardDark,
    surfaceContainerHigh = ApkadeCardElevatedDark,
    surfaceContainerHighest = Color(0xFF242A45),
    outline = ApkadeOutlineDark,
    outlineVariant = ApkadeOutlineSubtleDark,
    error = ApkadeError,
    onError = Color.White,
    errorContainer = Color(0xFF421824),
    onErrorContainer = Color(0xFFFFD8DF),
)

private val LightColorScheme = lightColorScheme(
    primary = ApkadeViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8E0FF),
    onPrimaryContainer = Color(0xFF251268),
    secondary = Color(0xFF0091A8),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD0F4FA),
    onSecondaryContainer = Color(0xFF00323B),
    tertiary = Color(0xFF0E9F6E),
    onTertiary = Color.White,
    background = ApkadeBgLight,
    onBackground = ApkadeTextPrimaryLight,
    surface = ApkadeBgLight,
    onSurface = ApkadeTextPrimaryLight,
    surfaceVariant = ApkadeCardLight,
    onSurfaceVariant = ApkadeTextSecondaryLight,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = ApkadeNavLight,
    surfaceContainer = ApkadeCardLight,
    surfaceContainerHigh = ApkadeCardElevatedLight,
    surfaceContainerHighest = Color(0xFFE1E6F4),
    outline = ApkadeOutlineLight,
    outlineVariant = Color(0xFFE7ECF6),
    error = Color(0xFFD92D4E),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4EA),
    onErrorContainer = Color(0xFF520818),
)

@Composable
fun ApkadeTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (isDark) DarkColorScheme else LightColorScheme,
        typography = ApkadeTypography,
        shapes = ApkadeShapes,
        content = content,
    )
}
