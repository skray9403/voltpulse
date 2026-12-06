package com.skray9403.voltpulse.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.skray9403.voltpulse.data.AlarmConfig
import com.skray9403.voltpulse.data.BatteryAnalyticsCalculator
import com.skray9403.voltpulse.ui.components.ExpressiveSurfaceCard
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AlarmsSettingsScreen(
    config: AlarmConfig,
    onUpdateConfig: ((AlarmConfig) -> AlarmConfig) -> Unit,
    onToggleOverlayPermission: () -> Unit,
    contentPadding: PaddingValues
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "alarms_header") {
            Text(
                text = "Alarms & Controls",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        // Charge Limit Alarm Card
        item(key = "charge_limit") {
            ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp)) {
                    SwitchRow(
                        title = "Charge Limit Alarm (${config.chargeLimitPercent}%)",
                        subtitle = "Alerts you to unplug early to extend cell lifespan.",
                        checked = config.chargeLimitAlarm,
                        onCheckedChange = { enabled -> onUpdateConfig { it.copy(chargeLimitAlarm = enabled) } }
                    )
                    AnimatedVisibility(
                        visible = config.chargeLimitAlarm,
                        enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(),
                        exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut()
                    ) {
                        Slider(
                            value = config.chargeLimitPercent.toFloat(),
                            onValueChange = { v -> onUpdateConfig { it.copy(chargeLimitPercent = v.roundToInt()) } },
                            valueRange = 50f..95f,
                            steps = 8
                        )
                    }
                }
            }
        }

        // Full & Low Battery Alarms
        item(key = "level_alarms") {
            ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SwitchRow(
                        title = "Full Charge Alarm (100%)",
                        subtitle = "Notify when battery reaches full capacity.",
                        checked = config.fullChargeAlarm,
                        onCheckedChange = { enabled -> onUpdateConfig { it.copy(fullChargeAlarm = enabled) } }
                    )
                    SwitchRow(
                        title = "Low Battery Alarm (${config.lowBatteryPercent}%)",
                        subtitle = "Prevent deep discharge stress below threshold.",
                        checked = config.lowBatteryAlarm,
                        onCheckedChange = { enabled -> onUpdateConfig { it.copy(lowBatteryAlarm = enabled) } }
                    )
                    AnimatedVisibility(
                        visible = config.lowBatteryAlarm,
                        enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(),
                        exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut()
                    ) {
                        Slider(
                            value = config.lowBatteryPercent.toFloat(),
                            onValueChange = { v -> onUpdateConfig { it.copy(lowBatteryPercent = v.roundToInt()) } },
                            valueRange = 10f..40f,
                            steps = 5
                        )
                    }
                }
            }
        }

        // Thermal Protection Card
        item(key = "thermal_alarms") {
            ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SwitchRow(
                        title = "High Temperature Alert (${BatteryAnalyticsCalculator.formatTemperature(config.highTempC, config.useFahrenheit)})",
                        subtitle = "Warn immediately if cell temperature spikes.",
                        checked = config.highTempAlarm,
                        onCheckedChange = { enabled -> onUpdateConfig { it.copy(highTempAlarm = enabled) } }
                    )
                    AnimatedVisibility(
                        visible = config.highTempAlarm,
                        enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(),
                        exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut()
                    ) {
                        Slider(
                            value = config.highTempC,
                            onValueChange = { v -> onUpdateConfig { it.copy(highTempC = v.roundToInt().toFloat()) } },
                            valueRange = 35f..50f,
                            steps = 14
                        )
                    }
                    SwitchRow(
                        title = "Low Temperature Alert (${BatteryAnalyticsCalculator.formatTemperature(config.lowTempC, config.useFahrenheit)})",
                        subtitle = "Warn before charging a cold lithium battery.",
                        checked = config.lowTempAlarm,
                        onCheckedChange = { enabled -> onUpdateConfig { it.copy(lowTempAlarm = enabled) } }
                    )
                }
            }
        }

        // Quiet Hours & Monitoring Chrome
        item(key = "chrome_settings") {
            ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SwitchRow(
                        title = "Quiet Hours (23:00 – 07:00)",
                        subtitle = "Silence non-critical alarms overnight.",
                        checked = config.quietHoursEnabled,
                        onCheckedChange = { enabled -> onUpdateConfig { it.copy(quietHoursEnabled = enabled) } }
                    )
                    SwitchRow(
                        title = "Persistent Live Notification",
                        subtitle = "Show real-time %, mA, W, and temperature in status bar.",
                        checked = config.persistentNotification,
                        onCheckedChange = { enabled -> onUpdateConfig { it.copy(persistentNotification = enabled) } }
                    )
                    SwitchRow(
                        title = "Floating Live Overlay Pill",
                        subtitle = "Draggable live telemetry pill across apps.",
                        checked = config.floatingOverlay,
                        onCheckedChange = { onToggleOverlayPermission() }
                    )
                    SwitchRow(
                        title = "Use Fahrenheit (°F)",
                        subtitle = "Switch all temperature displays and alerts to Fahrenheit.",
                        checked = config.useFahrenheit,
                        onCheckedChange = { enabled -> onUpdateConfig { it.copy(useFahrenheit = enabled) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
