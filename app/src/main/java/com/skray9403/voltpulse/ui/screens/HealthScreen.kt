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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.skray9403.voltpulse.data.AlarmConfig
import com.skray9403.voltpulse.data.BatteryAnalyticsCalculator
import com.skray9403.voltpulse.data.BatteryHealthReport
import com.skray9403.voltpulse.data.BatterySnapshot
import com.skray9403.voltpulse.data.ChargeSession
import com.skray9403.voltpulse.ui.components.ExpressiveHealthScatterChart
import com.skray9403.voltpulse.ui.components.ExpressiveMetricTile
import com.skray9403.voltpulse.ui.components.ExpressiveSurfaceCard
import com.skray9403.voltpulse.ui.components.RollingMetricText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HealthScreen(
    health: BatteryHealthReport,
    snapshot: BatterySnapshot,
    sessions: List<ChargeSession>,
    config: AlarmConfig,
    onUpdateConfig: ((AlarmConfig) -> AlarmConfig) -> Unit,
    contentPadding: PaddingValues
) {
    val animatedHealthFraction by animateFloatAsState(
        targetValue = (health.healthPercent / 100f).coerceIn(0f, 1f),
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "health_bar"
    )
    var showDesignSheet by remember { mutableStateOf(false) }
    var selectedChartSession by remember { mutableStateOf<ChargeSession?>(null) }
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "health_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Design Capacity",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(onClick = { showDesignSheet = true }) {
                    Icon(Icons.Rounded.Edit, contentDescription = null)
                    Text("  ${health.designCapacityMah} mAh")
                }
            }
        }

        // Primary Health Hero Card (Pixel Hardware SOH vs Automatic Session Fallback)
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
                                text = if (health.isHardwareReported) "Hardware State of Health (Pixel/OS)" else "Estimated Capacity (Session Fallback)",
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
                                text = if (health.isHardwareReported) "Hardware HAL" else health.confidence.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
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
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        gapSize = 0.dp,
                        drawStopIndicator = {}
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${health.estimatedCapacityMah} of ${health.designCapacityMah} mAh",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = snapshot.systemHealthLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Pixel / Android 14-17 Internal Fuel Gauge HAL Card
        item(key = "pixel_hal_card") {
            val px = health.pixelHealth
            ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Pixel / OS Internal Fuel Gauge",
                        style = MaterialTheme.typography.titleLarge
                    )
                    if (px.hasAnyHardwareHealth) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ExpressiveMetricTile(
                                icon = Icons.Rounded.Loop,
                                label = "Hardware Cycles",
                                value = px.cycleCount?.toString() ?: "${"%.1f".format(health.cycleCount)}",
                                subtitle = if (px.cycleCount != null) "Android HAL" else "Session tracked",
                                modifier = Modifier.weight(1f)
                            )
                            ExpressiveMetricTile(
                                icon = Icons.Rounded.Memory,
                                label = "Charging Policy",
                                value = px.chargingPolicyLabel ?: "Standard",
                                subtitle = px.stateOfHealthPct?.let { "SOH $it%" } ?: "Active policy",
                                accent = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (px.manufacturingDateSec != null || px.firstUsageDateSec != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ExpressiveMetricTile(
                                    icon = Icons.Rounded.CalendarMonth,
                                    label = "Manufactured",
                                    value = px.manufacturingDateSec?.let { dateFmt.format(Date(it * 1000L)) } ?: "—",
                                    modifier = Modifier.weight(1f)
                                )
                                ExpressiveMetricTile(
                                    icon = Icons.Rounded.CalendarMonth,
                                    label = "First Used",
                                    value = px.firstUsageDateSec?.let { dateFmt.format(Date(it * 1000L)) } ?: "—",
                                    accent = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "This device hasn't exposed internal SOH/Manufacture HAL fields yet—VoltPulse automatically falls back to session-based mAh estimation.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (!px.hasBatteryStatsPermission) {
                        Text(
                            text = "Unlock Pixel manufacturing date, first use & policy via ADB/Shizuku:\nadb shell pm grant com.skray9403.voltpulse.debug android.permission.BATTERY_STATS",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // 30-Day Measured Charges Scatter Chart
        item(key = "health_scatter") {
            ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Measured Charges (Last 30 Days)",
                        style = MaterialTheme.typography.titleLarge
                    )
                    ExpressiveHealthScatterChart(
                        sessions = sessions,
                        designCapacityMah = health.designCapacityMah,
                        onSelectSession = { selectedChartSession = it }
                    )
                    val sel = selectedChartSession
                    Text(
                        text = if (sel == null) {
                            "Tap a point above to inspect that charging session."
                        } else {
                            "Selected: ${sel.startLevel}% → ${sel.endLevel}% • +${"%.0f".format(sel.deltaMah)} mAh • Score ${sel.chargeScore}/100"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Sessions Included in Estimation 2x2 Grid
        item(key = "estimation_grid") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExpressiveMetricTile(
                    icon = Icons.Rounded.Favorite,
                    label = "Valid Sessions",
                    value = "${health.sessionsAnalyzed}",
                    subtitle = "Wear ${"%.3f".format(health.wearPerCyclePct)}%/cycle",
                    modifier = Modifier.weight(1f)
                )
                ExpressiveMetricTile(
                    icon = Icons.Rounded.BatteryChargingFull,
                    label = "Total Charged",
                    value = "${health.totalChargedPct}%",
                    subtitle = "${"%.0f".format(health.totalChargedMah)} mAh",
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Full Charging Calibration Reminder
        item(key = "full_reminder") {
            ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Full Charging Reminder", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Weekly reminder to charge from <15% to 100% for fuel-gauge calibration.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.fullChargingReminder,
                        onCheckedChange = { enabled -> onUpdateConfig { it.copy(fullChargingReminder = enabled) } }
                    )
                }
            }
        }
    }

    // Battery Guru-style Design Capacity ModalBottomSheet
    if (showDesignSheet) {
        var inputMah by remember(health.designCapacityMah) { mutableStateOf(health.designCapacityMah.toString()) }
        var dualCell by remember(config.dualCellBattery) { mutableStateOf(config.dualCellBattery) }

        ModalBottomSheet(
            onDismissRequest = { showDesignSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Design Capacity", style = MaterialTheme.typography.headlineSmall)
                    IconButton(onClick = {
                        onUpdateConfig { it.copy(designCapacityOverrideMah = 0) }
                        showDesignSheet = false
                    }) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset to detected")
                    }
                }
                Text(
                    text = "The rated capacity your battery had when new (e.g., 4492 mAh on Pixel 8a). Battery health % is calculated against this value.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = inputMah,
                    onValueChange = { inputMah = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Design capacity") },
                    suffix = { Text("mAh") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Dual-cell battery", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Enable only on phones with two series cells (foldables/gaming phones).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = dualCell, onCheckedChange = { dualCell = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showDesignSheet = false },
                        modifier = Modifier.weight(1f)
                    ) { Text("Cancel") }
                    Button(
                        onClick = {
                            val parsed = inputMah.toIntOrNull()?.takeIf { it in 1500..20000 } ?: 0
                            onUpdateConfig {
                                it.copy(
                                    designCapacityOverrideMah = parsed,
                                    dualCellBattery = dualCell
                                )
                            }
                            showDesignSheet = false
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Save") }
                }
            }
        }
    }
}
