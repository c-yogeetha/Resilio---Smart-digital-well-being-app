package com.team.wellbeing.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

data class ParticleBarDatum(
    val label: String,
    val value: Long
)

/** A Compose-native dot/particle bar chart inspired by ReactBits' Particle Chart. */
@Composable
fun ParticleBarChart(
    data: List<ParticleBarDatum>,
    modifier: Modifier = Modifier,
    barColor: Color = ResilioPurple
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(data) {
        progress.snapTo(0f)
        progress.animateTo(
            1f,
            spring(dampingRatio = 0.78f, stiffness = 190f)
        )
    }

    if (data.isEmpty()) {
        Box(modifier.fillMaxWidth().height(126.dp), contentAlignment = Alignment.Center) {
            Text("No screen-time history for this range yet.", color = ResilioMuted, fontSize = 11.sp)
        }
        return
    }

    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(128.dp)) {
            val maximum = data.maxOfOrNull { it.value }?.coerceAtLeast(1L) ?: 1L
            val slotWidth = size.width / data.size
            val dotStep = 7.dp.toPx().coerceAtMost(slotWidth * 0.42f)
            val radius = (dotStep * 0.31f).coerceAtLeast(1.35.dp.toPx())
            val rows = 14
            val baseY = size.height - 6.dp.toPx()

            data.forEachIndexed { index, datum ->
                val centerX = slotWidth * (index + 0.5f)
                val filledRows = ceil(
                    (datum.value.toDouble() / maximum.toDouble()) * rows * progress.value
                ).toInt().coerceIn(0, rows)

                for (row in 0 until rows) {
                    val y = baseY - row * dotStep
                    drawCircle(
                        color = ResilioPanelAlt,
                        radius = radius,
                        center = Offset(centerX, y)
                    )
                    if (row < filledRows) {
                        val intensity = if (row % 4 == 0) 1f else 0.76f
                        drawCircle(
                            color = (if (row % 4 == 0) ResilioLavender else barColor).copy(alpha = intensity),
                            radius = radius,
                            center = Offset(centerX, y)
                        )
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            data.forEach { datum ->
                val minutes = datum.value.coerceAtLeast(0L) / 60_000L
                val valueLabel = if (minutes >= 60L) "${minutes / 60}h${minutes % 60}m" else "${minutes}m"
                Text(
                    valueLabel,
                    modifier = Modifier.weight(1f),
                    color = ResilioLavender,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            data.forEach { datum ->
                Text(
                    datum.label,
                    modifier = Modifier.weight(1f),
                    color = ResilioMuted,
                    fontSize = 9.sp,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

/** Spring-weighted segmented selector inspired by ReactBits' Rubber Segment. */
@Composable
fun RubberSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelectionChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (options.isEmpty()) return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(ResilioPanel)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val weight by animateFloatAsState(
                targetValue = if (selected) 1.16f else 0.92f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 340f),
                label = "rubber-segment-weight"
            )
            val fill by animateColorAsState(
                targetValue = if (selected) Color(0xFF56367D) else Color.Transparent,
                animationSpec = tween(180),
                label = "rubber-segment-fill"
            )
            val ink by animateColorAsState(
                targetValue = if (selected) ResilioWhite else ResilioMuted,
                animationSpec = tween(180),
                label = "rubber-segment-ink"
            )

            Surface(
                onClick = { onSelectionChange(index) },
                modifier = Modifier.weight(weight).height(42.dp),
                shape = CircleShape,
                color = fill,
                contentColor = ink,
                interactionSource = remember { MutableInteractionSource() }
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(label, color = ink, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}

/** Small animated check control with a spring scale and a struck-through completed label. */
@Composable
fun SpringCheckRow(
    title: String,
    supportingText: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val scale by animateFloatAsState(
        targetValue = if (checked) 1f else 0.92f,
        animationSpec = spring(dampingRatio = 0.48f, stiffness = 520f),
        label = "spring-check-scale"
    )
    val titleColor by animateColorAsState(
        targetValue = if (checked) ResilioMuted else ResilioWhite,
        animationSpec = tween(180),
        label = "spring-check-title"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Checkbox) { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(26.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(RoundedCornerShape(8.dp))
                .background(if (checked) ResilioPurple else ResilioPanelAlt),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(Icons.Rounded.Check, contentDescription = "Completed", tint = ResilioBlack, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = titleColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None
            )
            Spacer(Modifier.height(3.dp))
            Text(supportingText, color = ResilioMuted, fontSize = 10.sp, maxLines = 2)
        }
    }
}

/** Swipe-to-reveal action row; the explicit delete action remains visible and accessible. */
@Composable
fun SwipeRevealRow(
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val revealWidth = with(density) { 92.dp.toPx() }
    val offset = remember { Animatable(0f) }

    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))) {
        Row(
            Modifier.matchParentSize().background(Color(0xFF3A1B32)),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                Modifier.width(92.dp).fillMaxHeight().clickable {
                    onDelete()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color(0xFFFFC1D2), modifier = Modifier.size(20.dp))
                Text("Delete", color = Color(0xFFFFC1D2), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .pointerInput(revealWidth) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                offset.snapTo((offset.value + dragAmount).coerceIn(-revealWidth, 0f))
                            }
                        },
                        onDragEnd = {
                            scope.launch {
                                offset.animateTo(
                                    targetValue = if (offset.value < -revealWidth * 0.42f) -revealWidth else 0f,
                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f)
                                )
                            }
                        },
                        onDragCancel = {
                            scope.launch { offset.animateTo(0f, spring()) }
                        }
                    )
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (offset.value < 0f) {
                        scope.launch { offset.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 420f)) }
                    }
                }
        ) {
            content()
        }
    }
}

/** A schedule badge that gently dodges a touch while its task is not yet ready to start. */
@Composable
fun DodgeScheduleBadge(
    label: String,
    isScheduledForLater: Boolean,
    modifier: Modifier = Modifier
) {
    val nudge = remember { Animatable(0f) }

    Box(
        modifier.pointerInput(isScheduledForLater) {
            detectTapGestures(
                onPress = {
                    if (isScheduledForLater) {
                        nudge.animateTo(8f, spring(dampingRatio = 0.45f, stiffness = 500f))
                        nudge.animateTo(-5f, spring(dampingRatio = 0.52f, stiffness = 500f))
                        nudge.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 420f))
                    }
                    tryAwaitRelease()
                }
            )
        }
    ) {
        Surface(
            modifier = Modifier.offset(x = nudge.value.dp),
            color = if (isScheduledForLater) Color(0xFF342543) else ResilioPanel,
            shape = CircleShape
        ) {
            Text(
                label,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                color = if (isScheduledForLater) ResilioLavender else ResilioMuted,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

/** Undo affordance with a shrinking fuse; it disappears automatically after five seconds. */
@Composable
fun FuseUndoBar(
    key: String,
    message: String,
    onUndo: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fuse = remember(key) { Animatable(1f) }

    LaunchedEffect(key) {
        fuse.animateTo(0f, animationSpec = tween(durationMillis = 5_000))
        onFinished()
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color(0xFF282039),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(message, modifier = Modifier.weight(1f), color = ResilioWhite, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                TextButton(onClick = onUndo) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, tint = ResilioLavender, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("UNDO", color = ResilioLavender, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            Box(Modifier.fillMaxWidth().height(3.dp).background(ResilioPanel, CircleShape)) {
                Box(
                    Modifier.fillMaxWidth(fuse.value.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(ResilioPurple, CircleShape)
                )
            }
        }
    }
}

@Composable
fun AnimatedCounter(
    value: Int,
    modifier: Modifier = Modifier,
    color: Color = ResilioWhite,
    fontSize: androidx.compose.ui.unit.TextUnit = 20.sp
) {
    val count by androidx.compose.animation.core.animateIntAsState(
        targetValue = value,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 180f),
        label = "resilio-counter"
    )
    AnimatedContent(
        targetState = count,
        modifier = modifier,
        transitionSpec = {
            (fadeIn(tween(180)) + slideInVertically { it / 3 }) togetherWith
                (fadeOut(tween(130)) + slideOutVertically { -it / 3 })
        },
        label = "resilio-rolling-counter"
    ) { animatedValue ->
        Text(animatedValue.toString(), color = color, fontSize = fontSize, fontWeight = FontWeight.Bold)
    }
}
