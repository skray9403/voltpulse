package com.skray9403.voltpulse

import android.Manifest
import android.content.Intent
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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skray9403.voltpulse.service.BatteryMonitorService
import com.skray9403.voltpulse.ui.VoltPulseViewModel
import com.skray9403.voltpulse.ui.screens.AlarmsSettingsScreen
import com.skray9403.voltpulse.ui.screens.AmbientChargingScreen
import com.skray9403.voltpulse.ui.screens.HealthScreen
import com.skray9403.voltpulse.ui.screens.HistoryScreen
import com.skray9403.voltpulse.ui.screens.MonitorScreen
import com.skray9403.voltpulse.ui.screens.UsageScreen
import com.skray9403.voltpulse.ui.theme.VoltPulseTheme
import kotlin.coroutines.cancellation.CancellationException

private enum class VoltTab(val label: String, val icon: ImageVector) {
    MONITOR("Monitor", Icons.Rounded.Bolt),
    HEALTH("Health", Icons.Rounded.Favorite),
    USAGE("Usage", Icons.Rounded.PieChart),
    HISTORY("History", Icons.Rounded.History),
    ALARMS("Alarms", Icons.Rounded.NotificationsActive)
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
            VoltPulseTheme {
                VoltPulseRootApp(
                    viewModel = viewModel,
                    onRequestUsagePermission = {
                        startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    },
                    onToggleOverlay = { handleOverlayToggle() }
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
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VoltPulseRootApp(
    viewModel: VoltPulseViewModel,
    onRequestUsagePermission: () -> Unit,
    onToggleOverlay: () -> Unit
) {
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val samples by viewModel.samples.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val health by viewModel.health.collectAsStateWithLifecycle()
    val sleepMetrics by viewModel.sleepMetrics.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val usage by viewModel.usage.collectAsStateWithLifecycle()
    val selectedMetric by viewModel.selectedMetric.collectAsStateWithLifecycle()
    val historyFilter by viewModel.historyFilter.collectAsStateWithLifecycle()
    val showChargingScreen by viewModel.showChargingScreen.collectAsStateWithLifecycle()

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val activeTab = VoltTab.entries[selectedTabIndex]

    if (selectedTabIndex != 0 && !showChargingScreen) {
        PredictiveBackHandler { progress ->
            try {
                progress.collect { }
                selectedTabIndex = 0
            } catch (_: CancellationException) {
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpanded = maxWidth >= 600.dp
            val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

            val contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = statusTop + 14.dp,
                bottom = if (isExpanded) navBottom + 24.dp else navBottom + 104.dp
            )

            val spatialOffset = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
            val effectsFloat = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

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
                                onClick = { selectedTabIndex = idx },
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
                                health = health,
                                sleepMetrics = sleepMetrics,
                                config = config,
                                selectedMetric = selectedMetric,
                                onSelectMetric = viewModel::selectChartMetric,
                                onOpenChargingScreen = { viewModel.toggleChargingScreenPreview(true) },
                                onToggleOverlay = onToggleOverlay,
                                contentPadding = contentPadding
                            )
                            VoltTab.HEALTH -> HealthScreen(
                                health = health,
                                snapshot = snapshot,
                                config = config,
                                onToggleDualCell = { enabled ->
                                    viewModel.updateConfig { it.copy(dualCellBattery = enabled) }
                                },
                                contentPadding = contentPadding
                            )
                            VoltTab.USAGE -> UsageScreen(
                                usage = usage,
                                sleepMetrics = sleepMetrics,
                                onRequestUsagePermission = onRequestUsagePermission,
                                onRefresh = viewModel::refreshUsage,
                                contentPadding = contentPadding
                            )
                            VoltTab.HISTORY -> HistoryScreen(
                                sessions = sessions,
                                filter = historyFilter,
                                config = config,
                                onSelectFilter = viewModel::selectHistoryFilter,
                                onExportPdf = viewModel::exportPdfReport,
                                onExportCsv = viewModel::exportCsv,
                                onExportJson = viewModel::exportJsonBackup,
                                contentPadding = contentPadding
                            )
                            VoltTab.ALARMS -> AlarmsSettingsScreen(
                                config = config,
                                onUpdateConfig = viewModel::updateConfig,
                                onToggleOverlayPermission = onToggleOverlay,
                                contentPadding = contentPadding
                            )
                        }
                    }

                    // Persistent Floating Material 3 Expressive Pill Dock (Compact / Phone)
                    if (!isExpanded) {
                        ExpressiveFloatingNavDock(
                            selectedIndex = selectedTabIndex,
                            onSelect = { selectedTabIndex = it },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 14.dp)
                                .padding(bottom = navBottom + 12.dp)
                        )
                    }
                }
            }

            // Full-Screen Ambient Charging Overlay with Expressive Scale+Fade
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
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveFloatingNavDock(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VoltTab.entries.forEachIndexed { idx, tab ->
                val isSelected = idx == selectedIndex
                val interaction = remember { MutableInteractionSource() }
                val isPressed by interaction.collectIsPressedAsState()

                val pillBg by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                    label = "dock_pill_bg"
                )
                val iconTint by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                    label = "dock_tint"
                )
                val pressScale by animateFloatAsState(
                    targetValue = if (isPressed) 0.91f else 1f,
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                    label = "dock_press"
                )
                val corner by animateDpAsState(
                    targetValue = if (isSelected) 28.dp else 16.dp,
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                    label = "dock_corner"
                )
                val slotWeight by animateFloatAsState(
                    targetValue = if (isSelected) 1.25f else 1f,
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                    label = "dock_weight"
                )

                Column(
                    modifier = Modifier
                        .weight(slotWeight)
                        .graphicsLayer {
                            scaleX = pressScale
                            scaleY = pressScale
                        }
                        .clip(RoundedCornerShape(corner))
                        .background(pillBg)
                        .clickable(
                            interactionSource = interaction,
                            indication = null
                        ) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(idx)
                        }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = iconTint,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(Modifier.size(2.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = iconTint,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
