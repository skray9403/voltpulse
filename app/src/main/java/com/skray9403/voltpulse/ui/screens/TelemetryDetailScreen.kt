package com.skray9403.voltpulse.ui.screens

import androidx.activity.compose.PredictiveBackHandler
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.skray9403.voltpulse.data.AlarmConfig
import com.skray9403.voltpulse.data.BatteryAnalyticsCalculator
import com.skray9403.voltpulse.data.BatterySnapshot
import com.skray9403.voltpulse.data.TelemetrySample
import com.skray9403.voltpulse.ui.ChartTimeWindow
import com.skray9403.voltpulse.ui.TelemetryChartMetric
import com.skray9403.voltpulse.ui.components.ExpressiveSegmentedBar
import com.skray9403.voltpulse.ui.components.ExpressiveSurfaceCard
import com.skray9403.voltpulse.ui.components.ExpressiveTelemetryChart
import com.skray9403.voltpulse.ui.components.RollingMetricText
import kotlin.coroutines.cancellation.CancellationException

private enum class TelemetryModeFilter(val label: String) {
    ALL("All"),
    CHARGING("Charging"),
    DISCHARGING("Discharging")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TelemetryDetailScreen(
    metric: TelemetryChartMetric,
    snapshot: BatterySnapshot,
    samples: List<TelemetrySample>,
    config: AlarmConfig,
    chartWindow: ChartTimeWindow,
    onSelectMetric: (TelemetryChartMetric) -> Unit,
    onSelectWindow: (ChartTimeWindow) -> Unit,
    onBack: () -> Unit
) {
    var modeFilter by remember { mutableStateOf(TelemetryModeFilter.ALL) }
    var backProgress by remember { mutableFloatStateOf(0f) }

    PredictiveBackHandler { progressFlow ->
        try {
            progressFlow.collect { backProgress = it.progress }
            onBack()
        } catch (_: CancellationException) {
            backProgress = 0f
        }
    }

    val filteredSamples = remember(samples, chartWindow, modeFilter) {
        val cutoff = System.currentTimeMillis() - chartWindow.durationMs
        val byTime = samples.filter { it.timestampMs >= cutoff }.let { if (it.size < 2) samples.takeLast(20) else it }
        when (modeFilter) {
            TelemetryModeFilter.ALL -> byTime
            TelemetryModeFilter.CHARGING -> byTime.filter { it.isCharging }
            TelemetryModeFilter.DISCHARGING -> byTime.filter { !it.isCharging }
        }
    }

    val values = filteredSamples.map { s ->
        when (metric) {
            TelemetryChartMetric.CURRENT -> s.currentMa
            TelemetryChartMetric.POWER -> s.powerWatts
            TelemetryChartMetric.TEMP -> if (config.useFahrenheit) s.temperatureC * 9f / 5f + 32f else s.temperatureC
            TelemetryChartMetric.VOLTAGE -> s.voltageMv.toFloat()
        }
    }
    val unit = if (metric == TelemetryChartMetric.TEMP && config.useFahrenheit) "°F" else metric.unit
    val title = when (metric) {
        TelemetryChartMetric.CURRENT -> "Electric Current"
        TelemetryChartMetric.POWER -> "Power Flow"
        TelemetryChartMetric.TEMP -> "Battery Temperature"
        TelemetryChartMetric.VOLTAGE -> "Cell Voltage"
    }
    val liveHeroValue = when (metric) {
        TelemetryChartMetric.CURRENT -> {
            val sign = if (snapshot.currentNowMa > 0) "+" else ""
            "${sign}${"%.0f".format(snapshot.currentNowMa)} mA"
        }
        TelemetryChartMetric.POWER -> "${"%.2f".format(snapshot.powerWatts)} W"
        TelemetryChartMetric.TEMP -> BatteryAnalyticsCalculator.formatTemperature(snapshot.temperatureC, config.useFahrenheit)
        TelemetryChartMetric.VOLTAGE -> "${snapshot.voltageMv} mV"
    }
    val accentColor = when (metric) {
        TelemetryChartMetric.CURRENT -> MaterialTheme.colorScheme.primary
        TelemetryChartMetric.POWER -> MaterialTheme.colorScheme.tertiary
        TelemetryChartMetric.TEMP -> MaterialTheme.colorScheme.error
        TelemetryChartMetric.VOLTAGE -> MaterialTheme.colorScheme.secondary
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val scale = 1f - backProgress * 0.08f
                scaleX = scale
                scaleY = scale
                translationX = backProgress * 48f
            },
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "mode_filter") {
                ExpressiveSegmentedBar(
                    options = TelemetryModeFilter.entries,
                    selected = modeFilter,
                    labelOf = { it.label },
                    onSelect = { modeFilter = it }
                )
            }

            item(key = "hero_live") {
                ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        RollingMetricText(
                            text = liveHeroValue,
                            style = MaterialTheme.typography.displaySmall,
                            color = accentColor
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${"%.2f".format(snapshot.powerWatts)} W • ${snapshot.voltageMv} mV • ${BatteryAnalyticsCalculator.formatTemperature(snapshot.temperatureC, config.useFahrenheit)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Measured at the battery fuel gauge, so net current reflects power entering the cell after live screen/CPU load.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item(key = "metric_switch") {
                ExpressiveSegmentedBar(
                    options = TelemetryChartMetric.entries,
                    selected = metric,
                    labelOf = { it.label },
                    onSelect = onSelectMetric
                )
            }

            item(key = "full_chart") {
                ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ExpressiveTelemetryChart(
                            values = values,
                            unit = unit,
                            accentColor = accentColor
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

            item(key = "hardware_note") {
                ExpressiveSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Hardware Fuel-Gauge Source", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Power Source", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(snapshot.chargerType.label, style = MaterialTheme.typography.labelLarge)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Charging Speed", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(snapshot.chargingSpeedLabel, style = MaterialTheme.typography.labelLarge)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Samples in Window", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${filteredSamples.size}", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}
