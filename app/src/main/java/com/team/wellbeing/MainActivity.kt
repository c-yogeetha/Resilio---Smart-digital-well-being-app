package com.team.wellbeing

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import com.team.wellbeing.ui.screens.DashboardScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFAA7BFF),
                    secondary = Color(0xFFD0B8FF),
                    background = Color(0xFF09080D),
                    surface = Color(0xFF17131F),
                    onBackground = Color(0xFFF7F3FF),
                    onSurface = Color(0xFFF7F3FF)
                )
            ) { DashboardScreen() }
        }
    }
}