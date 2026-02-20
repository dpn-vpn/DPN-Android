package com.oklookat.spectra.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DpnDarkColorScheme = darkColorScheme(
    primary = LinearDarkPrimary,
    onPrimary = LinearDarkBackground,
    secondary = LinearDarkSecondary,
    primaryContainer = LinearDarkBorder,
    onPrimaryContainer = LinearDarkPrimary,
    background = LinearDarkBackground,
    surface = LinearDarkSurface,
    surfaceVariant = LinearDarkBorder,
    onSurface = LinearDarkPrimary,
    onSurfaceVariant = LinearDarkSecondary,
    outline = LinearDarkBorder,
    error = LinearErrorVal
)

private val DpnLightColorScheme = lightColorScheme(
    primary = LinearLightPrimary,
    onPrimary = Color.White,
    secondary = LinearLightSecondary,
    primaryContainer = Color(0xFFE8EEFF),
    onPrimaryContainer = Color(0xFF113C96),
    background = LinearLightBackground,
    surface = LinearLightSurface,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurface = Color(0xFF0F172A),
    onSurfaceVariant = Color(0xFF475569),
    outline = LinearLightBorder,
    error = LinearErrorVal
)

@Composable
fun DpnTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DpnDarkColorScheme else DpnLightColorScheme
    val language = LocalConfiguration.current.locales[0]?.language ?: "en"
    val typography = appTypography(usePersianFont = language == "fa")
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        content = content
    )
}
