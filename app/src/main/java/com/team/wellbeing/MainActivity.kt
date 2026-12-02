package com.team.wellbeing

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.team.wellbeing.ui.screens.DashboardScreen
import com.team.wellbeing.ui.theme.ResilioTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ResilioTheme {
                DashboardScreen()
            }
        }
    }
}
