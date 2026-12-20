package com.jmcomic.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

enum class JmThemeMode { Auto, Light, Dark }

enum class JmAccent { Orange, Pink }

@Composable
fun JmTheme(
    mode: JmThemeMode = JmThemeMode.Auto,
    accent: JmAccent = JmAccent.Orange,
    fontFamily: androidx.compose.ui.text.font.FontFamily = androidx.compose.ui.text.font.FontFamily.Default,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        JmThemeMode.Auto -> isSystemInDarkTheme()
        JmThemeMode.Light -> false
        JmThemeMode.Dark -> true
    }
    val primary = when {
        dark && accent == JmAccent.Orange -> OrangeDark
        dark -> PinkDark
        accent == JmAccent.Orange -> Orange
        else -> Pink
    }
    val container = if (accent == JmAccent.Orange) OrangeContainer else PinkContainer
    val scheme = if (dark) {
        darkColorScheme(
            primary = primary,
            onPrimary = androidx.compose.ui.graphics.Color.Black,
            primaryContainer = container.copy(alpha = 0.35f),
            onPrimaryContainer = DarkOnSurface,
            secondary = primary,
            background = DarkSurface,
            onBackground = DarkOnSurface,
            surface = DarkSurface,
            onSurface = DarkOnSurface,
            surfaceVariant = DarkSurfaceVariant,
            onSurfaceVariant = DarkOnSurfaceVariant,
            outline = DarkOutline,
            error = Danger,
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = androidx.compose.ui.graphics.Color.White,
            primaryContainer = container,
            onPrimaryContainer = LightOnSurface,
            secondary = primary,
            background = LightSurface,
            onBackground = LightOnSurface,
            surface = LightSurface,
            onSurface = LightOnSurface,
            surfaceVariant = LightSurfaceVariant,
            onSurfaceVariant = LightOnSurfaceVariant,
            outline = LightOutline,
            error = Danger,
        )
    }
    MaterialTheme(colorScheme = scheme, typography = jmTypography(fontFamily), content = content)
}
