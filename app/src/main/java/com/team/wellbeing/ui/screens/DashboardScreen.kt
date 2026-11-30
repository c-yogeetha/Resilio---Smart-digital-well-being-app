package com.team.wellbeing.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.util.Locale
import com.team.wellbeing.baseline.BaselineObservation
import com.team.wellbeing.baseline.BaselinePolicy
import com.team.wellbeing.baseline.PersonalBaselineAnalysis
import com.team.wellbeing.baseline.PersonalBaselineEngine
import com.team.wellbeing.data.DailyCheckIn
import com.team.wellbeing.data.ResilioDatabase
import com.team.wellbeing.data.ScreenTimeSnapshot
import com.team.wellbeing.data.UsageStatsRepository
import com.team.wellbeing.data.UsageCoverageSummary
import com.team.wellbeing.data.UsageObservationStatus
import com.team.wellbeing.data.WellbeingAnalyzer
import com.team.wellbeing.data.WellbeingInsights
import com.team.wellbeing.data.formatSleepDuration
import com.team.wellbeing.data.localDateKey
import com.team.wellbeing.ui.components.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private data class DashboardRefreshState(
    val checkIn: DailyCheckIn?,
    val usage: ScreenTimeSnapshot,
    val insights: WellbeingInsights,
    val baseline: PersonalBaselineAnalysis,
    val usageCoverage: UsageCoverageSummary,
    val completedHabitIds: Set<String>
)

@Composable
fun DashboardScreen() {
    val context = LocalContext.current
    val database = remember { ResilioDatabase(context.applicationContext) }
    val coroutineScope = rememberCoroutineScope()
    var todayKey by remember { mutableStateOf(localDateKey()) }
    val comparisonDate = remember(todayKey) { LocalDate.parse(todayKey) }
    val baselinePolicy = remember { BaselinePolicy() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showCheckIn by remember { mutableStateOf(false) }
    var isSavingCheckIn by remember { mutableStateOf(false) }
    var checkInError by remember { mutableStateOf<String?>(null) }
    var stress by remember { mutableFloatStateOf(5f) }
    var sleepHours by remember { mutableFloatStateOf(7.5f) }
    var sleepQuality by remember { mutableIntStateOf(3) }
    var todayCheckIn by remember { mutableStateOf<DailyCheckIn?>(null) }
    var screenTime by remember {
        mutableStateOf(ScreenTimeSnapshot(hasUsageAccess = false))
    }
    var insights by remember { mutableStateOf(WellbeingInsights.empty()) }
    var usageCoverage by remember { mutableStateOf<UsageCoverageSummary?>(null) }
    var baseline by remember(comparisonDate) {
        mutableStateOf(
            PersonalBaselineEngine.analyze(
                historicalObservations = emptyList(),
                currentObservation = BaselineObservation(comparisonDate),
                policy = baselinePolicy
            )
        )
    }
    var completedHabitIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun refreshDashboard() {
        val refreshTimeMillis = System.currentTimeMillis()
        val refreshDateKey = localDateKey(refreshTimeMillis)
        val refreshDate = LocalDate.parse(refreshDateKey)
        todayKey = refreshDateKey
        coroutineScope.launch {
            val refreshed = withContext(Dispatchers.IO) {
                val usageCollection = UsageStatsRepository.collectRecentDailyUsage(
                    context = context.applicationContext,
                    nowMillis = refreshTimeMillis,
                    lookbackDays = baselinePolicy.windowDays
                )
                usageCollection.observations.forEach(database::saveUsageSnapshot)
                val todayUsage = usageCollection.todayObservation
                val usage = ScreenTimeSnapshot(
                    hasUsageAccess = usageCollection.hasUsageAccess,
                    totalForegroundMillis = todayUsage?.totalForegroundMillis ?: 0L,
                    appsWithUsage = todayUsage?.appsWithUsage ?: 0,
                    hasUsageData = todayUsage != null
                )

                val policy = baselinePolicy
                val historyStart = refreshDate.minusDays(policy.windowDays.toLong()).toString()
                val history = database.getRecentWellbeingRecords(
                    sinceDateKey = historyStart,
                    limit = policy.windowDays + 1,
                    untilDateKeyExclusive = refreshDate.plusDays(1).toString()
                )
                val checkIn = database.getCheckIn(refreshDateKey)
                val baselineObservations = history.map { record ->
                    BaselineObservation(
                        date = LocalDate.parse(record.dateKey),
                        screenTimeMillis = record.screenTimeMillis.takeIf {
                            record.usageObservationStatus == UsageObservationStatus.COMPLETE
                        },
                        sleepMinutes = record.sleepMinutes,
                        sleepQuality = record.sleepQuality,
                        stressLevel = record.stressLevel
                    )
                }
                val currentObservation = BaselineObservation(
                    date = refreshDate,
                    screenTimeMillis = todayUsage
                        ?.takeIf { it.observationStatus == UsageObservationStatus.COMPLETE }
                        ?.totalForegroundMillis,
                    sleepMinutes = checkIn?.sleepMinutes,
                    sleepQuality = checkIn?.sleepQuality,
                    stressLevel = checkIn?.stressLevel
                )
                val usageCoverage = UsageStatsRepository.summarizeCoverage(
                    today = refreshDate,
                    collection = usageCollection,
                    completeObservationDateKeys = history
                        .filter { it.usageObservationStatus == UsageObservationStatus.COMPLETE }
                        .map { it.dateKey }
                        .toSet()
                )
                DashboardRefreshState(
                    checkIn = checkIn,
                    usage = usage,
                    insights = WellbeingAnalyzer.analyze(history),
                    baseline = PersonalBaselineEngine.analyze(
                        historicalObservations = baselineObservations,
                        currentObservation = currentObservation,
                        policy = policy
                    ),
                    usageCoverage = usageCoverage,
                    completedHabitIds = database.getCompletedHabitIds(refreshDateKey)
                )
            }
            if (todayKey != refreshDateKey) return@launch
            todayCheckIn = refreshed.checkIn
            screenTime = refreshed.usage
            insights = refreshed.insights
            baseline = refreshed.baseline
            usageCoverage = refreshed.usageCoverage
            completedHabitIds = refreshed.completedHabitIds
        }
    }

    val usageAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        // The user returns here after changing Usage Access in Android Settings.
        refreshDashboard()
    }

    LaunchedEffect(Unit) {
        refreshDashboard()
    }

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
        when (selectedTab) {
            1 -> InsightsScreen(insights, baseline, usageCoverage, Modifier.padding(innerPadding))
            2 -> HabitsScreen(
                insights = insights,
                completedHabitIds = completedHabitIds,
                onHabitCheckedChange = { habitId, completed ->
                    completedHabitIds = if (completed) {
                        completedHabitIds + habitId
                    } else {
                        completedHabitIds - habitId
                    }
                    coroutineScope.launch(Dispatchers.IO) {
                        database.setHabitCompleted(todayKey, habitId, completed)
                    }
                },
                modifier = Modifier.padding(innerPadding)
            )
            3 -> ProfileScreen(insights, Modifier.padding(innerPadding))
            else -> Column(
                Modifier.fillMaxSize().background(ResilioBlack).verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp).padding(innerPadding)
            ) {
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(42.dp).background(ResilioPanelAlt, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "R",
                        color = ResilioLavender,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Spacer(Modifier.width(11.dp))
                Column {
                    Text(
                        "RESILIO",
                        color = ResilioWhite,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.sp
                    )
                    Text(
                        "YOUR DIGITAL WELLBEING",
                        color = ResilioMuted,
                        fontSize = 8.sp,
                        letterSpacing = 1.5.sp
                    )
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.size(38.dp).background(ResilioPanel, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("✧", color = ResilioLavender, fontSize = 20.sp)
                }
            }

            Spacer(Modifier.height(30.dp))
            Text(
                "YOUR SPACE. YOUR PACE.",
                color = ResilioPurple,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(8.dp))
            Text("Find your balance.", color = ResilioWhite, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(7.dp))
            Text(
                "A clearer picture of your digital habits starts here.",
                color = ResilioMuted,
                fontSize = 13.sp
            )

            Spacer(Modifier.height(22.dp))
            Surface(color = ResilioPanelAlt, shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text(
                        "✦  YOUR DAILY CHECK-IN",
                        color = ResilioLavender,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.3.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (todayCheckIn == null) "How are you feeling today?"
                        else "Your check-in is saved for today.",
                        color = ResilioWhite,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Record your sleep and stress. Your entries are saved locally.",
                        color = ResilioMuted,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            stress = (todayCheckIn?.stressLevel ?: 5).toFloat()
                            sleepHours = (todayCheckIn?.sleepMinutes ?: 450) / 60f
                            sleepQuality = todayCheckIn?.sleepQuality ?: 3
                            showCheckIn = true
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ResilioPurple,
                            contentColor = Color(0xFF170D2B)
                        )
                    ) {
                        Text(
                            if (todayCheckIn == null) "Start daily check-in" else "Edit today's check-in",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(Modifier.height(26.dp))
            SectionHeading("Today's snapshot")
            Spacer(Modifier.height(13.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.weight(1f).clickable {
                        usageAccessLauncher.launch(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    }
                ) {
                    MetricCard(
                        title = "Screen time",
                        value = if (!screenTime.hasUsageAccess) {
                            "Connect"
                        } else if (screenTime.hasUsageData) {
                            UsageStatsRepository.formatDuration(screenTime.totalForegroundMillis)
                        } else {
                            "Unavailable"
                        },
                        detail = if (!screenTime.hasUsageAccess) {
                            "Tap to enable Usage Access"
                        } else if (screenTime.hasUsageData) {
                            if (screenTime.appsWithUsage > 0) {
                                "Across ${screenTime.appsWithUsage} apps today"
                            } else {
                                "Usage data available today"
                            }
                        } else {
                            "No reliable observation; not treated as zero"
                        },
                        icon = "◷",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                MetricCard(
                    title = "Sleep",
                    value = todayCheckIn?.let { formatSleepDuration(it.sleepMinutes) } ?: "--",
                    detail = if (todayCheckIn == null) "Add your sleep duration" else {
                        "Self-reported · quality ${todayCheckIn!!.sleepQuality}/5"
                    },
                    icon = "☾",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(12.dp))
            Surface(color = ResilioPanel, shape = RoundedCornerShape(20.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(38.dp).background(ResilioPanelAlt, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("♡", color = ResilioLavender, fontSize = 20.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "Self-reported stress",
                            color = ResilioWhite,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        Text(
                            todayCheckIn?.let { "Saved for today" } ?: "No rating submitted today",
                            color = ResilioMuted,
                            fontSize = 11.sp
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        todayCheckIn?.let { "${it.stressLevel} / 10" } ?: "— / 10",
                        color = ResilioLavender,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                "Screen-time totals come from Android Usage Access. Resilio displays an aggregate only; it does not save app names.",
                color = ResilioMuted,
                fontSize = 10.sp,
                lineHeight = 15.sp
            )

            Spacer(Modifier.height(26.dp))
            SectionHeading("A little perspective")
            Spacer(Modifier.height(13.dp))
            Surface(color = ResilioPanel, shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Text(
                        "YOUR WELLBEING, IN CONTEXT",
                        color = ResilioPurple,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.3.sp
                    )
                    Spacer(Modifier.height(9.dp))
                    Text(
                        "Patterns matter more than a single number.",
                        color = ResilioWhite,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Resilio brings together screen use, sleep and your own stress check-ins to help you notice patterns over time. It does not diagnose or assume how you feel.",
                        color = ResilioMuted,
                        fontSize = 12.sp,
                        lineHeight = 19.sp
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(
                "Small changes. More intentional days.",
                color = ResilioLavender,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Spacer(Modifier.height(22.dp))
            }
        }
    }

    if (showCheckIn) {
        AlertDialog(
            onDismissRequest = { if (!isSavingCheckIn) showCheckIn = false },
            containerColor = ResilioPanelAlt,
            title = {
                Text("Daily check-in", color = ResilioWhite, fontWeight = FontWeight.Bold)
            },
            text = {
                Column {
                    Text("How would you rate your stress today?", color = ResilioMuted, fontSize = 13.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${stress.roundToInt()} / 10",
                        color = ResilioLavender,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Slider(
                        value = stress,
                        onValueChange = { stress = it },
                        valueRange = 1f..10f,
                        steps = 8
                    )

                    Spacer(Modifier.height(8.dp))
                    Text("How long did you sleep?", color = ResilioMuted, fontSize = 13.sp)
                    Text(
                        String.format(Locale.getDefault(), "%.1f hours", sleepHours),
                        color = ResilioLavender,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Slider(
                        value = sleepHours,
                        onValueChange = { sleepHours = it },
                        valueRange = 0f..12f,
                        steps = 23
                    )

                    Spacer(Modifier.height(4.dp))
                    Text("How was your sleep quality?", color = ResilioMuted, fontSize = 13.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        (1..5).forEach { quality ->
                            FilterChip(
                                selected = sleepQuality == quality,
                                onClick = { sleepQuality = quality },
                                label = { Text(quality.toString()) }
                            )
                        }
                    }
                    Text("1 = poor · 5 = great", color = ResilioMuted, fontSize = 10.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "These are your own reports, not a diagnosis or automatically detected sleep data.",
                        color = ResilioMuted,
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    )
                    checkInError?.let { message ->
                        Spacer(Modifier.height(6.dp))
                        Text(message, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isSavingCheckIn,
                    onClick = {
                        isSavingCheckIn = true
                        checkInError = null
                        val checkIn = DailyCheckIn(
                            dateKey = todayKey,
                            stressLevel = stress.roundToInt().coerceIn(1, 10),
                            sleepMinutes = (sleepHours * 60f).roundToInt().coerceIn(0, 720),
                            sleepQuality = sleepQuality.coerceIn(1, 5),
                            updatedAtMillis = System.currentTimeMillis()
                        )
                        coroutineScope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    database.saveCheckIn(checkIn)
                                }
                                todayCheckIn = checkIn
                                showCheckIn = false
                                refreshDashboard()
                            } catch (exception: Exception) {
                                checkInError = "Could not save your check-in. Please try again."
                            } finally {
                                isSavingCheckIn = false
                            }
                        }
                    }
                ) {
                    Text(if (isSavingCheckIn) "Saving…" else "Save check-in", color = ResilioLavender)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSavingCheckIn,
                    onClick = { showCheckIn = false }
                ) {
                    Text("Cancel", color = ResilioMuted)
                }
            }
        )
    }
}
