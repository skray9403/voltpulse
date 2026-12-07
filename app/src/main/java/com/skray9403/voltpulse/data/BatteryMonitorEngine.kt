package com.skray9403.voltpulse.data

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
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

    private val _dailyBars = MutableStateFlow<List<DailyHistoryBar>>(emptyList())
    val dailyBars: StateFlow<List<DailyHistoryBar>> = _dailyBars.asStateFlow()

    private val _health = MutableStateFlow(BatteryHealthReport())
    val health: StateFlow<BatteryHealthReport> = _health.asStateFlow()

    private val _sleepMetrics = MutableStateFlow(SleepMetrics())
    val sleepMetrics: StateFlow<SleepMetrics> = _sleepMetrics.asStateFlow()

    private val _activeSession = MutableStateFlow(ActiveSessionStats())
    val activeSession: StateFlow<ActiveSessionStats> = _activeSession.asStateFlow()

    private val _alarmEvents = MutableSharedFlow<BatteryAlarmEvent>(extraBufferCapacity = 8)
    val alarmEvents: SharedFlow<BatteryAlarmEvent> = _alarmEvents.asSharedFlow()

    private var started = false
    private var lastSampleSavedMs = 0L
    private var lastIntegrateTimeMs = 0L
    private var lastTickMs = SystemClock.elapsedRealtime()
    private var screenOnMsAccum = 0L
    private var screenOffMsAccum = 0L
    private var initialDeepSleepMs = (SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()).coerceAtLeast(0L)

    // Active session state (hardware CHARGE_COUNTER + real elapsed-time fallback)
    private var activeIsCharging: Boolean? = null
    private var sessionStartMs = 0L
    private var sessionStartLevel = 0
    private var sessionStartChargeCounterMah = 0f
    private var sessionIntegratedMah = 0f
    private var sessionScreenOnMs = 0L
    private var sessionScreenOnMah = 0f
    private var sessionScreenOffMs = 0L
    private var sessionScreenOffMah = 0f
    private var sessionCurrentSum = 0f
    private var sessionCurrentCount = 0
    private var sessionPeakCurrentMa = 0f
    private var sessionPeakWatts = 0f
    private var sessionPeakTempC = 0f
    private var sessionMinTempC = 99f
    private var sessionChargerType = ChargerType.NONE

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
        if (sticky != null) {
            scope.launch { sampleNow(sticky) }
        }

        scope.launch {
            reloadFromDb()
            while (isActive) {
                val cfg = settingsStore.config.value
                delay((cfg.notificationRefreshSec.coerceIn(1, 15) * 1000L))
                if (cfg.dontUpdateScreenOff && !powerManager.isInteractive) continue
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
        _dailyBars.value = database.get10DayHistoryBars()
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

    /**
     * Reads Pixel / Android 14-17 internal BatteryManager HAL properties safely.
     * Falls back cleanly to nulls on phones that don't expose these properties.
     */
    private fun readPixelHardwareHealth(systemCycleCount: Int?): PixelHardwareHealth {
        val hasBatteryStats = appContext.checkSelfPermission(android.Manifest.permission.BATTERY_STATS) ==
            PackageManager.PERMISSION_GRANTED

        // BATTERY_PROPERTY_STATE_OF_HEALTH = 10 (public on Android 16+, BATTERY_STATS on 14-15)
        val soh: Int? = runCatching {
            val v = batteryManager.getIntProperty(PROP_STATE_OF_HEALTH)
            if (v in 1..105) v else null
        }.getOrNull()

        // BATTERY_PROPERTY_MANUFACTURING_DATE = 7 (epoch seconds)
        val mfgDate: Long? = runCatching {
            val v = batteryManager.getLongProperty(PROP_MANUFACTURING_DATE)
            if (v > 1_262_304_000L && v < 2_524_608_000L) v else null
        }.getOrNull()

        // BATTERY_PROPERTY_FIRST_USAGE_DATE = 8 (epoch seconds)
        val firstUse: Long? = runCatching {
            val v = batteryManager.getLongProperty(PROP_FIRST_USAGE_DATE)
            if (v > 1_262_304_000L && v < 2_524_608_000L) v else null
        }.getOrNull()

        // BATTERY_PROPERTY_CHARGING_POLICY = 9
        val policyLabel: String? = runCatching {
            when (batteryManager.getIntProperty(PROP_CHARGING_POLICY)) {
                1 -> "Default"
                2 -> "Adaptive (Always On)"
                3 -> "Adaptive Charging"
                4 -> "Long-Life (80% Limit)"
                else -> null
            }
        }.getOrNull()

        return PixelHardwareHealth(
            stateOfHealthPct = soh,
            manufacturingDateSec = mfgDate,
            firstUsageDateSec = firstUse,
            chargingPolicyLabel = policyLabel,
            cycleCount = systemCycleCount,
            hasBatteryStatsPermission = hasBatteryStats
        )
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

        val pixelHealth = readPixelHardwareHealth(cycleCount)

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
            pixelHealth = pixelHealth,
            isScreenOn = screenOn,
            timestampMs = nowMs
        )
        _snapshot.value = snap

        trackSession(snap)
        recomputeHealth(_sessions.value)
        updateSleepAndEstimates(snap)
        evaluateAlarms(snap, cfg)

        val lastPersisted = _samples.value.lastOrNull()
        if (nowMs - lastSampleSavedMs >= 15_000L || lastPersisted == null || lastPersisted.level != level) {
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

        val dtMs = (snap.timestampMs - lastIntegrateTimeMs).coerceIn(0L, 120_000L)
        lastIntegrateTimeMs = snap.timestampMs

        if (prevState != chargingNow) {
            val durationMs = (snap.timestampMs - sessionStartMs).coerceAtLeast(0L)
            val levelSpan = abs(snap.level - sessionStartLevel)
            if (durationMs >= 120_000L || levelSpan >= 2) {
                val hardwareDeltaMah = if (sessionStartChargeCounterMah > 0f && snap.chargeCounterMah > 0f) {
                    abs(snap.chargeCounterMah - sessionStartChargeCounterMah)
                } else 0f
                val finalMah = if (hardwareDeltaMah > 10f) hardwareDeltaMah else sessionIntegratedMah
                val avgMa = if (sessionCurrentCount > 0) sessionCurrentSum / sessionCurrentCount else 0f
                val score = if (prevState) {
                    BatteryAnalyticsCalculator.computeChargeScore(
                        endLevel = snap.level,
                        peakTempC = sessionPeakTempC,
                        peakWatts = sessionPeakWatts
                    )
                } else 100

                val finished = ChargeSession(
                    isCharging = prevState,
                    startTimeMs = sessionStartMs,
                    endTimeMs = snap.timestampMs,
                    startLevel = sessionStartLevel,
                    endLevel = snap.level,
                    deltaMah = finalMah,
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
                    _dailyBars.value = database.get10DayHistoryBars()
                    recomputeHealth(updated)
                }
            }
            resetSession(snap)
            firedChargeLimit = false
            firedFullCharge = false
        } else {
            // Real elapsed-time current integration (accurate even in Doze/screen-off)
            val stepMah = abs(snap.currentNowMa) * (dtMs / 3_600_000f)
            sessionIntegratedMah += stepMah
            if (snap.isScreenOn) {
                sessionScreenOnMs += dtMs
                sessionScreenOnMah += stepMah
            } else {
                sessionScreenOffMs += dtMs
                sessionScreenOffMah += stepMah
            }
            sessionCurrentSum += abs(snap.currentNowMa)
            sessionCurrentCount += 1
            if (abs(snap.currentNowMa) > sessionPeakCurrentMa) sessionPeakCurrentMa = abs(snap.currentNowMa)
            if (snap.powerWatts > sessionPeakWatts) sessionPeakWatts = snap.powerWatts
            if (snap.temperatureC > sessionPeakTempC) sessionPeakTempC = snap.temperatureC
            if (snap.temperatureC in 1f..sessionMinTempC) sessionMinTempC = snap.temperatureC

            val durationMs = (snap.timestampMs - sessionStartMs).coerceAtLeast(1L)
            val hwDelta = if (sessionStartChargeCounterMah > 0f && snap.chargeCounterMah > 0f) {
                abs(snap.chargeCounterMah - sessionStartChargeCounterMah)
            } else 0f
            val bestMah = if (hwDelta > 5f) hwDelta else sessionIntegratedMah
            val deltaPct = snap.level - sessionStartLevel
            val hours = (durationMs / 3_600_000f).coerceAtLeast(1f / 3600f)
            val avgMa = if (sessionCurrentCount > 0) sessionCurrentSum / sessionCurrentCount else abs(snap.currentNowMa)

            _activeSession.value = ActiveSessionStats(
                isCharging = chargingNow,
                startTimeMs = sessionStartMs,
                durationMs = durationMs,
                deltaPct = deltaPct,
                deltaMah = bestMah,
                ratePctPerHr = abs(deltaPct) / hours,
                avgCurrentMa = avgMa,
                screenOnMs = sessionScreenOnMs,
                screenOnMah = sessionScreenOnMah,
                screenOffMs = sessionScreenOffMs,
                screenOffMah = sessionScreenOffMah,
                peakWatts = sessionPeakWatts,
                peakTempC = sessionPeakTempC,
                currentScore = if (chargingNow) {
                    BatteryAnalyticsCalculator.computeChargeScore(snap.level, sessionPeakTempC, sessionPeakWatts)
                } else 100
            )
        }
    }

    private fun resetSession(snap: BatterySnapshot) {
        activeIsCharging = snap.isCharging
        sessionStartMs = snap.timestampMs
        lastIntegrateTimeMs = snap.timestampMs
        sessionStartLevel = snap.level
        sessionStartChargeCounterMah = snap.chargeCounterMah
        sessionIntegratedMah = 0f
        sessionScreenOnMs = 0L
        sessionScreenOnMah = 0f
        sessionScreenOffMs = 0L
        sessionScreenOffMah = 0f
        sessionCurrentSum = abs(snap.currentNowMa)
        sessionCurrentCount = 1
        sessionPeakCurrentMa = abs(snap.currentNowMa)
        sessionPeakWatts = snap.powerWatts
        sessionPeakTempC = snap.temperatureC
        sessionMinTempC = snap.temperatureC
        sessionChargerType = snap.chargerType
        _activeSession.value = ActiveSessionStats(
            isCharging = snap.isCharging,
            startTimeMs = snap.timestampMs,
            peakWatts = snap.powerWatts,
            peakTempC = snap.temperatureC
        )
    }

    private fun recomputeHealth(sessions: List<ChargeSession>) {
        val design = getDesignCapacityMah()
        val snap = _snapshot.value
        _health.value = BatteryAnalyticsCalculator.estimateHealthReport(
            designCapacityMah = design,
            sessions = sessions,
            systemCycleCount = snap.systemCycleCount,
            pixelHealth = snap.pixelHealth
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

    companion object {
        // Android 14-17 AOSP BatteryManager internal/public property IDs
        private const val PROP_MANUFACTURING_DATE = 7
        private const val PROP_FIRST_USAGE_DATE = 8
        private const val PROP_CHARGING_POLICY = 9
        private const val PROP_STATE_OF_HEALTH = 10
    }
}
