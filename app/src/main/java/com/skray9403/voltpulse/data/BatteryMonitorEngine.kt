package com.skray9403.voltpulse.data

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.abs

data class BatteryAlarmEvent(
    val title: String,
    val message: String,
    val severity: String
)

class BatteryMonitorEngine(
    private val context: Context,
    private val database: BatteryDatabase,
    private val settingsStore: SettingsStore
) {
    private val appContext = context.applicationContext
    private val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _snapshot = MutableStateFlow(BatterySnapshot())
    val snapshot: StateFlow<BatterySnapshot> = _snapshot.asStateFlow()

    private val _samples = MutableStateFlow<List<TelemetrySample>>(emptyList())
    val samples: StateFlow<List<TelemetrySample>> = _samples.asStateFlow()

    private val _sessions = MutableStateFlow<List<ChargeSession>>(emptyList())
    val sessions: StateFlow<List<ChargeSession>> = _sessions.asStateFlow()

    private val _health = MutableStateFlow(BatteryHealthReport())
    val health: StateFlow<BatteryHealthReport> = _health.asStateFlow()

    private val _sleepMetrics = MutableStateFlow(SleepMetrics())
    val sleepMetrics: StateFlow<SleepMetrics> = _sleepMetrics.asStateFlow()

    private val _alarmEvents = MutableSharedFlow<BatteryAlarmEvent>(extraBufferCapacity = 8)
    val alarmEvents: SharedFlow<BatteryAlarmEvent> = _alarmEvents.asSharedFlow()

    private var started = false
    private var lastSampleSavedMs = 0L
    private var lastTickMs = SystemClock.elapsedRealtime()
    private var screenOnMsAccum = 0L
    private var screenOffMsAccum = 0L
    private var initialDeepSleepMs = (SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()).coerceAtLeast(0L)

    // Active session accumulator
    private var activeIsCharging: Boolean? = null
    private var sessionStartMs = 0L
    private var sessionStartLevel = 0
    private var sessionMahAccum = 0f
    private var sessionCurrentSum = 0f
    private var sessionCurrentCount = 0
    private var sessionPeakCurrentMa = 0f
    private var sessionPeakWatts = 0f
    private var sessionPeakTempC = 0f
    private var sessionMinTempC = 99f
    private var sessionChargerType = ChargerType.NONE

    // Alarm cooldown tracking
    private var firedChargeLimit = false
    private var firedFullCharge = false
    private var firedLowBattery = false
    private var lastTempAlarmMs = 0L

    private val detectedDesignCapacityMah: Int by lazy { readDesignCapacityFromPowerProfile() }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_BATTERY_CHANGED -> sampleNow(intent)
                Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF -> updateScreenCounters()
            }
        }
    }

    fun start() {
        if (started) return
        started = true

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        val sticky = appContext.registerReceiver(receiver, filter)
        if (sticky != null) sampleNow(sticky)

        scope.launch {
            reloadFromDb()
            while (isActive) {
                delay(2_000L)
                val latestIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                if (latestIntent != null) {
                    sampleNow(latestIntent)
                }
            }
        }
    }

    fun reloadFromDb() {
        val loadedSamples = database.getRecentSamples()
        val loadedSessions = database.getAllSessions()
        _samples.value = loadedSamples
        _sessions.value = loadedSessions
        recomputeHealth(loadedSessions)
    }

    fun getDesignCapacityMah(): Int {
        val override = settingsStore.config.value.designCapacityOverrideMah
        return if (override in 1500..20000) override else detectedDesignCapacityMah
    }

    private fun updateScreenCounters() {
        val now = SystemClock.elapsedRealtime()
        val delta = (now - lastTickMs).coerceAtLeast(0L)
        lastTickMs = now
        if (powerManager.isInteractive) {
            screenOnMsAccum += delta
        } else {
            screenOffMsAccum += delta
        }
    }

    private fun sampleNow(intent: Intent) {
        updateScreenCounters()
        val nowMs = System.currentTimeMillis()
        val cfg = settingsStore.config.value

        val rawLevel = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val level = if (rawLevel >= 0) ((rawLevel * 100f) / scale).toInt().coerceIn(0, 100) else _snapshot.value.level

        val statusInt = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val status = when (statusInt) {
            BatteryManager.BATTERY_STATUS_CHARGING -> ChargeStatus.CHARGING
            BatteryManager.BATTERY_STATUS_DISCHARGING -> ChargeStatus.DISCHARGING
            BatteryManager.BATTERY_STATUS_FULL -> ChargeStatus.FULL
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> ChargeStatus.NOT_CHARGING
            else -> ChargeStatus.UNKNOWN
        }

        val pluggedInt = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val chargerType = when (pluggedInt) {
            BatteryManager.BATTERY_PLUGGED_AC -> ChargerType.AC
            BatteryManager.BATTERY_PLUGGED_USB -> ChargerType.USB
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> ChargerType.WIRELESS
            BatteryManager.BATTERY_PLUGGED_DOCK -> ChargerType.DOCK
            else -> ChargerType.NONE
        }

        val voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
        val tempC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        val technology = intent.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "Li-ion"
        val healthInt = intent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_GOOD)
        val healthLabel = when (healthInt) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Unknown"
        }

        val cycleCount: Int? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val raw = intent.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)
            if (raw >= 0) raw else null
        } else {
            null
        }

        // Normalize currentNow (Android reports microamps on most devices, milliamps on a few OEMs)
        val rawCurrentNow = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val rawCurrentAvg = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
        val cellMultiplier = if (cfg.dualCellBattery) 2f else 1f
        val currentMa = normalizeCurrentToMa(rawCurrentNow, status == ChargeStatus.CHARGING) * cellMultiplier
        val currentAvgMa = normalizeCurrentToMa(rawCurrentAvg, status == ChargeStatus.CHARGING) * cellMultiplier

        val chargeCounterUah = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val chargeCounterMah = if (chargeCounterUah > 0) (chargeCounterUah / 1000f) * cellMultiplier else 0f

        val powerWatts = (abs(currentMa) * voltageMv) / 1_000_000f
        val screenOn = powerManager.isInteractive

        val snap = BatterySnapshot(
            level = level,
            status = status,
            chargerType = chargerType,
            currentNowMa = currentMa,
            currentAvgMa = currentAvgMa,
            voltageMv = voltageMv,
            powerWatts = powerWatts,
            temperatureC = tempC,
            technology = technology,
            systemHealthLabel = healthLabel,
            chargeCounterMah = chargeCounterMah,
            systemCycleCount = cycleCount,
            isScreenOn = screenOn,
            timestampMs = nowMs
        )
        _snapshot.value = snap

        trackSession(snap)
        updateSleepAndEstimates(snap)
        evaluateAlarms(snap, cfg)

        // Persist time-series sample every 30 seconds or on level change
        val lastPersisted = _samples.value.lastOrNull()
        if (nowMs - lastSampleSavedMs >= 30_000L || lastPersisted == null || lastPersisted.level != level) {
            lastSampleSavedMs = nowMs
            val sample = TelemetrySample(
                timestampMs = nowMs,
                level = level,
                currentMa = currentMa,
                powerWatts = powerWatts,
                voltageMv = voltageMv,
                temperatureC = tempC,
                isCharging = snap.isCharging,
                isScreenOn = screenOn
            )
            scope.launch {
                database.insertSample(sample)
                _samples.value = database.getRecentSamples()
            }
        }
    }

    private fun normalizeCurrentToMa(raw: Int, isCharging: Boolean): Float {
        if (raw == Int.MIN_VALUE || raw == 0) return 0f
        val mag = abs(raw).toFloat()
        val ma = if (mag > 10_000f) mag / 1000f else mag
        return if (isCharging) ma else -ma
    }

    private fun trackSession(snap: BatterySnapshot) {
        val chargingNow = snap.isCharging
        val prevState = activeIsCharging
        if (prevState == null) {
            resetSession(snap)
            return
        }

        if (prevState != chargingNow) {
            // Finalize previous session if it lasted >= 2 minutes or changed >= 2%
            val durationMs = snap.timestampMs - sessionStartMs
            val levelSpan = abs(snap.level - sessionStartLevel)
            if (durationMs >= 120_000L || levelSpan >= 2) {
                val avgMa = if (sessionCurrentCount > 0) sessionCurrentSum / sessionCurrentCount else 0f
                val score = if (prevState) {
                    BatteryAnalyticsCalculator.computeChargeScore(
                        endLevel = snap.level,
                        peakTempC = sessionPeakTempC,
                        peakWatts = sessionPeakWatts
                    )
                } else {
                    100
                }
                val finished = ChargeSession(
                    isCharging = prevState,
                    startTimeMs = sessionStartMs,
                    endTimeMs = snap.timestampMs,
                    startLevel = sessionStartLevel,
                    endLevel = snap.level,
                    deltaMah = sessionMahAccum,
                    avgCurrentMa = avgMa,
                    peakCurrentMa = sessionPeakCurrentMa,
                    peakWatts = sessionPeakWatts,
                    peakTempC = sessionPeakTempC,
                    minTempC = if (sessionMinTempC < 90f) sessionMinTempC else snap.temperatureC,
                    chargerType = sessionChargerType,
                    chargeScore = score
                )
                scope.launch {
                    database.insertSession(finished)
                    val updated = database.getAllSessions()
                    _sessions.value = updated
                    recomputeHealth(updated)
                }
            }
            resetSession(snap)
            firedChargeLimit = false
            firedFullCharge = false
        } else {
            // Integrate mAh over ~2s interval: mA * (2 / 3600)
            sessionMahAccum += abs(snap.currentNowMa) * (2f / 3600f)
            sessionCurrentSum += abs(snap.currentNowMa)
            sessionCurrentCount += 1
            if (abs(snap.currentNowMa) > sessionPeakCurrentMa) sessionPeakCurrentMa = abs(snap.currentNowMa)
            if (snap.powerWatts > sessionPeakWatts) sessionPeakWatts = snap.powerWatts
            if (snap.temperatureC > sessionPeakTempC) sessionPeakTempC = snap.temperatureC
            if (snap.temperatureC in 1f..sessionMinTempC) sessionMinTempC = snap.temperatureC
        }
    }

    private fun resetSession(snap: BatterySnapshot) {
        activeIsCharging = snap.isCharging
        sessionStartMs = snap.timestampMs
        sessionStartLevel = snap.level
        sessionMahAccum = 0f
        sessionCurrentSum = abs(snap.currentNowMa)
        sessionCurrentCount = 1
        sessionPeakCurrentMa = abs(snap.currentNowMa)
        sessionPeakWatts = snap.powerWatts
        sessionPeakTempC = snap.temperatureC
        sessionMinTempC = snap.temperatureC
        sessionChargerType = snap.chargerType
    }

    private fun recomputeHealth(sessions: List<ChargeSession>) {
        val design = getDesignCapacityMah()
        _health.value = BatteryAnalyticsCalculator.estimateHealthReport(
            designCapacityMah = design,
            sessions = sessions,
            systemCycleCount = _snapshot.value.systemCycleCount
        )
    }

    private fun updateSleepAndEstimates(snap: BatterySnapshot) {
        val currentDeepSleep = ((SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()) - initialDeepSleepMs)
            .coerceAtLeast(0L)
        val screenOff = screenOffMsAccum.coerceAtLeast(currentDeepSleep)
        val awakeOff = (screenOff - currentDeepSleep).coerceAtLeast(0L)
        val estCap = _health.value.estimatedCapacityMah.coerceAtLeast(1500)

        val avgDischargeMa = _samples.value
            .filter { !it.isCharging && abs(it.currentMa) > 10f }
            .takeLast(30)
            .map { abs(it.currentMa) }
            .takeIf { it.isNotEmpty() }
            ?.average()?.toFloat()
            ?: abs(snap.currentNowMa).coerceAtLeast(180f)

        val timeToFull = if (snap.isCharging) {
            BatteryAnalyticsCalculator.estimateTimeToFullMs(snap.level, estCap, snap.currentNowMa)
        } else 0L

        val timeRemaining = if (!snap.isCharging) {
            BatteryAnalyticsCalculator.estimateRemainingDischargeMs(snap.level, estCap, avgDischargeMa)
        } else 0L

        val screenOnDrainPct = (avgDischargeMa / estCap) * 100f
        val screenOffDrainPct = (screenOnDrainPct * 0.14f).coerceIn(0.2f, 4.5f)

        _sleepMetrics.value = SleepMetrics(
            screenOnMs = screenOnMsAccum,
            screenOffMs = screenOff,
            deepSleepMs = currentDeepSleep,
            awakeScreenOffMs = awakeOff,
            screenOnDrainPctPerHr = screenOnDrainPct,
            screenOffDrainPctPerHr = screenOffDrainPct,
            overnightDropPct = computeOvernightDrop(),
            estimatedTimeRemainingMs = timeRemaining,
            estimatedTimeToFullMs = timeToFull
        )
    }

    private fun computeOvernightDrop(): Int? {
        val samples = _samples.value
        if (samples.size < 4) return null
        val cal = Calendar.getInstance()
        val nightSamples = samples.filter {
            cal.timeInMillis = it.timestampMs
            val hr = cal.get(Calendar.HOUR_OF_DAY)
            (hr >= 23 || hr < 7) && !it.isCharging
        }
        if (nightSamples.size < 2) return null
        return (nightSamples.first().level - nightSamples.last().level).coerceAtLeast(0)
    }

    private fun evaluateAlarms(snap: BatterySnapshot, cfg: AlarmConfig) {
        if (cfg.quietHoursEnabled && isQuietHour(cfg.quietStartHour, cfg.quietEndHour)) return

        if (cfg.chargeLimitAlarm && snap.isCharging && snap.level >= cfg.chargeLimitPercent && !firedChargeLimit) {
            firedChargeLimit = true
            _alarmEvents.tryEmit(
                BatteryAlarmEvent(
                    title = "Charge Limit Reached (${snap.level}%)",
                    message = "Unplug your charger to reduce long-term battery wear.",
                    severity = "INFO"
                )
            )
        }
        if (cfg.fullChargeAlarm && snap.isCharging && snap.level >= 100 && !firedFullCharge) {
            firedFullCharge = true
            _alarmEvents.tryEmit(
                BatteryAlarmEvent(
                    title = "Battery Fully Charged",
                    message = "100% reached at ${BatteryAnalyticsCalculator.formatTemperature(snap.temperatureC, cfg.useFahrenheit)}.",
                    severity = "INFO"
                )
            )
        }
        if (cfg.lowBatteryAlarm && !snap.isCharging && snap.level <= cfg.lowBatteryPercent && !firedLowBattery) {
            firedLowBattery = true
            _alarmEvents.tryEmit(
                BatteryAlarmEvent(
                    title = "Low Battery (${snap.level}%)",
                    message = "Battery dropped to your ${cfg.lowBatteryPercent}% alert threshold.",
                    severity = "WARN"
                )
            )
        } else if (snap.level > cfg.lowBatteryPercent + 3) {
            firedLowBattery = false
        }

        val now = snap.timestampMs
        if (now - lastTempAlarmMs >= 10 * 60_000L) {
            if (cfg.highTempAlarm && snap.temperatureC >= cfg.highTempC) {
                lastTempAlarmMs = now
                _alarmEvents.tryEmit(
                    BatteryAlarmEvent(
                        title = "High Battery Temperature",
                        message = "Battery reached ${BatteryAnalyticsCalculator.formatTemperature(snap.temperatureC, cfg.useFahrenheit)}.",
                        severity = "CRITICAL"
                    )
                )
            } else if (cfg.lowTempAlarm && snap.temperatureC > 0f && snap.temperatureC <= cfg.lowTempC) {
                lastTempAlarmMs = now
                _alarmEvents.tryEmit(
                    BatteryAlarmEvent(
                        title = "Low Battery Temperature",
                        message = "Battery cooled to ${BatteryAnalyticsCalculator.formatTemperature(snap.temperatureC, cfg.useFahrenheit)}.",
                        severity = "WARN"
                    )
                )
            }
        }
    }

    private fun isQuietHour(startHour: Int, endHour: Int): Boolean {
        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return if (startHour <= endHour) {
            currentHour in startHour until endHour
        } else {
            currentHour >= startHour || currentHour < endHour
        }
    }

    @SuppressLint("PrivateApi")
    private fun readDesignCapacityFromPowerProfile(): Int {
        return runCatching {
            val clazz = Class.forName("com.android.internal.os.PowerProfile")
            val instance = clazz.getConstructor(Context::class.java).newInstance(appContext)
            val method = clazz.getMethod("getBatteryCapacity")
            val cap = (method.invoke(instance) as? Double)?.toInt() ?: 4500
            if (cap in 1500..20000) cap else 4500
        }.getOrDefault(4500)
    }
}
