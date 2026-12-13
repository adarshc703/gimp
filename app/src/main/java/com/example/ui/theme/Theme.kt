package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val StudioDarkColorScheme =
  darkColorScheme(
    primary = StudioCyan,
    onPrimary = Color(0xFF04131D),
    primaryContainer = Color(0xFF0E344B),
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = StudioAmber,
    onSecondary = Color(0xFF1F1200),
    secondaryContainer = Color(0xFF422C06),
    onSecondaryContainer = Color(0xFFFDE68A),
    tertiary = StudioEmerald,
    background = StudioVoid,
    onBackground = StudioTextPrimary,
    surface = StudioSurface,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioPanel,
    onSurfaceVariant = StudioTextSecondary,
    surfaceContainer = StudioPanel,
    surfaceContainerHigh = StudioCard,
    outline = StudioBorder,
    outlineVariant = Color(0xFF282D3A),
    error = StudioCoral,
  )

private val StudioLightColorScheme =
  lightColorScheme(
    primary = StudioCyanDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF082F49),
    secondary = Color(0xFFD97706),
    background = LightBg,
    onBackground = Color(0xFF0F172A),
    surface = LightSurface,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = LightPanel,
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
  )

@Composable
fun GimpStudioTheme(
  darkTheme: Boolean = true,
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) StudioDarkColorScheme else StudioLightColorScheme
  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
