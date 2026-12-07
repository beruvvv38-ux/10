package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val LibertyDarkScheme =
  darkColorScheme(
    primary = LibertyAmber,
    onPrimary = LibertyAsphalt,
    secondary = LibertySlate,
    onSecondary = LibertyAsphalt,
    tertiary = StatusVerified,
    background = LibertyAsphalt,
    onBackground = LibertyOffWhite,
    surface = LibertyConcrete,
    onSurface = LibertyOffWhite,
    surfaceVariant = LibertySteel,
    onSurfaceVariant = LibertySlate,
    outline = LibertyBorder,
    error = StatusCritical,
    onError = LibertyOffWhite,
  )

@Composable
fun CuzzIvTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = LibertyDarkScheme,
    typography = CuzzTypography,
    content = content,
  )
}
