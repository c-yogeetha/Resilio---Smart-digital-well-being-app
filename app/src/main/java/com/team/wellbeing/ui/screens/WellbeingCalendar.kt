package com.team.wellbeing.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.team.wellbeing.baseline.BaselineComparisonStatus
import com.team.wellbeing.baseline.BaselineMetric
import com.team.wellbeing.baseline.BaselineObservation
import com.team.wellbeing.baseline.BaselinePolicy
import com.team.wellbeing.baseline.PersonalBaselineAnalysis
import com.team.wellbeing.baseline.PersonalBaselineEngine
import com.team.wellbeing.data.DailyWellbeingRecord
import com.team.wellbeing.data.UsageObservationStatus
import com.team.wellbeing.data.UsageStatsRepository
import com.team.wellbeing.data.formatSleepDuration
import com.team.wellbeing.ui.components.ResilioLavender
import com.team.wellbeing.ui.components.ResilioMuted
import com.team.wellbeing.ui.components.ResilioPanel
import com.team.wellbeing.ui.components.ResilioPanelAlt
import com.team.wellbeing.ui.components.ResilioWhite
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun WellbeingCalendarSection(
    records: List<DailyWellbeingRecord>,
    modifier: Modifier = Modifier
) {
    val today = remember { LocalDate.now() }
    var displayedMonthKey by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    var selectedDateKey by rememberSaveable { mutableStateOf(today.toString()) }
    val month = remember(displayedMonthKey) { YearMonth.parse(displayedMonthKey) }
    val recordsByDate = remember(records) { records.associateBy { it.dateKey } }
    val selectedDate = remember(selectedDateKey) { runCatching { LocalDate.parse(selectedDateKey) }.getOrDefault(today) }
    val selectedRecord = recordsByDate[selectedDateKey]
    val policy = remember { BaselinePolicy(windowDays = 30, minimumObservations = 5) }
    val selectedBaseline = remember(records, selectedDateKey) {
        val start = selectedDate.minusDays(policy.windowDays.toLong())
        val history = records.mapNotNull { record ->
            val date = runCatching { LocalDate.parse(record.dateKey) }.getOrNull() ?: return@mapNotNull null
            if (date < start || date >= selectedDate) return@mapNotNull null
            BaselineObservation(
                date = date,
                screenTimeMillis = record.screenTimeMillis.takeIf {
                    it != null && record.usageObservationStatus == UsageObservationStatus.COMPLETE
                },
                sleepMinutes = record.sleepMinutes,
                sleepQuality = record.sleepQuality,
                stressLevel = record.stressLevel
            )
        }
        val current = BaselineObservation(
            date = selectedDate,
            screenTimeMillis = selectedRecord?.screenTimeMillis.takeIf {
                it != null && selectedRecord?.usageObservationStatus == UsageObservationStatus.COMPLETE
            },
            sleepMinutes = selectedRecord?.sleepMinutes,
            sleepQuality = selectedRecord?.sleepQuality,
            stressLevel = selectedRecord?.stressLevel
        )
        PersonalBaselineEngine.analyze(history, current, policy)
    }

    Surface(
        modifier = modifier.fillMaxWidth().testTag("wellbeing-calendar"),
        color = ResilioPanel,
        shape = RoundedCornerShape(22.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("YOUR WELLBEING CALENDAR", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
            Spacer(Modifier.height(5.dp))
            Text("Every day, in one place", color = ResilioWhite, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Choose a date to see its saved screen time, sleep, stress, daily insight and personal baseline.",
                color = ResilioMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
            Spacer(Modifier.height(14.dp))

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { displayedMonthKey = month.minusMonths(1).toString() }) {
                    Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous month", tint = ResilioLavender)
                }
                Text(
                    month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())),
                    modifier = Modifier.weight(1f),
                    color = ResilioWhite,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = { displayedMonthKey = month.plusMonths(1).toString() }) {
                    Icon(Icons.Outlined.ChevronRight, contentDescription = "Next month", tint = ResilioLavender)
                }
            }

            val weekdays = listOf("M", "T", "W", "T", "F", "S", "S")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                weekdays.forEach { day ->
                    Box(Modifier.weight(1f).height(24.dp), contentAlignment = Alignment.Center) {
                        Text(day, color = ResilioMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            val calendarCells = buildList<LocalDate?> {
                repeat(month.atDay(1).dayOfWeek.value - 1) { add(null) }
                for (day in 1..month.lengthOfMonth()) add(month.atDay(day))
            }
            calendarCells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEach { date ->
                        if (date == null) {
                            Spacer(Modifier.weight(1f).height(44.dp))
                        } else {
                            val key = date.toString()
                            val record = recordsByDate[key]
                            val isSelected = key == selectedDateKey
                            val isToday = date == today
                            Column(
                                Modifier.weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        when {
                                            isSelected -> MaterialTheme.colorScheme.primaryContainer
                                            isToday -> MaterialTheme.colorScheme.surfaceContainerHigh
                                            else -> MaterialTheme.colorScheme.surface
                                        }
                                    )
                                    .clickable {
                                        selectedDateKey = key
                                        displayedMonthKey = YearMonth.from(date).toString()
                                    }
                                    .padding(top = 5.dp, bottom = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    date.dayOfMonth.toString(),
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else ResilioWhite,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (record?.screenTimeMillis != null) CalendarDot(MaterialTheme.colorScheme.primary)
                                    if (record?.sleepMinutes != null) CalendarDot(MaterialTheme.colorScheme.secondary)
                                    if (record?.stressLevel != null) CalendarDot(MaterialTheme.colorScheme.tertiary)
                                }
                            }
                        }
                    }
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f).height(44.dp)) }
                }
                Spacer(Modifier.height(4.dp))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CalendarLegend(MaterialTheme.colorScheme.primary, "Screen time")
                CalendarLegend(MaterialTheme.colorScheme.secondary, "Sleep")
                CalendarLegend(MaterialTheme.colorScheme.tertiary, "Stress")
            }

            Spacer(Modifier.height(16.dp))
            Surface(color = ResilioPanelAlt, shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Text(
                        selectedDate.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.getDefault())),
                        color = ResilioWhite,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(10.dp))
                    if (selectedRecord == null) {
                        Text(
                            "No saved wellbeing entry for this date. Dates with recorded data appear as dots in the calendar.",
                            color = ResilioMuted,
                            fontSize = 11.sp,
                            lineHeight = 17.sp
                        )
                    } else {
                        CalendarMetricLine("Screen time", selectedRecord.screenTimeMillis?.let(UsageStatsRepository::formatDuration) ?: "Not recorded", "calendar-screen-time-value")
                        val usageProvenance = when (selectedRecord.usageObservationStatus) {
                            UsageObservationStatus.COMPLETE -> "Verified completed-day total"
                            UsageObservationStatus.PARTIAL -> "Incomplete lower bound"
                            UsageObservationStatus.LEGACY_UNVERIFIED, null -> "Historical · coverage unverified"
                        }
                        if (selectedRecord.screenTimeMillis != null) {
                            Text(usageProvenance, color = ResilioMuted, fontSize = 9.sp)
                        }
                        CalendarMetricLine("Sleep", selectedRecord.sleepMinutes?.let(::formatSleepDuration) ?: "Not recorded", "calendar-sleep-value")
                        CalendarMetricLine("Sleep quality", selectedRecord.sleepQuality?.let { "$it / 5" } ?: "Not recorded")
                        CalendarMetricLine("Stress", selectedRecord.stressLevel?.let { "$it / 10" } ?: "Not recorded", "calendar-stress-value")
                        selectedRecord.unlockCount?.let { CalendarMetricLine("Phone unlocks", it.toString()) }
                        selectedRecord.firstUseMinute?.let { CalendarMetricLine("First phone use", formatClockMinute(it)) }
                        selectedRecord.lastUseMinute?.let { CalendarMetricLine("Last phone use", formatClockMinute(it)) }
                        selectedRecord.longestSessionMillis?.let {
                            CalendarMetricLine("Longest session", UsageStatsRepository.formatDuration(it))
                        }
                        selectedRecord.lateNightPhoneMinutes?.let {
                            CalendarMetricLine("Self-estimated late-night use", "$it min")
                        }
                        val purpose = when (selectedRecord.mainPhonePurpose.name) {
                            "STUDY" -> "Study"
                            "MIXED" -> "Mixed"
                            "LEISURE" -> "Leisure"
                            else -> null
                        }
                        purpose?.let { CalendarMetricLine("Main phone-use purpose", it) }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            CalendarDailyInsight(selectedRecord, selectedBaseline)
            Spacer(Modifier.height(12.dp))
            CalendarPersonalBaseline(selectedBaseline)
        }
    }
}

@Composable
private fun CalendarDot(color: androidx.compose.ui.graphics.Color) {
    Box(Modifier.size(4.dp).background(color, CircleShape))
}

@Composable
private fun CalendarLegend(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        Text(label, color = ResilioMuted, fontSize = 8.sp)
    }
}

@Composable
private fun CalendarMetricLine(label: String, value: String, valueTestTag: String? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), color = ResilioMuted, fontSize = 11.sp)
        Text(
            value,
            modifier = if (valueTestTag == null) Modifier else Modifier.testTag(valueTestTag),
            color = ResilioWhite,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun CalendarDailyInsight(
    record: DailyWellbeingRecord?,
    analysis: PersonalBaselineAnalysis
) {
    val comparisons = analysis.comparisons.values.filter {
        it.currentValue != null && it.status != BaselineComparisonStatus.BASELINE_UNAVAILABLE
    }
    val summary = when {
        record == null -> "No daily insight is available because nothing was saved for this date."
        comparisons.isEmpty() -> "This day's saved values are shown above. A personal comparison appears as your history builds to five earlier entries for each metric."
        else -> {
            val descriptions = comparisons.mapNotNull { comparison ->
                val metric = when (comparison.metric) {
                    BaselineMetric.SCREEN_TIME -> "screen time"
                    BaselineMetric.SLEEP_DURATION -> "sleep"
                    BaselineMetric.SLEEP_QUALITY -> "sleep quality"
                    BaselineMetric.STRESS -> "stress"
                }
                val position = when (comparison.status) {
                    BaselineComparisonStatus.WITHIN_REFERENCE_RANGE -> "within your usual range"
                    BaselineComparisonStatus.HIGHER_THAN_REFERENCE_RANGE -> "above your usual range"
                    BaselineComparisonStatus.LOWER_THAN_REFERENCE_RANGE -> "below your usual range"
                    else -> null
                }
                position?.let { "$metric was $it" }
            }
            if (descriptions.isEmpty()) "Your earlier entries are not yet sufficient to compare this day with a personal range."
            else "Compared with your earlier records, ${descriptions.joinToString("; ")}. This describes a difference from your own history, not a good/bad score or a cause."
        }
    }
    Surface(color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(13.dp)) {
            Text("DAILY INSIGHT", color = ResilioLavender, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
            Spacer(Modifier.height(6.dp))
            Text(summary, color = ResilioWhite, fontSize = 11.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun CalendarPersonalBaseline(analysis: PersonalBaselineAnalysis) {
    Surface(color = ResilioPanelAlt, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(13.dp)) {
            Text("PERSONAL BASELINE · PRIOR 30 DAYS", color = ResilioLavender, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(4.dp))
            Text("Each metric is compared independently. Five earlier entries are required to establish its reference range.", color = ResilioMuted, fontSize = 9.sp, lineHeight = 14.sp)
            Spacer(Modifier.height(8.dp))
            BaselineMetric.entries.forEach { metric ->
                val baseline = analysis.baseline.metrics.getValue(metric)
                val comparison = analysis.comparisons.getValue(metric)
                val label = when (metric) {
                    BaselineMetric.SCREEN_TIME -> "Screen time"
                    BaselineMetric.SLEEP_DURATION -> "Sleep"
                    BaselineMetric.SLEEP_QUALITY -> "Sleep quality"
                    BaselineMetric.STRESS -> "Stress"
                }
                val currentLabel = comparison.currentValue?.let { formatCalendarMetric(metric, it) } ?: "Not recorded"
                val baselineLabel = baseline.referenceRange?.let { range ->
                    "Usual range ${formatCalendarMetric(metric, range.lowerInclusive)}–${formatCalendarMetric(metric, range.upperInclusive)}"
                } ?: "Building · ${baseline.observationCount}/${analysis.baseline.policy.minimumObservations} prior entries"
                val statusLabel = when (comparison.status) {
                    BaselineComparisonStatus.WITHIN_REFERENCE_RANGE -> "Within usual range"
                    BaselineComparisonStatus.HIGHER_THAN_REFERENCE_RANGE -> "Above usual range"
                    BaselineComparisonStatus.LOWER_THAN_REFERENCE_RANGE -> "Below usual range"
                    BaselineComparisonStatus.BASELINE_UNAVAILABLE -> "Not enough history"
                    BaselineComparisonStatus.CURRENT_VALUE_UNAVAILABLE -> "No value on this date"
                }
                Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, modifier = Modifier.weight(1f), color = ResilioWhite, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        Text(currentLabel, color = ResilioWhite, fontSize = 10.sp)
                    }
                    Text(baselineLabel, color = ResilioMuted, fontSize = 9.sp)
                    Text(statusLabel, color = ResilioLavender, fontSize = 9.sp)
                }
            }
        }
    }
}

private fun formatCalendarMetric(metric: BaselineMetric, value: Double): String = when (metric) {
    BaselineMetric.SCREEN_TIME -> UsageStatsRepository.formatDuration(value.toLong().coerceAtLeast(0L))
    BaselineMetric.SLEEP_DURATION -> formatSleepDuration(value.toInt().coerceAtLeast(0))
    BaselineMetric.SLEEP_QUALITY -> "%.1f/5".format(Locale.getDefault(), value)
    BaselineMetric.STRESS -> "%.1f/10".format(Locale.getDefault(), value)
}

private fun formatClockMinute(value: Int): String {
    val safeMinute = value.coerceIn(0, 1439)
    return "%02d:%02d".format(Locale.getDefault(), safeMinute / 60, safeMinute % 60)
}
