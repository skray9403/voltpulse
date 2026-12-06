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
        chargingScreenEnabled = prefs.getBoolean("charging_screen_enabled", false),
        themeMode = runCatching {
            AppThemeMode.valueOf(prefs.getString("theme_mode", AppThemeMode.SYSTEM.name) ?: AppThemeMode.SYSTEM.name)
        }.getOrDefault(AppThemeMode.SYSTEM),
        notificationRefreshSec = prefs.getInt("notif_refresh_sec", 2),
        notificationPriority = runCatching {
            NotificationPriorityMode.valueOf(
                prefs.getString("notif_priority", NotificationPriorityMode.DEFAULT.name) ?: NotificationPriorityMode.DEFAULT.name
            )
        }.getOrDefault(NotificationPriorityMode.DEFAULT),
        showOnSecureLockscreen = prefs.getBoolean("show_secure_lockscreen", true),
        dontUpdateScreenOff = prefs.getBoolean("dont_update_screen_off", false),
        showActiveIdleStats = prefs.getBoolean("show_active_idle_stats", true),
        showScreenStats = prefs.getBoolean("show_screen_stats", true),
        showSleepStats = prefs.getBoolean("show_sleep_stats", true),
        showDailyTips = prefs.getBoolean("show_daily_tips", true),
        resetUsageOnUnplug = prefs.getBoolean("reset_usage_on_unplug", false),
        excludeFromRecents = prefs.getBoolean("exclude_from_recents", false),
        lockPortrait = prefs.getBoolean("lock_portrait", false),
        fullChargingReminder = prefs.getBoolean("full_charging_reminder", true),
        startAfterBoot = prefs.getBoolean("start_after_boot", true)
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
            .putString("theme_mode", next.themeMode.name)
            .putInt("notif_refresh_sec", next.notificationRefreshSec)
            .putString("notif_priority", next.notificationPriority.name)
            .putBoolean("show_secure_lockscreen", next.showOnSecureLockscreen)
            .putBoolean("dont_update_screen_off", next.dontUpdateScreenOff)
            .putBoolean("show_active_idle_stats", next.showActiveIdleStats)
            .putBoolean("show_screen_stats", next.showScreenStats)
            .putBoolean("show_sleep_stats", next.showSleepStats)
            .putBoolean("show_daily_tips", next.showDailyTips)
            .putBoolean("reset_usage_on_unplug", next.resetUsageOnUnplug)
            .putBoolean("exclude_from_recents", next.excludeFromRecents)
            .putBoolean("lock_portrait", next.lockPortrait)
            .putBoolean("full_charging_reminder", next.fullChargingReminder)
            .putBoolean("start_after_boot", next.startAfterBoot)
            .apply()
    }
}
