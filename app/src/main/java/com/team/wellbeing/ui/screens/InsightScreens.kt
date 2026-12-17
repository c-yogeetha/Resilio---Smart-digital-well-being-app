package com.team.wellbeing.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.widget.Toast
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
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
import com.team.wellbeing.data.WellbeingPatternSection
import com.team.wellbeing.data.WellbeingRecommendation
import com.team.wellbeing.data.UsageStatsRepository
import com.team.wellbeing.data.formatSleepDuration
import com.team.wellbeing.data.recentCheckInRecords
import com.team.wellbeing.ui.components.FocusSessionCard
import com.team.wellbeing.ui.components.AnimatedCounter
import com.team.wellbeing.ui.components.DodgeScheduleBadge
import com.team.wellbeing.ui.components.FuseUndoBar
import com.team.wellbeing.ui.components.ScreenTimeBarChart
import com.team.wellbeing.ui.components.ScreenTimeBarDatum
import com.team.wellbeing.ui.components.AnalyticsRangeSelector
import com.team.wellbeing.ui.components.SpringCheckRow
import com.team.wellbeing.ui.components.SwipeRevealRow
import com.team.wellbeing.ui.components.ResilioBlack
import com.team.wellbeing.ui.components.ResilioLavender
import com.team.wellbeing.ui.components.ResilioMuted
import com.team.wellbeing.ui.components.ResilioPanel
import com.team.wellbeing.ui.components.ResilioPanelAlt
import com.team.wellbeing.ui.components.ResilioPurple
import com.team.wellbeing.ui.components.ResilioWhite

private enum class AnalyticsRange(val label: String) {
    DAILY("Daily"), WEEKLY("Weekly"), MONTHLY("Monthly")
}

@Composable
internal fun InsightsScreen(
    insights: WellbeingInsights,
    baseline: PersonalBaselineAnalysis,
    usageCoverage: UsageCoverageSummary?,
    aiAdvisor: WellbeingAdvisorResult,
    allRecords: List<com.team.wellbeing.data.DailyWellbeingRecord>,
    modifier: Modifier = Modifier
) {
    var showAllLogs by remember { mutableStateOf(false) }
    var selectedRangeIndex by rememberSaveable { mutableIntStateOf(1) }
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
            "Charts, personal baselines and pattern comparisons use up to 30 calendar days. Missing dates are skipped, not filled in.",
            color = ResilioMuted,
            fontSize = 12.sp
        )

        Spacer(Modifier.height(20.dp))
        Text("ANALYSIS WINDOW", color = ResilioMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
        Spacer(Modifier.height(9.dp))
        AnalyticsRangeSelector(
            options = AnalyticsRange.entries.map { it.label },
            selectedIndex = selectedRangeIndex,
            onSelectionChange = { selectedRangeIndex = it.coerceIn(0, AnalyticsRange.entries.lastIndex) }
        )

        Spacer(Modifier.height(14.dp))
        WeeklyScreenTimeChart(insights.records, selectedRangeIndex)

        Spacer(Modifier.height(14.dp))
        CheckInTrendChart(insights.records, selectedRangeIndex)


        Spacer(Modifier.height(18.dp))
        AiAdvisorCard(aiAdvisor)

        Spacer(Modifier.height(22.dp))
        Surface(color = ResilioPanel, shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("30-DAY COLLECTION COVERAGE", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Spacer(Modifier.height(12.dp))
                CoverageRow("Completed usage days", usageCoverage?.observedCompletedDays ?: insights.screenTimeDays)
                CoverageRow("Days without verified totals", usageCoverage?.missingDateKeys?.size ?: 0)
                Spacer(Modifier.height(9.dp))
                androidx.compose.material3.HorizontalDivider(color = ResilioPanelAlt)
                Spacer(Modifier.height(10.dp))
                Text("30-DAY PERSONAL ANALYSIS", color = ResilioLavender, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                Spacer(Modifier.height(7.dp))
                CoverageRow("Verified screen-time days", insights.screenTimeDays)
                CoverageRow("Check-in days", insights.checkInDays)
                CoverageRow("Sleep entries", insights.sleepDays)
                CoverageRow("Stress entries", insights.stressDays)
                CoverageRow("Matched screen-time/stress days", insights.matchedDays)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Sleep and stress counts are separate because you may report them on different days. Reliable screen-time comparisons require four complete matched days per metric; the pattern summary also describes available sleep and stress check-ins when a matched comparison is not yet possible. Missing dates and values are skipped, never treated as zero.",
                    color = ResilioMuted,
                    fontSize = 10.sp,
                    lineHeight = 15.sp
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        PersonalBaselineCard(baseline)

        Spacer(Modifier.height(16.dp))
        WellbeingCalendarSection(allRecords)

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

        Spacer(Modifier.height(18.dp))
        Surface(color = ResilioPanelAlt, shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("PATTERN CHECK", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Spacer(Modifier.height(14.dp))
                insights.patternSections.forEachIndexed { index, section ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.Top
                    ) {
                        Surface(color = ResilioLavender.copy(alpha = 0.16f), shape = RoundedCornerShape(9.dp)) {
                            Text(
                                text = "${index + 1}",
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                color = ResilioLavender,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(section.title, color = ResilioWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            section.points.forEach { point ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    verticalAlignment = androidx.compose.ui.Alignment.Top
                                ) {
                                    Text("•", color = ResilioLavender, fontSize = 13.sp)
                                    Text(point, color = ResilioWhite, fontSize = 12.sp, lineHeight = 18.sp)
                                }
                            }
                        }
                    }
                    if (index != insights.patternSections.lastIndex) Spacer(Modifier.height(14.dp))
                }
                Spacer(Modifier.height(12.dp))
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
            val screenTimeLabel = record.screenTimeMillis?.let { UsageStatsRepository.formatDuration(it) } ?: "not recorded"
            val usageStatusLabel = when (record.usageObservationStatus) {
                com.team.wellbeing.data.UsageObservationStatus.PARTIAL -> " · incomplete lower bound"
                com.team.wellbeing.data.UsageObservationStatus.LEGACY_UNVERIFIED, null -> " · historical; coverage unverified"
                else -> ""
            }
            Text(
                "Screen time: $screenTimeLabel$usageStatusLabel",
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
    val scheme = MaterialTheme.colorScheme
    val hasAdvice = recommendation != null && advice.status != AdvisorStatus.INSUFFICIENT_DATA
    Surface(
        modifier = Modifier.testTag("resilio-ai-advisor-card"),
        color = scheme.primaryContainer,
        shape = RoundedCornerShape(26.dp)
    ) {
        Column(
            Modifier.fillMaxWidth()
                .background(
                    androidx.compose.ui.graphics.Brush.linearGradient(
                        listOf(scheme.primaryContainer, scheme.surfaceContainerHigh, scheme.surfaceContainer)
                    )
                )
                .padding(20.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Surface(color = scheme.primary.copy(alpha = 0.14f), shape = RoundedCornerShape(13.dp)) {
                    Text("✦", Modifier.padding(horizontal = 11.dp, vertical = 8.dp), color = scheme.primary, fontSize = 18.sp)
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("RESILIO AI ADVISOR", color = scheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text("Personal patterns · on-device", color = scheme.onSurfaceVariant, fontSize = 10.sp)
                }
                Surface(color = scheme.surface.copy(alpha = 0.78f), shape = RoundedCornerShape(30.dp)) {
                    Text(
                        if (hasAdvice) "INSIGHT READY" else "BUILDING BASELINE",
                        Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        color = scheme.primary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                if (advice.status == AdvisorStatus.INSUFFICIENT_DATA) "More information needed" else "Your next step",
                color = scheme.onSurface,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(5.dp))
            Text(
                result.dateKey?.let { "Based on your latest saved check-in · ${formatDateLabel(it)}" }
                    ?: "Your advisor is ready when your first check-in is saved",
                color = scheme.onSurfaceVariant,
                fontSize = 11.sp
            )
            val usageContext = when (result.usageObservationStatus) {
                com.team.wellbeing.data.UsageObservationStatus.PARTIAL -> "Today's screen-time total is still accumulating."
                com.team.wellbeing.data.UsageObservationStatus.COMPLETE -> "Screen time comes from a completed-day usage record."
                com.team.wellbeing.data.UsageObservationStatus.LEGACY_UNVERIFIED -> "Older unverified screen-time totals are excluded from this advice."
                null -> "No verified screen-time total is available for this record."
            }
            Spacer(Modifier.height(14.dp))
            Surface(color = scheme.surface.copy(alpha = 0.76f), shape = RoundedCornerShape(16.dp)) {
                Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).background(scheme.primary, RoundedCornerShape(50)))
                    Spacer(Modifier.width(10.dp))
                    Text(usageContext, color = scheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 16.sp)
                }
            }
            Spacer(Modifier.height(16.dp))
            if (recommendation != null) {
                Text(recommendation.action, color = scheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 23.sp)
                Spacer(Modifier.height(7.dp))
                Text(recommendation.explanation, color = scheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 18.sp)
            } else {
                Text(
                    "Keep logging your own screen time, sleep and stress check-ins. The advisor will use those entries when enough information is available.",
                    color = scheme.onSurface,
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
            }
            if (advice.insights.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text("SIGNALS BEHIND THIS", color = scheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(8.dp))
                advice.insights.take(3).forEach { insight ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = androidx.compose.ui.Alignment.Top) {
                        Text("•", color = scheme.primary, fontSize = 13.sp)
                        Spacer(Modifier.width(8.dp))
                        Text(insight, color = scheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                }
            }
            if (advice.missingInputs.isNotEmpty()) {
                Spacer(Modifier.height(11.dp))
                Text(
                    "Not recorded yet: ${advice.missingInputs.joinToString()}. Adding these optional check-in details can give the advisor more context.",
                    color = scheme.onSurfaceVariant,
                    fontSize = 10.sp,
                    lineHeight = 15.sp
                )
            }
            Spacer(Modifier.height(16.dp))
            androidx.compose.material3.HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
            Spacer(Modifier.height(10.dp))
            Text(advice.disclaimer, color = scheme.onSurfaceVariant, fontSize = 10.sp, lineHeight = 15.sp)
            Text(
                "Uses local, project-defined rules. It does not diagnose, prove causes or predict future stress.",
                color = scheme.onSurfaceVariant,
                fontSize = 10.sp,
                lineHeight = 15.sp
            )
        }
    }
}

private fun formatChartDay(dateKey: String): String = try {
    java.time.LocalDate.parse(dateKey).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault())
} catch (_: Exception) {
    dateKey.takeLast(2)
}

@Composable
private fun WeeklyScreenTimeChart(
    records: List<com.team.wellbeing.data.DailyWellbeingRecord>,
    rangeIndex: Int
) {
    val days = records.filter { it.screenTimeMillis != null }.sortedBy { it.dateKey }
    val completeDays = days.filter { it.usageObservationStatus == com.team.wellbeing.data.UsageObservationStatus.COMPLETE }
    val legacyDays = days.filter { it.usageObservationStatus == com.team.wellbeing.data.UsageObservationStatus.LEGACY_UNVERIFIED }
    fun marker(status: com.team.wellbeing.data.UsageObservationStatus?): String = when (status) {
        com.team.wellbeing.data.UsageObservationStatus.COMPLETE -> ""
        com.team.wellbeing.data.UsageObservationStatus.PARTIAL -> "†"
        else -> "*"
    }
    val points = when (rangeIndex) {
        0 -> days.takeLast(1).map {
            ScreenTimeBarDatum("Latest${marker(it.usageObservationStatus)}", it.screenTimeMillis ?: 0L)
        }
        2 -> days.takeLast(30).chunked(7).mapNotNull { group ->
            val completeGroup = group.filter {
                it.usageObservationStatus == com.team.wellbeing.data.UsageObservationStatus.COMPLETE
            }
            val legacyGroup = group.filter {
                it.usageObservationStatus == com.team.wellbeing.data.UsageObservationStatus.LEGACY_UNVERIFIED
            }
            val chartGroup = completeGroup.ifEmpty { legacyGroup }
            if (chartGroup.isEmpty()) {
                null
            } else {
                val suffix = if (completeGroup.isNotEmpty()) "" else "*"
                ScreenTimeBarDatum(
                    "${group.first().dateKey.takeLast(2)}–${group.last().dateKey.takeLast(2)}$suffix",
                    chartGroup.mapNotNull { it.screenTimeMillis }.average().toLong()
                )
            }
        }
        else -> days.takeLast(7).map {
            ScreenTimeBarDatum("${formatChartDay(it.dateKey)}${marker(it.usageObservationStatus)}", it.screenTimeMillis ?: 0L)
        }
    }
    val summary = when (rangeIndex) {
        0 -> days.lastOrNull()?.screenTimeMillis?.let { UsageStatsRepository.formatDuration(it) } ?: "—"
        2 -> completeDays.takeLast(30).mapNotNull { it.screenTimeMillis }.takeIf { it.isNotEmpty() }
            ?.average()?.toLong()?.let { UsageStatsRepository.formatDuration(it) }
            ?: legacyDays.takeLast(30).mapNotNull { it.screenTimeMillis }.takeIf { it.isNotEmpty() }
                ?.average()?.toLong()?.let { "~${UsageStatsRepository.formatDuration(it)}" }
            ?: "—"
        else -> completeDays.takeLast(7).mapNotNull { it.screenTimeMillis }.takeIf { it.isNotEmpty() }
            ?.average()?.toLong()?.let { UsageStatsRepository.formatDuration(it) } ?: "—"
    }
    val latestStatus = days.lastOrNull()?.usageObservationStatus
    val summaryLabel = when {
        rangeIndex == 0 && latestStatus == com.team.wellbeing.data.UsageObservationStatus.PARTIAL -> "incomplete lower bound"
        rangeIndex == 0 && latestStatus != com.team.wellbeing.data.UsageObservationStatus.COMPLETE -> "historical · coverage unverified"
        rangeIndex == 0 -> "verified daily total"
        legacyDays.isNotEmpty() && completeDays.isEmpty() -> "~ historical average · unverified"
        else -> "complete-day average"
    }
    val rangeDescription = when (rangeIndex) {
        0 -> "Most recent recorded day"
        2 -> "Average daily screen time by 7-day group"
        else -> "Daily totals across the last seven recorded days"
    }

    Surface(color = ResilioPanel, shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("SCREEN-TIME RHYTHM", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(rangeDescription, color = ResilioMuted, fontSize = 10.sp)
                }
                Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                    Text(summary, color = ResilioWhite, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(summaryLabel, color = ResilioMuted, fontSize = 8.sp)
                }
            }
            Spacer(Modifier.height(17.dp))
            if (points.isEmpty()) {
                Text("Your screen-time trend will appear after Usage Access records a daily total.", color = ResilioMuted, fontSize = 11.sp, lineHeight = 17.sp)
            } else {
                ScreenTimeBarChart(points, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                if (days.any { it.usageObservationStatus == com.team.wellbeing.data.UsageObservationStatus.PARTIAL }) {
                    Text("† Incomplete lower bound.", color = ResilioMuted, fontSize = 9.sp)
                }
                if (legacyDays.isNotEmpty()) {
                    Text("* Saved by an earlier Resilio version; collection coverage was not recorded. Shown for context, excluded from verified averages.", color = ResilioMuted, fontSize = 9.sp, lineHeight = 13.sp)
                }
            }
        }
    }
}

private data class CheckInChartPoint(
    val label: String,
    val sleepMinutes: Int?,
    val stress: Float?
)

@Composable
private fun CheckInTrendChart(
    records: List<com.team.wellbeing.data.DailyWellbeingRecord>,
    rangeIndex: Int
) {
    val checkIns = records.filter {
        it.sleepMinutes != null || it.stressLevel != null
    }.sortedBy { it.dateKey }.takeLast(if (rangeIndex == 0) 1 else if (rangeIndex == 1) 7 else 30)

    val points = if (rangeIndex == 2) {
        checkIns.chunked(7).mapIndexed { index, group ->
            CheckInChartPoint(
                label = "W${index + 1}",
                sleepMinutes = group.mapNotNull { it.sleepMinutes }.takeIf { it.isNotEmpty() }?.average()?.toInt(),
                stress = group.mapNotNull { it.stressLevel }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
            )
        }
    } else {
        checkIns.map { record ->
            CheckInChartPoint(
                label = if (rangeIndex == 0) "Latest" else record.dateKey.takeLast(2),
                sleepMinutes = record.sleepMinutes,
                stress = record.stressLevel?.toFloat()
            )
        }
    }

    Surface(color = ResilioPanel, shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text("SLEEP & STRESS", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                when (rangeIndex) {
                    0 -> "Most recent saved check-in"
                    2 -> "Averages per group of up to seven check-in days"
                    else -> "Your last seven check-in days"
                },
                color = ResilioMuted,
                fontSize = 10.sp
            )
            Spacer(Modifier.height(15.dp))

            if (points.isEmpty()) {
                Text(
                    "Your sleep and stress trend will appear after you save a daily check-in.",
                    color = ResilioMuted,
                    fontSize = 11.sp,
                    lineHeight = 17.sp
                )
            } else {
                points.forEach { point ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(point.label, modifier = Modifier.width(38.dp), color = ResilioMuted, fontSize = 9.sp)
                        Column(Modifier.weight(1f)) {
                            TrendMetricRow(
                                label = "Sleep",
                                value = point.sleepMinutes?.let { formatSleepDuration(it) } ?: "—",
                                fraction = point.sleepMinutes?.let { (it / (12f * 60f)).coerceIn(0f, 1f) },
                                barColor = ResilioPurple
                            )
                            Spacer(Modifier.height(5.dp))
                            TrendMetricRow(
                                label = "Stress",
                                value = point.stress?.let { "%.1f/10".format(java.util.Locale.getDefault(), it) } ?: "—",
                                fraction = point.stress?.let { (it / 10f).coerceIn(0f, 1f) },
                                barColor = ResilioLavender
                            )
                        }
                    }
                    Spacer(Modifier.height(11.dp))
                }
                Text(
                    "Sleep bars use a 0–12 hour scale. Stress is your own 1–10 rating; Resilio does not infer a missing value.",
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

private data class UndoAction(
    val key: String,
    val message: String,
    val restore: () -> Unit
)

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
    var wallClockNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var pendingUndo by remember { mutableStateOf<UndoAction?>(null) }
    val context = LocalContext.current
    val visibleHabits = habits.filterNot { it.id == "focused_session" }
    val completedCount = visibleHabits.count { completedHabitIds.contains(it.id) } + focusTasks.count { it.isCompleted }
    val totalCount = visibleHabits.size + focusTasks.size

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            wallClockNow = System.currentTimeMillis()
        }
    }

    Column(modifier.fillMaxSize().background(ResilioBlack).verticalScroll(rememberScrollState()).padding(20.dp)) {
        Spacer(Modifier.height(18.dp))
        Text("YOUR DAY, WITH INTENTION", color = ResilioPurple, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(8.dp))
        Text("Make space for focus.", color = ResilioWhite, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("Practices, planned tasks and focus sessions — all in one calm workspace.", color = ResilioMuted, fontSize = 12.sp, lineHeight = 18.sp)

        Spacer(Modifier.height(18.dp))
        Surface(color = ResilioPanelAlt, shape = RoundedCornerShape(23.dp)) {
            Column(Modifier.fillMaxWidth().padding(17.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("TODAY'S MOMENTUM", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                        Spacer(Modifier.height(5.dp))
                        Row(verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
                            AnimatedCounter(completedCount, color = ResilioWhite, fontSize = 28.sp)
                            Text(" / $totalCount done", color = ResilioMuted, fontSize = 11.sp, modifier = Modifier.padding(start = 5.dp, bottom = 4.dp))
                        }
                    }
                    Surface(color = Color(0xFF39274F), shape = RoundedCornerShape(14.dp)) {
                        Text(
                            if (totalCount > 0 && completedCount == totalCount) "ALL CLEAR" else "KEEP GOING",
                            Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            color = ResilioLavender,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        )
                    }
                }
                Spacer(Modifier.height(11.dp))
                val progress = if (totalCount == 0) 0f else completedCount.toFloat() / totalCount.toFloat()
                Box(Modifier.fillMaxWidth().height(8.dp).background(ResilioPanel, RoundedCornerShape(50))) {
                    Box(
                        Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f))
                            .background(
                                androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(ResilioPurple, ResilioLavender)),
                                RoundedCornerShape(50)
                            )
                    )
                }
            }
        }

        Spacer(Modifier.height(15.dp))
        FocusSessionCard(
            remainingMillis = focusRemainingMillis,
            durationMinutes = focusDurationMinutes,
            isRunning = focusIsRunning,
            onDurationChange = onFocusDurationChange,
            onToggle = onFocusToggle,
            onReset = onFocusReset
        )

        Spacer(Modifier.height(19.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("DAILY PRACTICES", color = ResilioMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                Text("Small things that add up", color = ResilioWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = { showAdd = true }) {
                Icon(Icons.Outlined.Add, null, tint = ResilioLavender)
                Text("Add to-do", color = ResilioLavender)
            }
        }
        Spacer(Modifier.height(8.dp))

        visibleHabits.forEach { habit ->
            val done = completedHabitIds.contains(habit.id)
            SwipeRevealRow(onDelete = { onDeleteHabit(habit.id) }) {
                Surface(color = ResilioPanel, shape = RoundedCornerShape(18.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        SpringCheckRow(
                            title = habit.title,
                            supportingText = habit.suggestedDuration,
                            checked = done,
                            onCheckedChange = { checked ->
                                onHabitCheckedChange(habit.id, checked)
                                pendingUndo = if (checked) UndoAction("habit:${habit.id}", "Practice completed") {
                                    onHabitCheckedChange(habit.id, false)
                                } else null
                            },
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { onAddFocusTask(habit.title, -1L, duration.toIntOrNull()?.coerceIn(1, 60) ?: 10) },
                            enabled = !done
                        ) {
                            Text("Focus", color = ResilioLavender, fontSize = 11.sp)
                        }
                        Spacer(Modifier.width(5.dp))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(17.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("FOCUS TASKS", color = ResilioMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                Text("Now, scheduled or later", color = ResilioWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = { showAdd = true }) {
                Icon(Icons.Outlined.Add, null, tint = ResilioLavender)
                Text("New", color = ResilioLavender)
            }
        }
        Spacer(Modifier.height(8.dp))

        focusTasks.forEach { task ->
            val isFutureScheduled = task.scheduledAtMillis?.let { it > wallClockNow } == true
            val isReadyToStart = !task.isCompleted && task.sessionStartedAtMillis == null && !isFutureScheduled
            val scheduleLabel = when {
                task.sessionCompletedAtMillis != null || task.isCompleted -> "Completed"
                task.sessionStartedAtMillis != null -> "Focus session in progress"
                task.scheduledAtMillis != null && isFutureScheduled -> "Scheduled · ${SimpleDateFormat("EEE, d MMM · h:mm a", Locale.getDefault()).format(task.scheduledAtMillis)}"
                task.scheduledAtMillis != null -> "Ready now · ${task.durationMinutes} min"
                else -> "Saved for later · ${task.durationMinutes} min"
            }

            SwipeRevealRow(onDelete = { onDeleteFocusTask(task.id) }) {
                Surface(color = ResilioPanelAlt, shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            SpringCheckRow(
                                title = task.title,
                                supportingText = "${task.durationMinutes} min focus block",
                                checked = task.isCompleted,
                                onCheckedChange = { checked ->
                                    onToggleFocusTask(task.id, checked)
                                    pendingUndo = if (checked) UndoAction("task:${task.id}", "Task marked complete") {
                                        onToggleFocusTask(task.id, false)
                                    } else null
                                },
                                modifier = Modifier.weight(1f)
                            )
                            if (isReadyToStart) {
                                TextButton(onClick = { onStartFocusTask(task.id) }) {
                                    Text("Start", color = ResilioLavender, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(start = 38.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            DodgeScheduleBadge(scheduleLabel, isScheduledForLater = isFutureScheduled)
                            Spacer(Modifier.weight(1f))
                            if (!task.isCompleted && task.sessionStartedAtMillis == null && !isFutureScheduled && task.scheduledAtMillis == null) {
                                Text("Swipe to manage", color = ResilioMuted, fontSize = 8.sp)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (totalCount == 0) {
            Surface(color = ResilioPanel, shape = RoundedCornerShape(17.dp)) {
                Text("Your list is clear. Add one small task to get started.", Modifier.padding(16.dp), color = ResilioMuted, fontSize = 12.sp)
            }
        }

        pendingUndo?.let { undo ->
            Spacer(Modifier.height(8.dp))
            FuseUndoBar(
                key = undo.key,
                message = undo.message,
                onUndo = {
                    undo.restore()
                    pendingUndo = null
                },
                onFinished = {
                    if (pendingUndo?.key == undo.key) pendingUndo = null
                }
            )
        }

        Spacer(Modifier.height(20.dp))
        Text("A GENTLE NUDGE", color = ResilioMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
        Spacer(Modifier.height(9.dp))
        insights.recommendations.forEachIndexed { index, recommendation ->
            RecommendationCard(recommendation, index + 1)
            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showAdd) AlertDialog(
        onDismissRequest = { showAdd = false },
        containerColor = ResilioPanelAlt,
        title = { Text("Add a to-do", color = ResilioWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("What do you want to do?") },
                    singleLine = true,
                    modifier = Modifier.testTag("focus-task-input")
                )
                OutlinedTextField(
                    value = duration,
                    onValueChange = { value -> if (value.length <= 2 && value.all(Char::isDigit)) duration = value },
                    label = { Text("Timer length (1–60 minutes)") },
                    singleLine = true
                )
                Text("Choose when you want to work on it.", color = ResilioMuted, fontSize = 11.sp)
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = {
                onAddFocusTask(title.trim(), -1L, duration.toIntOrNull()?.coerceIn(1, 60) ?: 25)
                title = ""
                showAdd = false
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
                                set(Calendar.YEAR, year)
                                set(Calendar.MONTH, month)
                                set(Calendar.DAY_OF_MONTH, day)
                                set(Calendar.HOUR_OF_DAY, hour)
                                set(Calendar.MINUTE, minute)
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                            }.timeInMillis
                            if (startAt <= System.currentTimeMillis()) {
                                Toast.makeText(context, "Choose a future time.", Toast.LENGTH_LONG).show()
                            } else {
                                onAddFocusTask(title.trim(), startAt, duration.toIntOrNull()?.coerceIn(1, 60) ?: 25)
                                title = ""
                                showAdd = false
                            }
                        }, selected.get(Calendar.HOUR_OF_DAY), selected.get(Calendar.MINUTE), false).show()
                    }, selected.get(Calendar.YEAR), selected.get(Calendar.MONTH), selected.get(Calendar.DAY_OF_MONTH)).apply {
                        datePicker.minDate = System.currentTimeMillis()
                    }.show()
                }) { Text("Schedule", color = ResilioLavender) }
                TextButton(enabled = title.isNotBlank(), onClick = {
                    onAddFocusTask(title.trim(), null, duration.toIntOrNull()?.coerceIn(1, 60) ?: 25)
                    title = ""
                    showAdd = false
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
    lastBackgroundCollectionAt: Long?,
    onOpenAppSettings: () -> Unit,
    onAskResilioSettingsClick: () -> Unit = {},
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
                PrivacyRow("App usage", "Daily screen-time totals are aggregated. App names and foreground durations collected for Late Night review are stored locally on this device.")
                PrivacyRow("Sleep", "Sleep duration and quality are entered by you; they are not automatically detected.")
                PrivacyRow("Analysis", "Pattern comparisons and recommendations are calculated locally from saved records.")
                PrivacyRow("Habits and tasks", "Daily practice completions, to-do items and focus-session details are stored locally.")
                PrivacyRow("Late-night review", "App names, late-night durations and your activity/productivity answers are stored locally for your review and are not uploaded.")
                PrivacyRow("Data sharing", "Core records stay on this device. Ask Resilio sends only a user-approved 30-day aggregate summary and your question directly to the AI provider you configure. App names and package labels are excluded.")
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
                    "Insights analyse a rolling 30-calendar-day window. Earlier saved screen-time values remain visible with a coverage-unverified label and are not mixed into verified averages. CSV export includes your complete saved history.",
                    color = ResilioMuted,
                    fontSize = 11.sp,
                    lineHeight = 17.sp
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Surface(color = ResilioPanel, shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("BACKGROUND COLLECTION", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                val collectionLabel = lastBackgroundCollectionAt?.let {
                    DateTimeFormatter.ofPattern("dd MMM yyyy, h:mm a", Locale.getDefault())
                        .withZone(ZoneId.systemDefault())
                        .format(Instant.ofEpochMilli(it))
                } ?: "Not recorded yet"
                Text("Last background collection: $collectionLabel", color = ResilioWhite, fontSize = 13.sp)
                Spacer(Modifier.height(5.dp))
                Text(
                    "Android battery optimisation and some device manufacturers may delay background work. Keep Usage Access enabled for accurate collection.",
                    color = ResilioMuted, fontSize = 11.sp, lineHeight = 17.sp
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onOpenAppSettings, modifier = Modifier.fillMaxWidth()) {
                    Text("Open app settings", color = ResilioWhite)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("AI ASSISTANT", color = ResilioMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onAskResilioSettingsClick, modifier = Modifier.fillMaxWidth()) {
            Text("Configure Ask Resilio", color = ResilioWhite)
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
        AnimatedCounter(count, color = ResilioWhite, fontSize = 12.sp)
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
            Text("Previous ${policy.windowDays} calendar days; comparison day excluded. Each measure needs ${policy.minimumObservations} observed values. Missing dates are skipped.", color = ResilioMuted, fontSize = 10.sp, lineHeight = 15.sp)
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
