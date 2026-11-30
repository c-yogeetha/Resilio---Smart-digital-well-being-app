package com.team.wellbeing.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.team.wellbeing.baseline.BaselineComparisonStatus
import com.team.wellbeing.baseline.BaselineMetric
import com.team.wellbeing.baseline.PersonalBaselineAnalysis
import com.team.wellbeing.data.HabitCatalog
import com.team.wellbeing.data.WellbeingInsights
import com.team.wellbeing.data.WellbeingRecommendation
import com.team.wellbeing.data.UsageCollectionStatus
import com.team.wellbeing.data.UsageCoverageSummary
import com.team.wellbeing.data.UsageStatsRepository
import com.team.wellbeing.data.formatSleepDuration
import com.team.wellbeing.ui.components.ResilioBlack
import com.team.wellbeing.ui.components.ResilioLavender
import com.team.wellbeing.ui.components.ResilioMuted
import com.team.wellbeing.ui.components.ResilioPanel
import com.team.wellbeing.ui.components.ResilioPanelAlt
import com.team.wellbeing.ui.components.ResilioPurple
import com.team.wellbeing.ui.components.ResilioWhite
import kotlin.math.roundToInt

@Composable
internal fun InsightsScreen(
    insights: WellbeingInsights,
    baseline: PersonalBaselineAnalysis,
    usageCoverage: UsageCoverageSummary?,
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
        Text("YOUR PERSONAL PATTERNS", color = ResilioPurple, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.7.sp)
        Spacer(Modifier.height(8.dp))
        Text("Insights", color = ResilioWhite, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            "A rolling view of the last 14 days recorded on this device.",
            color = ResilioMuted,
            fontSize = 12.sp
        )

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
                Spacer(Modifier.height(12.dp))
                if (usageCoverage == null) {
                    Text(
                        "Daily screen-time history coverage is loading.",
                        color = ResilioMuted,
                        fontSize = 10.sp,
                        lineHeight = 15.sp
                    )
                } else {
                    Text(
                        "Verified completed days: ${usageCoverage.observedCompletedDays}/${usageCoverage.expectedCompletedDays}; missing: ${usageCoverage.missingDateKeys.size}.",
                        color = ResilioWhite,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                    Text(
                        when {
                            !usageCoverage.hasUsageAccess ->
                                "Usage Access is off. Missing days are not interpreted as zero."
                            !usageCoverage.usageStatsServiceAvailable ->
                                "Android UsageStats is unavailable. Missing days are not interpreted as zero."
                            else ->
                                "Coverage is based on available UsageStats; Android may not retain all requested history."
                        },
                        color = ResilioMuted,
                        fontSize = 10.sp,
                        lineHeight = 15.sp
                    )
                    Text(
                        when (usageCoverage.todayStatus) {
                            UsageCollectionStatus.COMPLETE -> "Today: complete observation."
                            UsageCollectionStatus.PARTIAL -> "Today: partial observation; excluded from completed-day baselines."
                            UsageCollectionStatus.UNAVAILABLE -> "Today: unavailable; not treated as zero."
                        },
                        color = ResilioMuted,
                        fontSize = 10.sp,
                        lineHeight = 15.sp
                    )
                    Text(
                        "Existing pattern summaries keep their stored-history behavior; the verified count excludes legacy rows and today's partial sample.",
                        color = ResilioMuted,
                        fontSize = 10.sp,
                        lineHeight = 15.sp
                    )
                }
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

        Spacer(Modifier.height(18.dp))
        PersonalBaselineCard(baseline)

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
            insights.records.forEach { record ->
                Surface(color = ResilioPanel, shape = RoundedCornerShape(16.dp)) {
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
                Spacer(Modifier.height(8.dp))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PersonalBaselineCard(analysis: PersonalBaselineAnalysis) {
    val policy = analysis.baseline.policy
    Surface(color = ResilioPanel, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text(
                "PERSONAL BASELINE",
                color = ResilioLavender,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Previous ${policy.windowDays} calendar days; comparison day excluded. Each measure needs ${policy.minimumObservations} valid days. Missing dates are not zero.",
                color = ResilioMuted,
                fontSize = 10.sp,
                lineHeight = 15.sp
            )
            Spacer(Modifier.height(12.dp))
            BaselineMetricRow(analysis, BaselineMetric.SCREEN_TIME, "Screen time") {
                UsageStatsRepository.formatDuration(it.toLong())
            }
            BaselineMetricRow(analysis, BaselineMetric.SLEEP_DURATION, "Sleep duration") {
                formatSleepDuration(it.roundToInt())
            }
            BaselineMetricRow(analysis, BaselineMetric.SLEEP_QUALITY, "Sleep quality") {
                "%.1f / 5".format(java.util.Locale.getDefault(), it)
            }
            BaselineMetricRow(analysis, BaselineMetric.STRESS, "Self-reported stress") {
                "%.1f / 10".format(java.util.Locale.getDefault(), it)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "A reference range describes this history; it is not a wellbeing threshold or diagnosis.",
                color = ResilioMuted,
                fontSize = 10.sp,
                lineHeight = 15.sp
            )
        }
    }
}

@Composable
private fun BaselineMetricRow(
    analysis: PersonalBaselineAnalysis,
    metric: BaselineMetric,
    label: String,
    formatValue: (Double) -> String
) {
    val metricBaseline = analysis.baseline.metrics.getValue(metric)
    val comparison = analysis.comparisons.getValue(metric)
    val statusText = when (comparison.status) {
        BaselineComparisonStatus.WITHIN_REFERENCE_RANGE -> "Within your reference range"
        BaselineComparisonStatus.HIGHER_THAN_REFERENCE_RANGE -> "Higher than your reference range"
        BaselineComparisonStatus.LOWER_THAN_REFERENCE_RANGE -> "Lower than your reference range"
        BaselineComparisonStatus.BASELINE_UNAVAILABLE -> "Baseline unavailable"
        BaselineComparisonStatus.CURRENT_VALUE_UNAVAILABLE -> "Today's value unavailable"
    }
    val rangeText = metricBaseline.referenceRange?.let { range ->
        "${formatValue(range.lowerInclusive)}–${formatValue(range.upperInclusive)}"
    } ?: "unavailable"
    val currentText = comparison.currentValue?.let(formatValue) ?: "unavailable"

    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, color = ResilioWhite, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
        Spacer(Modifier.height(2.dp))
        Text(statusText, color = ResilioLavender, fontSize = 11.sp)
        Text(
            "${metricBaseline.observationCount} valid days · Today: $currentText · Personal range: $rangeText",
            color = ResilioMuted,
            fontSize = 10.sp,
            lineHeight = 15.sp
        )
    }
}

@Composable
internal fun HabitsScreen(
    insights: WellbeingInsights,
    completedHabitIds: Set<String>,
    onHabitCheckedChange: (habitId: String, completed: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val completedCount = HabitCatalog.all.count { it.id in completedHabitIds }
    val progress = completedCount.toFloat() / HabitCatalog.all.size.coerceAtLeast(1)

    Column(
        modifier
            .fillMaxSize()
            .background(ResilioBlack)
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Spacer(Modifier.height(18.dp))
        Text("SMALL, PRACTICAL EXPERIMENTS", color = ResilioPurple, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(8.dp))
        Text("Your daily habits", color = ResilioWhite, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            "Choose small actions that fit your day. Your progress is saved only on this device.",
            color = ResilioMuted,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )

        Spacer(Modifier.height(20.dp))
        Surface(color = ResilioPanelAlt, shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Text("TODAY'S PROGRESS", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text("$completedCount / ${HabitCatalog.all.size}", color = ResilioWhite, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.fillMaxWidth().height(8.dp)
                        .background(ResilioPanel, RoundedCornerShape(50))
                ) {
                    Box(
                        Modifier.fillMaxHeight().fillMaxWidth(progress)
                            .background(ResilioPurple, RoundedCornerShape(50))
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (completedCount == HabitCatalog.all.size) "All done for today. Nice work."
                    else "No streak pressure. Complete what feels useful today.",
                    color = ResilioMuted,
                    fontSize = 10.sp
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("DAILY PRACTICES", color = ResilioMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(10.dp))

        HabitCatalog.all.forEach { habit ->
            val completed = habit.id in completedHabitIds
            Surface(color = ResilioPanel, shape = RoundedCornerShape(18.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            habit.title,
                            color = if (completed) ResilioLavender else ResilioWhite,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(habit.description, color = ResilioMuted, fontSize = 11.sp, lineHeight = 16.sp)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (completed) "COMPLETED TODAY" else "SUGGESTED · ${habit.suggestedDuration}",
                            color = ResilioPurple,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                    }
                    Checkbox(
                        checked = completed,
                        onCheckedChange = { checked -> onHabitCheckedChange(habit.id, checked) },
                        colors = CheckboxDefaults.colors(
                            checkedColor = ResilioPurple,
                            uncheckedColor = ResilioMuted
                        )
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        Spacer(Modifier.height(10.dp))
        Text("BASED ON YOUR RECENT CHECK-INS", color = ResilioMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        Spacer(Modifier.height(10.dp))
        insights.recommendations.forEachIndexed { index, recommendation ->
            RecommendationCard(recommendation, index + 1)
            Spacer(Modifier.height(12.dp))
        }

        Surface(color = ResilioPanelAlt, shape = RoundedCornerShape(18.dp)) {
            Text(
                "These are optional habit experiments, not medical advice. Untick a habit to undo today's completion. Your daily progress is stored locally.",
                modifier = Modifier.padding(16.dp),
                color = ResilioMuted,
                fontSize = 11.sp,
                lineHeight = 17.sp
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
internal fun ProfileScreen(
    insights: WellbeingInsights,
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
                PrivacyRow("Storage", "Check-ins and daily usage totals are stored in the app's local SQLite database.")
                PrivacyRow("App names", "Resilio stores aggregate screen-time totals only, not individual package names.")
                PrivacyRow("Sleep", "Sleep duration and quality are entered by you; they are not automatically detected.")
                PrivacyRow("Analysis", "Pattern comparisons and recommendations are calculated locally from saved records.")
                PrivacyRow("Habits", "Daily habit completions are stored locally by date and are not uploaded.")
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
                    "You can remove all app data through Android Settings → Apps → Resilio → Storage. That also removes saved check-ins.",
                    color = ResilioMuted,
                    fontSize = 11.sp,
                    lineHeight = 17.sp
                )
            }
        }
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
