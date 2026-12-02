package com.team.wellbeing.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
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
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 480f),
        label = "bento-press-scale"
    )

    Row(
        modifier = modifier.fillMaxWidth().height(222.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Box(
            Modifier
                .weight(1.14f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(26.dp))
                .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(0xFF503174),
                            Color(0xFF2C1B43),
                            Color(0xFF1A1424)
                        )
                    )
                )
                .clickable(interactionSource = interactionSource, indication = null, onClick = onUsageClick)
        ) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    color = Color(0xFFB78AFF).copy(alpha = 0.13f),
                    radius = size.minDimension * 0.47f,
                    center = Offset(size.width * 0.92f, size.height * 0.08f)
                )
                drawCircle(
                    color = Color(0xFFD5BDFF).copy(alpha = 0.16f),
                    radius = size.minDimension * 0.25f,
                    center = Offset(size.width * 0.93f, size.height * 0.09f),
                    style = Stroke(width = 1.2.dp.toPx())
                )
                drawCircle(
                    color = Color(0xFFD5BDFF).copy(alpha = 0.22f),
                    radius = size.minDimension * 0.12f,
                    center = Offset(size.width * 0.93f, size.height * 0.09f),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
            Column(Modifier.fillMaxSize().padding(17.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = Color.White.copy(alpha = 0.12f), shape = CircleShape) {
                        Text("◷", modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), color = Color(0xFFE7D8FF), fontSize = 17.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    Text("TODAY", color = Color(0xFFD8C9EC), fontSize = 9.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(19.dp))
                Text("SCREEN TIME", color = Color(0xFFE3D7F4), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                Spacer(Modifier.height(6.dp))
                AnimatedContent(
                    targetState = screenTime,
                    transitionSpec = {
                        (fadeIn(tween(220)) + slideInVertically { it / 4 }) togetherWith
                            (fadeOut(tween(150)) + slideOutVertically { -it / 4 })
                    },
                    label = "screen-time-counter"
                ) { value ->
                    Text(value, color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                }
                Spacer(Modifier.height(5.dp))
                Text(screenTimeDetail, color = Color(0xFFC6B6D8), fontSize = 10.sp, lineHeight = 14.sp)
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).background(Color(0xFFD0B8FF), CircleShape))
                    Spacer(Modifier.size(6.dp))
                    if (hasUsageAccess) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AnimatedCounter(appsUsed, color = Color(0xFFE5D9F3), fontSize = 10.sp)
                            Text(" apps recorded", color = Color(0xFFE5D9F3), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Text("Connect Usage Access", color = Color(0xFFE5D9F3), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Column(
            Modifier.weight(0.86f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            BentoMiniCard(
                title = "SLEEP",
                value = sleep,
                detail = sleepDetail,
                icon = "☾",
                modifier = Modifier.weight(1f),
                accent = Color(0xFFC4A6FF)
            )
            BentoMiniCard(
                title = "STRESS",
                value = stress,
                detail = stressDetail,
                icon = "♡",
                modifier = Modifier.weight(1f),
                accent = Color(0xFFE5B6DA)
            )
        }
    }
}

@Composable
private fun BentoMiniCard(
    title: String,
    value: String,
    detail: String,
    icon: String,
    modifier: Modifier = Modifier,
    accent: Color
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = ResilioPanel,
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp).background(ResilioPanelAlt, CircleShape), contentAlignment = Alignment.Center) {
                    Text(icon, color = accent, fontSize = 16.sp)
                }
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(5.dp).background(accent.copy(alpha = 0.8f), CircleShape))
            }
            Column {
                Text(title, color = ResilioMuted, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Spacer(Modifier.height(4.dp))
                Text(value, color = ResilioWhite, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(detail, color = ResilioMuted, fontSize = 9.sp, maxLines = 2, lineHeight = 12.sp)
            }
        }
    }
}
