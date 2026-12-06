package com.skray9403.voltpulse.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.skray9403.voltpulse.VoltPulseApp
import com.skray9403.voltpulse.data.AlarmConfig
import com.skray9403.voltpulse.data.BatteryHealthReport
import com.skray9403.voltpulse.data.BatterySnapshot
import com.skray9403.voltpulse.data.ChargeSession
import com.skray9403.voltpulse.data.SleepMetrics
import com.skray9403.voltpulse.data.TelemetrySample
import com.skray9403.voltpulse.data.UsageSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class TelemetryChartMetric(val label: String, val unit: String) {
    CURRENT("Current", "mA"),
    POWER("Power", "W"),
    TEMP("Temp", "°C"),
    LEVEL("Level", "%")
}

enum class HistoryFilter(val label: String) {
    ALL("All"),
    CHARGING("Charges"),
    DISCHARGING("Discharges")
}

class VoltPulseViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VoltPulseApp

    val snapshot: StateFlow<BatterySnapshot> = app.monitorEngine.snapshot
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BatterySnapshot())

    val samples: StateFlow<List<TelemetrySample>> = app.monitorEngine.samples
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sessions: StateFlow<List<ChargeSession>> = app.monitorEngine.sessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val health: StateFlow<BatteryHealthReport> = app.monitorEngine.health
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BatteryHealthReport())

    val sleepMetrics: StateFlow<SleepMetrics> = app.monitorEngine.sleepMetrics
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SleepMetrics())

    val config: StateFlow<AlarmConfig> = app.settingsStore.config
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlarmConfig())

    private val _usage = MutableStateFlow(
        UsageSnapshot(
            hasUsagePermission = false,
            apps = emptyList(),
            hasDumpPermission = false,
            wakelocks = emptyList()
        )
    )
    val usage: StateFlow<UsageSnapshot> = _usage.asStateFlow()

    private val _selectedMetric = MutableStateFlow(TelemetryChartMetric.CURRENT)
    val selectedMetric: StateFlow<TelemetryChartMetric> = _selectedMetric.asStateFlow()

    private val _historyFilter = MutableStateFlow(HistoryFilter.ALL)
    val historyFilter: StateFlow<HistoryFilter> = _historyFilter.asStateFlow()

    private val _showChargingScreen = MutableStateFlow(false)
    val showChargingScreen: StateFlow<Boolean> = _showChargingScreen.asStateFlow()

    init {
        refreshUsage()
    }

    fun selectChartMetric(metric: TelemetryChartMetric) {
        _selectedMetric.value = metric
    }

    fun selectHistoryFilter(filter: HistoryFilter) {
        _historyFilter.value = filter
    }

    fun toggleChargingScreenPreview(show: Boolean) {
        _showChargingScreen.value = show
    }

    fun refreshUsage() {
        viewModelScope.launch {
            _usage.value = app.usageRepository.loadUsageAndWakelocks(health.value.estimatedCapacityMah)
        }
    }

    fun updateConfig(transform: (AlarmConfig) -> AlarmConfig) {
        app.settingsStore.update(transform)
        app.monitorEngine.reloadFromDb()
    }

    fun exportCsv() = app.exportManager.exportCsvAndShare()
    fun exportJsonBackup() = app.exportManager.exportJsonBackupAndShare()
    fun exportPdfReport() = app.exportManager.exportPdfReportAndShare(health.value, snapshot.value)
}
