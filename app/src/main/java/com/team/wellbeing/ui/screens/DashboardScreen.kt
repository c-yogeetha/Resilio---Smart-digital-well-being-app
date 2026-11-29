package com.team.wellbeing.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.team.wellbeing.ui.components.*

@Composable
fun DashboardScreen() {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCheckIn by remember { mutableStateOf(false) }
    var stress by remember { mutableFloatStateOf(5f) }

    Scaffold(
        containerColor = ResilioBlack,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF110E17)) {
                listOf("Home", "Insights", "Habits", "Profile").forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Text(listOf("⌂", "◈", "✦", "○")[index], fontSize = 19.sp) },
                        label = { Text(label, fontSize = 10.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = ResilioLavender,
                            selectedTextColor = ResilioLavender,
                            indicatorColor = ResilioPanelAlt,
                            unselectedIconColor = ResilioMuted,
                            unselectedTextColor = ResilioMuted
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            Modifier.fillMaxSize().background(ResilioBlack).verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(innerPadding)
        ) {
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).background(ResilioPanelAlt, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    Text("R", color = ResilioLavender, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
                }
                Spacer(Modifier.width(11.dp))
                Column {
                    Text("RESILIO", color = ResilioWhite, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                    Text("YOUR DIGITAL WELLBEING", color = ResilioMuted, fontSize = 8.sp, letterSpacing = 1.5.sp)
                }
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(38.dp).background(ResilioPanel, CircleShape), contentAlignment = Alignment.Center) {
                    Text("✧", color = ResilioLavender, fontSize = 20.sp)
                }
            }

            Spacer(Modifier.height(30.dp))
            Text("YOUR SPACE. YOUR PACE.", color = ResilioPurple, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Spacer(Modifier.height(8.dp))
            Text("Find your balance.", color = ResilioWhite, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(7.dp))
            Text("A clearer picture of your digital habits starts here.", color = ResilioMuted, fontSize = 13.sp)

            Spacer(Modifier.height(22.dp))
            Surface(color = ResilioPanelAlt, shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("✦  YOUR DAILY CHECK-IN", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                    Spacer(Modifier.height(12.dp))
                    Text("How are you feeling today?", color = ResilioWhite, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("Your check-in helps put your phone habits in context.", color = ResilioMuted, fontSize = 12.sp)
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { showCheckIn = true },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ResilioPurple, contentColor = Color(0xFF170D2B))
                    ) { Text("Start daily check-in", fontWeight = FontWeight.Bold) }
                }
            }

            Spacer(Modifier.height(26.dp))
            SectionHeading("Today's snapshot", "View details")
            Spacer(Modifier.height(13.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricCard("Screen time", "--", "Usage data not connected", "◷", Modifier.weight(1f))
                MetricCard("Sleep", "--", "Add your sleep duration", "☾", Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Surface(color = ResilioPanel, shape = RoundedCornerShape(20.dp)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(38.dp).background(ResilioPanelAlt, CircleShape), contentAlignment = Alignment.Center) {
                        Text("♡", color = ResilioLavender, fontSize = 20.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Self-reported stress", color = ResilioWhite, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("No rating submitted today", color = ResilioMuted, fontSize = 11.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    Text("— / 10", color = ResilioLavender, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }

            Spacer(Modifier.height(26.dp))
            SectionHeading("A little perspective")
            Spacer(Modifier.height(13.dp))
            Surface(color = ResilioPanel, shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Text("YOUR WELLBEING, IN CONTEXT", color = ResilioPurple, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                    Spacer(Modifier.height(9.dp))
                    Text("Patterns matter more than a single number.", color = ResilioWhite, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("Resilio brings together screen use, sleep and your own stress check-ins to help you notice patterns over time. It does not diagnose or assume how you feel.", color = ResilioMuted, fontSize = 12.sp, lineHeight = 19.sp)
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("Small changes. More intentional days.", color = ResilioLavender, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(22.dp))
        }
    }

    if (showCheckIn) {
        AlertDialog(
            onDismissRequest = { showCheckIn = false },
            containerColor = ResilioPanelAlt,
            title = { Text("Daily stress check-in", color = ResilioWhite, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("How would you rate your stress today?", color = ResilioMuted, fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                    Text("${stress.toInt()} / 10", color = ResilioLavender, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    Slider(value = stress, onValueChange = { stress = it }, valueRange = 1f..10f)
                    Text("This is self-reported, not a diagnosis.", color = ResilioMuted, fontSize = 11.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showCheckIn = false }) { Text("Save rating", color = ResilioLavender) } },
            dismissButton = { TextButton(onClick = { showCheckIn = false }) { Text("Cancel", color = ResilioMuted) } }
        )
    }
}