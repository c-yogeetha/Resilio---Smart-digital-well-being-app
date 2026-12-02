package com.team.wellbeing.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

data class ScreenTimeBarDatum(
    val label: String,
    val value: Long
)

/** A readable, touch-selectable time-series chart built with native Compose layout and Canvas gridlines. */
@Composable
fun ScreenTimeBarChart(
    data: List<ScreenTimeBarDatum>,
    modifier: Modifier = Modifier,
    barColor: Color? = null
) {
    if (data.isEmpty()) {
        Box(modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
            Text("No screen-time history for this range yet.", color = ResilioMuted, fontSize = 12.sp)
        }
        return
    }

    var selectedIndex by remember(data) { mutableIntStateOf(data.lastIndex) }
    val maximum = data.maxOfOrNull { it.value }?.coerceAtLeast(1L) ?: 1L
    val chartBarColor = barColor ?: MaterialTheme.colorScheme.primary
    val gridColor = ResilioMuted.copy(alpha = 0.20f)
    val selected = data[selectedIndex.coerceIn(data.indices)]
    val selectedMinutes = selected.value.coerceAtLeast(0L) / 60_000L
    val selectedValue = if (selectedMinutes >= 60L) {
        "${selectedMinutes / 60}h ${selectedMinutes % 60}m"
    } else "${selectedMinutes}m"
    val maxMinutes = maximum / 60_000L
    val axisMaximumMinutes = if (maxMinutes >= 60L) ((maxMinutes + 59L) / 60L) * 60L else maxMinutes.coerceAtLeast(1L)
    val middleMinutes = axisMaximumMinutes / 2L
    val axisMaximumMillis = axisMaximumMinutes * 60_000L
    fun durationLabel(minutes: Long) = if (minutes >= 60L) "${minutes / 60}h" else "${minutes}m"

    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${selected.label} · selected", color = ResilioMuted, fontSize = 10.sp)
                Text(selectedValue, color = MaterialTheme.colorScheme.onSurface, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp)) {
                Text(
                    "${selectedIndex + 1} of ${data.size}",
                    Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(
                Modifier.width(38.dp).height(168.dp).padding(bottom = 20.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(durationLabel(axisMaximumMinutes), color = ResilioMuted, fontSize = 9.sp)
                Text(durationLabel(middleMinutes), color = ResilioMuted, fontSize = 9.sp)
                Text("0", color = ResilioMuted, fontSize = 9.sp)
            }
            Spacer(Modifier.width(8.dp))
            BoxWithConstraints(Modifier.weight(1f).height(168.dp)) {
                val plotHeight = maxHeight - 22.dp
                Canvas(Modifier.fillMaxSize()) {
                    val top = 5.dp.toPx()
                    val bottom = size.height - 22.dp.toPx()
                    listOf(top, (top + bottom) / 2f, bottom).forEach { y ->
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                }
                Row(
                    Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    data.forEachIndexed { index, datum ->
                        val fraction = (datum.value.toFloat() / axisMaximumMillis.toFloat()).coerceIn(0f, 1f)
                        val targetHeight = (plotHeight - 23.dp) * fraction
                        val animatedHeight by animateDpAsState(
                            targetValue = targetHeight.coerceAtLeast(5.dp),
                            animationSpec = spring(dampingRatio = 0.82f, stiffness = 250f),
                            label = "usage-bar-height-$index"
                        )
                        val isSelected = index == selectedIndex
                        Column(
                            Modifier.weight(1f).fillMaxHeight()
                                .clip(RoundedCornerShape(9.dp))
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Select ${datum.label}, ${durationLabel(datum.value / 60_000L)}"
                                ) { selectedIndex = index }
                                .semantics {
                                    contentDescription = "${datum.label}: ${durationLabel(datum.value / 60_000L)}"
                                }
                                .padding(horizontal = 1.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom
                        ) {
                            Text(
                                durationLabel(datum.value.coerceAtLeast(0L) / 60_000L),
                                color = if (isSelected) MaterialTheme.colorScheme.primary else ResilioMuted,
                                fontSize = 8.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                            Spacer(Modifier.weight(1f))
                            Box(
                                Modifier.fillMaxWidth(0.62f).height(animatedHeight)
                                    .clip(RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            if (isSelected) listOf(
                                                MaterialTheme.colorScheme.primary,
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.62f)
                                            ) else listOf(
                                                chartBarColor.copy(alpha = 0.72f),
                                                chartBarColor.copy(alpha = 0.36f)
                                            )
                                        )
                                    )
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                datum.label,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else ResilioMuted,
                                fontSize = 9.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Material 3 filter-chip range selector, sized evenly for compact phone screens. */
@Composable
fun AnalyticsRangeSelector(
    options: List<String>,
    selectedIndex: Int,
    onSelectionChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (options.isEmpty()) return
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { index, label ->
            androidx.compose.material3.FilterChip(
                selected = selectedIndex == index,
                onClick = { onSelectionChange(index) },
                label = { Text(label, maxLines = 1) },
                modifier = Modifier.weight(1f)
            )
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
        androidx.compose.material3.Checkbox(
            checked = checked,
            onCheckedChange = null,
            colors = androidx.compose.material3.CheckboxDefaults.colors(
                checkedColor = MaterialTheme.colorScheme.primary,
                uncheckedColor = MaterialTheme.colorScheme.outline,
                checkmarkColor = MaterialTheme.colorScheme.onPrimary
            )
        )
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

/** Native Material 3 swipe-to-dismiss with a clear destructive action background. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SwipeRevealRow(
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val dismissState = androidx.compose.material3.rememberSwipeToDismissBoxState()
    androidx.compose.material3.SwipeToDismissBox(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)),
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Row(
                Modifier.fillMaxSize()
                    .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(18.dp))
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = "Delete item",
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(Modifier.width(8.dp))
                Text("Delete", color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
        },
        onDismiss = { direction ->
            if (direction == androidx.compose.material3.SwipeToDismissBoxValue.EndToStart) onDelete()
        }
    ) {
        content()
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
            color = if (isScheduledForLater) MaterialTheme.colorScheme.tertiaryContainer else ResilioPanel,
            shape = CircleShape
        ) {
            Text(
                label,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                color = if (isScheduledForLater) MaterialTheme.colorScheme.onTertiaryContainer else ResilioMuted,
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
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
