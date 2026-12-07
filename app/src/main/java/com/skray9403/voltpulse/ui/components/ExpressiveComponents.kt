package com.skray9403.voltpulse.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.skray9403.voltpulse.data.AppDailyUsagePoint
import com.skray9403.voltpulse.data.ChargeSession
import com.skray9403.voltpulse.data.DailyHistoryBar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val DefaultCardShape = RoundedCornerShape(24.dp)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveSurfaceCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    onClick: (() -> Unit)? = null,
    animateSize: Boolean = false,
    content: @Composable () -> Unit
) {
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
    val sizeMod = if (animateSize) {
        Modifier.animateContentSize(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec())
    } else Modifier

    if (onClick == null) {
        Surface(
            modifier = modifier.then(sizeMod),
            shape = DefaultCardShape,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = 0.dp
        ) {
            content()
        }
        return
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.975f else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "card_press_scale"
    )
    val cornerRadius by animateDpAsState(
        targetValue = if (isPressed) 18.dp else 24.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "card_corner_morph"
    )
    val shape = if (isPressed) RoundedCornerShape(cornerRadius) else DefaultCardShape

    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .then(sizeMod),
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp
    ) {
        content()
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RollingMetricText(
    text: String,
    style: TextStyle,
    color: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    val spatial = MaterialTheme.motionScheme.fastSpatialSpec<IntOffset>()
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (slideInVertically(spatial) { it / 3 } + fadeIn(effects)) togetherWith
                (slideOutVertically(spatial) { -it / 3 } + fadeOut(effects))
        },
        modifier = modifier,
        label = "rolling_metric"
    ) { target ->
        Text(
            text = target,
            style = style.copy(fontFeatureSettings = "tnum"),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveBatteryHeroRing(
    level: Int,
    isCharging: Boolean,
    temperatureC: Float,
    speedLabel: String,
    modifier: Modifier = Modifier,
    size: Dp = 184.dp
) {
    val animatedProgress by animateFloatAsState(
        targetValue = (level / 100f).coerceIn(0f, 1f),
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "battery_sweep"
    )
    val accentColor by animateColorAsState(
        targetValue = when {
            temperatureC >= 42f -> MaterialTheme.colorScheme.error
            isCharging -> MaterialTheme.colorScheme.primary
            level <= 20 -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.tertiary
        },
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "ring_accent"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    val infiniteTransition = rememberInfiniteTransition(label = "charge_wave")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 15.dp.toPx()
            val inset = strokePx / 2f + 6.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2f, this.size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = trackColor,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                color = accentColor,
                startAngle = 135f,
                sweepAngle = 270f * animatedProgress,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            if (isCharging && animatedProgress > 0.02f) {
                val tipAngleRad = Math.toRadians((135.0 + 270.0 * animatedProgress))
                val radius = arcSize.width / 2f
                val cx = center.x + (radius * cos(tipAngleRad)).toFloat()
                val cy = center.y + (radius * sin(tipAngleRad)).toFloat()
                val pulseRadius = (5.5f + 2.2f * sin(wavePhase)).dp.toPx()
                drawCircle(
                    color = accentColor.copy(alpha = 0.28f),
                    radius = pulseRadius * 1.9f,
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = Color.White,
                    radius = 4.dp.toPx(),
                    center = Offset(cx, cy)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            RollingMetricText(
                text = "$level%",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Surface(
                shape = CircleShape,
                color = accentColor.copy(alpha = 0.16f)
            ) {
                Text(
                    text = speedLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    subtitle: String? = null,
    accent: Color = MaterialTheme.colorScheme.primary,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    ExpressiveSurfaceCard(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = onClick
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onClick != null) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Open $label details",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            RollingMetricText(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun <T> ExpressiveSegmentedBar(
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { item ->
            val isSelected = item == selected
            val bgColor by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                label = "seg_bg"
            )
            val contentColor by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                label = "seg_fg"
            )
            val corner by animateDpAsState(
                targetValue = if (isSelected) 24.dp else 10.dp,
                animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                label = "seg_corner"
            )
            val weight by animateFloatAsState(
                targetValue = if (isSelected) 1.2f else 1f,
                animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                label = "seg_weight"
            )

            Box(
                modifier = Modifier
                    .weight(weight)
                    .clip(RoundedCornerShape(corner))
                    .background(bgColor)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(item)
                    }
                    .padding(vertical = 9.dp, horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = labelOf(item),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveTelemetryChart(
    values: List<Float>,
    unit: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    var scrubbedIndex by remember(values) { mutableStateOf<Int?>(null) }
    val minVal = remember(values) { values.minOrNull() ?: 0f }
    val maxVal = remember(values) { values.maxOrNull() ?: 100f }
    val avgVal = remember(values) { if (values.isNotEmpty()) values.average().toFloat() else 0f }
    val range = (maxVal - minVal).takeIf { it > 0.01f } ?: 1f

    val activeValue = scrubbedIndex?.let { values.getOrNull(it) } ?: values.lastOrNull()
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (scrubbedIndex != null) "Selected Point" else "Live Waveform",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (activeValue != null) {
                Surface(
                    shape = CircleShape,
                    color = accentColor.copy(alpha = 0.16f)
                ) {
                    RollingMetricText(
                        text = "${"%.1f".format(activeValue)} $unit",
                        style = MaterialTheme.typography.labelLarge,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        if (values.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(138.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Collecting live telemetry samples…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return
        }

        val gridDash = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f) }
        val chartPath = remember { Path() }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .pointerInput(values) {
                    detectTapGestures { offset ->
                        val idx = ((offset.x / size.width) * values.lastIndex)
                            .roundToInt()
                            .coerceIn(0, values.lastIndex)
                        scrubbedIndex = idx
                    }
                }
                .pointerInput(values) {
                    detectHorizontalDragGestures(
                        onDragEnd = { scrubbedIndex = null },
                        onDragCancel = { scrubbedIndex = null }
                    ) { change, _ ->
                        val idx = ((change.position.x / size.width) * values.lastIndex)
                            .roundToInt()
                            .coerceIn(0, values.lastIndex)
                        scrubbedIndex = idx
                    }
                }
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            val w = size.width
            val h = size.height
            val dash = gridDash

            for (i in 0..3) {
                val y = h * (i / 3f)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dash
                )
            }

            val points = values.mapIndexed { idx, v ->
                val x = (idx.toFloat() / values.lastIndex.toFloat()) * w
                val norm = ((v - minVal) / range).coerceIn(0f, 1f)
                val y = h - (norm * h)
                Offset(x, y)
            }

            chartPath.reset()
            val path = chartPath.apply {
                moveTo(points.first().x, points.first().y)
                for (i in 1 until points.size) {
                    val prev = points[i - 1]
                    val curr = points[i]
                    val midX = (prev.x + curr.x) / 2f
                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                }
            }

            drawPath(
                path = path,
                color = accentColor,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
            )

            val focusIdx = scrubbedIndex ?: points.lastIndex
            val focusPt = points[focusIdx]
            drawLine(
                color = accentColor.copy(alpha = 0.35f),
                start = Offset(focusPt.x, 0f),
                end = Offset(focusPt.x, h),
                strokeWidth = 1.5.dp.toPx()
            )
            drawCircle(
                color = accentColor.copy(alpha = 0.25f),
                radius = 9.dp.toPx(),
                center = focusPt
            )
            drawCircle(
                color = accentColor,
                radius = 4.5.dp.toPx(),
                center = focusPt
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Battery Guru-style Average / Minimum / Maximum summary strip
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp, horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ChartStatColumn("Average", "${"%.1f".format(avgVal)} $unit")
                ChartStatColumn("Minimum", "${"%.1f".format(minVal)} $unit")
                ChartStatColumn("Maximum", "${"%.1f".format(maxVal)} $unit")
            }
        }
    }
}

@Composable
private fun ChartStatColumn(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * 10-day Charged vs. Discharged dual-bar chart matching Battery Guru's History widget.
 */
@Composable
fun ExpressiveDualBarHistoryChart(
    bars: List<DailyHistoryBar>,
    modifier: Modifier = Modifier
) {
    val chargedColor = MaterialTheme.colorScheme.primary
    val dischargedColor = MaterialTheme.colorScheme.error
    val emptyColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val maxPct = remember(bars) {
        (bars.maxOfOrNull { maxOf(it.chargedPct, it.dischargedPct) } ?: 100).coerceAtLeast(100)
    }
    val refColor = MaterialTheme.colorScheme.outlineVariant

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(chargedColor, "Charged")
            LegendDot(dischargedColor, "Discharged")
            Text(
                text = "-- 100%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(12.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
        ) {
            if (bars.isEmpty()) return@Canvas
            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            val y100 = size.height * (1f - (100f / maxPct.toFloat()).coerceIn(0f, 1f))
            drawLine(
                color = refColor,
                start = Offset(0f, y100),
                end = Offset(size.width, y100),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dash
            )

            val slotW = size.width / bars.size
            val barW = (slotW * 0.28f).coerceAtMost(12.dp.toPx())
            val gap = 3.dp.toPx()

            bars.forEachIndexed { idx, bar ->
                val centerX = slotW * idx + slotW / 2f
                val chH = ((bar.chargedPct.toFloat() / maxPct.toFloat()) * size.height).coerceAtLeast(
                    if (bar.chargedPct > 0) 6.dp.toPx() else 12.dp.toPx()
                )
                val disH = ((bar.dischargedPct.toFloat() / maxPct.toFloat()) * size.height).coerceAtLeast(
                    if (bar.dischargedPct > 0) 6.dp.toPx() else 12.dp.toPx()
                )

                drawRoundRect(
                    color = if (bar.chargedPct > 0) chargedColor else emptyColor,
                    topLeft = Offset(centerX - barW - gap / 2f, size.height - chH),
                    size = Size(barW, chH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
                drawRoundRect(
                    color = if (bar.dischargedPct > 0) dischargedColor else emptyColor,
                    topLeft = Offset(centerX + gap / 2f, size.height - disH),
                    size = Size(barW, disH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            bars.forEach { bar ->
                Text(
                    text = bar.dayLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Horizontal stacked bar for Screen On / Held Awake / Deep Sleep time split.
 */
@Composable
fun ExpressiveTimeSplitBar(
    screenOnMs: Long,
    heldAwakeMs: Long,
    deepSleepMs: Long,
    modifier: Modifier = Modifier
) {
    val total = (screenOnMs + heldAwakeMs + deepSleepMs).coerceAtLeast(1L).toFloat()
    val onFrac = (screenOnMs / total).coerceIn(0f, 1f)
    val awakeFrac = (heldAwakeMs / total).coerceIn(0f, 1f)
    val sleepFrac = (deepSleepMs / total).coerceIn(0f, 1f)

    val onColor = MaterialTheme.colorScheme.primary
    val awakeColor = MaterialTheme.colorScheme.tertiary
    val sleepColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(CircleShape)
            .background(sleepColor),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (onFrac > 0.01f) {
            Box(
                modifier = Modifier
                    .weight(onFrac)
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(onColor)
            )
        }
        if (awakeFrac > 0.01f) {
            Box(
                modifier = Modifier
                    .weight(awakeFrac)
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(awakeColor)
            )
        }
        if (sleepFrac > 0.01f) {
            Box(
                modifier = Modifier
                    .weight(sleepFrac)
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(sleepColor)
            )
        }
    }
}

/**
 * 30-day Battery Health scatter chart showing measured capacity per charging session.
 */
@Composable
fun ExpressiveHealthScatterChart(
    sessions: List<ChargeSession>,
    designCapacityMah: Int,
    onSelectSession: (ChargeSession?) -> Unit,
    modifier: Modifier = Modifier
) {
    val qualifying = remember(sessions) {
        sessions.filter { it.isCharging && it.levelDelta >= 15 && it.deltaMah > 100f }.reversed().takeLast(20)
    }
    var selectedIdx by remember(qualifying) { mutableStateOf<Int?>(null) }
    val pointColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    if (qualifying.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(110.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Complete 15%+ charging sessions to plot capacity points.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(130.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .pointerInput(qualifying) {
                detectTapGestures { offset ->
                    val idx = ((offset.x / size.width) * qualifying.lastIndex)
                        .roundToInt()
                        .coerceIn(0, qualifying.lastIndex)
                    selectedIdx = idx
                    onSelectSession(qualifying[idx])
                }
            }
            .padding(14.dp)
    ) {
        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        for (i in 0..2) {
            val y = size.height * (i / 2f)
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = dash)
        }

        val coords = qualifying.mapIndexed { idx, s ->
            val pct = ((s.deltaMah / (s.levelDelta / 100f)) / designCapacityMah.toFloat() * 100f)
                .coerceIn(50f, 105f)
            val x = if (qualifying.size == 1) size.width / 2f else (idx.toFloat() / qualifying.lastIndex) * size.width
            val y = size.height * (1f - ((pct - 50f) / 55f).coerceIn(0f, 1f))
            Offset(x, y)
        }

        if (coords.size >= 2) {
            val path = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                coords.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(path, pointColor.copy(alpha = 0.5f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }

        coords.forEachIndexed { idx, pt ->
            val isSel = idx == selectedIdx
            drawCircle(
                color = if (isSel) pointColor else pointColor.copy(alpha = 0.85f),
                radius = if (isSel) 6.5.dp.toPx() else 4.dp.toPx(),
                center = pt
            )
        }
    }
}

/**
 * 7-day per-app daily battery usage bar chart shown inside the App Battery Detail sheet.
 */
@Composable
fun ExpressiveAppHistoryChart(
    points: List<AppDailyUsagePoint>,
    modifier: Modifier = Modifier
) {
    val barColor = MaterialTheme.colorScheme.primary
    val emptyColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val maxMah = remember(points) {
        (points.maxOfOrNull { it.estimatedMah } ?: 10f).coerceAtLeast(10f)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
        ) {
            if (points.isEmpty()) return@Canvas
            val slotW = size.width / points.size
            val barW = (slotW * 0.44f).coerceAtMost(22.dp.toPx())

            points.forEachIndexed { idx, pt ->
                val cx = slotW * idx + slotW / 2f
                val h = if (pt.estimatedMah > 0.5f) {
                    ((pt.estimatedMah / maxMah) * size.height).coerceAtLeast(8.dp.toPx())
                } else {
                    6.dp.toPx()
                }
                drawRoundRect(
                    color = if (pt.estimatedMah > 0.5f) barColor else emptyColor,
                    topLeft = Offset(cx - barW / 2f, size.height - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            points.forEach { pt ->
                Text(
                    text = pt.dayLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
