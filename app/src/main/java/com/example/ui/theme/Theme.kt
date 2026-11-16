package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = OrangePrimary,
    onPrimary = Color.White,
    primaryContainer = OrangeSoft,
    onPrimaryContainer = OrangeOnSoft,
    secondary = OrangeDeep,
    onSecondary = Color.White,
    secondaryContainer = OrangeSoft,
    onSecondaryContainer = OrangeDeep,
    tertiary = GreenSuccess,
    onTertiary = Color.White,
    tertiaryContainer = GreenSoft,
    onTertiaryContainer = GreenSuccess,
    background = Color(0xFFF6F6F8),
    onBackground = TextPrimary,
    surface = Color.White,
    onSurface = TextPrimary,
    surfaceVariant = Color(0xFFF6F6F8),
    onSurfaceVariant = TextSoft,
    outline = AppBorder,
    error = RedDanger,
    onError = Color.White,
    errorContainer = RedSoft,
    onErrorContainer = RedDanger
)

@Composable
fun PainelClientesTheme(
    darkTheme: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = AppTypography,
        content = content
    )
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    PainelClientesTheme(
        darkTheme = false,
        dynamicColor = false,
        content = content
    )
}

