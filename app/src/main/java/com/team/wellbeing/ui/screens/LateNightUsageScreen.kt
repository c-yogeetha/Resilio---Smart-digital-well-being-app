package com.team.wellbeing.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.team.wellbeing.data.LateNightAppUsage
import com.team.wellbeing.data.UsageStatsRepository
import com.team.wellbeing.ui.components.*

@Composable
internal fun LateNightUsageScreen(
    rows: List<LateNightAppUsage>,
    collected: Boolean,
    onProductivityChange: (LateNightAppUsage, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("LATE-NIGHT USAGE", color = ResilioLavender, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Text("Your overnight screen time", color = ResilioWhite, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("10:30 PM – 5:00 AM · App activity is collected automatically and reviewed the next morning.", color = ResilioMuted, fontSize = 12.sp, lineHeight = 18.sp)
        when {
            !collected -> Surface(color = ResilioPanelAlt, shape = RoundedCornerShape(18.dp)) {
                Text("Your late-night usage summary will appear here after the overnight tracking window is collected.", Modifier.padding(16.dp), color = ResilioMuted, fontSize = 13.sp)
            }
            rows.isEmpty() -> Surface(color = ResilioPanelAlt, shape = RoundedCornerShape(18.dp)) {
                Text("No app usage of one minute or more was recorded in the late-night window.", Modifier.padding(16.dp), color = ResilioMuted, fontSize = 13.sp)
            }
            else -> {
                val total = rows.sumOf { it.foregroundMillis }
                Surface(color = ResilioPanelAlt, shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(UsageStatsRepository.formatDuration(total), color = ResilioWhite, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        Text("${rows.size} apps recorded · ${rows.first().dateKey}", color = ResilioMuted, fontSize = 11.sp)
                    }
                }
                Surface(color = ResilioPanelAlt, shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("APP", Modifier.weight(1.4f), color = ResilioMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("TIME", Modifier.weight(0.8f), color = ResilioMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("PRODUCTIVE", Modifier.weight(1f), color = ResilioMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        HorizontalDivider(color = ResilioPanel)
                        rows.forEach { row ->
                            val lockedUnproductive = isDefaultUnproductive(row)
                            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1.4f)) {
                                    Text(row.appLabel, color = ResilioWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    if (lockedUnproductive) Text("Entertainment", color = ResilioMuted, fontSize = 9.sp)
                                }
                                Text(UsageStatsRepository.formatDuration(row.foregroundMillis), Modifier.weight(0.8f), color = ResilioLavender, fontSize = 11.sp)
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Switch(checked = row.productive == true, onCheckedChange = { onProductivityChange(row, it) }, enabled = !lockedUnproductive)
                                    Text(if (row.productive == true) "Productive" else "Unproductive", color = ResilioMuted, fontSize = 9.sp)
                                }
                            }
                            HorizontalDivider(color = ResilioPanel)
                        }
                    }
                }
            }
        }
    }
}

private fun isDefaultUnproductive(row: LateNightAppUsage): Boolean {
    val app = (row.appLabel + " " + row.packageName).lowercase()
    return listOf("netflix", "prime video", "disney+", "hotstar", "twitch", "mx player", "youtube music").any(app::contains)
}
