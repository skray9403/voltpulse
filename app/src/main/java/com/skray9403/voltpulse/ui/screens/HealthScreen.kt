package com.skray9403.voltpulse.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.skray9403.voltpulse.data.AlarmConfig
import com.skray9403.voltpulse.data.BatteryAnalyticsCalculator
import com.skray9403.voltpulse.data.BatteryHealthReport
import com.skray9403.voltpulse.data.BatterySnapshot
import com.skray9403.voltpulse.ui.components.ExpressiveMetricTile
import com.skray9403.voltpulse.ui.components.ExpressiveSurfaceCard
import com.skray9403.voltpulse.ui.components.RollingMetricText

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HealthScreen(
    health: BatteryHealthReport,
    snapshot: BatterySnapshot,
    config: AlarmConfig,
    onToggleDualCell: (Boolean) -> Unit,
    contentPadding: PaddingValues
) {
    val animatedHealthFraction by animateFloatAsState(
        targetValue = (health.healthPercent / 100f).coerceIn(0f, 1f),
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "health_bar"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "health_header") {
            Text(
                text = "Battery Health",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        item(key = "health_hero") {
            ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Estimated Capacity",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            RollingMetricText(
                                text = "${"%.1f".format(health.healthPercent)}%",
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = health.confidence.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    LinearProgressIndicator(
                        progress = { animatedHealthFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Estimated: ${health.estimatedCapacityMah} mAh",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Design: ${health.designCapacityMah} mAh",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "health_metrics") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExpressiveMetricTile(
                    icon = Icons.Rounded.Loop,
                    label = "Cycle Count",
                    value = "${"%.1f".format(health.cycleCount)}",
                    subtitle = if (snapshot.systemCycleCount != null) "Android OS counter" else "Session tracked",
                    modifier = Modifier.weight(1f)
                )
                ExpressiveMetricTile(
                    icon = Icons.Rounded.Favorite,
                    label = "Wear / Cycle",
                    value = "${"%.3f".format(health.wearPerCyclePct)}%",
                    subtitle = "${health.sessionsAnalyzed} charges analyzed",
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Last Unplug Summary Card
        item(key = "last_unplug") {
            val last = health.lastUnplugSummary
            ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Last Unplug Charge Summary",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (last == null) {
                        Text(
                            text = "Complete a charging session (15%+ span) to calculate your unplug summary, peak temperature, and 0–100 charge score.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${last.startLevel}% → ${last.endLevel}% (${last.chargerType.label})",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Score ${last.chargeScore}/100",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = "Added ${"%.0f".format(last.deltaMah)} mAh • Peak ${"%.1f".format(last.peakWatts)} W • Peak ${BatteryAnalyticsCalculator.formatTemperature(last.peakTempC, config.useFahrenheit)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Calibration & Dual-Cell Config
        item(key = "calibration") {
            ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Dual-Cell Battery Mode",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Enable on phones with dual series cells (e.g. OnePlus/OPPO/Realme) if current reads half.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = config.dualCellBattery,
                            onCheckedChange = onToggleDualCell
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ExpressiveMetricTile(
                            icon = Icons.Rounded.CheckCircle,
                            label = "System Health",
                            value = snapshot.systemHealthLabel,
                            subtitle = snapshot.technology,
                            modifier = Modifier.weight(1f)
                        )
                        ExpressiveMetricTile(
                            icon = Icons.Rounded.BatteryChargingFull,
                            label = "Charge Counter",
                            value = if (snapshot.chargeCounterMah > 0f) "${"%.0f".format(snapshot.chargeCounterMah)} mAh" else "N/A",
                            subtitle = "Hardware fuel gauge",
                            accent = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
