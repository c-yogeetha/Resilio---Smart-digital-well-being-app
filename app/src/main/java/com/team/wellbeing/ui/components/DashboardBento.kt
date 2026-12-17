package com.team.wellbeing.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun DashboardBento(
    screenTime: String,
    screenTimeDetail: String,
    hasUsageAccess: Boolean,
    appsUsed: Int,
    sleep: String,
    sleepDetail: String,
    stress: String,
    stressDetail: String,
    onUsageClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.99f else 1f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "usage-card-press"
    )

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth().graphicsLayer { scaleX = pressScale; scaleY = pressScale }
                .clickable(interactionSource = interactionSource, indication = null, onClick = onUsageClick),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF49316B))
        ) {
            Box(Modifier.fillMaxWidth().defaultMinSize(minHeight = 204.dp)) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.075f),
                        radius = size.minDimension * 0.56f,
                        center = androidx.compose.ui.geometry.Offset(size.width * 0.98f, size.height * 0.02f)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.11f),
                        radius = size.minDimension * 0.34f,
                        center = androidx.compose.ui.geometry.Offset(size.width * 0.98f, size.height * 0.02f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2.dp.toPx())
                    )
                }
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = Color.White.copy(alpha = 0.13f), shape = RoundedCornerShape(13.dp)) {
                            Icon(Icons.Outlined.Schedule, contentDescription = null, tint = Color.White, modifier = Modifier.padding(9.dp).size(19.dp))
                        }
                        Spacer(Modifier.size(10.dp))
                        Text("SCREEN TIME", color = Color.White.copy(alpha = 0.82f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        Spacer(Modifier.weight(1f))
                        Text("TODAY", color = Color.White.copy(alpha = 0.78f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    }
                    Spacer(Modifier.height(16.dp))
                    AnimatedContent(
                        targetState = screenTime,
                        transitionSpec = {
                            (fadeIn(tween(180)) + slideInVertically { it / 5 }) togetherWith
                                (fadeOut(tween(130)) + slideOutVertically { -it / 5 })
                        },
                        label = "screen-time-value"
                    ) { value ->
                        Text(value, modifier = Modifier.fillMaxWidth(), color = Color.White, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(screenTimeDetail, color = Color.White.copy(alpha = 0.76f), fontSize = 12.sp, maxLines = 2, lineHeight = 16.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).background(Color(0xFFC8F2D0), CircleShape))
                        Spacer(Modifier.size(7.dp))
                        Text(
                            if (hasUsageAccess) "$appsUsed apps included in today's total" else "Connect Usage Access to see your total",
                            color = Color.White.copy(alpha = 0.90f), fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 2, lineHeight = 13.sp
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricTile(
                title = "Sleep",
                value = sleep,
                detail = sleepDetail,
                icon = Icons.Outlined.Bedtime,
                accent = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                title = "Stress",
                value = stress,
                detail = stressDetail,
                icon = Icons.Outlined.FavoriteBorder,
                accent = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MetricTile(
    title: String,
    value: String,
    detail: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.height(124.dp),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(Modifier.fillMaxSize().padding(15.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = accent.copy(alpha = 0.14f), shape = RoundedCornerShape(10.dp)) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.padding(7.dp).size(18.dp))
                }
                Spacer(Modifier.weight(1f))
                Text(title.uppercase(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
            }
            Column {
                Text(value, color = MaterialTheme.colorScheme.onSurface, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, maxLines = 1)
            }
        }
    }
}
