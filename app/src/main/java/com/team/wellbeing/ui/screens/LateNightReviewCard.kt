package com.team.wellbeing.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.team.wellbeing.data.LateNightActivity
import com.team.wellbeing.data.LateNightAppUsage
import com.team.wellbeing.data.UsageStatsRepository
import com.team.wellbeing.ui.components.ResilioLavender
import com.team.wellbeing.ui.components.ResilioMuted
import com.team.wellbeing.ui.components.ResilioPanel
import com.team.wellbeing.ui.components.ResilioPanelAlt
import com.team.wellbeing.ui.components.ResilioPurple
import com.team.wellbeing.ui.components.ResilioWhite

@Composable
internal fun LateNightReviewCard(
    rows: List<LateNightAppUsage>,
    onSaveReview: (LateNightAppUsage) -> Unit,
    modifier: Modifier = Modifier
) {
    if (rows.isEmpty()) return
    val pending = rows.filterNot { it.isReviewed }
    val flagged = rows.filter { it.shouldFlag }
    Surface(modifier.fillMaxWidth(), color = ResilioPanelAlt, shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("LATE-NIGHT USAGE REVIEW", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Text("Review for ${rows.first().dateKey}", color = ResilioMuted, fontSize = 10.sp)
            Text("${UsageStatsRepository.formatDuration(rows.sumOf { it.foregroundMillis })} tracked · ${rows.size} apps", color = ResilioWhite, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            if (pending.isEmpty()) {
                Text("Review completed. ${flagged.size} app ${if (flagged.size == 1) "was" else "were"} flagged for non-productive or unintentional use.", color = if (flagged.isEmpty()) ResilioLavender else ResilioPurple, fontSize = 12.sp)
                flagged.forEach { row ->
                    Text("${row.appLabel} · ${UsageStatsRepository.formatDuration(row.foregroundMillis)} — ${if (!row.intentional!!) "Unintentional" else "Intentional but non-productive"}", color = ResilioWhite, fontSize = 11.sp)
                }
            } else {
                Text("What were you doing in each app? Intentional use is not automatically productive; non-productive or unplanned use is flagged.", color = ResilioMuted, fontSize = 11.sp, lineHeight = 16.sp)
                pending.forEach { row -> LateNightAppReviewRow(row, onSaveReview) }
            }
        }
    }
}

@Composable
private fun LateNightAppReviewRow(row: LateNightAppUsage, onSave: (LateNightAppUsage) -> Unit) {
    var activity by remember(row.dateKey, row.packageName) { mutableStateOf(LateNightActivity.from(row.activity)) }
    var expanded by remember(row.dateKey, row.packageName) { mutableStateOf(false) }
    var activityDetail by remember(row.dateKey, row.packageName) { mutableStateOf(row.activityDetail.orEmpty()) }
    var intentional by remember(row.dateKey, row.packageName) { mutableStateOf(row.intentional) }
    var productive by remember(row.dateKey, row.packageName) { mutableStateOf(row.productive) }
    Surface(color = ResilioPanel, shape = RoundedCornerShape(15.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(row.appLabel, color = ResilioWhite, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(UsageStatsRepository.formatDuration(row.foregroundMillis), color = ResilioLavender, fontSize = 11.sp)
            TextButton(onClick = { expanded = true }) {
                Text(activity?.label ?: "What were you doing?", color = ResilioLavender)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                LateNightActivity.entries.forEach { option ->
                    DropdownMenuItem(text = { Text(option.label) }, onClick = { activity = option; expanded = false })
                }
            }
            OutlinedTextField(
                value = activityDetail,
                onValueChange = { activityDetail = it.take(180) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("What exactly were you doing? (optional)") },
                singleLine = true
            )
            Text("Was it intentional?", color = ResilioMuted, fontSize = 11.sp)
            ChoiceRow("Yes", "No", intentional == true, intentional == false, { intentional = true }, { intentional = false })
            Text("Was it productive or useful?", color = ResilioMuted, fontSize = 11.sp)
            ChoiceRow("Productive", "Not productive", productive == true, productive == false, { productive = true }, { productive = false })
            Button(
                onClick = { onSave(row.copy(activity = activity!!.name, activityDetail = activityDetail.trim().takeIf { it.isNotEmpty() }, intentional = intentional, productive = productive)) },
                enabled = activity != null && intentional != null && productive != null,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = ResilioPurple, contentColor = ResilioWhite)
            ) { Text("Save review") }
        }
    }
}

@Composable
private fun ChoiceRow(
    first: String, second: String, firstSelected: Boolean, secondSelected: Boolean,
    onFirst: () -> Unit, onSecond: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = onFirst, modifier = Modifier.weight(1f)) {
            Text(if (firstSelected) "✓ $first" else first, color = if (firstSelected) ResilioLavender else ResilioMuted)
        }
        TextButton(onClick = onSecond, modifier = Modifier.weight(1f)) {
            Text(if (secondSelected) "✓ $second" else second, color = if (secondSelected) ResilioLavender else ResilioMuted)
        }
    }
}
