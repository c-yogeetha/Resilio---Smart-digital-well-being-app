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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.team.wellbeing.data.FocusSessionTimer

@Composable
fun FocusSessionCard(
    remainingMillis: Long,
    isRunning: Boolean,
    onToggle: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = FocusSessionTimer.progress(remainingMillis)
    val isComplete = remainingMillis <= 0L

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
                        remainingMillis < FocusSessionTimer.DEFAULT_DURATION_MILLIS -> "PAUSED"
                        else -> "25-MIN BLOCK"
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
            Spacer(Modifier.height(10.dp))
            Text(
                when {
                    isRunning -> "Keep your attention on one task. You can pause at any time."
                    isComplete -> "Nice work. Your Focus Session habit has been marked complete for today."
                    remainingMillis < FocusSessionTimer.DEFAULT_DURATION_MILLIS -> "Your session is paused. Resume when you are ready."
                    else -> "Set one task aside and give it 25 minutes of focused attention."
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
                    modifier = Modifier.weight(1f),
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
                            remainingMillis < FocusSessionTimer.DEFAULT_DURATION_MILLIS -> "Resume"
                            else -> "Start 25 min"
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
