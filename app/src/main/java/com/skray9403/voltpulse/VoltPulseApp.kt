package com.skray9403.voltpulse

import android.app.Application
import com.skray9403.voltpulse.data.BatteryDatabase
import com.skray9403.voltpulse.data.BatteryMonitorEngine
import com.skray9403.voltpulse.data.ExportManager
import com.skray9403.voltpulse.data.SettingsStore
import com.skray9403.voltpulse.data.UsageAndWakelockRepository

class VoltPulseApp : Application() {
    val database: BatteryDatabase by lazy(LazyThreadSafetyMode.NONE) { BatteryDatabase(this) }
    val settingsStore: SettingsStore by lazy(LazyThreadSafetyMode.NONE) { SettingsStore(this) }
    val monitorEngine: BatteryMonitorEngine by lazy(LazyThreadSafetyMode.NONE) {
        BatteryMonitorEngine(this, database, settingsStore)
    }
    val usageRepository: UsageAndWakelockRepository by lazy(LazyThreadSafetyMode.NONE) {
        UsageAndWakelockRepository(this)
    }
    val exportManager: ExportManager by lazy(LazyThreadSafetyMode.NONE) {
        ExportManager(this, database)
    }

    override fun onCreate() {
        super.onCreate()
        monitorEngine.start()
    }
}
