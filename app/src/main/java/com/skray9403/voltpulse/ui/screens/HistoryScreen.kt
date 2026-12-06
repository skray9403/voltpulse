package com.skray9403.voltpulse.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.skray9403.voltpulse.data.AlarmConfig
import com.skray9403.voltpulse.data.BatteryAnalyticsCalculator
import com.skray9403.voltpulse.data.ChargeSession
import com.skray9403.voltpulse.data.DailyHistoryBar
import com.skray9403.voltpulse.ui.HistoryFilter
import com.skray9403.voltpulse.ui.components.ExpressiveDualBarHistoryChart
import com.skray9403.voltpulse.ui.components.ExpressiveSegmentedBar
import com.skray9403.voltpulse.ui.components.ExpressiveSurfaceCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HistoryScreen(
    sessions: List<ChargeSession>,
    dailyBars: List<DailyHistoryBar>,
    filter: HistoryFilter,
    config: AlarmConfig,
    onSelectFilter: (HistoryFilter) -> Unit,
    onExportPdf: () -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    contentPadding: PaddingValues
) {
    val filtered = remember(sessions, filter) {
        when (filter) {
            HistoryFilter.ALL -> sessions
            HistoryFilter.CHARGING -> sessions.filter { it.isCharging }
            HistoryFilter.DISCHARGING -> sessions.filter { !it.isCharging }
        }
    }
    val totalCharged10d = remember(dailyBars) { dailyBars.sumOf { it.chargedPct } }
    val totalDischarged10d = remember(dailyBars) { dailyBars.sumOf { it.dischargedPct } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "history_header") {
            Text(
                text = "Statistics & History",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        // 10-Day Dual-Bar History Chart Card (matching Battery Guru)
        item(key = "ten_day_chart") {
            ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("History", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Last 10 days",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ExpressiveDualBarHistoryChart(bars = dailyBars)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Charged", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("$totalCharged10d%", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Discharged", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("$totalDischarged10d%", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.error)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Sessions", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${sessions.size}", style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                }
            }
        }

        // Export Actions Card
        item(key = "export_actions") {
            ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Export Diagnostics & Backup", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(onClick = onExportPdf, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("PDF")
                        }
                        FilledTonalButton(onClick = onExportCsv, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.FileDownload, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("CSV")
                        }
                        FilledTonalButton(onClick = onExportJson, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.SaveAlt, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Backup")
                        }
                    }
                }
            }
        }

        item(key = "filter_bar") {
            ExpressiveSegmentedBar(
                options = HistoryFilter.entries,
                selected = filter,
                labelOf = { it.label },
                onSelect = onSelectFilter
            )
        }

        if (filtered.isEmpty()) {
            item(key = "empty_sessions") {
                ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("No Recorded Sessions Yet", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "VoltPulse logs every charge and discharge session (2+ minutes or 2%+ span) with hardware mAh, peak power, peak temp, and a 0–100 charge score.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { "${it.id}_${it.endTimeMs}" }) { session ->
                ExpandableSessionCard(session = session, useFahrenheit = config.useFahrenheit)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpandableSessionCard(
    session: ChargeSession,
    useFahrenheit: Boolean
) {
    var expanded by remember(session.id) { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "chevron_rot"
    )
    val dateFormat = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    ExpressiveSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = { expanded = !expanded }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (session.isCharging) Icons.Rounded.Bolt else Icons.Rounded.TrendingDown,
                        contentDescription = null,
                        tint = if (session.isCharging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                    )
                    Column {
                        Text(
                            text = "${session.startLevel}% → ${session.endLevel}% (${if (session.isCharging) session.chargerType.label else "Discharge"})",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${dateFormat.format(Date(session.endTimeMs))} • ${BatteryAnalyticsCalculator.formatDuration(session.durationMs)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (session.isCharging) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "${session.chargeScore}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = "Expand details",
                        modifier = Modifier.graphicsLayer { rotationZ = chevronRotation }
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                    fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
                exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                    fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())
            ) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DetailRow("Transferred Energy", "${"%.0f".format(session.deltaMah)} mAh")
                    DetailRow("Avg / Peak Current", "${"%.0f".format(session.avgCurrentMa)} / ${"%.0f".format(session.peakCurrentMa)} mA")
                    DetailRow("Peak Power", "${"%.1f".format(session.peakWatts)} W")
                    DetailRow(
                        "Temperature Range",
                        "${BatteryAnalyticsCalculator.formatTemperature(session.minTempC, useFahrenheit)} – ${BatteryAnalyticsCalculator.formatTemperature(session.peakTempC, useFahrenheit)}"
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge)
    }
}
