package com.skray9403.voltpulse.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.skray9403.voltpulse.data.AlarmConfig
import com.skray9403.voltpulse.data.BatteryAnalyticsCalculator
import com.skray9403.voltpulse.data.BatteryHealthReport
import com.skray9403.voltpulse.data.BatterySnapshot
import com.skray9403.voltpulse.data.SleepMetrics
import com.skray9403.voltpulse.data.TelemetrySample
import com.skray9403.voltpulse.ui.TelemetryChartMetric
import com.skray9403.voltpulse.ui.components.ExpressiveBatteryHeroRing
import com.skray9403.voltpulse.ui.components.ExpressiveMetricTile
import com.skray9403.voltpulse.ui.components.ExpressiveSegmentedBar
import com.skray9403.voltpulse.ui.components.ExpressiveSurfaceCard
import com.skray9403.voltpulse.ui.components.ExpressiveTelemetryChart

@Composable
fun MonitorScreen(
    snapshot: BatterySnapshot,
    samples: List<TelemetrySample>,
    health: BatteryHealthReport,
    sleepMetrics: SleepMetrics,
    config: AlarmConfig,
    selectedMetric: TelemetryChartMetric,
    onSelectMetric: (TelemetryChartMetric) -> Unit,
    onOpenChargingScreen: () -> Unit,
    onToggleOverlay: () -> Unit,
    contentPadding: PaddingValues
) {
    val sign = if (snapshot.currentNowMa > 0) "+" else ""
    val tempDisplay = BatteryAnalyticsCalculator.formatTemperature(snapshot.temperatureC, config.useFahrenheit)
    val etaLabel = if (snapshot.isCharging) "Est. Time to Full" else "Est. Time Remaining"
    val etaValue = if (snapshot.isCharging) {
        if (sleepMetrics.estimatedTimeToFullMs > 0L) BatteryAnalyticsCalculator.formatDuration(sleepMetrics.estimatedTimeToFullMs) else "Calculating…"
    } else {
        if (sleepMetrics.estimatedTimeRemainingMs > 0L) BatteryAnalyticsCalculator.formatDuration(sleepMetrics.estimatedTimeRemainingMs) else "Calculating…"
    }

    val chartValues = samples.map { s ->
        when (selectedMetric) {
            TelemetryChartMetric.CURRENT -> s.currentMa
            TelemetryChartMetric.POWER -> s.powerWatts
            TelemetryChartMetric.TEMP -> if (config.useFahrenheit) s.temperatureC * 9f / 5f + 32f else s.temperatureC
            TelemetryChartMetric.LEVEL -> s.level.toFloat()
        }
    }
    val chartUnit = if (selectedMetric == TelemetryChartMetric.TEMP && config.useFahrenheit) "°F" else selectedMetric.unit

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Battery Gauge Card
        item(key = "hero") {
            ExpressiveSurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "VoltPulse",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${snapshot.chargerType.label} • ${snapshot.technology} • ${snapshot.systemHealthLabel}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(onClick = onOpenChargingScreen) {
                            Icon(Icons.Rounded.Bolt, contentDescription = "Charging screen")
                            Spacer(Modifier.width(4.dp))
                            Text("Ambient")
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    ExpressiveBatteryHeroRing(
                        level = snapshot.level,
                        isCharging = snapshot.isCharging,
                        temperatureC = snapshot.temperatureC,
                        speedLabel = snapshot.chargingSpeedLabel
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(etaLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(etaValue, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Est. Health", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "${"%.0f".format(health.healthPercent)}% (${health.estimatedCapacityMah} mAh)",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // Live 2x2 Hardware Telemetry Grid
        item(key = "telemetry_grid") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ExpressiveMetricTile(
                        icon = Icons.Rounded.ElectricBolt,
                        label = "Electric Current",
                        value = "${sign}${"%.0f".format(snapshot.currentNowMa)} mA",
                        subtitle = "Avg ${"%.0f".format(snapshot.currentAvgMa)} mA",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    ExpressiveMetricTile(
                        icon = Icons.Rounded.Bolt,
                        label = "Power Flow",
                        value = "${"%.2f".format(snapshot.powerWatts)} W",
                        subtitle = snapshot.chargingSpeedLabel,
                        accent = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ExpressiveMetricTile(
                        icon = Icons.Rounded.DeviceThermostat,
                        label = "Temperature",
                        value = tempDisplay,
                        subtitle = if (snapshot.temperatureC >= config.highTempC) "Elevated" else "Optimal range",
                        accent = if (snapshot.temperatureC >= config.highTempC) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    ExpressiveMetricTile(
                        icon = Icons.Rounded.Memory,
                        label = "Voltage",
                        value = "${snapshot.voltageMv} mV",
                        subtitle = if (snapshot.chargeCounterMah > 0f) "${"%.0f".format(snapshot.chargeCounterMah)} mAh left" else snapshot.technology,
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Interactive 24h Telemetry Chart with Morphing Metric Selector
        item(key = "live_chart") {
            ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp)) {
                    ExpressiveSegmentedBar(
                        options = TelemetryChartMetric.entries,
                        selected = selectedMetric,
                        labelOf = { it.label },
                        onSelect = onSelectMetric
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    ExpressiveTelemetryChart(
                        values = chartValues,
                        unit = chartUnit,
                        accentColor = when (selectedMetric) {
                            TelemetryChartMetric.CURRENT -> MaterialTheme.colorScheme.primary
                            TelemetryChartMetric.POWER -> MaterialTheme.colorScheme.tertiary
                            TelemetryChartMetric.TEMP -> MaterialTheme.colorScheme.error
                            TelemetryChartMetric.LEVEL -> MaterialTheme.colorScheme.secondary
                        }
                    )
                }
            }
        }

        // Active / Standby / Deep Sleep Snapshot
        item(key = "sleep_summary") {
            ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Session Activity & Sleep",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ExpressiveMetricTile(
                            icon = Icons.Rounded.PhoneAndroid,
                            label = "Screen On",
                            value = BatteryAnalyticsCalculator.formatDuration(sleepMetrics.screenOnMs),
                            subtitle = "${"%.1f".format(sleepMetrics.screenOnDrainPctPerHr)}%/hr",
                            modifier = Modifier.weight(1f)
                        )
                        ExpressiveMetricTile(
                            icon = Icons.Rounded.NightlightRound,
                            label = "Deep Sleep",
                            value = "${(sleepMetrics.deepSleepRatio * 100).toInt()}%",
                            subtitle = BatteryAnalyticsCalculator.formatDuration(sleepMetrics.deepSleepMs),
                            accent = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Layers, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (config.floatingOverlay) "Live Floating Overlay Active" else "Floating Live Stats Pill",
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                        FilledTonalButton(onClick = onToggleOverlay) {
                            Text(if (config.floatingOverlay) "Disable" else "Enable")
                        }
                    }
                }
            }
        }
    }
}
