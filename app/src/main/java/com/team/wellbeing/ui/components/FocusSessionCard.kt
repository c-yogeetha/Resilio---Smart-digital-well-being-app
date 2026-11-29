package com.team.wellbeing.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.team.wellbeing.data.FocusSessionTimer
import kotlin.math.roundToInt

@Composable
fun FocusSessionCard(
    remainingMillis: Long,
    durationMinutes: Int,
    isRunning: Boolean,
    onDurationChange: (Int) -> Unit,
    onToggle: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalDurationMillis = FocusSessionTimer.durationMillis(durationMinutes)
    val progress = FocusSessionTimer.progress(remainingMillis, totalDurationMillis)
    val isComplete = remainingMillis <= 0L
    val isPaused = remainingMillis < totalDurationMillis && !isComplete

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = ResilioPanelAlt,
        shape = RoundedCornerShape(22.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "FOCUS SESSION",
                    color = ResilioLavender,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.3.sp
                )
                Spacer(Modifier.weight(1f))
                Text(
                    when {
                        isRunning -> "IN PROGRESS"
                        isComplete -> "COMPLETED"
                        isPaused -> "PAUSED"
                        else -> "$durationMinutes-MIN BLOCK"
                    },
                    color = ResilioMuted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                FocusSessionTimer.formatCountdown(remainingMillis),
                color = ResilioWhite,
                fontFamily = FontFamily.Monospace,
                fontSize = 38.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.fillMaxWidth()
                    .height(7.dp)
                    .background(ResilioPanel, CircleShape)
            ) {
                Box(
                    Modifier.fillMaxWidth(progress)
                        .fillMaxHeight()
                        .background(ResilioPurple, CircleShape)
                )
            }

            if (!isRunning) {
                Spacer(Modifier.height(14.dp))
                Text(
                    "SESSION LENGTH · $durationMinutes MIN",
                    color = ResilioLavender,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(3, 5, 10, 25).forEach { minutes ->
                        FilterChip(
                            selected = durationMinutes == minutes,
                            onClick = { onDurationChange(minutes) },
                            label = { Text("$minutes min", fontSize = 10.sp) }
                        )
                    }
                }
                Slider(
                    modifier = Modifier.testTag("focus-duration-slider"),
                    value = durationMinutes.toFloat(),
                    onValueChange = { onDurationChange(it.roundToInt()) },
                    valueRange = FocusSessionTimer.MIN_DURATION_MINUTES.toFloat()..
                        FocusSessionTimer.MAX_DURATION_MINUTES.toFloat(),
                    steps = FocusSessionTimer.MAX_DURATION_MINUTES -
                        FocusSessionTimer.MIN_DURATION_MINUTES - 1
                )
                Text(
                    "Choose a preset or adjust from 1 to 60 minutes. You can change the length while paused.",
                    color = ResilioMuted,
                    fontSize = 10.sp,
                    lineHeight = 15.sp
                )
            } else {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Your focus block is running. Pause it to change its duration.",
                    color = ResilioMuted,
                    fontSize = 10.sp
                )
            }

            Spacer(Modifier.height(14.dp))
            Text(
                when {
                    isRunning -> "Keep your attention on one task. You can pause at any time."
                    isComplete -> "Nice work. Your Focus Session habit has been marked complete for today."
                    isPaused -> "Your session is paused. Resume when you are ready."
                    else -> "Choose one task and give it a focused block of time."
                },
                color = ResilioMuted,
                fontSize = 11.sp,
                lineHeight = 17.sp
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onToggle,
                    modifier = Modifier.weight(1f).testTag("focus-session-toggle"),
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ResilioPurple,
                        contentColor = ResilioBlack
                    )
                ) {
                    Text(
                        when {
                            isRunning -> "Pause"
                            isComplete -> "Start again"
                            isPaused -> "Resume"
                            else -> "Start $durationMinutes min"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = onReset,
                    shape = RoundedCornerShape(13.dp)
                ) {
                    Text("Reset", color = ResilioLavender)
                }
            }
        }
    }
}
