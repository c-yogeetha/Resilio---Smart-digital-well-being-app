package com.team.wellbeing.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ResilioDarkColors = darkColorScheme(
    primary = Color(0xFFC7A7FF),
    onPrimary = Color(0xFF2C174A),
    primaryContainer = Color(0xFF49316B),
    onPrimaryContainer = Color(0xFFEBDDFF),
    secondary = Color(0xFFB8C8F5),
    onSecondary = Color(0xFF202D4B),
    secondaryContainer = Color(0xFF303F61),
    onSecondaryContainer = Color(0xFFDCE3FF),
    tertiary = Color(0xFFE9B8D8),
    onTertiary = Color(0xFF40263A),
    background = Color(0xFF100E14),
    onBackground = Color(0xFFF3EFF8),
    surface = Color(0xFF18151E),
    onSurface = Color(0xFFF3EFF8),
    surfaceVariant = Color(0xFF292431),
    onSurfaceVariant = Color(0xFFC5BDCE),
    surfaceContainer = Color(0xFF201C27),
    surfaceContainerHigh = Color(0xFF292431),
    surfaceContainerHighest = Color(0xFF332E3B),
    outline = Color(0xFF8F859B),
    outlineVariant = Color(0xFF494251),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

private val ResilioLightColors = lightColorScheme(
    primary = Color(0xFF68449B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEBDDFF),
    onPrimaryContainer = Color(0xFF24113E),
    secondary = Color(0xFF52648D),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE3FF),
    onSecondaryContainer = Color(0xFF101D3A),
    tertiary = Color(0xFF80536F),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFD8EE),
    onTertiaryContainer = Color(0xFF321328),
    background = Color(0xFFF8F5FB),
    onBackground = Color(0xFF1D1922),
    surface = Color(0xFFFFFBFF),
    onSurface = Color(0xFF1D1922),
    surfaceVariant = Color(0xFFECE6F1),
    onSurfaceVariant = Color(0xFF4B4553),
    surfaceContainer = Color(0xFFF1ECF4),
    surfaceContainerHigh = Color(0xFFEAE4EE),
    surfaceContainerHighest = Color(0xFFE3DDE8),
    outline = Color(0xFF7A7182),
    outlineVariant = Color(0xFFD0C7D8),
    error = Color(0xFFBA1A1A),
    onError = Color.White
)

@Composable
fun ResilioTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // The brand palette stays consistent across devices; the system setting selects light/dark.
    val colors = if (darkTheme) ResilioDarkColors else ResilioLightColors
    MaterialTheme(
        colorScheme = colors,
        typography = Typography,
        content = content
    )
}
