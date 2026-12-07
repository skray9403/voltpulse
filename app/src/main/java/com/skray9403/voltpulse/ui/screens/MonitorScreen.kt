package com.skray9403.voltpulse.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.skray9403.voltpulse.data.ActiveSessionStats
import com.skray9403.voltpulse.data.AlarmConfig
import com.skray9403.voltpulse.data.BatteryAnalyticsCalculator
import com.skray9403.voltpulse.data.BatteryHealthReport
import com.skray9403.voltpulse.data.BatterySnapshot
import com.skray9403.voltpulse.data.SleepMetrics
import com.skray9403.voltpulse.data.TelemetrySample
import com.skray9403.voltpulse.ui.ChartTimeWindow
import com.skray9403.voltpulse.ui.TelemetryChartMetric
import com.skray9403.voltpulse.ui.components.ExpressiveBatteryHeroRing
import com.skray9403.voltpulse.ui.components.ExpressiveMetricTile
import com.skray9403.voltpulse.ui.components.ExpressiveSegmentedBar
import com.skray9403.voltpulse.ui.components.ExpressiveSurfaceCard
import com.skray9403.voltpulse.ui.components.ExpressiveTelemetryChart
import com.skray9403.voltpulse.ui.components.ExpressiveTimeSplitBar

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MonitorScreen(
    snapshot: BatterySnapshot,
    samples: List<TelemetrySample>,
    activeSession: ActiveSessionStats,
    health: BatteryHealthReport,
    sleepMetrics: SleepMetrics,
    config: AlarmConfig,
    selectedMetric: TelemetryChartMetric,
    chartWindow: ChartTimeWindow,
    onSelectMetric: (TelemetryChartMetric) -> Unit,
    onSelectWindow: (ChartTimeWindow) -> Unit,
    onOpenMetricDetail: (TelemetryChartMetric) -> Unit,
    onOpenHealthTab: () -> Unit,
    onOpenChargingScreen: () -> Unit,
    onDismissTip: () -> Unit,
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

    val windowedSamples = remember(samples, chartWindow) {
        val cutoff = System.currentTimeMillis() - chartWindow.durationMs
        samples.filter { it.timestampMs >= cutoff }.ifEmpty { samples.takeLast(30) }
    }
    val chartValues = windowedSamples.map { s ->
        when (selectedMetric) {
            TelemetryChartMetric.CURRENT -> s.currentMa
            TelemetryChartMetric.POWER -> s.powerWatts
            TelemetryChartMetric.TEMP -> if (config.useFahrenheit) s.temperatureC * 9f / 5f + 32f else s.temperatureC
            TelemetryChartMetric.VOLTAGE -> s.voltageMv.toFloat()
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

                    Spacer(modifier = Modifier.height(14.dp))

                    ExpressiveBatteryHeroRing(
                        level = snapshot.level,
                        isCharging = snapshot.isCharging,
                        temperatureC = snapshot.temperatureC,
                        speedLabel = snapshot.chargingSpeedLabel
                    )

                    if (snapshot.isCharging) {
                        Spacer(modifier = Modifier.height(12.dp))
                        LinearWavyProgressIndicator(
                            progress = { (snapshot.level / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(etaLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(etaValue, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onOpenHealthTab)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (health.isHardwareReported) "Hardware SOH" else "Est. Health",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "Open Health tab",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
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

        // Live 2x2 Hardware Telemetry Grid (tap any tile to open dedicated live detail page)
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
                        onClick = { onOpenMetricDetail(TelemetryChartMetric.CURRENT) },
                        modifier = Modifier.weight(1f)
                    )
                    ExpressiveMetricTile(
                        icon = Icons.Rounded.Bolt,
                        label = "Power Flow",
                        value = "${"%.2f".format(snapshot.powerWatts)} W",
                        subtitle = "Peak ${"%.1f".format(activeSession.peakWatts)} W",
                        accent = MaterialTheme.colorScheme.tertiary,
                        onClick = { onOpenMetricDetail(TelemetryChartMetric.POWER) },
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
                        subtitle = "Peak ${BatteryAnalyticsCalculator.formatTemperature(activeSession.peakTempC, config.useFahrenheit)}",
                        accent = if (snapshot.temperatureC >= config.highTempC) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                        onClick = { onOpenMetricDetail(TelemetryChartMetric.TEMP) },
                        modifier = Modifier.weight(1f)
                    )
                    ExpressiveMetricTile(
                        icon = Icons.Rounded.Memory,
                        label = "Voltage",
                        value = "${snapshot.voltageMv} mV",
                        subtitle = if (snapshot.chargeCounterMah > 0f) "${"%.0f".format(snapshot.chargeCounterMah)} mAh left" else snapshot.technology,
                        accent = MaterialTheme.colorScheme.secondary,
                        onClick = { onOpenMetricDetail(TelemetryChartMetric.VOLTAGE) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Electric Current Live Chart with 1m / 10m / 1h / 6h & Series Selector
        item(key = "live_chart") {
            ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ExpressiveSegmentedBar(
                        options = TelemetryChartMetric.entries,
                        selected = selectedMetric,
                        labelOf = { it.label },
                        onSelect = onSelectMetric
                    )
                    ExpressiveTelemetryChart(
                        values = chartValues,
                        unit = chartUnit,
                        accentColor = when (selectedMetric) {
                            TelemetryChartMetric.CURRENT -> MaterialTheme.colorScheme.primary
                            TelemetryChartMetric.POWER -> MaterialTheme.colorScheme.tertiary
                            TelemetryChartMetric.TEMP -> MaterialTheme.colorScheme.error
                            TelemetryChartMetric.VOLTAGE -> MaterialTheme.colorScheme.secondary
                        }
                    )
                    ExpressiveSegmentedBar(
                        options = ChartTimeWindow.entries,
                        selected = chartWindow,
                        labelOf = { it.label },
                        onSelect = onSelectWindow
                    )
                }
            }
        }

        // Active Session Breakdown (Charging / Discharging + Screen On/Off + Deep Sleep Time Split)
        item(key = "session_breakdown") {
            ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (activeSession.isCharging) "Active Charging Session" else "Active Discharging Session",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = BatteryAnalyticsCalculator.formatDuration(activeSession.durationMs),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val deltaPrefix = if (activeSession.deltaPct > 0) "+" else ""
                        ExpressiveMetricTile(
                            icon = Icons.Rounded.PhoneAndroid,
                            label = if (activeSession.isCharging) "Charged" else "Used",
                            value = "$deltaPrefix${activeSession.deltaPct}%",
                            subtitle = "${"%.0f".format(activeSession.deltaMah)} mAh",
                            modifier = Modifier.weight(1f)
                        )
                        ExpressiveMetricTile(
                            icon = Icons.Rounded.NightlightRound,
                            label = if (activeSession.isCharging) "Charge Rate" else "Drain Rate",
                            value = "${"%.1f".format(activeSession.ratePctPerHr)}%/h",
                            subtitle = "~${"%.0f".format(activeSession.avgCurrentMa)} mA",
                            accent = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(
                        text = "Time Split • Screen On ${BatteryAnalyticsCalculator.formatDuration(sleepMetrics.screenOnMs)} • Held Awake ${BatteryAnalyticsCalculator.formatDuration(sleepMetrics.awakeScreenOffMs)} • Deep Sleep ${BatteryAnalyticsCalculator.formatDuration(sleepMetrics.deepSleepMs)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ExpressiveTimeSplitBar(
                        screenOnMs = sleepMetrics.screenOnMs,
                        heldAwakeMs = sleepMetrics.awakeScreenOffMs,
                        deepSleepMs = sleepMetrics.deepSleepMs
                    )
                }
            }
        }

        // Dismissible Today's Battery Care Tip Card
        item(key = "daily_tip") {
            AnimatedVisibility(
                visible = config.showDailyTips,
                enter = fadeIn(),
                exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut()
            ) {
                ExpressiveSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lightbulb,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Today's Tip • Charging Habits",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Keeping daily charges between 20% and 80% and avoiding heat above 40°C minimizes lithium-ion anode stress over hundreds of cycles.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.86f)
                            )
                        }
                        IconButton(onClick = onDismissTip) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Dismiss tip",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }
    }
}
