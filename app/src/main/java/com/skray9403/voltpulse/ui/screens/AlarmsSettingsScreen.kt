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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.skray9403.voltpulse.data.AlarmConfig
import com.skray9403.voltpulse.data.AppThemeMode
import com.skray9403.voltpulse.data.BatteryAnalyticsCalculator
import com.skray9403.voltpulse.data.NotificationPriorityMode
import com.skray9403.voltpulse.ui.components.ExpressiveSegmentedBar
import com.skray9403.voltpulse.ui.components.ExpressiveSurfaceCard
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AlarmsSettingsScreen(
    config: AlarmConfig,
    onUpdateConfig: ((AlarmConfig) -> AlarmConfig) -> Unit,
    onToggleOverlayPermission: () -> Unit,
    onOpenSystemNotificationSettings: () -> Unit,
    contentPadding: PaddingValues
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "alarms_header") {
            Text(
                text = "Alarms & Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        // Charge Limit Alarm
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

        // Full, Low Battery & Thermal Alarms
        item(key = "level_and_thermal_alarms") {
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
                        subtitle = "Warn before deep discharge below threshold.",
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
                        title = "Do Not Disturb (23:00 – 07:00)",
                        subtitle = "Silence non-critical alarms overnight.",
                        checked = config.quietHoursEnabled,
                        onCheckedChange = { enabled -> onUpdateConfig { it.copy(quietHoursEnabled = enabled) } }
                    )
                }
            }
        }

        // Notifications Section (Battery Guru parity)
        item(key = "notifications_section") {
            ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Notifications", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Notification refresh rate",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ExpressiveSegmentedBar(
                        options = listOf(2, 5, 10),
                        selected = config.notificationRefreshSec,
                        labelOf = { "${it}s" },
                        onSelect = { sec -> onUpdateConfig { it.copy(notificationRefreshSec = sec) } }
                    )

                    SwitchRow(
                        title = "Show on secure lockscreen",
                        subtitle = "Display live battery service notification on locked screen.",
                        checked = config.showOnSecureLockscreen,
                        onCheckedChange = { enabled -> onUpdateConfig { it.copy(showOnSecureLockscreen = enabled) } }
                    )
                    SwitchRow(
                        title = "Don't update when screen is off",
                        subtitle = "Saves background CPU cycles while sleeping.",
                        checked = config.dontUpdateScreenOff,
                        onCheckedChange = { enabled -> onUpdateConfig { it.copy(dontUpdateScreenOff = enabled) } }
                    )
                    SwitchRow(
                        title = "Show screen stats in notification",
                        subtitle = "Include Screen-On Time in persistent status text.",
                        checked = config.showScreenStats,
                        onCheckedChange = { enabled -> onUpdateConfig { it.copy(showScreenStats = enabled) } }
                    )
                    SwitchRow(
                        title = "Show Awake / Deep Sleep stats",
                        subtitle = "Include Deep Sleep ratio in persistent status text.",
                        checked = config.showSleepStats,
                        onCheckedChange = { enabled -> onUpdateConfig { it.copy(showSleepStats = enabled) } }
                    )

                    Text(
                        text = "Notification appearance",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    NotificationPriorityMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = config.notificationPriority == mode,
                                onClick = { onUpdateConfig { it.copy(notificationPriority = mode) } }
                            )
                            Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }

                    FilledTonalButton(
                        onClick = onOpenSystemNotificationSettings,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Notifications, contentDescription = null)
                        Text("  System Notification Settings")
                    }
                }
            }
        }

        // Interface & Behavior Section
        item(key = "interface_behavior") {
            ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Interface & Behavior", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Theme mode",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ExpressiveSegmentedBar(
                        options = AppThemeMode.entries,
                        selected = config.themeMode,
                        labelOf = {
                            when (it) {
                                AppThemeMode.SYSTEM -> "Auto"
                                AppThemeMode.LIGHT -> "Light"
                                AppThemeMode.DARK -> "Dark"
                                AppThemeMode.AMOLED -> "AMOLED"
                            }
                        },
                        onSelect = { mode -> onUpdateConfig { it.copy(themeMode = mode) } }
                    )

                    SwitchRow(
                        title = "Show daily tips",
                        subtitle = "Display Battery Care tip card on Monitor.",
                        checked = config.showDailyTips,
                        onCheckedChange = { enabled -> onUpdateConfig { it.copy(showDailyTips = enabled) } }
                    )
                    SwitchRow(
                        title = "Floating live overlay pill",
                        subtitle = "Draggable live telemetry pill over other apps.",
                        checked = config.floatingOverlay,
                        onCheckedChange = { onToggleOverlayPermission() }
                    )
                    SwitchRow(
                        title = "Start measuring after boot",
                        subtitle = "Automatically resume monitoring after device restart.",
                        checked = config.startAfterBoot,
                        onCheckedChange = { enabled -> onUpdateConfig { it.copy(startAfterBoot = enabled) } }
                    )
                    SwitchRow(
                        title = "Exclude from recents",
                        subtitle = "Hide VoltPulse from Android's recent apps switcher.",
                        checked = config.excludeFromRecents,
                        onCheckedChange = { enabled -> onUpdateConfig { it.copy(excludeFromRecents = enabled) } }
                    )
                    SwitchRow(
                        title = "Lock to portrait",
                        subtitle = "Keep the app locked to portrait orientation.",
                        checked = config.lockPortrait,
                        onCheckedChange = { enabled -> onUpdateConfig { it.copy(lockPortrait = enabled) } }
                    )
                    SwitchRow(
                        title = "Show Fahrenheit (°F)",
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
