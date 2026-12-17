package com.team.wellbeing.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import java.time.LocalDate
import java.time.LocalTime
import com.team.wellbeing.ai.WellbeingAdvisor
import com.team.wellbeing.ai.WellbeingAdvisorResult
import com.team.wellbeing.baseline.BaselineObservation
import com.team.wellbeing.baseline.BaselinePolicy
import com.team.wellbeing.baseline.PersonalBaselineAnalysis
import com.team.wellbeing.baseline.PersonalBaselineEngine
import com.team.wellbeing.data.UsageCoverageSummary
import com.team.wellbeing.data.UsageObservationStatus
import com.team.wellbeing.data.FocusTask
import com.team.wellbeing.data.HabitCatalog
import com.team.wellbeing.data.HabitDefinition
import com.team.wellbeing.data.DailyCheckIn
import com.team.wellbeing.data.DailyWellbeingRecord
import com.team.wellbeing.data.PhoneUsePurpose
import com.team.wellbeing.data.FocusSessionTimer
import com.team.wellbeing.data.FocusSessionNotifications
import com.team.wellbeing.data.LateNightAppUsage
import com.team.wellbeing.data.LateNightReviewScheduler
import com.team.wellbeing.data.LateNightUsageRepository
import com.team.wellbeing.data.ResilioDatabase
import com.team.wellbeing.data.AndroidUsageEventSource
import com.team.wellbeing.data.RefreshUseCase
import com.team.wellbeing.data.ScreenTimeSnapshot
import com.team.wellbeing.data.UsageStatsRepository
import com.team.wellbeing.data.WellbeingAnalyzer
import com.team.wellbeing.data.WellbeingCsvExporter
import com.team.wellbeing.data.WellbeingInsights
import com.team.wellbeing.data.formatSleepDuration
import com.team.wellbeing.data.localDateKey
import com.team.wellbeing.ui.components.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private data class DashboardRefreshState(
    val checkIn: DailyCheckIn?,
    val usage: ScreenTimeSnapshot,
    val insights: WellbeingInsights,
    val calendarRecords: List<DailyWellbeingRecord>,
    val baseline: PersonalBaselineAnalysis,
    val usageCoverage: UsageCoverageSummary,
    val aiAdvisor: WellbeingAdvisorResult,
    val completedHabitIds: Set<String>,
    val lateNightUsage: List<LateNightAppUsage>,
    val lateNightWindowCollected: Boolean,
    val lastBackgroundCollectionAt: Long?
)

@Composable
fun DashboardScreen(
    focusNowElapsedMillis: () -> Long = { SystemClock.elapsedRealtime() }
) {
    val context = LocalContext.current
    val database = remember { ResilioDatabase(context.applicationContext) }
    val coroutineScope = rememberCoroutineScope()
    var todayKey by remember { mutableStateOf(localDateKey()) }
    val comparisonDate = remember(todayKey) { LocalDate.parse(todayKey) }
    val baselinePolicy = remember { BaselinePolicy(windowDays = 30, minimumObservations = 5) }

    var selectedTab by remember { mutableIntStateOf(0) }
    var focusDurationMinutes by rememberSaveable {
        mutableIntStateOf(FocusSessionTimer.DEFAULT_DURATION_MINUTES)
    }
    var focusRemainingMillis by rememberSaveable {
        mutableStateOf(FocusSessionTimer.DEFAULT_DURATION_MILLIS)
    }
    var focusDeadlineElapsedMillis by rememberSaveable { mutableStateOf(0L) }
    var focusIsRunning by rememberSaveable { mutableStateOf(false) }
    var activeFocusTaskId by rememberSaveable { mutableStateOf(0L) }
    var showCheckIn by remember { mutableStateOf(false) }
    var isSavingCheckIn by remember { mutableStateOf(false) }
    var checkInError by remember { mutableStateOf<String?>(null) }
    var stress by remember { mutableFloatStateOf(5f) }
    var sleepHours by remember { mutableFloatStateOf(7.5f) }
    var sleepQuality by remember { mutableIntStateOf(3) }
    var includeLateNightEstimate by remember { mutableStateOf(false) }
    var lateNightPhoneMinutes by remember { mutableFloatStateOf(0f) }
    var mainPhonePurpose by remember { mutableStateOf(PhoneUsePurpose.UNKNOWN) }
    var todayCheckIn by remember { mutableStateOf<DailyCheckIn?>(null) }
    var screenTime by remember {
        mutableStateOf(ScreenTimeSnapshot(hasUsageAccess = false))
    }
    var insights by remember { mutableStateOf(WellbeingInsights.empty()) }
    var calendarRecords by remember { mutableStateOf<List<DailyWellbeingRecord>>(emptyList()) }
    var aiAdvisor by remember { mutableStateOf(WellbeingAdvisor.evaluate(null)) }
    var usageCoverage by remember { mutableStateOf<UsageCoverageSummary?>(null) }
    var baseline by remember(comparisonDate) {
        mutableStateOf(PersonalBaselineEngine.analyze(emptyList(), BaselineObservation(comparisonDate), baselinePolicy))
    }
    var completedHabitIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var habitDefinitions by remember { mutableStateOf(HabitCatalog.all) }
    var focusTasks by remember { mutableStateOf<List<FocusTask>>(emptyList()) }
    var lateNightUsage by remember { mutableStateOf<List<LateNightAppUsage>>(emptyList()) }
    var lateNightWindowCollected by remember { mutableStateOf(false) }
    var lastBackgroundCollectionAt by remember { mutableStateOf<Long?>(null) }
    var showDeleteDataConfirmation by remember { mutableStateOf(false) }
    var showAskResilio by remember { mutableStateOf(false) }
    var openAskResilioSettings by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }

    fun refreshDashboard(saveUsageSnapshot: Boolean = true) {
        if (isRefreshing) return
        isRefreshing = true
        val refreshTime = System.currentTimeMillis()
        val refreshDateKey = localDateKey(refreshTime)
        val refreshDate = LocalDate.parse(refreshDateKey)
        todayKey = refreshDateKey
        coroutineScope.launch {
            try {
                val refreshed = withContext(Dispatchers.IO) {
                    val analyticsHistoryDays = UsageStatsRepository.MAX_HISTORICAL_LOOKBACK_DAYS
                    val collection = RefreshUseCase(
                        database = database,
                        eventSource = AndroidUsageEventSource(context.applicationContext),
                        packageName = context.packageName
                    ).refresh(mergeSnapshots = saveUsageSnapshot).collection
                    val expectedNightDateKey = LateNightUsageRepository.previousNightWindow(refreshTime).first
                    if (collection.hasUsageAccess && collection.usageStatsServiceAvailable && LocalTime.now().hour >= LateNightUsageRepository.REVIEW_HOUR) {
                        val nightRows = LateNightUsageRepository.collectPreviousNight(context.applicationContext, refreshTime)
                        if (nightRows != null) {
                            database.replaceLateNightUsage(expectedNightDateKey, nightRows)
                            database.markLateNightWindowCollected(expectedNightDateKey, refreshTime)
                        }
                    }
                    val nightReviewRows = database.getLateNightUsage(expectedNightDateKey)
                    val nightWindowCollected = database.wasLateNightWindowCollected(expectedNightDateKey)
                    val todayObservation = collection.todayObservation
                    val savedTodayUsage = if (todayObservation == null) {
                        database.getRecentWellbeingRecords(
                            refreshDateKey, 1, refreshDate.plusDays(1).toString()
                        ).firstOrNull()?.screenTimeMillis
                    } else {
                        null
                    }
                    val todayUsage = ScreenTimeSnapshot(
                        hasUsageAccess = collection.hasUsageAccess,
                        totalForegroundMillis = todayObservation?.totalForegroundMillis ?: savedTodayUsage ?: 0L,
                        appsWithUsage = todayObservation?.appsWithUsage ?: 0,
                        hasUsageData = todayObservation != null || savedTodayUsage != null
                    )
                    val historyStart = refreshDate.minusDays(analyticsHistoryDays.toLong()).toString()
                    val history = database.getRecentWellbeingRecords(
                        historyStart, analyticsHistoryDays + 1, refreshDate.plusDays(1).toString()
                    )
                    val checkIn = database.getCheckIn(refreshDateKey)
                    val baselineStart = refreshDate.minusDays(baselinePolicy.windowDays.toLong()).toString()
                    val baselineHistory = history.filter { it.dateKey >= baselineStart && it.dateKey < refreshDateKey }.map { record ->
                        BaselineObservation(
                            date = LocalDate.parse(record.dateKey),
                            screenTimeMillis = record.screenTimeMillis.takeIf { record.usageObservationStatus == UsageObservationStatus.COMPLETE },
                            sleepMinutes = record.sleepMinutes,
                            sleepQuality = record.sleepQuality,
                            stressLevel = record.stressLevel
                        )
                    }
                    val current = BaselineObservation(
                        date = refreshDate,
                        screenTimeMillis = todayUsage.totalForegroundMillis.takeIf { todayUsage.hasUsageData },
                        sleepMinutes = checkIn?.sleepMinutes,
                        sleepQuality = checkIn?.sleepQuality,
                        stressLevel = checkIn?.stressLevel
                    )
                    val coverage = UsageStatsRepository.summarizeCoverage(
                        today = refreshDate,
                        collection = collection,
                        completeObservationDateKeys = history.filter {
                            it.usageObservationStatus == UsageObservationStatus.COMPLETE
                        }.map { it.dateKey }.toSet()
                    )
                    DashboardRefreshState(
                        checkIn = checkIn,
                        usage = todayUsage,
                        insights = WellbeingAnalyzer.analyze(history, referenceDate = refreshDate),
                        calendarRecords = database.getAllWellbeingRecords(),
                        baseline = PersonalBaselineEngine.analyze(baselineHistory, current, baselinePolicy),
                        usageCoverage = coverage,
                        aiAdvisor = WellbeingAdvisor.evaluate(
                            history.firstOrNull(),
                            lateNightMinutesOverride = if (nightWindowCollected) nightReviewRows.sumOf { it.foregroundMillis }.div(60_000L).toInt() else null,
                            flaggedLateNightMinutes = if (nightWindowCollected && nightReviewRows.all { it.isReviewed }) {
                                nightReviewRows.filter { it.shouldFlag }.sumOf { it.foregroundMillis }.div(60_000L).toInt()
                            } else null
                        ),
                        completedHabitIds = database.getCompletedHabitIds(refreshDateKey),
                        lateNightUsage = nightReviewRows,
                        lateNightWindowCollected = nightWindowCollected,
                        lastBackgroundCollectionAt = database.getLastBackgroundCollectionAt()
                    )
                }
                if (todayKey != refreshDateKey) return@launch
                todayCheckIn = refreshed.checkIn
                screenTime = refreshed.usage
                insights = refreshed.insights
                calendarRecords = refreshed.calendarRecords
                baseline = refreshed.baseline
                usageCoverage = refreshed.usageCoverage
                aiAdvisor = refreshed.aiAdvisor
                completedHabitIds = refreshed.completedHabitIds
                lateNightUsage = refreshed.lateNightUsage
                lateNightWindowCollected = refreshed.lateNightWindowCollected
                lastBackgroundCollectionAt = refreshed.lastBackgroundCollectionAt
            } finally {
                isRefreshing = false
            }
        }
    }

    fun refreshHabitCompletions() {
        coroutineScope.launch {
            val savedIds = withContext(Dispatchers.IO) {
                database.getCompletedHabitIds(todayKey)
            }
            completedHabitIds = savedIds
        }
    }

    val usageAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        // The user returns here after changing Usage Access in Android Settings.
        refreshDashboard()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) Toast.makeText(context, "Enable notifications for late-night reviews and focus-session alerts.", Toast.LENGTH_LONG).show()
    }

    fun requestFocusNotificationPermission() {
        FocusSessionNotifications.createChannel(context)
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun beginFocusSession(durationMinutes: Int, taskId: Long = 0L, taskTitle: String = "Focus session") {
        val durationMillis = FocusSessionTimer.durationMillis(durationMinutes)
        focusDurationMinutes = durationMinutes.coerceIn(1, 60)
        focusRemainingMillis = durationMillis
        focusDeadlineElapsedMillis = focusNowElapsedMillis() + durationMillis
        focusIsRunning = true
        activeFocusTaskId = taskId
        selectedTab = 0
        if (taskId > 0L) {
            FocusSessionNotifications.scheduleTaskCompletion(context, taskId, taskTitle, focusDeadlineElapsedMillis)
        } else {
            FocusSessionNotifications.scheduleManualCompletion(context, focusDeadlineElapsedMillis)
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                try {
                    val csv = withContext(Dispatchers.IO) {
                        WellbeingCsvExporter.build(
                            records = database.getAllWellbeingRecords(),
                            completedHabitIdsByDate = database.getHabitCompletionsByDate(),
                            lateNightUsage = database.getAllLateNightUsage(),
                            appDailyUsage = database.getAllAppDailyUsage(),
                            hourlyUsage = database.getAllHourlyUsage()
                        )
                    }
                    withContext(Dispatchers.IO) {
                        val output = context.contentResolver.openOutputStream(uri)
                            ?: throw IllegalStateException("Unable to open the selected export location.")
                        output.bufferedWriter(Charsets.UTF_8).use { writer -> writer.write(csv) }
                    }
                    Toast.makeText(context, "Resilio data exported successfully.", Toast.LENGTH_LONG).show()
                } catch (exception: Exception) {
                    Toast.makeText(context, "Export failed. Please choose another location and try again.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        // Do not interrupt first launch with a permission dialog. Request notifications
        // contextually when the user starts or schedules a focus session.
        LateNightReviewScheduler.scheduleNext(context)
        refreshDashboard()
        val saved = withContext(Dispatchers.IO) { database.getDailyPractices() to database.getFocusTasks() }
        habitDefinitions = saved.first
        focusTasks = saved.second
    }

    LaunchedEffect(Unit) {
        while (true) {
            val (savedTasks, activeTask) = withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                val due = database.getFocusTasks().firstOrNull {
                    it.scheduledAtMillis != null && it.scheduledAtMillis <= now && it.sessionStartedAtMillis == null && !it.isCompleted
                }
                if (due != null) database.markFocusTaskStarted(due.id, due.scheduledAtMillis!!)
                database.getFocusTasks() to database.getActiveFocusTask()
            }
            if (focusTasks != savedTasks) focusTasks = savedTasks
            if (activeTask != null && activeFocusTaskId != activeTask.id && !focusIsRunning) {
                val startedAt = activeTask.sessionStartedAtMillis ?: System.currentTimeMillis()
                val deadlineWall = startedAt + FocusSessionTimer.durationMillis(activeTask.durationMinutes)
                val remaining = (deadlineWall - System.currentTimeMillis()).coerceAtLeast(0L)
                focusDurationMinutes = activeTask.durationMinutes
                focusRemainingMillis = remaining
                activeFocusTaskId = activeTask.id
                selectedTab = 0
                focusTasks = withContext(Dispatchers.IO) { database.getFocusTasks() }
                if (remaining > 0L) {
                    focusDeadlineElapsedMillis = focusNowElapsedMillis() + remaining
                    focusIsRunning = true
                    FocusSessionNotifications.scheduleTaskCompletion(
                        context, activeTask.id, activeTask.title, focusDeadlineElapsedMillis
                    )
                } else {
                    withContext(Dispatchers.IO) {
                        database.markFocusTaskSessionCompleted(activeTask.id, System.currentTimeMillis())
                        database.setHabitCompleted(todayKey, "focused_session", true)
                    }
                    completedHabitIds = withContext(Dispatchers.IO) { database.getCompletedHabitIds(localDateKey()) }
                    focusTasks = withContext(Dispatchers.IO) { database.getFocusTasks() }
                    activeFocusTaskId = 0L
                }
            }
            delay(1_000L)
        }
    }

    LaunchedEffect(focusIsRunning, focusDeadlineElapsedMillis) {
        if (focusIsRunning) {
            while (true) {
                val remaining = FocusSessionTimer.remainingMillis(
                    deadlineElapsedMillis = focusDeadlineElapsedMillis,
                    nowElapsedMillis = focusNowElapsedMillis()
                )
                focusRemainingMillis = remaining

                if (remaining == 0L) {
                    try {
                        // Persist first, then read the authoritative set back from
                        // SQLite so the Habits UI reflects the stored completion.
                        val savedIds = withContext(Dispatchers.IO) {
                            val completionDateKey = localDateKey()
                            database.setHabitCompleted(completionDateKey, "focused_session", true)
                            if (activeFocusTaskId > 0L) {
                                database.markFocusTaskSessionCompleted(activeFocusTaskId, System.currentTimeMillis())
                            }
                            database.getCompletedHabitIds(completionDateKey).also { persistedIds ->
                                check("focused_session" in persistedIds) {
                                    "Focus-session completion was not persisted to the local database."
                                }
                            }
                        }
                        completedHabitIds = savedIds
                        val completedTaskId = activeFocusTaskId
                        val completedTaskTitle = focusTasks.firstOrNull { it.id == completedTaskId }?.title ?: "Focus session"
                        FocusSessionNotifications.showCompletionNotification(context, completedTaskId, completedTaskTitle)
                        focusTasks = withContext(Dispatchers.IO) { database.getFocusTasks() }
                        activeFocusTaskId = 0L
                        Handler(Looper.getMainLooper()).post {
                            Toast.makeText(
                                context.applicationContext,
                                "Focus session complete. Your habit is saved.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    } catch (exception: Exception) {
                        Log.e("ResilioFocus", "Failed to persist automatic focus-session completion.", exception)
                        Handler(Looper.getMainLooper()).post {
                            Toast.makeText(
                                context.applicationContext,
                                "Session finished, but the habit could not be saved. Open Habits and retry.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    } finally {
                        focusIsRunning = false
                    }
                    break
                }
                delay(250L)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (selectedTab == 0 || selectedTab == 1) {
                ExtendedFloatingActionButton(
                    onClick = { showAskResilio = true },
                    icon = { ResilioMascot(Modifier.size(28.dp)) },
                    text = { Text("Ask Resilio", fontWeight = FontWeight.SemiBold) },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        },
        bottomBar = {
            val navItems = listOf(
                Triple("Home", Icons.Outlined.Home, 0),
                Triple("Insights", Icons.Outlined.QueryStats, 1),
                Triple("To-do", Icons.Outlined.CalendarMonth, 2),
                Triple("Late Night", Icons.Outlined.Bedtime, 3),
                Triple("Profile", Icons.Outlined.PersonOutline, 4)
            )
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 4.dp
            ) {
                navItems.forEach { (label, icon, index) ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = {
                            selectedTab = index
                            if (index == 2) {
                                refreshHabitCompletions()
                                coroutineScope.launch {
                                    focusTasks = withContext(Dispatchers.IO) { database.getFocusTasks() }
                                }
                            }
                        },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, maxLines = 1) },
                        alwaysShowLabel = false,
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        when (selectedTab) {
            1 -> InsightsScreen(insights, baseline, usageCoverage, aiAdvisor, calendarRecords, Modifier.padding(innerPadding))
            2 -> HabitsScreen(
                insights = insights, habits = habitDefinitions, completedHabitIds = completedHabitIds,
                focusTasks = focusTasks,
                focusRemainingMillis = focusRemainingMillis,
                focusDurationMinutes = focusDurationMinutes,
                focusIsRunning = focusIsRunning,
                onFocusDurationChange = { minutes ->
                    focusDurationMinutes = minutes
                    focusRemainingMillis = FocusSessionTimer.durationMillis(minutes)
                    focusDeadlineElapsedMillis = 0L
                },
                onFocusToggle = {
                    if (focusIsRunning) {
                        focusRemainingMillis = FocusSessionTimer.remainingMillis(focusDeadlineElapsedMillis, focusNowElapsedMillis())
                        focusIsRunning = false
                        if (activeFocusTaskId > 0L) FocusSessionNotifications.cancelTaskCompletion(context, activeFocusTaskId)
                        else FocusSessionNotifications.cancelManualCompletion(context)
                    } else {
                        val duration = if (focusRemainingMillis <= 0L) FocusSessionTimer.durationMillis(focusDurationMinutes) else focusRemainingMillis
                        val nowWall = System.currentTimeMillis()
                        val conflicts = focusTasks.any { task ->
                            val scheduled = task.scheduledAtMillis ?: task.sessionStartedAtMillis
                            scheduled != null && task.sessionCompletedAtMillis == null && scheduled < nowWall + duration &&
                                scheduled + FocusSessionTimer.durationMillis(task.durationMinutes) > nowWall
                        }
                        if (conflicts) Toast.makeText(context, "A focus task is scheduled during this timer. Finish or reschedule it first.", Toast.LENGTH_LONG).show()
                        else {
                            requestFocusNotificationPermission()
                            focusRemainingMillis = duration
                            focusDeadlineElapsedMillis = focusNowElapsedMillis() + duration
                            focusIsRunning = true
                            selectedTab = 0
                            if (activeFocusTaskId > 0L) {
                                val task = focusTasks.firstOrNull { it.id == activeFocusTaskId }
                                FocusSessionNotifications.scheduleTaskCompletion(context, activeFocusTaskId, task?.title ?: "Focus session", focusDeadlineElapsedMillis)
                            } else FocusSessionNotifications.scheduleManualCompletion(context, focusDeadlineElapsedMillis)
                        }
                    }
                },
                onFocusReset = {
                    focusIsRunning = false
                    if (activeFocusTaskId > 0L) {
                        val taskId = activeFocusTaskId
                        FocusSessionNotifications.cancelTaskCompletion(context, taskId)
                        coroutineScope.launch(Dispatchers.IO) { database.cancelFocusTaskSession(taskId) }
                    } else FocusSessionNotifications.cancelManualCompletion(context)
                    activeFocusTaskId = 0L
                    focusRemainingMillis = FocusSessionTimer.durationMillis(focusDurationMinutes)
                    focusDeadlineElapsedMillis = 0L
                },
                onHabitCheckedChange = { habitId, completed ->
                    completedHabitIds = if (completed) completedHabitIds + habitId else completedHabitIds - habitId
                    coroutineScope.launch(Dispatchers.IO) { database.setHabitCompleted(todayKey, habitId, completed) }
                },
                onDeleteHabit = { id -> coroutineScope.launch {
                    habitDefinitions = withContext(Dispatchers.IO) {
                        database.deleteDailyPractice(id); database.getDailyPractices()
                    }
                    completedHabitIds = withContext(Dispatchers.IO) { database.getCompletedHabitIds(todayKey) }
                } },
                onAddFocusTask = { title, scheduledAtMillis, durationMinutes -> coroutineScope.launch {
                    val result = withContext(Dispatchers.IO) {
                        val existing = database.getFocusTasks()
                        val newStart = scheduledAtMillis?.takeIf { it > 0L } ?: System.currentTimeMillis()
                        val newEnd = newStart + FocusSessionTimer.durationMillis(durationMinutes)
                        val conflictsWithTask = scheduledAtMillis != null && existing.any { task ->
                            val existingStart = task.scheduledAtMillis ?: task.sessionStartedAtMillis
                            val existingEnd = existingStart?.plus(FocusSessionTimer.durationMillis(task.durationMinutes))
                            task.sessionCompletedAtMillis == null && existingStart != null && existingEnd != null &&
                                newStart < existingEnd && existingStart < newEnd
                        }
                        val conflictsWithRunningTimer = scheduledAtMillis != null && focusIsRunning && newStart <
                            (System.currentTimeMillis() + focusRemainingMillis) &&
                            System.currentTimeMillis() < newEnd
                        if (conflictsWithTask || conflictsWithRunningTimer) {
                            null
                        } else {
                            val id = database.addFocusTask(title, scheduledAtMillis?.takeIf { it > 0L }, durationMinutes)
                            id to database.getFocusTasks()
                        }
                    }
                    if (result == null) {
                        Toast.makeText(context, "Another focus session overlaps that time. Choose a different start time.", Toast.LENGTH_LONG).show()
                    } else {
                        val (id, updatedTasks) = result
                        focusTasks = updatedTasks
                        when {
                            scheduledAtMillis == -1L -> {
                                requestFocusNotificationPermission()
                                focusTasks = withContext(Dispatchers.IO) {
                                    database.markFocusTaskStarted(id, System.currentTimeMillis())
                                    database.getFocusTasks()
                                }
                                beginFocusSession(durationMinutes, id, title)
                            }
                            scheduledAtMillis != null -> {
                                requestFocusNotificationPermission()
                                FocusSessionNotifications.scheduleTaskStart(context, id, title, scheduledAtMillis, durationMinutes)
                                Toast.makeText(context, "Focus task scheduled.", Toast.LENGTH_SHORT).show()
                            }
                            else -> Toast.makeText(context, "To-do saved for later.", Toast.LENGTH_SHORT).show()
                        }
                    }
                } },
                onToggleFocusTask = { id, done -> coroutineScope.launch {
                    if (done) {
                        FocusSessionNotifications.cancelTaskStart(context, id)
                        FocusSessionNotifications.cancelTaskCompletion(context, id)
                        if (activeFocusTaskId == id) {
                            focusIsRunning = false
                            activeFocusTaskId = 0L
                        }
                    }
                    focusTasks = withContext(Dispatchers.IO) { database.setFocusTaskCompleted(id, done); database.getFocusTasks() }
                } },
                onStartFocusTask = { id -> coroutineScope.launch {
                    val task = withContext(Dispatchers.IO) { database.getFocusTasks().firstOrNull { it.id == id } }
                    if (task != null && !task.isCompleted) {
                        val now = System.currentTimeMillis()
                        val end = now + FocusSessionTimer.durationMillis(task.durationMinutes)
                        val overlapsScheduled = focusTasks.any { other ->
                            val start = other.scheduledAtMillis ?: other.sessionStartedAtMillis
                            other.id != id && other.sessionCompletedAtMillis == null && start != null &&
                                now < start + FocusSessionTimer.durationMillis(other.durationMinutes) && start < end
                        }
                        when {
                            focusIsRunning -> Toast.makeText(context, "Finish or pause the current focus session first.", Toast.LENGTH_LONG).show()
                            overlapsScheduled -> Toast.makeText(context, "This overlaps another scheduled focus session. Reschedule that task first.", Toast.LENGTH_LONG).show()
                            else -> {
                                requestFocusNotificationPermission()
                                FocusSessionNotifications.cancelTaskStart(context, id)
                                withContext(Dispatchers.IO) { database.markFocusTaskStarted(id, now) }
                                focusTasks = withContext(Dispatchers.IO) { database.getFocusTasks() }
                                beginFocusSession(task.durationMinutes, id, task.title)
                            }
                        }
                    }
                } },
                onDeleteFocusTask = { id -> coroutineScope.launch {
                    FocusSessionNotifications.cancelTaskStart(context, id)
                    FocusSessionNotifications.cancelTaskCompletion(context, id)
                    if (activeFocusTaskId == id) {
                        focusIsRunning = false
                        focusRemainingMillis = FocusSessionTimer.durationMillis(focusDurationMinutes)
                        activeFocusTaskId = 0L
                    }
                    focusTasks = withContext(Dispatchers.IO) { database.deleteFocusTask(id); database.getFocusTasks() }
                } },
                modifier = Modifier.padding(innerPadding)
            )
            3 -> LateNightUsageScreen(
                rows = lateNightUsage,
                collected = lateNightWindowCollected,
                onProductivityChange = { row, productive ->
                    coroutineScope.launch {
                        val updated = row.copy(productive = productive)
                        withContext(Dispatchers.IO) { database.saveLateNightReview(updated) }
                        lateNightUsage = withContext(Dispatchers.IO) { database.getLateNightUsage(row.dateKey) }
                        refreshDashboard()
                    }
                },
                modifier = Modifier.padding(innerPadding)
            )
            4 -> ProfileScreen(
                insights = insights,
                onExportClick = { exportCsvLauncher.launch("resilio-wellbeing-export.csv") },
                onDeleteClick = { showDeleteDataConfirmation = true },
                lastBackgroundCollectionAt = lastBackgroundCollectionAt,
                onOpenAppSettings = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    context.startActivity(intent)
                },
                onAskResilioSettingsClick = {
                    openAskResilioSettings = true
                    showAskResilio = true
                },
                modifier = Modifier.padding(innerPadding)
            )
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
                    Icon(
                        Icons.Outlined.Psychology,
                        contentDescription = "Resilio brain logo",
                        tint = ResilioLavender,
                        modifier = Modifier.size(29.dp)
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

            if (focusIsRunning) {
                Spacer(Modifier.height(18.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable { selectedTab = 2 },
                    color = ResilioPanelAlt, shape = RoundedCornerShape(18.dp)
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("FOCUS SESSION IN PROGRESS", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(UsageStatsRepository.formatDuration(focusRemainingMillis), color = ResilioWhite, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        }
                        Text("Open timer →", color = ResilioLavender, fontSize = 11.sp)
                    }
                }
            }

            val pendingLateNightReviews = lateNightUsage.count { !it.isReviewed }
            if (lateNightWindowCollected && pendingLateNightReviews > 0) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable { selectedTab = 3 },
                    color = ResilioPanelAlt,
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("LATE-NIGHT REVIEW READY", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            Text("$pendingLateNightReviews app${if (pendingLateNightReviews == 1) "" else "s"} waiting for your review", color = ResilioWhite, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("Review whenever you are ready.", color = ResilioMuted, fontSize = 11.sp)
                        }
                        Text("Review →", color = ResilioLavender, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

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
                            includeLateNightEstimate = todayCheckIn?.lateNightPhoneMinutes != null
                            lateNightPhoneMinutes = (todayCheckIn?.lateNightPhoneMinutes ?: 0).toFloat()
                            mainPhonePurpose = todayCheckIn?.mainPhonePurpose ?: PhoneUsePurpose.UNKNOWN
                            showCheckIn = true
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ResilioPurple,
                            contentColor = MaterialTheme.colorScheme.onPrimary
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "TODAY'S SNAPSHOT",
                    color = ResilioMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                )
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = { refreshDashboard() },
                    enabled = !isRefreshing
                ) {
                    Text(
                        if (isRefreshing) "Refreshing…" else "Refresh",
                        color = ResilioLavender,
                        fontSize = 12.sp
                    )
                }
            }
            Spacer(Modifier.height(13.dp))
            DashboardBento(
                screenTime = if (screenTime.hasUsageAccess) {
                    UsageStatsRepository.formatDuration(screenTime.totalForegroundMillis)
                } else {
                    "Connect"
                },
                screenTimeDetail = if (screenTime.hasUsageAccess) {
                    "Foreground use recorded today"
                } else {
                    "Tap to enable Usage Access"
                },
                hasUsageAccess = screenTime.hasUsageAccess,
                appsUsed = screenTime.appsWithUsage,
                sleep = todayCheckIn?.let { formatSleepDuration(it.sleepMinutes) } ?: "—",
                sleepDetail = todayCheckIn?.let { "Quality ${it.sleepQuality}/5" } ?: "Check-in pending",
                stress = todayCheckIn?.let { "${it.stressLevel}/10" } ?: "—",
                stressDetail = if (todayCheckIn == null) "Check-in pending" else "Self-reported today",
                onUsageClick = {
                    if (screenTime.hasUsageAccess) refreshDashboard()
                    else usageAccessLauncher.launch(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                }
            )


            Spacer(Modifier.height(14.dp))
            Text(
                "Daily screen-time totals are aggregated. App names and durations collected for Late Night review are stored locally on this device; they are not uploaded.",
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
                Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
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
                    Spacer(Modifier.height(12.dp))
                    Text("Main purpose of phone use today (optional)", color = ResilioMuted, fontSize = 13.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(
                            PhoneUsePurpose.STUDY to "Study",
                            PhoneUsePurpose.MIXED to "Mixed",
                            PhoneUsePurpose.LEISURE to "Leisure"
                        ).forEach { (purpose, label) ->
                            FilterChip(
                                selected = mainPhonePurpose == purpose,
                                onClick = { mainPhonePurpose = if (mainPhonePurpose == purpose) PhoneUsePurpose.UNKNOWN else purpose },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = includeLateNightEstimate,
                            onCheckedChange = { includeLateNightEstimate = it }
                        )
                        Text("Add a manual late-night estimate (only if automatic tracking is unavailable)", color = ResilioMuted, fontSize = 11.sp)
                    }
                    if (includeLateNightEstimate) {
                        Text(
                            "${lateNightPhoneMinutes.roundToInt()} minutes (your estimate)",
                            color = ResilioLavender,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Slider(
                            value = lateNightPhoneMinutes,
                            onValueChange = { lateNightPhoneMinutes = it },
                            valueRange = 0f..180f,
                            steps = 35
                        )
                        Text("Automatic tracking uses the 10:30 PM–5:00 AM window when Usage Access is enabled. This estimate is only a fallback.", color = ResilioMuted, fontSize = 10.sp)
                    }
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
                            updatedAtMillis = System.currentTimeMillis(),
                            lateNightPhoneMinutes = if (includeLateNightEstimate) lateNightPhoneMinutes.roundToInt().coerceIn(0, 180) else null,
                            mainPhonePurpose = mainPhonePurpose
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

    if (showAskResilio) {
        AskResilioDialog(
            records = insights.records,
            openSettings = openAskResilioSettings,
            onDismiss = {
                showAskResilio = false
                openAskResilioSettings = false
            }
        )
    }

    if (showDeleteDataConfirmation) {
        AlertDialog(
            onDismissRequest = { showDeleteDataConfirmation = false },
            containerColor = ResilioPanelAlt,
            title = {
                Text("Delete all local data?", color = ResilioWhite, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "This permanently removes saved screen-time history, daily check-ins, habit completions, focus tasks and custom daily practices from this device. Built-in practices will be restored. This action cannot be undone.",
                    color = ResilioMuted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDataConfirmation = false
                        coroutineScope.launch {
                            try {
                                val tasksToCancel = withContext(Dispatchers.IO) {
                                    database.getFocusTasks()
                                }
                                tasksToCancel.forEach { task ->
                                    FocusSessionNotifications.cancelTaskStart(context, task.id)
                                    FocusSessionNotifications.cancelTaskCompletion(context, task.id)
                                }
                                FocusSessionNotifications.cancelManualCompletion(context)
                                focusIsRunning = false
                                activeFocusTaskId = 0L
                                focusDeadlineElapsedMillis = 0L
                                focusDurationMinutes = FocusSessionTimer.DEFAULT_DURATION_MINUTES
                                focusRemainingMillis = FocusSessionTimer.DEFAULT_DURATION_MILLIS
                                val restoredPractices = withContext(Dispatchers.IO) {
                                    database.deleteAllWellbeingData()
                                    database.getDailyPractices()
                                }
                                todayCheckIn = null
                                completedHabitIds = emptySet()
                                habitDefinitions = restoredPractices
                                focusTasks = emptyList()
                                refreshDashboard(saveUsageSnapshot = false)
                                Toast.makeText(context, "All local Resilio data was deleted.", Toast.LENGTH_LONG).show()
                            } catch (exception: Exception) {
                                Toast.makeText(context, "Could not delete local records. Please try again.", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                ) {
                    Text("Delete all data", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDataConfirmation = false }) {
                    Text("Cancel", color = ResilioMuted)
                }
            }
        )
    }
}
