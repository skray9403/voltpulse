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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.skray9403.voltpulse.data.BatteryAnalyticsCalculator
import com.skray9403.voltpulse.data.SleepMetrics
import com.skray9403.voltpulse.data.UsageSnapshot
import com.skray9403.voltpulse.ui.components.ExpressiveMetricTile
import com.skray9403.voltpulse.ui.components.ExpressiveSurfaceCard

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UsageScreen(
    usage: UsageSnapshot,
    sleepMetrics: SleepMetrics,
    onRequestUsagePermission: () -> Unit,
    onRefresh: () -> Unit,
    contentPadding: PaddingValues
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "usage_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Usage & Drain",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh usage")
                }
            }
        }

        // Screen-On vs Overnight / Deep Sleep Card
        item(key = "drain_overview") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExpressiveMetricTile(
                    icon = Icons.Rounded.LightMode,
                    label = "Active Drain",
                    value = "${"%.1f".format(sleepMetrics.screenOnDrainPctPerHr)}%/hr",
                    subtitle = "SoT ${BatteryAnalyticsCalculator.formatDuration(sleepMetrics.screenOnMs)}",
                    modifier = Modifier.weight(1f)
                )
                ExpressiveMetricTile(
                    icon = Icons.Rounded.Bedtime,
                    label = "Overnight Drop",
                    value = sleepMetrics.overnightDropPct?.let { "$it%" } ?: "Pending",
                    subtitle = "Standby ${"%.1f".format(sleepMetrics.screenOffDrainPctPerHr)}%/hr",
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Per-App Foreground Drain Section
        item(key = "apps_section_header") {
            Text(
                text = "Foreground App Consumption (24h)",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        if (!usage.hasUsagePermission) {
            item(key = "usage_perm_card") {
                ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Grant Usage Access",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Allow Usage Access to rank foreground apps by estimated mAh, screen time, and launch count.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(onClick = onRequestUsagePermission) {
                            Icon(Icons.Rounded.LockOpen, contentDescription = null)
                            Spacer(Modifier.height(0.dp))
                            Text("  Open Usage Access Settings")
                        }
                    }
                }
            }
        } else if (usage.apps.isEmpty()) {
            item(key = "apps_empty") {
                ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No foreground app activity recorded in the last 24 hours yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(usage.apps, key = { it.packageName }) { app ->
                val animatedShare by animateFloatAsState(
                    targetValue = (app.sharePercent / 100f).coerceIn(0.02f, 1f),
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    label = "app_share_${app.packageName}"
                )
                ExpressiveSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.appName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${BatteryAnalyticsCalculator.formatDuration(app.foregroundTimeMs)} • ${app.launchCount} launches",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "${"%.0f".format(app.estimatedMah)} mAh",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { animatedShare },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    }
                }
            }
        }

        // Wakelocks & ADB/Shizuku Section
        item(key = "wakelocks_header") {
            Text(
                text = "Wakelocks & Deep Sleep Attribution",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        if (!usage.hasDumpPermission) {
            item(key = "wakelock_adb_card") {
                ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Optional ADB / Shizuku Grant Required",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Android restricts kernel & partial wakelocks to privileged DUMP access. Run this once via ADB or Shizuku:",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "adb shell pm grant com.skray9403.voltpulse android.permission.DUMP",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        } else {
            items(usage.wakelocks, key = { "${it.name}_${it.count}" }) { wl ->
                ExpressiveSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = wl.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${wl.count} wakeups",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = BatteryAnalyticsCalculator.formatDuration(wl.durationMs),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
        }
    }
}
