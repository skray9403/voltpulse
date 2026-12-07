package com.skray9403.voltpulse.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import android.util.LruCache
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import com.skray9403.voltpulse.data.AppHistoricalUsage
import com.skray9403.voltpulse.data.BatteryAnalyticsCalculator
import com.skray9403.voltpulse.data.SleepMetrics
import com.skray9403.voltpulse.data.UsageSnapshot
import com.skray9403.voltpulse.data.WakelockActionResult
import com.skray9403.voltpulse.data.WakelockEntry
import com.skray9403.voltpulse.ui.UsageWindow
import com.skray9403.voltpulse.ui.components.ExpressiveAppHistoryChart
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
    wakelockFeedback: WakelockActionResult?,
    selectedAppHistory: AppHistoricalUsage?,
    onSelectUsageWindow: (UsageWindow) -> Unit,
    onRequestUsagePermission: () -> Unit,
    onOpenAppInfo: (String) -> Unit,
    onLoadAppHistory: (String) -> Unit,
    onClearAppHistory: () -> Unit,
    onRevokeWakelock: (String) -> Unit,
    onRestoreWakelock: (String) -> Unit,
    onForceStopApp: (String) -> Unit,
    onClearWakelockFeedback: () -> Unit,
    onRefresh: () -> Unit,
    contentPadding: PaddingValues
) {
    val context = LocalContext.current
    val totalLaunches = remember(usage.apps) { usage.apps.sumOf { it.launchCount } }
    var selectedApp by remember { mutableStateOf<AppDrainEntry?>(null) }
    var selectedWakelock by remember { mutableStateOf<WakelockEntry?>(null) }
    var showDrainSheet by remember { mutableStateOf(false) }

    LaunchedEffect(wakelockFeedback) {
        if (wakelockFeedback != null && !wakelockFeedback.executedDirectly) {
            copyToClipboard(context, "VoltPulse ADB Command", wakelockFeedback.adbCommand)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {


        item(key = "usage_window") {
            ExpressiveSegmentedBar(
                options = UsageWindow.entries,
                selected = usageWindow,
                labelOf = { it.label },
                onSelect = onSelectUsageWindow
            )
        }

        // Overview Grid (tap either tile to inspect full Drain & Deep Sleep Breakdown + Held Awake Culprits)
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
            items(usage.apps, key = { it.packageName }, contentType = { "app_row" }) { app ->
                val shareFraction = (app.sharePercent / 100f).coerceIn(0.02f, 1f)
                val drainLabel = remember(app.estimatedMah, app.sharePercent) {
                    "${"%.0f".format(app.estimatedMah)} mAh • ${"%.1f".format(app.sharePercent)}%"
                }
                val timeLabel = remember(app.foregroundTimeMs, app.launchCount) {
                    "${BatteryAnalyticsCalculator.formatDuration(app.foregroundTimeMs)} • ${app.launchCount} launches"
                }
                val iconBitmap = rememberAppIcon(app.packageName, 72)
                ExpressiveSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    onClick = {
                        onClearWakelockFeedback()
                        selectedApp = app
                        onLoadAppHistory(app.packageName)
                    }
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
                                        text = drainLabel,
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
                                text = timeLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { shareFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                gapSize = 0.dp,
                                drawStopIndicator = {}
                            )
                        }
                    }
                }
            }
        }

        // Wakelocks & Held Awake Attribution Section
        item(key = "wakelocks_header") {
            Text(
                text = "Wakelocks & Held Awake Attribution",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        if (!usage.hasDumpPermission) {
            item(key = "wakelock_adb_card") {
                val dumpCmd = "adb shell pm grant ${context.packageName} android.permission.DUMP"
                ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Unlock App Wakelock Attribution", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Grant DUMP once via ADB or Shizuku to identify which exact app is holding your phone awake and revoke its wakelock:",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = dumpCmd,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        FilledTonalButton(
                            onClick = {
                                copyToClipboard(context, "VoltPulse DUMP Command", dumpCmd)
                                Toast.makeText(context, "ADB grant command copied", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Copy ADB Grant Command")
                        }
                    }
                }
            }
        } else if (usage.wakelocks.isEmpty()) {
            item(key = "wakelocks_empty") {
                ExpressiveSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No partial or active wakelocks detected in the current charge cycle.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(usage.wakelocks, key = { "${it.packageName}_${it.name}_${it.isActiveNow}" }, contentType = { "wakelock_row" }) { wl ->
                WakelockRowCard(
                    wl = wl,
                    onClick = {
                        onClearWakelockFeedback()
                        selectedWakelock = wl
                    }
                )
            }
        }
    }

    // App Battery Detail Sheet
    val appDetail = selectedApp
    if (appDetail != null) {
        val detailIcon = rememberAppIcon(appDetail.packageName, 96)
        ModalBottomSheet(
            onDismissRequest = {
                selectedApp = null
                onClearAppHistory()
                onClearWakelockFeedback()
            },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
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

                // Historical 7-day & 30-day battery usage for this app
                ExpressiveSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("7-Day Usage History", style = MaterialTheme.typography.titleMedium)
                            val h = selectedAppHistory?.takeIf { it.packageName == appDetail.packageName }
                            if (h != null) {
                                Text(
                                    text = "Avg ${BatteryAnalyticsCalculator.formatDuration(h.avgDailyMs)}/day",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        val history = selectedAppHistory?.takeIf { it.packageName == appDetail.packageName }
                        if (history == null) {
                            Text(
                                text = "Loading 7-day & 30-day usage history…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            ExpressiveAppHistoryChart(points = history.dailyPoints)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SheetMetricCard(
                                    label = "Last 7 Days",
                                    value = "${"%.0f".format(history.total7dMah)} mAh",
                                    sub = BatteryAnalyticsCalculator.formatDuration(history.total7dMs),
                                    modifier = Modifier.weight(1f)
                                )
                                SheetMetricCard(
                                    label = "Last 30 Days",
                                    value = "${"%.0f".format(history.total30dMah)} mAh",
                                    sub = BatteryAnalyticsCalculator.formatDuration(history.total30dMs),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        selectedApp = null
                        onClearAppHistory()
                        onOpenAppInfo(appDetail.packageName)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Open Android App Battery Settings")
                }

                FilledTonalButton(
                    onClick = { onRevokeWakelock(appDetail.packageName) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Block, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Revoke WAKE_LOCK (AppOps)")
                }

                if (wakelockFeedback != null) {
                    WakelockFeedbackCard(wakelockFeedback)
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Wakelock Control & Revocation Sheet
    val wlDetail = selectedWakelock
    if (wlDetail != null) {
        val wlIcon = rememberAppIcon(wlDetail.packageName, 96)
        val displayApp = wlDetail.appName.ifBlank { wlDetail.packageName }
        ModalBottomSheet(
            onDismissRequest = {
                selectedWakelock = null
                onClearWakelockFeedback()
            },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (wlIcon != null) {
                        Image(
                            bitmap = wlIcon,
                            contentDescription = displayApp,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Apps,
                            contentDescription = displayApp,
                            modifier = Modifier.size(44.dp),
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = displayApp,
                                style = MaterialTheme.typography.headlineSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (wlDetail.isActiveNow) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Text(
                                        text = "ACTIVE",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "${wlDetail.packageName}${if (wlDetail.uid > 0) " • UID ${wlDetail.uid}" else ""}",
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
                        label = "Wakelock Tag",
                        value = wlDetail.name,
                        sub = if (wlDetail.isActiveNow) "Holding CPU awake now" else "${wlDetail.count} wakeups",
                        modifier = Modifier.weight(1f)
                    )
                    SheetMetricCard(
                        label = "Held Awake",
                        value = BatteryAnalyticsCalculator.formatDuration(wlDetail.durationMs),
                        sub = "Since last unplug",
                        modifier = Modifier.weight(1f)
                    )
                }

                Button(
                    onClick = {
                        selectedWakelock = null
                        onOpenAppInfo(wlDetail.packageName)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Restrict / Force Stop in Android Settings")
                }

                FilledTonalButton(
                    onClick = { onRevokeWakelock(wlDetail.packageName) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Block, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Revoke WAKE_LOCK (AppOps)")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onForceStopApp(wlDetail.packageName) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Force Stop")
                    }
                    OutlinedButton(
                        onClick = { onRestoreWakelock(wlDetail.packageName) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restore")
                    }
                }

                if (wakelockFeedback != null) {
                    WakelockFeedbackCard(wakelockFeedback)
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Drain & Deep Sleep Breakdown Sheet (now includes Top Held-Awake Culprits)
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

                if (usage.wakelocks.isNotEmpty()) {
                    Text(
                        text = "Top Held-Awake Apps (Tap to Revoke)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    usage.wakelocks.take(3).forEach { wl ->
                        WakelockRowCard(
                            wl = wl,
                            onClick = {
                                showDrainSheet = false
                                onClearWakelockFeedback()
                                selectedWakelock = wl
                            }
                        )
                    }
                } else if (!usage.hasDumpPermission) {
                    Text(
                        text = "Tip: Grant DUMP via ADB/Shizuku in the Wakelocks section below to see which exact app held your phone awake.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun WakelockRowCard(
    wl: WakelockEntry,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val displayApp = wl.appName.ifBlank { wl.packageName }
    val iconBitmap = rememberAppIcon(wl.packageName, 64)
    ExpressiveSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = onClick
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
                    contentDescription = displayApp,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Apps,
                    contentDescription = displayApp,
                    modifier = Modifier.size(34.dp),
                    tint = MaterialTheme.colorScheme.tertiary
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = displayApp,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (wl.isActiveNow) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = "ACTIVE",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "${wl.name} • ${wl.count} wakeups",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = BatteryAnalyticsCalculator.formatDuration(wl.durationMs),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (wl.isActiveNow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Manage wakelock",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun WakelockFeedbackCard(feedback: WakelockActionResult) {
    ExpressiveSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = if (feedback.executedDirectly) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        }
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = feedback.message,
                style = MaterialTheme.typography.bodyMedium,
                color = if (feedback.executedDirectly) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
                }
            )
            if (!feedback.executedDirectly) {
                Text(
                    text = feedback.adbCommand,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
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
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

private val appIconCache = LruCache<String, ImageBitmap>(64)

@Composable
private fun rememberAppIcon(packageName: String, sizePx: Int): ImageBitmap? {
    val context = LocalContext.current
    val cached = appIconCache.get(packageName)
    val state by produceState<ImageBitmap?>(initialValue = cached, key1 = packageName) {
        if (value == null) {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    context.packageManager
                        .getApplicationIcon(packageName)
                        .toBitmap(sizePx, sizePx)
                        .asImageBitmap()
                }.getOrNull()
            }
            if (loaded != null) {
                appIconCache.put(packageName, loaded)
                value = loaded
            }
        }
    }
    return state
}
