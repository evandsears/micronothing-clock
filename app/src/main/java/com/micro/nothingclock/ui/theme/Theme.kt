package com.micro.nothingclock.ui.theme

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
import com.micro.nothingclock.data.AppThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = NothingRedLight,
    onPrimary = Color.White,
    primaryContainer = NothingRedContainerDark,
    onPrimaryContainer = Color(0xFFFFDAD6),
    secondary = Color(0xFFE5E5EA),
    onSecondary = Color(0xFF111113),
    secondaryContainer = Color(0xFF26262B),
    onSecondaryContainer = Color(0xFFF5F5F7),
    tertiary = Color(0xFF70B6F6),
    onTertiary = Color(0xFF003258),
    tertiaryContainer = Color(0xFF00497D),
    onTertiaryContainer = Color(0xFFD1E4FF),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceContainerHigh,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2A0002),
    errorContainer = Color(0xFF3A1114),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val LightColorScheme = lightColorScheme(
    primary = NothingRed,
    onPrimary = Color.White,
    primaryContainer = NothingRedContainerLight,
    onPrimaryContainer = Color(0xFF410002),
    secondary = Color(0xFF1C1C1F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8E8EC),
    onSecondaryContainer = Color(0xFF111113),
    tertiary = Color(0xFF00639B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCEE5FF),
    onTertiaryContainer = Color(0xFF001D33),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceContainerHigh,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFCE6E6),
    onErrorContainer = Color(0xFF5F0A0D)
)

@Composable
fun MicroNothingClockTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemInDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> systemInDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    // Nothing OS 5.0 hybrid: keep structural surfaces crisp monochrome (pure black / neutral light),
    // while letting Android's Dynamic Color shine cleanly on accents, switches, and interactive highlights.
    val baseScheme = if (isDark) DarkColorScheme else LightColorScheme
    val colorScheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val dynamic = if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        baseScheme.copy(
            primary = dynamic.primary,
            onPrimary = dynamic.onPrimary,
            primaryContainer = dynamic.primaryContainer,
            onPrimaryContainer = dynamic.onPrimaryContainer,
            tertiary = dynamic.tertiary,
            onTertiary = dynamic.onTertiary,
            tertiaryContainer = dynamic.tertiaryContainer,
            onTertiaryContainer = dynamic.onTertiaryContainer
        )
    } else {
        baseScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = NothingTypography,
        content = content
    )
}
