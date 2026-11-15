package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

val Shapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),     // 16dp corner radius
    large = RoundedCornerShape(20.dp),      // 20dp corner radius
    extraLarge = RoundedCornerShape(24.dp)  // 24dp corner radius
)

private val DarkColorScheme =
  darkColorScheme(
    primary = AccentIndigo,
    secondary = AccentCyan,
    tertiary = AccentPink,
    background = DeepCharcoal,
    surface = DarkSurface,
    onPrimary = TextPrimary,
    onSecondary = DeepCharcoal,
    onTertiary = TextPrimary,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    error = SemanticError,
    onError = TextPrimary,
    surfaceVariant = CardSurface,
    onSurfaceVariant = TextSecondary,
    outline = BorderColor
  )

private val LightColorScheme = DarkColorScheme // Standard Force-Dark for premium cinema look

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = true, // Force dark-first visual look for premium cinema atmosphere
  dynamicColor: Boolean = false, // Disable dynamic colors to preserve our strict custom cinematic branding
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = DarkColorScheme,
    typography = Typography,
    shapes = Shapes,
    content = content
  )
}

