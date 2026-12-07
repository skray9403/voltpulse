package com.skray9403.voltpulse.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.skray9403.voltpulse.VoltPulseApp
import com.skray9403.voltpulse.data.ActiveSessionStats
import com.skray9403.voltpulse.data.AlarmConfig
import com.skray9403.voltpulse.data.AppHistoricalUsage
import com.skray9403.voltpulse.data.BatteryHealthReport
import com.skray9403.voltpulse.data.BatterySnapshot
import com.skray9403.voltpulse.data.ChargeSession
import com.skray9403.voltpulse.data.DailyHistoryBar
import com.skray9403.voltpulse.data.SleepMetrics
import com.skray9403.voltpulse.data.TelemetrySample
import com.skray9403.voltpulse.data.UsageSnapshot
import com.skray9403.voltpulse.data.WakelockActionResult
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
    VOLTAGE("Voltage", "mV")
}

enum class ChartTimeWindow(val label: String, val durationMs: Long) {
    M1("1m", 60_000L),
    M10("10m", 10 * 60_000L),
    H1("1h", 60 * 60_000L),
    H6("6h", 6 * 60 * 60_000L)
}

enum class UsageWindow(val label: String, val days: Int) {
    CURRENT("Current", 1),
    WEEK("Week", 7),
    MONTH("Month", 30)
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

    val dailyBars: StateFlow<List<DailyHistoryBar>> = app.monitorEngine.dailyBars
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeSession: StateFlow<ActiveSessionStats> = app.monitorEngine.activeSession
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActiveSessionStats())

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

    private val _chartWindow = MutableStateFlow(ChartTimeWindow.M10)
    val chartWindow: StateFlow<ChartTimeWindow> = _chartWindow.asStateFlow()

    private val _usageWindow = MutableStateFlow(UsageWindow.CURRENT)
    val usageWindow: StateFlow<UsageWindow> = _usageWindow.asStateFlow()

    private val _historyFilter = MutableStateFlow(HistoryFilter.ALL)
    val historyFilter: StateFlow<HistoryFilter> = _historyFilter.asStateFlow()

    private val _showChargingScreen = MutableStateFlow(false)
    val showChargingScreen: StateFlow<Boolean> = _showChargingScreen.asStateFlow()

    private val _detailMetric = MutableStateFlow<TelemetryChartMetric?>(null)
    val detailMetric: StateFlow<TelemetryChartMetric?> = _detailMetric.asStateFlow()

    private val _wakelockActionFeedback = MutableStateFlow<WakelockActionResult?>(null)
    val wakelockActionFeedback: StateFlow<WakelockActionResult?> = _wakelockActionFeedback.asStateFlow()

    private val _selectedAppHistory = MutableStateFlow<AppHistoricalUsage?>(null)
    val selectedAppHistory: StateFlow<AppHistoricalUsage?> = _selectedAppHistory.asStateFlow()

    init {
        refreshUsage()
    }

    fun selectChartMetric(metric: TelemetryChartMetric) {
        _selectedMetric.value = metric
    }

    fun openTelemetryDetail(metric: TelemetryChartMetric) {
        _selectedMetric.value = metric
        _detailMetric.value = metric
    }

    fun closeTelemetryDetail() {
        _detailMetric.value = null
    }

    fun selectChartWindow(window: ChartTimeWindow) {
        _chartWindow.value = window
    }

    fun selectUsageWindow(window: UsageWindow) {
        _usageWindow.value = window
        refreshUsage()
    }

    fun selectHistoryFilter(filter: HistoryFilter) {
        _historyFilter.value = filter
    }

    fun toggleChargingScreenPreview(show: Boolean) {
        _showChargingScreen.value = show
    }

    fun refreshUsage() {
        viewModelScope.launch {
            _usage.value = app.usageRepository.loadUsageAndWakelocks(
                estimatedCapacityMah = health.value.estimatedCapacityMah,
                windowDays = _usageWindow.value.days
            )
        }
    }

    fun revokeWakelock(packageName: String) {
        viewModelScope.launch {
            val res = app.usageRepository.revokeWakelock(packageName)
            _wakelockActionFeedback.value = res
            if (res.executedDirectly) refreshUsage()
        }
    }

    fun restoreWakelock(packageName: String) {
        viewModelScope.launch {
            val res = app.usageRepository.restoreWakelock(packageName)
            _wakelockActionFeedback.value = res
            if (res.executedDirectly) refreshUsage()
        }
    }

    fun forceStopApp(packageName: String) {
        viewModelScope.launch {
            val res = app.usageRepository.forceStopPackage(packageName)
            _wakelockActionFeedback.value = res
            if (res.executedDirectly) refreshUsage()
        }
    }

    fun clearWakelockFeedback() {
        _wakelockActionFeedback.value = null
    }

    fun loadAppHistory(packageName: String) {
        _selectedAppHistory.value = null
        viewModelScope.launch {
            _selectedAppHistory.value = app.usageRepository.loadAppHistoricalUsage(
                packageName = packageName,
                estimatedCapacityMah = health.value.estimatedCapacityMah
            )
        }
    }

    fun clearAppHistory() {
        _selectedAppHistory.value = null
    }

    fun updateConfig(transform: (AlarmConfig) -> AlarmConfig) {
        app.settingsStore.update(transform)
        app.monitorEngine.reloadFromDb()
    }

    fun exportCsv() = app.exportManager.exportCsvAndShare()
    fun exportJsonBackup() = app.exportManager.exportJsonBackupAndShare()
    fun exportPdfReport() = app.exportManager.exportPdfReportAndShare(health.value, snapshot.value)
}
