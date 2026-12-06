package com.skray9403.voltpulse

import android.app.Application
import com.skray9403.voltpulse.data.BatteryDatabase
import com.skray9403.voltpulse.data.BatteryMonitorEngine
import com.skray9403.voltpulse.data.ExportManager
import com.skray9403.voltpulse.data.SettingsStore
import com.skray9403.voltpulse.data.UsageAndWakelockRepository

class VoltPulseApp : Application() {
    lateinit var database: BatteryDatabase
        private set
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var monitorEngine: BatteryMonitorEngine
        private set
    lateinit var usageRepository: UsageAndWakelockRepository
        private set
    lateinit var exportManager: ExportManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = BatteryDatabase(this)
        settingsStore = SettingsStore(this)
        monitorEngine = BatteryMonitorEngine(this, database, settingsStore)
        usageRepository = UsageAndWakelockRepository(this)
        exportManager = ExportManager(this, database)
        monitorEngine.start()
    }
}
