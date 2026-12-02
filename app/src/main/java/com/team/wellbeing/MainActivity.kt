package com.team.wellbeing

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import com.team.wellbeing.ui.screens.DashboardScreen

private val ResilioColorScheme = darkColorScheme(
    primary = Color(0xFFB68CFF),
    onPrimary = Color(0xFF1B102A),
    primaryContainer = Color(0xFF56367D),
    onPrimaryContainer = Color(0xFFF0E7FF),
    secondary = Color(0xFFD9C1FF),
    onSecondary = Color(0xFF241837),
    secondaryContainer = Color(0xFF38264F),
    onSecondaryContainer = Color(0xFFE8DCFA),
    tertiary = Color(0xFFE8B4D7),
    onTertiary = Color(0xFF2A1425),
    background = Color(0xFF09080D),
    onBackground = Color(0xFFF7F3FF),
    surface = Color(0xFF17131F),
    onSurface = Color(0xFFF7F3FF),
    surfaceVariant = Color(0xFF211A2D),
    onSurfaceVariant = Color(0xFFAFA4BE),
    outline = Color(0xFF584B69),
    error = Color(0xFFFFB4C5),
    onError = Color(0xFF3A0B1D)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = ResilioColorScheme) {
                DashboardScreen()
            }
        }
    }
}
