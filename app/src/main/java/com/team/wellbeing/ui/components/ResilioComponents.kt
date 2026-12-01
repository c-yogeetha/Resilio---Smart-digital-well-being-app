package com.team.wellbeing.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val ResilioBlack = Color(0xFF09080D)
val ResilioPanel = Color(0xFF17131F)
val ResilioPanelAlt = Color(0xFF211A2D)
val ResilioPurple = Color(0xFFAA7BFF)
val ResilioLavender = Color(0xFFD0B8FF)
val ResilioMuted = Color(0xFFA9A1B5)
val ResilioWhite = Color(0xFFF7F3FF)

@Composable
fun SectionHeading(title: String, action: String? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title.uppercase(), color = ResilioMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        if (action != null) Text(action, color = ResilioLavender, fontSize = 12.sp)
    }
}

@Composable
fun MetricCard(title: String, value: String, detail: String, icon: String, modifier: Modifier = Modifier) {
    Surface(modifier, color = ResilioPanel, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).background(ResilioPanelAlt, CircleShape), contentAlignment = Alignment.Center) {
                    Text(icon, color = ResilioLavender, fontSize = 17.sp)
                }
                Spacer(Modifier.weight(1f))
                Text("TODAY", color = ResilioMuted, fontSize = 9.sp, letterSpacing = 1.sp)
            }
            Spacer(Modifier.height(16.dp))
            Text(value, color = ResilioWhite, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(title, color = ResilioWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(detail, color = ResilioMuted, fontSize = 11.sp)
        }
    }
}