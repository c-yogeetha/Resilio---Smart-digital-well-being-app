package com.team.wellbeing.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.team.wellbeing.ai.Status as AdvisorStatus
import com.team.wellbeing.ai.WellbeingAdvisorResult
import com.team.wellbeing.baseline.BaselineComparisonStatus
import com.team.wellbeing.baseline.BaselineMetric
import com.team.wellbeing.baseline.PersonalBaselineAnalysis
import com.team.wellbeing.data.UsageCollectionStatus
import com.team.wellbeing.data.UsageCoverageSummary
import com.team.wellbeing.data.HabitCatalog
import com.team.wellbeing.data.HabitDefinition
import com.team.wellbeing.data.FocusTask
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import com.team.wellbeing.data.WellbeingInsights
import com.team.wellbeing.data.WellbeingRecommendation
import com.team.wellbeing.data.UsageStatsRepository
import com.team.wellbeing.data.formatSleepDuration
import com.team.wellbeing.data.recentCheckInRecords
import com.team.wellbeing.ui.components.FocusSessionCard
import com.team.wellbeing.ui.components.ResilioBlack
import com.team.wellbeing.ui.components.ResilioLavender
import com.team.wellbeing.ui.components.ResilioMuted
import com.team.wellbeing.ui.components.ResilioPanel
import com.team.wellbeing.ui.components.ResilioPanelAlt
import com.team.wellbeing.ui.components.ResilioPurple
import com.team.wellbeing.ui.components.ResilioWhite

@Composable
internal fun InsightsScreen(
    insights: WellbeingInsights,
    baseline: PersonalBaselineAnalysis,
    usageCoverage: UsageCoverageSummary?,
    aiAdvisor: WellbeingAdvisorResult,
    modifier: Modifier = Modifier
) {
    var showAllLogs by remember { mutableStateOf(false) }
    Column(
        modifier
            .fillMaxSize()
            .background(ResilioBlack)
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Spacer(Modifier.height(18.dp))
        Text("YOUR PERSONAL PATTERNS", color = ResilioPurple, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.7.sp)
        Spacer(Modifier.height(8.dp))
        Text("Insights", color = ResilioWhite, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            "A rolling view of the last 14 days recorded on this device.",
            color = ResilioMuted,
            fontSize = 12.sp
        )

        Spacer(Modifier.height(18.dp))
        AiAdvisorCard(aiAdvisor)

        Spacer(Modifier.height(22.dp))
        Surface(color = ResilioPanel, shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("YOUR DATA COVERAGE", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Spacer(Modifier.height(12.dp))
                CoverageRow("Screen-time days", insights.screenTimeDays)
                CoverageRow("Daily check-ins", insights.checkInDays)
                CoverageRow("Matched days", insights.matchedDays)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Matched days contain both a screen-time total and a stress check-in. Comparisons need at least four matched days.",
                    color = ResilioMuted,
                    fontSize = 10.sp,
                    lineHeight = 15.sp
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("YOUR RECENT AVERAGES", color = ResilioMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(10.dp))
        AverageCard(
            label = "Average daily screen time",
            value = insights.averageScreenTimeMillis?.let { UsageStatsRepository.formatDuration(it) } ?: "Not available",
            detail = "Based on saved Android usage totals"
        )
        Spacer(Modifier.height(9.dp))
        AverageCard(
            label = "Average reported sleep",
            value = insights.averageSleepMinutes?.let { formatSleepDuration(it) } ?: "Not available",
            detail = "Based on your manual sleep entries"
        )
        Spacer(Modifier.height(9.dp))
        AverageCard(
            label = "Average reported stress",
            value = insights.averageStress?.let { "%.1f / 10".format(java.util.Locale.getDefault(), it) } ?: "Not available",
            detail = insights.averageSleepQuality?.let {
                "Average sleep quality: %.1f / 5".format(java.util.Locale.getDefault(), it)
            } ?: "Based on your daily check-ins"
        )

        Spacer(Modifier.height(20.dp))
        WeeklyScreenTimeChart(insights.records)

        Spacer(Modifier.height(14.dp))
        CheckInTrendChart(insights.records)

        Spacer(Modifier.height(18.dp))
        Surface(color = ResilioPanelAlt, shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("PATTERN CHECK", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Spacer(Modifier.height(10.dp))
                Text(insights.patternSummary, color = ResilioWhite, fontSize = 13.sp, lineHeight = 20.sp)
                Spacer(Modifier.height(10.dp))
                Text(
                    "This is a descriptive comparison of your own entries. It cannot establish cause and effect or diagnose a health condition.",
                    color = ResilioMuted,
                    fontSize = 10.sp,
                    lineHeight = 15.sp
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("RECENT DAILY LOG", color = ResilioMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(10.dp))
        if (insights.records.isEmpty()) {
            EmptyState("No history yet", "Keep Usage Access enabled and add a daily check-in. Each day is stored on this device.")
        } else {
            insights.records.take(5).forEach { record ->
                DailyLogCard(record)
                Spacer(Modifier.height(8.dp))
            }
            if (insights.records.size > 5) {
                TextButton(onClick = { showAllLogs = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("See more (${insights.records.size - 5} older logs)", color = ResilioLavender)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    if (showAllLogs) AlertDialog(
        onDismissRequest = { showAllLogs = false },
        containerColor = ResilioPanelAlt,
        title = { Text("All recent logs", color = ResilioWhite, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                insights.records.forEachIndexed { index, record ->
                    DailyLogCard(record)
                    if (index != insights.records.lastIndex) Spacer(Modifier.height(8.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = { showAllLogs = false }) { Text("Close", color = ResilioLavender) } }
    )
}

@Composable
private fun DailyLogCard(record: com.team.wellbeing.data.DailyWellbeingRecord) {
    Surface(modifier = Modifier.testTag("daily-log-card"), color = ResilioPanel, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(formatDateLabel(record.dateKey), color = ResilioWhite, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Spacer(Modifier.height(5.dp))
            Text(
                "Screen time: " + (record.screenTimeMillis?.let { UsageStatsRepository.formatDuration(it) } ?: "not recorded"),
                color = ResilioMuted,
                fontSize = 11.sp
            )
            Text(
                "Sleep: " + (record.sleepMinutes?.let { formatSleepDuration(it) } ?: "not recorded") +
                    "   ·   Stress: " + (record.stressLevel?.let { "$it/10" } ?: "not recorded"),
                color = ResilioMuted,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun AiAdvisorCard(result: WellbeingAdvisorResult) {
    val advice = result.advice
    val recommendation = advice.recommendation
    Surface(
        modifier = Modifier.testTag("resilio-ai-advisor-card"),
        color = ResilioPanelAlt,
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text("RESILIO AI ADVISOR", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
            Spacer(Modifier.height(7.dp))
            Text(
                if (advice.status == AdvisorStatus.INSUFFICIENT_DATA) "More information needed" else "Your next step",
                color = ResilioWhite,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                result.dateKey?.let { "Based on your latest saved record · ${formatDateLabel(it)}" }
                    ?: "No saved record is available yet",
                color = ResilioMuted,
                fontSize = 10.sp
            )
            val usageContext = when (result.usageObservationStatus) {
                com.team.wellbeing.data.UsageObservationStatus.PARTIAL -> "Today's screen-time total is still accumulating."
                com.team.wellbeing.data.UsageObservationStatus.COMPLETE -> "Screen time is from a completed-day usage record."
                com.team.wellbeing.data.UsageObservationStatus.LEGACY_UNVERIFIED -> "Older unverified screen-time totals are excluded from this advice."
                null -> "No verified screen-time total is available for this record."
            }
            Spacer(Modifier.height(4.dp))
            Text(usageContext, color = ResilioMuted, fontSize = 9.sp)
            Spacer(Modifier.height(13.dp))
            if (recommendation != null) {
                Text(recommendation.action, color = ResilioWhite, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
                Spacer(Modifier.height(8.dp))
                Text(recommendation.explanation, color = ResilioMuted, fontSize = 11.sp, lineHeight = 17.sp)
            }
            if (advice.insights.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                advice.insights.forEach { insight ->
                    Text("• $insight", color = ResilioLavender, fontSize = 11.sp, lineHeight = 17.sp)
                    Spacer(Modifier.height(4.dp))
                }
            }
            if (advice.missingInputs.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Not recorded: ${advice.missingInputs.joinToString()}. Add the optional check-in details and keep Usage Access enabled to give the advisor more context.",
                    color = ResilioMuted,
                    fontSize = 10.sp,
                    lineHeight = 15.sp
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(advice.disclaimer, color = ResilioMuted, fontSize = 9.sp, lineHeight = 14.sp)
            Text(
                "Uses local, project-defined rules. It does not diagnose, prove causes or predict future stress.",
                color = ResilioMuted,
                fontSize = 9.sp,
                lineHeight = 14.sp
            )
        }
    }
}

@Composable
private fun WeeklyScreenTimeChart(records: List<com.team.wellbeing.data.DailyWellbeingRecord>) {
    val days = records.filter { it.screenTimeMillis != null }
        .sortedByDescending { it.dateKey }.take(7).reversed()

    Surface(color = ResilioPanel, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text("SCREEN-TIME TREND", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Spacer(Modifier.height(4.dp))
            Text("Your last ${days.size} recorded days", color = ResilioMuted, fontSize = 10.sp)
            Spacer(Modifier.height(16.dp))
            if (days.isEmpty()) {
                Text("Your screen-time trend will appear after Usage Access records a daily total.", color = ResilioMuted, fontSize = 11.sp, lineHeight = 17.sp)
            } else {
                val maxMillis = days.maxOf { it.screenTimeMillis ?: 0L }.coerceAtLeast(1L)
                Row(Modifier.fillMaxWidth().height(142.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
                    days.forEach { day ->
                        val millis = day.screenTimeMillis ?: 0L
                        val fraction = (millis.toFloat() / maxMillis).coerceIn(0.04f, 1f)
                        Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                            Text(UsageStatsRepository.formatDuration(millis), color = ResilioMuted, fontSize = 8.sp, maxLines = 1)
                            Spacer(Modifier.height(5.dp))
                            Box(Modifier.width(22.dp).height(88.dp).background(ResilioPanelAlt, RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp)), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
                                Box(Modifier.fillMaxWidth().fillMaxHeight(fraction).background(ResilioPurple, RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp)))
                            }
                            Spacer(Modifier.height(7.dp))
                            Text(day.dateKey.takeLast(5), color = ResilioMuted, fontSize = 8.sp, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Bars compare your recorded daily totals; they are not a target or limit.", color = ResilioMuted, fontSize = 9.sp, lineHeight = 14.sp)
            }
        }
    }
}

@Composable
private fun CheckInTrendChart(records: List<com.team.wellbeing.data.DailyWellbeingRecord>) {
    val days = recentCheckInRecords(records)

    Surface(color = ResilioPanel, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text("SLEEP & STRESS TREND", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Spacer(Modifier.height(4.dp))
            Text("Your last ${days.size} check-in days", color = ResilioMuted, fontSize = 10.sp)
            Spacer(Modifier.height(14.dp))

            if (days.isEmpty()) {
                Text(
                    "Your sleep and stress trend will appear after you save a daily check-in.",
                    color = ResilioMuted,
                    fontSize = 11.sp,
                    lineHeight = 17.sp
                )
            } else {
                days.forEach { day ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Text(
                            day.dateKey.takeLast(5),
                            modifier = Modifier.width(42.dp),
                            color = ResilioMuted,
                            fontSize = 9.sp
                        )
                        Column(Modifier.weight(1f)) {
                            TrendMetricRow(
                                label = "Sleep",
                                value = day.sleepMinutes?.let { formatSleepDuration(it) } ?: "—",
                                fraction = day.sleepMinutes?.let { (it / (12f * 60f)).coerceIn(0f, 1f) },
                                barColor = ResilioPurple
                            )
                            Spacer(Modifier.height(5.dp))
                            TrendMetricRow(
                                label = "Stress",
                                value = day.stressLevel?.let { "$it/10" } ?: "—",
                                fraction = day.stressLevel?.let { (it / 10f).coerceIn(0f, 1f) },
                                barColor = ResilioLavender
                            )
                        }
                    }
                    Spacer(Modifier.height(11.dp))
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "Sleep bars use a 0–12 hour scale. Stress is your self-reported 1–10 rating; these values are not predictions.",
                    color = ResilioMuted,
                    fontSize = 9.sp,
                    lineHeight = 14.sp
                )
            }
        }
    }
}

@Composable
private fun TrendMetricRow(
    label: String,
    value: String,
    fraction: Float?,
    barColor: androidx.compose.ui.graphics.Color
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.width(38.dp), color = ResilioMuted, fontSize = 8.sp)
        Box(
            Modifier.weight(1f).height(7.dp)
                .background(ResilioPanelAlt, RoundedCornerShape(50))
        ) {
            if (fraction != null) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(fraction)
                        .background(barColor, RoundedCornerShape(50))
                )
            }
        }
        Text(
            value,
            modifier = Modifier.width(42.dp),
            color = ResilioWhite,
            fontSize = 8.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.End
        )
    }
}

@Composable
internal fun HabitsScreen(
    insights: WellbeingInsights,
    habits: List<HabitDefinition>,
    completedHabitIds: Set<String>,
    focusTasks: List<FocusTask>,
    onHabitCheckedChange: (String, Boolean) -> Unit,
    onDeleteHabit: (String) -> Unit,
    onAddFocusTask: (String, Long?, Int) -> Unit,
    onToggleFocusTask: (Long, Boolean) -> Unit,
    onDeleteFocusTask: (Long) -> Unit,
    modifier: Modifier = Modifier,
    focusRemainingMillis: Long = 1_500_000L,
    focusDurationMinutes: Int = 25,
    focusIsRunning: Boolean = false,
    onFocusDurationChange: (Int) -> Unit = {},
    onFocusToggle: () -> Unit = {},
    onFocusReset: () -> Unit = {},
    onStartFocusTask: (Long) -> Unit = {}
) {
    var showAdd by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var duration by remember { mutableStateOf("25") }
    val context = LocalContext.current
    val visibleHabits = habits.filterNot { it.id == "focused_session" }
    val completedCount = visibleHabits.count { completedHabitIds.contains(it.id) } + focusTasks.count { it.isCompleted }
    val totalCount = visibleHabits.size + focusTasks.size

    Column(modifier.fillMaxSize().background(ResilioBlack).verticalScroll(rememberScrollState()).padding(20.dp)) {
        Spacer(Modifier.height(18.dp))
        Text("PLAN YOUR DAY", color = ResilioPurple, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(8.dp))
        Text("Your to-do list", color = ResilioWhite, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("Keep practices, study tasks and focus sessions together. Start now, schedule a session, or save it for later.", color = ResilioMuted, fontSize = 12.sp)
        Spacer(Modifier.height(18.dp))
        Surface(color = ResilioPanelAlt, shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("TODAY'S PROGRESS", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("$completedCount / $totalCount", color = ResilioWhite, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(8.dp).background(ResilioPanel, RoundedCornerShape(50))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(if (totalCount == 0) 0f else completedCount.toFloat() / totalCount)
                        .background(ResilioPurple, RoundedCornerShape(50)))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        FocusSessionCard(
            remainingMillis = focusRemainingMillis,
            durationMinutes = focusDurationMinutes,
            isRunning = focusIsRunning,
            onDurationChange = onFocusDurationChange,
            onToggle = onFocusToggle,
            onReset = onFocusReset
        )
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("ALL TASKS", color = ResilioMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { showAdd = true }) {
                Icon(Icons.Outlined.Add, null, tint = ResilioLavender)
                Text("Add to-do", color = ResilioLavender)
            }
        }

        visibleHabits.forEach { habit ->
            val done = completedHabitIds.contains(habit.id)
            Surface(color = ResilioPanel, shape = RoundedCornerShape(16.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Checkbox(checked = done, onCheckedChange = { onHabitCheckedChange(habit.id, it) },
                        colors = CheckboxDefaults.colors(checkedColor = ResilioPurple, uncheckedColor = ResilioMuted))
                    Column(Modifier.weight(1f)) {
                        Text(habit.title, color = if (done) ResilioMuted else ResilioWhite, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(habit.suggestedDuration, color = ResilioLavender, fontSize = 10.sp)
                    }
                    TextButton(onClick = { onAddFocusTask(habit.title, -1L, duration.toIntOrNull()?.coerceIn(1, 60) ?: 10) }, enabled = !done) {
                        Text("Focus", color = ResilioLavender)
                    }
                    if (!habit.isFocusLinked) IconButton(onClick = { onDeleteHabit(habit.id) }) {
                        Icon(Icons.Outlined.Delete, "Delete practice", tint = ResilioMuted)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        focusTasks.forEach { task ->
            Surface(color = ResilioPanelAlt, shape = RoundedCornerShape(16.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Checkbox(checked = task.isCompleted, onCheckedChange = { onToggleFocusTask(task.id, it) },
                        colors = CheckboxDefaults.colors(checkedColor = ResilioPurple, uncheckedColor = ResilioMuted))
                    Column(Modifier.weight(1f)) {
                        Text(task.title, color = if (task.isCompleted) ResilioMuted else ResilioWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        val scheduleLabel = when {
                            task.sessionCompletedAtMillis != null -> "Completed"
                            task.sessionStartedAtMillis != null -> "Focus session in progress"
                            task.scheduledAtMillis != null -> "Scheduled · ${SimpleDateFormat("EEE, d MMM · h:mm a", Locale.getDefault()).format(task.scheduledAtMillis)}"
                            else -> "Later · ${task.durationMinutes} min timer"
                        }
                        Text(scheduleLabel, color = ResilioLavender, fontSize = 9.sp)
                    }
                    if (!task.isCompleted && task.sessionStartedAtMillis == null && task.scheduledAtMillis == null) {
                        TextButton(onClick = { onStartFocusTask(task.id) }) { Text("Start", color = ResilioLavender) }
                    }
                    IconButton(onClick = { onDeleteFocusTask(task.id) }) {
                        Icon(Icons.Outlined.Delete, "Delete task", tint = ResilioMuted)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (totalCount == 0) Text("Your list is empty. Add a task or practice to get started.", color = ResilioMuted, fontSize = 12.sp)

        Spacer(Modifier.height(18.dp))
        Text("SUGGESTED FROM YOUR RECENT CHECK-INS", color = ResilioMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        insights.recommendations.forEachIndexed { index, recommendation ->
            RecommendationCard(recommendation, index + 1)
            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showAdd) AlertDialog(
        onDismissRequest = { showAdd = false }, containerColor = ResilioPanelAlt,
        title = { Text("Add a to-do", color = ResilioWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("What do you want to do?") }, singleLine = true, modifier = Modifier.testTag("focus-task-input"))
                OutlinedTextField(value = duration, onValueChange = { value -> if (value.length <= 2 && value.all(Char::isDigit)) duration = value },
                    label = { Text("Timer length (1–60 minutes)") }, singleLine = true)
                Text("Choose when you want to work on it.", color = ResilioMuted, fontSize = 11.sp)
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = {
                onAddFocusTask(title.trim(), -1L, duration.toIntOrNull()?.coerceIn(1, 60) ?: 25)
                title = ""; showAdd = false
            }) { Text("Start now", color = ResilioLavender) }
        },
        dismissButton = {
            Row {
                TextButton(enabled = title.isNotBlank(), onClick = {
                    val now = Calendar.getInstance()
                    val selected = Calendar.getInstance().apply { timeInMillis = now.timeInMillis + 60L * 60L * 1000L }
                    DatePickerDialog(context, { _, year, month, day ->
                        TimePickerDialog(context, { _, hour, minute ->
                            val startAt = Calendar.getInstance().apply {
                                set(Calendar.YEAR, year); set(Calendar.MONTH, month); set(Calendar.DAY_OF_MONTH, day)
                                set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                            }.timeInMillis
                            if (startAt <= System.currentTimeMillis()) {
                                Toast.makeText(context, "Choose a future time.", Toast.LENGTH_LONG).show()
                            } else {
                                onAddFocusTask(title.trim(), startAt, duration.toIntOrNull()?.coerceIn(1, 60) ?: 25)
                                title = ""; showAdd = false
                            }
                        }, selected.get(Calendar.HOUR_OF_DAY), selected.get(Calendar.MINUTE), false).show()
                    }, selected.get(Calendar.YEAR), selected.get(Calendar.MONTH), selected.get(Calendar.DAY_OF_MONTH)).apply {
                        datePicker.minDate = System.currentTimeMillis()
                    }.show()
                }) { Text("Schedule", color = ResilioLavender) }
                TextButton(enabled = title.isNotBlank(), onClick = {
                    onAddFocusTask(title.trim(), null, duration.toIntOrNull()?.coerceIn(1, 60) ?: 25)
                    title = ""; showAdd = false
                }) { Text("Later", color = ResilioLavender) }
                TextButton(onClick = { showAdd = false }) { Text("Cancel", color = ResilioMuted) }
            }
        }
    )

}

@Composable
internal fun ProfileScreen(
    insights: WellbeingInsights,
    onExportClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxSize()
            .background(ResilioBlack)
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Spacer(Modifier.height(18.dp))
        Text("RESILIO", color = ResilioPurple, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.7.sp)
        Spacer(Modifier.height(8.dp))
        Text("Your data & privacy", color = ResilioWhite, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(20.dp))
        Surface(color = ResilioPanel, shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                PrivacyRow("Storage", "Check-ins, daily usage totals, late-night app usage, reviews and tasks are stored in the app's local SQLite database.")
                PrivacyRow("App usage", "Resilio reads app names and foreground durations for your late-night review. This information stays on this device.")
                PrivacyRow("Sleep", "Sleep duration and quality are entered by you; they are not automatically detected.")
                PrivacyRow("Analysis", "Pattern comparisons and recommendations are calculated locally from saved records.")
                PrivacyRow("Habits and tasks", "Daily practice completions, to-do items and focus-session details are stored locally.")
                PrivacyRow("Late-night review", "App names, late-night durations and your activity/productivity answers are stored locally for your review and are not uploaded.")
                PrivacyRow("Data sharing", "This version does not upload these records to a Resilio server.")
            }
        }
        Spacer(Modifier.height(14.dp))
        Surface(color = ResilioPanelAlt, shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("YOUR STORED HISTORY", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "${insights.records.size} recorded days are currently available to the insights view.",
                    color = ResilioWhite,
                    fontSize = 13.sp
                )
                Text(
                    "Insights displays your recent 14-day window. CSV export includes your complete saved history.",
                    color = ResilioMuted,
                    fontSize = 11.sp,
                    lineHeight = 17.sp
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("DATA CONTROLS", color = ResilioMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onExportClick,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ResilioPurple,
                contentColor = ResilioBlack
            )
        ) {
            Text("Export my data (CSV)", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onDeleteClick,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Delete all local data", color = ResilioWhite)
        }
        Text(
            "Exports are saved to a location you choose. Deletion removes check-ins, usage history, late-night app reviews, tasks and habit completions from this device.",
            color = ResilioMuted,
            fontSize = 10.sp,
            lineHeight = 15.sp
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CoverageRow(label: String, count: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = ResilioMuted, fontSize = 12.sp)
        Text(count.toString(), color = ResilioWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

@Composable
private fun AverageCard(label: String, value: String, detail: String) {
    Surface(color = ResilioPanel, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(15.dp)) {
            Text(label, color = ResilioMuted, fontSize = 11.sp)
            Spacer(Modifier.height(5.dp))
            Text(value, color = ResilioLavender, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = ResilioMuted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun RecommendationCard(recommendation: WellbeingRecommendation, number: Int) {
    Surface(color = ResilioPanel, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text("SUGGESTION $number", color = ResilioPurple, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            Text(recommendation.title, color = ResilioWhite, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(6.dp))
            Text(recommendation.explanation, color = ResilioMuted, fontSize = 12.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(12.dp))
            Surface(color = ResilioPanelAlt, shape = RoundedCornerShape(12.dp)) {
                Text(
                    recommendation.action,
                    modifier = Modifier.padding(12.dp),
                    color = ResilioLavender,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun PrivacyRow(title: String, body: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
        Text(title, color = ResilioLavender, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(3.dp))
        Text(body, color = ResilioMuted, fontSize = 11.sp, lineHeight = 17.sp)
    }
}

@Composable
private fun EmptyState(title: String, message: String) {
    Surface(color = ResilioPanel, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(title, color = ResilioWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(5.dp))
            Text(message, color = ResilioMuted, fontSize = 11.sp, lineHeight = 17.sp)
        }
    }
}

private fun formatDateLabel(dateKey: String): String {
    val parts = dateKey.split("-")
    return if (parts.size == 3) "${parts[2]}-${parts[1]}-${parts[0]}" else dateKey
}


@Composable
private fun PersonalBaselineCard(analysis: PersonalBaselineAnalysis) {
    val policy = analysis.baseline.policy
    Surface(color = ResilioPanel, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text("PERSONAL BASELINE", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Spacer(Modifier.height(6.dp))
            Text("Previous ${policy.windowDays} calendar days; comparison day excluded. Each measure needs ${policy.minimumObservations} valid days. Missing dates are not zero.", color = ResilioMuted, fontSize = 10.sp, lineHeight = 15.sp)
            Spacer(Modifier.height(12.dp))
            BaselineMetricRow(analysis, BaselineMetric.SCREEN_TIME, "Screen time") { UsageStatsRepository.formatDuration(it.toLong()) }
            BaselineMetricRow(analysis, BaselineMetric.SLEEP_DURATION, "Sleep duration") { formatSleepDuration(it.roundToInt()) }
            BaselineMetricRow(analysis, BaselineMetric.SLEEP_QUALITY, "Sleep quality") { "%.1f / 5".format(java.util.Locale.getDefault(), it) }
            BaselineMetricRow(analysis, BaselineMetric.STRESS, "Self-reported stress") { "%.1f / 10".format(java.util.Locale.getDefault(), it) }
            Spacer(Modifier.height(8.dp))
            Text("A reference range describes this history; it is not a wellbeing threshold or diagnosis.", color = ResilioMuted, fontSize = 10.sp, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun BaselineMetricRow(analysis: PersonalBaselineAnalysis, metric: BaselineMetric, label: String, formatValue: (Double) -> String) {
    val metricBaseline = analysis.baseline.metrics.getValue(metric)
    val comparison = analysis.comparisons.getValue(metric)
    val statusText = when (comparison.status) {
        BaselineComparisonStatus.WITHIN_REFERENCE_RANGE -> "Within your reference range"
        BaselineComparisonStatus.HIGHER_THAN_REFERENCE_RANGE -> "Higher than your reference range"
        BaselineComparisonStatus.LOWER_THAN_REFERENCE_RANGE -> "Lower than your reference range"
        BaselineComparisonStatus.BASELINE_UNAVAILABLE -> "Baseline unavailable"
        BaselineComparisonStatus.CURRENT_VALUE_UNAVAILABLE -> "Today's value unavailable"
    }
    val rangeText = metricBaseline.referenceRange?.let { "${formatValue(it.lowerInclusive)}–${formatValue(it.upperInclusive)}" } ?: "unavailable"
    val currentText = comparison.currentValue?.let(formatValue) ?: "unavailable"
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, color = ResilioWhite, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
        Spacer(Modifier.height(2.dp))
        Text(statusText, color = ResilioLavender, fontSize = 11.sp)
        Text("${metricBaseline.observationCount} valid days · Today: $currentText · Personal range: $rangeText", color = ResilioMuted, fontSize = 10.sp, lineHeight = 15.sp)
    }
}
