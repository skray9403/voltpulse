package com.skray9403.voltpulse.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.skray9403.voltpulse.data.AppDrainEntry
import com.skray9403.voltpulse.data.BatteryAnalyticsCalculator
import com.skray9403.voltpulse.data.SleepMetrics
import com.skray9403.voltpulse.data.UsageSnapshot
import com.skray9403.voltpulse.ui.UsageWindow
import com.skray9403.voltpulse.ui.components.ExpressiveMetricTile
import com.skray9403.voltpulse.ui.components.ExpressiveSegmentedBar
import com.skray9403.voltpulse.ui.components.ExpressiveSurfaceCard
import com.skray9403.voltpulse.ui.components.ExpressiveTimeSplitBar

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun UsageScreen(
    usage: UsageSnapshot,
    sleepMetrics: SleepMetrics,
    usageWindow: UsageWindow,
    onSelectUsageWindow: (UsageWindow) -> Unit,
    onRequestUsagePermission: () -> Unit,
    onOpenAppInfo: (String) -> Unit,
    onRefresh: () -> Unit,
    contentPadding: PaddingValues
) {
    val context = LocalContext.current
    val totalLaunches = remember(usage.apps) { usage.apps.sumOf { it.launchCount } }
    var selectedApp by remember { mutableStateOf<AppDrainEntry?>(null) }
    var showDrainSheet by remember { mutableStateOf(false) }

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
                    text = "App Usage",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh usage")
                }
            }
        }

        item(key = "usage_window") {
            ExpressiveSegmentedBar(
                options = UsageWindow.entries,
                selected = usageWindow,
                labelOf = { it.label },
                onSelect = onSelectUsageWindow
            )
        }

        // Overview Grid (tap either tile to inspect full Drain & Deep Sleep Breakdown)
        item(key = "drain_overview") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExpressiveMetricTile(
                    icon = Icons.Rounded.LightMode,
                    label = "Active Drain",
                    value = "${"%.1f".format(sleepMetrics.screenOnDrainPctPerHr)}%/h",
                    subtitle = "SoT ${BatteryAnalyticsCalculator.formatDuration(sleepMetrics.screenOnMs)}",
                    onClick = { showDrainSheet = true },
                    modifier = Modifier.weight(1f)
                )
                ExpressiveMetricTile(
                    icon = Icons.Rounded.Bedtime,
                    label = "Overnight / Launches",
                    value = sleepMetrics.overnightDropPct?.let { "$it% drop" } ?: "$totalLaunches launches",
                    subtitle = "Standby ${"%.1f".format(sleepMetrics.screenOffDrainPctPerHr)}%/h",
                    accent = MaterialTheme.colorScheme.tertiary,
                    onClick = { showDrainSheet = true },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item(key = "apps_section_header") {
            Text(
                text = "All Apps (${usageWindow.label})",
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
                        Text("Grant Usage Access", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Allow Usage Access to rank foreground apps by estimated mAh, screen time, and launches.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(onClick = onRequestUsagePermission) {
                            Icon(Icons.Rounded.LockOpen, contentDescription = null)
                            Text("  Open Usage Access Settings")
                        }
                    }
                }
            }
        } else if (usage.apps.isEmpty()) {
            item(key = "apps_empty") {
                ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No foreground app activity recorded in the selected window yet.",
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
                val iconBitmap = remember(app.packageName) {
                    runCatching {
                        context.packageManager.getApplicationIcon(app.packageName).toBitmap(72, 72).asImageBitmap()
                    }.getOrNull()
                }
                ExpressiveSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    onClick = { selectedApp = app }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (iconBitmap != null) {
                            Image(
                                bitmap = iconBitmap,
                                contentDescription = app.appName,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Apps,
                                contentDescription = app.appName,
                                modifier = Modifier.size(36.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = app.appName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${"%.0f".format(app.estimatedMah)} mAh • ${"%.1f".format(app.sharePercent)}%",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = "App details",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${BatteryAnalyticsCalculator.formatDuration(app.foregroundTimeMs)} • ${app.launchCount} launches",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { animatedShare },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                        }
                    }
                }
            }
        }

        // Wakelocks Section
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
                        Text("Optional ADB / Shizuku Grant", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Run once via ADB or Shizuku to unlock kernel & partial wakelocks:",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "adb shell pm grant com.skray9403.voltpulse.debug android.permission.DUMP",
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

    // App Battery Detail Sheet
    val appDetail = selectedApp
    if (appDetail != null) {
        val detailIcon = remember(appDetail.packageName) {
            runCatching {
                context.packageManager.getApplicationIcon(appDetail.packageName).toBitmap(96, 96).asImageBitmap()
            }.getOrNull()
        }
        ModalBottomSheet(
            onDismissRequest = { selectedApp = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (detailIcon != null) {
                        Image(
                            bitmap = detailIcon,
                            contentDescription = appDetail.appName,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Apps,
                            contentDescription = appDetail.appName,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = appDetail.appName,
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = appDetail.packageName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SheetMetricCard(
                        label = "Estimated Drain",
                        value = "${"%.0f".format(appDetail.estimatedMah)} mAh",
                        sub = "${"%.1f".format(appDetail.sharePercent)}% of window",
                        modifier = Modifier.weight(1f)
                    )
                    SheetMetricCard(
                        label = "Drain Rate",
                        value = "${"%.1f".format(appDetail.drainPctPerHr)}%/h",
                        sub = "${usageWindow.label} window",
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SheetMetricCard(
                        label = "Foreground Time",
                        value = BatteryAnalyticsCalculator.formatDuration(appDetail.foregroundTimeMs),
                        sub = "Active on screen",
                        modifier = Modifier.weight(1f)
                    )
                    SheetMetricCard(
                        label = "App Launches",
                        value = "${appDetail.launchCount}",
                        sub = "Opened times",
                        modifier = Modifier.weight(1f)
                    )
                }

                Button(
                    onClick = {
                        selectedApp = null
                        onOpenAppInfo(appDetail.packageName)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Open Android App Battery Settings")
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Drain & Deep Sleep Breakdown Sheet
    if (showDrainSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDrainSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Drain & Deep Sleep Breakdown",
                    style = MaterialTheme.typography.headlineSmall
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SheetMetricCard(
                        label = "Screen On",
                        value = BatteryAnalyticsCalculator.formatDuration(sleepMetrics.screenOnMs),
                        sub = "Active ${"%.1f".format(sleepMetrics.screenOnDrainPctPerHr)}%/h",
                        modifier = Modifier.weight(1f)
                    )
                    SheetMetricCard(
                        label = "Screen Off",
                        value = BatteryAnalyticsCalculator.formatDuration(sleepMetrics.screenOffMs),
                        sub = "Standby ${"%.1f".format(sleepMetrics.screenOffDrainPctPerHr)}%/h",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SheetMetricCard(
                        label = "Deep Sleep",
                        value = BatteryAnalyticsCalculator.formatDuration(sleepMetrics.deepSleepMs),
                        sub = "${"%.0f".format(sleepMetrics.deepSleepRatio * 100f)}% of screen off",
                        modifier = Modifier.weight(1f)
                    )
                    SheetMetricCard(
                        label = "Held Awake",
                        value = BatteryAnalyticsCalculator.formatDuration(sleepMetrics.awakeScreenOffMs),
                        sub = sleepMetrics.overnightDropPct?.let { "Overnight: $it% drop" } ?: "$totalLaunches app launches",
                        modifier = Modifier.weight(1f)
                    )
                }

                ExpressiveSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Time Split", style = MaterialTheme.typography.titleMedium)
                        ExpressiveTimeSplitBar(
                            screenOnMs = sleepMetrics.screenOnMs,
                            heldAwakeMs = sleepMetrics.awakeScreenOffMs,
                            deepSleepMs = sleepMetrics.deepSleepMs
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SheetMetricCard(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    ExpressiveSurfaceCard(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
