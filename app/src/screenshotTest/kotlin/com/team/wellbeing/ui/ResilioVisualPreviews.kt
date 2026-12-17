package com.team.wellbeing.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.tools.screenshot.PreviewTest
import com.team.wellbeing.ai.AdviceOutput
import com.team.wellbeing.ai.DISCLAIMER
import com.team.wellbeing.ai.Recommendation
import com.team.wellbeing.ai.Status
import com.team.wellbeing.ai.WellbeingAdvisorResult
import com.team.wellbeing.baseline.BaselineObservation
import com.team.wellbeing.baseline.PersonalBaselineEngine
import com.team.wellbeing.data.DailyWellbeingRecord
import com.team.wellbeing.data.FocusTask
import com.team.wellbeing.data.HabitCatalog
import com.team.wellbeing.data.PhoneUsePurpose
import com.team.wellbeing.data.UsageCollectionStatus
import com.team.wellbeing.data.UsageCoverageSummary
import com.team.wellbeing.data.UsageObservationStatus
import com.team.wellbeing.data.WellbeingInsights
import com.team.wellbeing.data.WellbeingPatternSection
import com.team.wellbeing.data.WellbeingRecommendation
import com.team.wellbeing.ui.screens.HabitsScreen
import com.team.wellbeing.ui.screens.InsightsScreen
import java.time.LocalDate
import com.team.wellbeing.ui.components.DashboardBento
import com.team.wellbeing.ui.components.ScreenTimeBarChart
import com.team.wellbeing.ui.components.ScreenTimeBarDatum
import com.team.wellbeing.ui.theme.ResilioTheme

private val previewUsage = listOf(
    ScreenTimeBarDatum("Mon", 2_280_000L),
    ScreenTimeBarDatum("Tue", 3_720_000L),
    ScreenTimeBarDatum("Wed", 5_040_000L),
    ScreenTimeBarDatum("Thu", 3_180_000L),
    ScreenTimeBarDatum("Fri", 6_120_000L),
    ScreenTimeBarDatum("Sat", 4_260_000L),
    ScreenTimeBarDatum("Sun", 2_940_000L)
)


private val insightPreviewDate = LocalDate.parse("2026-12-02")
private val insightPreviewRecords = (0..6).map { offset ->
    val day = insightPreviewDate.minusDays((6 - offset).toLong())
    DailyWellbeingRecord(
        dateKey = day.toString(),
        screenTimeMillis = listOf(2_280_000L, 3_720_000L, 5_040_000L, 3_180_000L, 6_120_000L, 4_260_000L, 2_940_000L)[offset],
        stressLevel = listOf(4, 5, 6, 4, 7, 5, 4)[offset],
        sleepMinutes = listOf(450, 430, 390, 465, 360, 420, 450)[offset],
        sleepQuality = listOf(4, 4, 3, 4, 2, 4, 4)[offset],
        usageObservationStatus = UsageObservationStatus.COMPLETE,
        mainPhonePurpose = PhoneUsePurpose.MIXED
    )
}
private val insightPreview = WellbeingInsights(
    records = insightPreviewRecords,
    averageScreenTimeMillis = insightPreviewRecords.mapNotNull { it.screenTimeMillis }.average().toLong(),
    averageSleepMinutes = insightPreviewRecords.mapNotNull { it.sleepMinutes }.average().toInt(),
    averageStress = insightPreviewRecords.mapNotNull { it.stressLevel }.average().toFloat(),
    averageSleepQuality = insightPreviewRecords.mapNotNull { it.sleepQuality }.average().toFloat(),
    screenTimeDays = 7,
    checkInDays = 7,
    matchedDays = 7,
    patternSummary = "Your higher screen-time days also include higher reported stress in this sample. This is a personal association, not evidence that one caused the other.",
    patternSections = listOf(
        WellbeingPatternSection("Recorded-data picture", listOf("7 verified days average 4h 12m; 7 sleep and stress check-ins are available.")),
        WellbeingPatternSection("Early direction", listOf("Recent sleep entries are similar to the earlier part of this sample.")),
        WellbeingPatternSection("Screen-time comparison", listOf("Stress: higher on higher-screen-time days across 7 matched days.", "Sleep: no clear difference across 7 matched days."))
    ),
    recommendations = listOf(WellbeingRecommendation("Take a short reset", "A short pause can create space between sessions.", "Try a five-minute phone-free break.")),
    sleepDays = 7,
    stressDays = 7
)
private val insightPreviewBaseline = PersonalBaselineEngine.analyze(
    historicalObservations = insightPreviewRecords.dropLast(1).map { record ->
        BaselineObservation(
            date = LocalDate.parse(record.dateKey),
            screenTimeMillis = record.screenTimeMillis,
            sleepMinutes = record.sleepMinutes,
            sleepQuality = record.sleepQuality,
            stressLevel = record.stressLevel
        )
    },
    currentObservation = BaselineObservation(
        date = insightPreviewDate,
        screenTimeMillis = insightPreviewRecords.last().screenTimeMillis,
        sleepMinutes = insightPreviewRecords.last().sleepMinutes,
        sleepQuality = insightPreviewRecords.last().sleepQuality,
        stressLevel = insightPreviewRecords.last().stressLevel
    )
)
private val insightPreviewCoverage = UsageCoverageSummary(
    windowStartDateKey = "2026-11-02",
    todayDateKey = "2026-12-02",
    expectedCompletedDays = 30,
    observedCompletedDays = 26,
    missingDateKeys = listOf("2026-11-06", "2026-11-12", "2026-11-18", "2026-11-24"),
    hasUsageAccess = true,
    usageStatsServiceAvailable = true,
    todayStatus = UsageCollectionStatus.PARTIAL
)
private val insightPreviewAdvisor = WellbeingAdvisorResult(
    dateKey = "2026-12-02",
    usageObservationStatus = UsageObservationStatus.COMPLETE,
    advice = AdviceOutput(
        status = Status.OK,
        insights = listOf("Your sleep was shorter on higher-stress days.", "Your screen-time total is lower than yesterday."),
        recommendation = Recommendation("C2", "Try a five-minute phone-free pause after your next session.", 0, "A short reset can help you transition between activities."),
        rejected = emptyList(),
        trace = emptyList(),
        missingInputs = emptyList(),
        disclaimer = DISCLAIMER
    )
)

@PreviewTest
@Preview(name = "Dashboard · Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 393, heightDp = 852)
@Composable
fun DashboardDarkPreview() {
    ResilioTheme(darkTheme = true) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text("YOUR SPACE. YOUR PACE.", color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Text("Find your balance.", color = MaterialTheme.colorScheme.onBackground, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                DashboardBento(
                    screenTime = "3h 12m",
                    screenTimeDetail = "Foreground use recorded today",
                    hasUsageAccess = true,
                    appsUsed = 18,
                    sleep = "7h 30m",
                    sleepDetail = "Quality 4/5",
                    stress = "4/10",
                    stressDetail = "Self-reported today",
                    onUsageClick = {}
                )
            }
        }
    }
}

@PreviewTest
@Preview(name = "Dashboard · Light", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 393, heightDp = 852)
@Composable
fun DashboardLightPreview() {
    ResilioTheme(darkTheme = false) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text("YOUR SPACE. YOUR PACE.", color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Text("Find your balance.", color = MaterialTheme.colorScheme.onBackground, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                DashboardBento(
                    screenTime = "3h 12m",
                    screenTimeDetail = "Foreground use recorded today",
                    hasUsageAccess = true,
                    appsUsed = 18,
                    sleep = "7h 30m",
                    sleepDetail = "Quality 4/5",
                    stress = "4/10",
                    stressDetail = "Self-reported today",
                    onUsageClick = {}
                )
            }
        }
    }
}

@PreviewTest
@Preview(name = "To-do screen · Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 393, heightDp = 852)
@Composable
fun HabitsScreenDarkPreview() {
    ResilioTheme(darkTheme = true) {
        HabitsScreen(
            insights = insightPreview,
            habits = HabitCatalog.all,
            completedHabitIds = setOf("phone_free_pause"),
            focusTasks = listOf(
                FocusTask(1L, "Finish network design", false, durationMinutes = 25),
                FocusTask(2L, "Review Java collections", true, durationMinutes = 30)
            ),
            onHabitCheckedChange = { _, _ -> },
            onDeleteHabit = {},
            onAddFocusTask = { _, _, _ -> },
            onToggleFocusTask = { _, _ -> },
            onDeleteFocusTask = {},
            focusRemainingMillis = 14 * 60 * 1000L,
            focusDurationMinutes = 25,
            focusIsRunning = false,
            onFocusDurationChange = {},
            onFocusToggle = {},
            onFocusReset = {},
            onStartFocusTask = {}
        )
    }
}

@PreviewTest
@Preview(name = "To-do screen · Light", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 393, heightDp = 852)
@Composable
fun HabitsScreenLightPreview() {
    ResilioTheme(darkTheme = false) {
        HabitsScreen(
            insights = insightPreview,
            habits = HabitCatalog.all,
            completedHabitIds = setOf("phone_free_pause"),
            focusTasks = listOf(
                FocusTask(1L, "Finish network design", false, durationMinutes = 25),
                FocusTask(2L, "Review Java collections", true, durationMinutes = 30)
            ),
            onHabitCheckedChange = { _, _ -> },
            onDeleteHabit = {},
            onAddFocusTask = { _, _, _ -> },
            onToggleFocusTask = { _, _ -> },
            onDeleteFocusTask = {},
            focusRemainingMillis = 14 * 60 * 1000L,
            focusDurationMinutes = 25,
            focusIsRunning = false,
            onFocusDurationChange = {},
            onFocusToggle = {},
            onFocusReset = {},
            onStartFocusTask = {}
        )
    }
}

@PreviewTest
@Preview(name = "Insights screen · Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 393, heightDp = 852)
@Composable
fun InsightsScreenDarkPreview() {
    ResilioTheme(darkTheme = true) {
        InsightsScreen(insightPreview, insightPreviewBaseline, insightPreviewCoverage, insightPreviewAdvisor, insightPreviewRecords)
    }
}

@PreviewTest
@Preview(name = "Insights screen · Light", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 393, heightDp = 852)
@Composable
fun InsightsScreenLightPreview() {
    ResilioTheme(darkTheme = false) {
        InsightsScreen(insightPreview, insightPreviewBaseline, insightPreviewCoverage, insightPreviewAdvisor, insightPreviewRecords)
    }
}

@PreviewTest
@Preview(name = "Insights chart · Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true, widthDp = 393, heightDp = 852)
@Composable
fun InsightsChartDarkPreview() {
    ResilioTheme(darkTheme = true) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Text("YOUR PERSONAL PATTERNS", color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(8.dp))
                Text("Insights", color = MaterialTheme.colorScheme.onBackground, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(18.dp))
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Text("SCREEN-TIME RHYTHM", color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                        Spacer(Modifier.height(6.dp))
                        Text("Daily totals across the last seven recorded days", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        Spacer(Modifier.height(18.dp))
                        ScreenTimeBarChart(previewUsage)
                    }
                }
            }
        }
    }
}

@PreviewTest
@Preview(name = "Insights chart · Light", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true, widthDp = 393, heightDp = 852)
@Composable
fun InsightsChartLightPreview() {
    ResilioTheme(darkTheme = false) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Text("YOUR PERSONAL PATTERNS", color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(8.dp))
                Text("Insights", color = MaterialTheme.colorScheme.onBackground, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(18.dp))
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Text("SCREEN-TIME RHYTHM", color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                        Spacer(Modifier.height(6.dp))
                        Text("Daily totals across the last seven recorded days", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        Spacer(Modifier.height(18.dp))
                        ScreenTimeBarChart(previewUsage)
                    }
                }
            }
        }
    }
}
