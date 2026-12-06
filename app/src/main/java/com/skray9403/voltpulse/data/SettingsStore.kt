package com.skray9403.voltpulse.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("voltpulse_prefs", Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(load())
    val config: StateFlow<AlarmConfig> = _config.asStateFlow()

    private fun load(): AlarmConfig = AlarmConfig(
        fullChargeAlarm = prefs.getBoolean("full_charge_alarm", true),
        chargeLimitAlarm = prefs.getBoolean("charge_limit_alarm", true),
        chargeLimitPercent = prefs.getInt("charge_limit_percent", 80),
        lowBatteryAlarm = prefs.getBoolean("low_battery_alarm", true),
        lowBatteryPercent = prefs.getInt("low_battery_percent", 20),
        highTempAlarm = prefs.getBoolean("high_temp_alarm", true),
        highTempC = prefs.getFloat("high_temp_c", 42f),
        lowTempAlarm = prefs.getBoolean("low_temp_alarm", false),
        lowTempC = prefs.getFloat("low_temp_c", 5f),
        abnormalDrainAlarm = prefs.getBoolean("abnormal_drain_alarm", true),
        quietHoursEnabled = prefs.getBoolean("quiet_hours_enabled", false),
        quietStartHour = prefs.getInt("quiet_start_hour", 23),
        quietEndHour = prefs.getInt("quiet_end_hour", 7),
        dualCellBattery = prefs.getBoolean("dual_cell_battery", false),
        designCapacityOverrideMah = prefs.getInt("design_capacity_override", 0),
        useFahrenheit = prefs.getBoolean("use_fahrenheit", false),
        persistentNotification = prefs.getBoolean("persistent_notification", true),
        floatingOverlay = prefs.getBoolean("floating_overlay", false),
        chargingScreenEnabled = prefs.getBoolean("charging_screen_enabled", false)
    )

    fun update(transform: (AlarmConfig) -> AlarmConfig) {
        val next = transform(_config.value)
        _config.value = next
        prefs.edit()
            .putBoolean("full_charge_alarm", next.fullChargeAlarm)
            .putBoolean("charge_limit_alarm", next.chargeLimitAlarm)
            .putInt("charge_limit_percent", next.chargeLimitPercent)
            .putBoolean("low_battery_alarm", next.lowBatteryAlarm)
            .putInt("low_battery_percent", next.lowBatteryPercent)
            .putBoolean("high_temp_alarm", next.highTempAlarm)
            .putFloat("high_temp_c", next.highTempC)
            .putBoolean("low_temp_alarm", next.lowTempAlarm)
            .putFloat("low_temp_c", next.lowTempC)
            .putBoolean("abnormal_drain_alarm", next.abnormalDrainAlarm)
            .putBoolean("quiet_hours_enabled", next.quietHoursEnabled)
            .putInt("quiet_start_hour", next.quietStartHour)
            .putInt("quiet_end_hour", next.quietEndHour)
            .putBoolean("dual_cell_battery", next.dualCellBattery)
            .putInt("design_capacity_override", next.designCapacityOverrideMah)
            .putBoolean("use_fahrenheit", next.useFahrenheit)
            .putBoolean("persistent_notification", next.persistentNotification)
            .putBoolean("floating_overlay", next.floatingOverlay)
            .putBoolean("charging_screen_enabled", next.chargingScreenEnabled)
            .apply()
    }
}
