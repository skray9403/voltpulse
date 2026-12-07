package com.skray9403.voltpulse

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skray9403.voltpulse.service.BatteryMonitorService
import com.skray9403.voltpulse.ui.TelemetryChartMetric
import com.skray9403.voltpulse.ui.VoltPulseViewModel
import com.skray9403.voltpulse.ui.screens.AlarmsSettingsScreen
import com.skray9403.voltpulse.ui.screens.AmbientChargingScreen
import com.skray9403.voltpulse.ui.screens.HealthScreen
import com.skray9403.voltpulse.ui.screens.HistoryScreen
import com.skray9403.voltpulse.ui.screens.MonitorScreen
import com.skray9403.voltpulse.ui.screens.TelemetryDetailScreen
import com.skray9403.voltpulse.ui.screens.UsageScreen
import com.skray9403.voltpulse.ui.theme.VoltPulseTheme
import kotlin.coroutines.cancellation.CancellationException

private enum class VoltTab(val label: String, val icon: ImageVector) {
    MONITOR("Monitor", Icons.Rounded.Bolt),
    HEALTH("Health", Icons.Rounded.Favorite),
    USAGE("Usage", Icons.Rounded.PieChart),
    HISTORY("History", Icons.Rounded.History),
    ALARMS("Settings", Icons.Rounded.NotificationsActive)
}

class MainActivity : ComponentActivity() {

    private val viewModel: VoltPulseViewModel by viewModels()

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        BatteryMonitorService.start(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ensureMonitoringService()

        setContent {
            val config by viewModel.config.collectAsStateWithLifecycle()

            LaunchedEffect(config.lockPortrait) {
                @SuppressLint("SourceLockedOrientationActivity")
                requestedOrientation = if (config.lockPortrait) {
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }

            LaunchedEffect(config.excludeFromRecents) {
                val am = getSystemService(ACTIVITY_SERVICE) as? ActivityManager
                am?.appTasks?.firstOrNull()?.setExcludeFromRecents(config.excludeFromRecents)
            }

            VoltPulseTheme(themeMode = config.themeMode) {
                VoltPulseRootApp(
                    viewModel = viewModel,
                    onRequestUsagePermission = {
                        startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    },
                    onOpenAppInfo = { pkg ->
                        startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:$pkg")
                            )
                        )
                    },
                    onToggleOverlay = { handleOverlayToggle() },
                    onOpenSystemNotificationSettings = { openSystemNotificationSettings() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshUsage()
    }

    private fun ensureMonitoringService() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            BatteryMonitorService.start(this)
        }
    }

    private fun handleOverlayToggle() {
        val current = viewModel.config.value.floatingOverlay
        if (!current && !Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
            return
        }
        viewModel.updateConfig { it.copy(floatingOverlay = !current) }
    }

    private fun openSystemNotificationSettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        }
        startActivity(intent)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VoltPulseRootApp(
    viewModel: VoltPulseViewModel,
    onRequestUsagePermission: () -> Unit,
    onOpenAppInfo: (String) -> Unit,
    onToggleOverlay: () -> Unit,
    onOpenSystemNotificationSettings: () -> Unit
) {
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val samples by viewModel.samples.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val dailyBars by viewModel.dailyBars.collectAsStateWithLifecycle()
    val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()
    val health by viewModel.health.collectAsStateWithLifecycle()
    val sleepMetrics by viewModel.sleepMetrics.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val usage by viewModel.usage.collectAsStateWithLifecycle()
    val selectedMetric by viewModel.selectedMetric.collectAsStateWithLifecycle()
    val chartWindow by viewModel.chartWindow.collectAsStateWithLifecycle()
    val usageWindow by viewModel.usageWindow.collectAsStateWithLifecycle()
    val historyFilter by viewModel.historyFilter.collectAsStateWithLifecycle()
    val showChargingScreen by viewModel.showChargingScreen.collectAsStateWithLifecycle()
    val detailMetric by viewModel.detailMetric.collectAsStateWithLifecycle()
    val wakelockFeedback by viewModel.wakelockActionFeedback.collectAsStateWithLifecycle()

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val activeTab = VoltTab.entries[selectedTabIndex]
    val haptic = LocalHapticFeedback.current

    if (selectedTabIndex != 0 && !showChargingScreen && detailMetric == null) {
        PredictiveBackHandler { progress ->
            try {
                progress.collect { }
                selectedTabIndex = 0
            } catch (_: CancellationException) {
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 600.dp
        val spatialOffset = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
        val effectsFloat = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

        Scaffold(
            bottomBar = {
                if (!isExpanded) {
                    // Standard docked Material 3 NavigationBar (no floating bar)
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 0.dp
                    ) {
                        VoltTab.entries.forEachIndexed { idx, tab ->
                            NavigationBarItem(
                                selected = idx == selectedTabIndex,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedTabIndex = idx
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val listPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 12.dp,
                bottom = innerPadding.calculateBottomPadding() + 16.dp
            )

            Row(modifier = Modifier.fillMaxSize()) {
                if (isExpanded) {
                    NavigationRail(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(top = statusTop + 8.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        VoltTab.entries.forEachIndexed { idx, tab ->
                            NavigationRailItem(
                                selected = idx == selectedTabIndex,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedTabIndex = idx
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    AnimatedContent(
                        targetState = activeTab,
                        transitionSpec = {
                            val forward = targetState.ordinal >= initialState.ordinal
                            val enterOffset = if (forward) { w: Int -> w / 5 } else { w: Int -> -w / 5 }
                            val exitOffset = if (forward) { w: Int -> -w / 6 } else { w: Int -> w / 6 }
                            (slideInHorizontally(spatialOffset, enterOffset) + fadeIn(effectsFloat)) togetherWith
                                (slideOutHorizontally(spatialOffset, exitOffset) + fadeOut(effectsFloat))
                        },
                        label = "tab_transition"
                    ) { tab ->
                        when (tab) {
                            VoltTab.MONITOR -> MonitorScreen(
                                snapshot = snapshot,
                                samples = samples,
                                activeSession = activeSession,
                                health = health,
                                sleepMetrics = sleepMetrics,
                                config = config,
                                selectedMetric = selectedMetric,
                                chartWindow = chartWindow,
                                onSelectMetric = viewModel::selectChartMetric,
                                onSelectWindow = viewModel::selectChartWindow,
                                onOpenMetricDetail = viewModel::openTelemetryDetail,
                                onOpenHealthTab = { selectedTabIndex = VoltTab.HEALTH.ordinal },
                                onOpenChargingScreen = { viewModel.toggleChargingScreenPreview(true) },
                                onDismissTip = { viewModel.updateConfig { it.copy(showDailyTips = false) } },
                                contentPadding = listPadding
                            )
                            VoltTab.HEALTH -> HealthScreen(
                                health = health,
                                snapshot = snapshot,
                                sessions = sessions,
                                config = config,
                                onUpdateConfig = viewModel::updateConfig,
                                contentPadding = listPadding
                            )
                            VoltTab.USAGE -> UsageScreen(
                                usage = usage,
                                sleepMetrics = sleepMetrics,
                                usageWindow = usageWindow,
                                wakelockFeedback = wakelockFeedback,
                                onSelectUsageWindow = viewModel::selectUsageWindow,
                                onRequestUsagePermission = onRequestUsagePermission,
                                onOpenAppInfo = onOpenAppInfo,
                                onRevokeWakelock = viewModel::revokeWakelock,
                                onRestoreWakelock = viewModel::restoreWakelock,
                                onForceStopApp = viewModel::forceStopApp,
                                onClearWakelockFeedback = viewModel::clearWakelockFeedback,
                                onRefresh = viewModel::refreshUsage,
                                contentPadding = listPadding
                            )
                            VoltTab.HISTORY -> HistoryScreen(
                                sessions = sessions,
                                dailyBars = dailyBars,
                                filter = historyFilter,
                                config = config,
                                onSelectFilter = viewModel::selectHistoryFilter,
                                onExportPdf = viewModel::exportPdfReport,
                                onExportCsv = viewModel::exportCsv,
                                onExportJson = viewModel::exportJsonBackup,
                                contentPadding = listPadding
                            )
                            VoltTab.ALARMS -> AlarmsSettingsScreen(
                                config = config,
                                onUpdateConfig = viewModel::updateConfig,
                                onToggleOverlayPermission = onToggleOverlay,
                                onOpenSystemNotificationSettings = onOpenSystemNotificationSettings,
                                contentPadding = listPadding
                            )
                        }
                    }
                }
            }
        }

        var lastDetailMetric by remember { mutableStateOf(TelemetryChartMetric.CURRENT) }
        LaunchedEffect(detailMetric) {
            if (detailMetric != null) lastDetailMetric = detailMetric!!
        }

        AnimatedVisibility(
            visible = detailMetric != null,
            enter = slideInHorizontally(spatialOffset) { it } + fadeIn(effectsFloat),
            exit = slideOutHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()) { it } + fadeOut(effectsFloat)
        ) {
            TelemetryDetailScreen(
                metric = detailMetric ?: lastDetailMetric,
                snapshot = snapshot,
                samples = samples,
                config = config,
                chartWindow = chartWindow,
                onSelectMetric = viewModel::openTelemetryDetail,
                onSelectWindow = viewModel::selectChartWindow,
                onBack = viewModel::closeTelemetryDetail
            )
        }

        AnimatedVisibility(
            visible = showChargingScreen,
            enter = scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec(), initialScale = 0.92f) +
                fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
            exit = scaleOut(MaterialTheme.motionScheme.fastSpatialSpec(), targetScale = 0.92f) +
                fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())
        ) {
            AmbientChargingScreen(
                snapshot = snapshot,
                config = config,
                onDismiss = { viewModel.toggleChargingScreenPreview(false) }
            )
        }
    }
}
