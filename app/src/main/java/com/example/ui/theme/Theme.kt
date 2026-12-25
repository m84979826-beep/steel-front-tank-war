package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val SteelFrontDarkScheme = darkColorScheme(
    primary = TacticalBrass,
    onPrimary = SteelVoid,
    primaryContainer = BlueTeamDark,
    onPrimaryContainer = SteelText,
    secondary = BlueTeam,
    onSecondary = SteelText,
    secondaryContainer = SteelPanel,
    onSecondaryContainer = SteelText,
    tertiary = RedTeam,
    onTertiary = SteelText,
    background = SteelVoid,
    onBackground = SteelText,
    surface = SteelSurface,
    onSurface = SteelText,
    surfaceVariant = SteelPanel,
    onSurfaceVariant = SteelMuted,
    outline = SteelPanelBorder,
    error = RedTeam,
    onError = SteelText
)

@Composable
fun SteelFrontTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SteelFrontDarkScheme,
        typography = SteelFrontTypography,
        content = content
    )
}
