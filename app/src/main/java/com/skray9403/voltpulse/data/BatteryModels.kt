package com.skray9403.voltpulse.data

import androidx.compose.runtime.Immutable
import kotlin.math.abs
import kotlin.math.roundToInt

enum class ChargeStatus(val label: String) {
    CHARGING("Charging"),
    DISCHARGING("Discharging"),
    FULL("Full"),
    NOT_CHARGING("Not Charging"),
    UNKNOWN("Unknown")
}

enum class ChargerType(val label: String) {
    NONE("Battery"),
    AC("AC Adapter"),
    USB("USB Port"),
    WIRELESS("Wireless"),
    DOCK("Dock")
}

enum class HealthConfidence(val label: String) {
    LEARNING("Learning"),
    APPROXIMATE("Approximate"),
    ESTIMATED("Estimated"),
    VERIFIED("Verified")
}

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED Black")
}

enum class NotificationPriorityMode(val label: String) {
    HIGH("High priority"),
    DEFAULT("Default"),
    MINIMAL("Minimal")
}

@Immutable
data class PixelHardwareHealth(
    val stateOfHealthPct: Int? = null,
    val manufacturingDateSec: Long? = null,
    val firstUsageDateSec: Long? = null,
    val chargingPolicyLabel: String? = null,
    val cycleCount: Int? = null,
    val hasBatteryStatsPermission: Boolean = false
) {
    val hasAnyHardwareHealth: Boolean
        get() = stateOfHealthPct != null || manufacturingDateSec != null || firstUsageDateSec != null || cycleCount != null
}

@Immutable
data class BatterySnapshot(
    val level: Int = 0,
    val status: ChargeStatus = ChargeStatus.UNKNOWN,
    val chargerType: ChargerType = ChargerType.NONE,
    val currentNowMa: Float = 0f,
    val currentAvgMa: Float = 0f,
    val voltageMv: Int = 0,
    val powerWatts: Float = 0f,
    val temperatureC: Float = 0f,
    val technology: String = "Li-ion",
    val systemHealthLabel: String = "Good",
    val chargeCounterMah: Float = 0f,
    val systemCycleCount: Int? = null,
    val pixelHealth: PixelHardwareHealth = PixelHardwareHealth(),
    val isScreenOn: Boolean = true,
    val timestampMs: Long = System.currentTimeMillis()
) {
    val isCharging: Boolean
        get() = status == ChargeStatus.CHARGING || status == ChargeStatus.FULL

    val chargingSpeedLabel: String
        get() = when {
            status == ChargeStatus.FULL -> "Fully Charged"
            status != ChargeStatus.CHARGING -> "Discharging"
            powerWatts >= 25f -> "Super Fast"
            powerWatts >= 14f -> "Fast Charging"
            powerWatts >= 7.5f -> "Standard"
            else -> "Slow Charging"
        }
}

@Immutable
data class TelemetrySample(
    val id: Long = 0,
    val timestampMs: Long,
    val level: Int,
    val currentMa: Float,
    val powerWatts: Float,
    val voltageMv: Int,
    val temperatureC: Float,
    val isCharging: Boolean,
    val isScreenOn: Boolean
)

@Immutable
data class ChargeSession(
    val id: Long = 0,
    val isCharging: Boolean,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val startLevel: Int,
    val endLevel: Int,
    val deltaMah: Float,
    val avgCurrentMa: Float,
    val peakCurrentMa: Float,
    val peakWatts: Float,
    val peakTempC: Float,
    val minTempC: Float,
    val chargerType: ChargerType,
    val chargeScore: Int
) {
    val durationMs: Long get() = (endTimeMs - startTimeMs).coerceAtLeast(0L)
    val levelDelta: Int get() = endLevel - startLevel
}

@Immutable
data class ActiveSessionStats(
    val isCharging: Boolean = false,
    val startTimeMs: Long = System.currentTimeMillis(),
    val durationMs: Long = 0L,
    val deltaPct: Int = 0,
    val deltaMah: Float = 0f,
    val ratePctPerHr: Float = 0f,
    val avgCurrentMa: Float = 0f,
    val screenOnMs: Long = 0L,
    val screenOnMah: Float = 0f,
    val screenOffMs: Long = 0L,
    val screenOffMah: Float = 0f,
    val peakWatts: Float = 0f,
    val peakTempC: Float = 0f,
    val currentScore: Int = 100
)

@Immutable
data class DailyHistoryBar(
    val dayLabel: String,
    val chargedPct: Int,
    val dischargedPct: Int
)

@Immutable
data class BatteryHealthReport(
    val designCapacityMah: Int = 4500,
    val estimatedCapacityMah: Int = 4500,
    val healthPercent: Float = 100f,
    val confidence: HealthConfidence = HealthConfidence.LEARNING,
    val isHardwareReported: Boolean = false,
    val cycleCount: Float = 0f,
    val wearPerCyclePct: Float = 0f,
    val sessionsAnalyzed: Int = 0,
    val totalChargedPct: Int = 0,
    val totalChargedMah: Float = 0f,
    val lastFullChargeMs: Long? = null,
    val pixelHealth: PixelHardwareHealth = PixelHardwareHealth(),
    val lastUnplugSummary: ChargeSession? = null
)

@Immutable
data class SleepMetrics(
    val screenOnMs: Long = 0L,
    val screenOffMs: Long = 0L,
    val deepSleepMs: Long = 0L,
    val awakeScreenOffMs: Long = 0L,
    val screenOnDrainPctPerHr: Float = 0f,
    val screenOffDrainPctPerHr: Float = 0f,
    val overnightDropPct: Int? = null,
    val estimatedTimeRemainingMs: Long = 0L,
    val estimatedTimeToFullMs: Long = 0L
) {
    val deepSleepRatio: Float
        get() = if (screenOffMs > 0L) (deepSleepMs.toFloat() / screenOffMs.toFloat()).coerceIn(0f, 1f) else 0f
}

@Immutable
data class AppDrainEntry(
    val packageName: String,
    val appName: String,
    val foregroundTimeMs: Long,
    val launchCount: Int,
    val estimatedMah: Float,
    val sharePercent: Float,
    val drainPctPerHr: Float = 0f
)

@Immutable
data class AppDailyUsagePoint(
    val dayLabel: String,
    val foregroundMs: Long,
    val estimatedMah: Float
)

@Immutable
data class AppHistoricalUsage(
    val packageName: String,
    val dailyPoints: List<AppDailyUsagePoint>,
    val total7dMs: Long,
    val total7dMah: Float,
    val total30dMs: Long,
    val total30dMah: Float,
    val avgDailyMs: Long
)

@Immutable
data class WakelockEntry(
    val name: String,
    val packageName: String,
    val appName: String = "",
    val uid: Int = -1,
    val durationMs: Long,
    val count: Int,
    val isActiveNow: Boolean = false
)

@Immutable
data class WakelockActionResult(
    val executedDirectly: Boolean,
    val message: String,
    val adbCommand: String
)

@Immutable
data class AlarmConfig(
    val fullChargeAlarm: Boolean = true,
    val chargeLimitAlarm: Boolean = true,
    val chargeLimitPercent: Int = 80,
    val lowBatteryAlarm: Boolean = true,
    val lowBatteryPercent: Int = 20,
    val highTempAlarm: Boolean = true,
    val highTempC: Float = 42f,
    val lowTempAlarm: Boolean = false,
    val lowTempC: Float = 5f,
    val abnormalDrainAlarm: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val quietStartHour: Int = 23,
    val quietEndHour: Int = 7,
    val dualCellBattery: Boolean = false,
    val designCapacityOverrideMah: Int = 0,
    val useFahrenheit: Boolean = false,
    val persistentNotification: Boolean = true,
    val floatingOverlay: Boolean = false,
    val chargingScreenEnabled: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val notificationRefreshSec: Int = 2,
    val notificationPriority: NotificationPriorityMode = NotificationPriorityMode.DEFAULT,
    val showOnSecureLockscreen: Boolean = true,
    val dontUpdateScreenOff: Boolean = false,
    val showActiveIdleStats: Boolean = true,
    val showScreenStats: Boolean = true,
    val showSleepStats: Boolean = true,
    val showDailyTips: Boolean = true,
    val resetUsageOnUnplug: Boolean = false,
    val excludeFromRecents: Boolean = false,
    val lockPortrait: Boolean = false,
    val fullChargingReminder: Boolean = true,
    val startAfterBoot: Boolean = true
)

object BatteryAnalyticsCalculator {

    fun computeChargeScore(
        endLevel: Int,
        peakTempC: Float,
        peakWatts: Float
    ): Int {
        var score = 100f
        if (endLevel > 85) score -= (endLevel - 85) * 1.1f
        if (endLevel >= 98) score -= 6f
        if (peakTempC > 37f) score -= (peakTempC - 37f) * 3.5f
        if (peakTempC > 43f) score -= 10f
        if (peakWatts > 45f && peakTempC > 40f) score -= 6f
        return score.roundToInt().coerceIn(0, 100)
    }

    /**
     * Prioritizes Pixel / Android 14-17 internal Hardware State of Health (SOH %) when exposed by the
     * device HAL, and automatically falls back to session-based mAh integration on phones without SOH HAL.
     */
    fun estimateHealthReport(
        designCapacityMah: Int,
        sessions: List<ChargeSession>,
        systemCycleCount: Int?,
        pixelHealth: PixelHardwareHealth = PixelHardwareHealth()
    ): BatteryHealthReport {
        val chargingSessions = sessions.filter { it.isCharging && it.levelDelta > 0 }
        val validCharging = chargingSessions.filter { it.levelDelta >= 15 && it.deltaMah > 100f }
        val totalChargedPct = chargingSessions.sumOf { it.levelDelta }
        val totalChargedMah = chargingSessions.sumOf { it.deltaMah.toDouble() }.toFloat()
        val lastFullChargeMs = chargingSessions.firstOrNull { it.endLevel >= 98 }?.endTimeMs
        val calculatedCycles = totalChargedPct / 100f
        val effectiveCycles = (pixelHealth.cycleCount ?: systemCycleCount)?.toFloat() ?: calculatedCycles

        // 1. Hardware Fuel-Gauge SOH path (Pixel 8a / Android 14-17 HAL)
        val hwSoh = pixelHealth.stateOfHealthPct
        if (hwSoh != null && hwSoh in 40..105) {
            val estMah = ((designCapacityMah * hwSoh) / 100f).roundToInt()
            val totalWear = (100f - hwSoh).coerceAtLeast(0f)
            val wearPerCycle = if (effectiveCycles >= 1f) totalWear / effectiveCycles else 0f
            return BatteryHealthReport(
                designCapacityMah = designCapacityMah,
                estimatedCapacityMah = estMah,
                healthPercent = hwSoh.toFloat(),
                confidence = HealthConfidence.VERIFIED,
                isHardwareReported = true,
                cycleCount = effectiveCycles,
                wearPerCyclePct = wearPerCycle,
                sessionsAnalyzed = validCharging.size,
                totalChargedPct = totalChargedPct,
                totalChargedMah = totalChargedMah,
                lastFullChargeMs = lastFullChargeMs,
                pixelHealth = pixelHealth,
                lastUnplugSummary = chargingSessions.firstOrNull()
            )
        }

        // 2. Fallback: Session-based mAh integration for non-Pixel / non-HAL devices
        if (validCharging.isEmpty()) {
            return BatteryHealthReport(
                designCapacityMah = designCapacityMah,
                estimatedCapacityMah = designCapacityMah,
                healthPercent = 100f,
                confidence = HealthConfidence.LEARNING,
                isHardwareReported = false,
                cycleCount = effectiveCycles,
                wearPerCyclePct = 0f,
                sessionsAnalyzed = 0,
                totalChargedPct = totalChargedPct,
                totalChargedMah = totalChargedMah,
                lastFullChargeMs = lastFullChargeMs,
                pixelHealth = pixelHealth,
                lastUnplugSummary = chargingSessions.firstOrNull()
            )
        }

        var weightedSum = 0f
        var weightTotal = 0f
        validCharging.take(25).forEach { session ->
            val projectedFullMah = (session.deltaMah / (session.levelDelta / 100f))
                .coerceIn(designCapacityMah * 0.45f, designCapacityMah * 1.12f)
            val weight = session.levelDelta.toFloat()
            weightedSum += projectedFullMah * weight
            weightTotal += weight
        }

        val estimatedMah = (weightedSum / weightTotal).roundToInt()
        val healthPct = ((estimatedMah.toFloat() / designCapacityMah.toFloat()) * 100f)
            .coerceIn(40f, 105f)
        val confidence = when {
            validCharging.size >= 8 -> HealthConfidence.VERIFIED
            validCharging.size >= 4 -> HealthConfidence.ESTIMATED
            validCharging.size >= 2 -> HealthConfidence.APPROXIMATE
            else -> HealthConfidence.LEARNING
        }
        val totalWear = (100f - healthPct).coerceAtLeast(0f)
        val wearPerCycle = if (effectiveCycles >= 1f) totalWear / effectiveCycles else 0f

        return BatteryHealthReport(
            designCapacityMah = designCapacityMah,
            estimatedCapacityMah = estimatedMah,
            healthPercent = healthPct,
            confidence = confidence,
            isHardwareReported = false,
            cycleCount = effectiveCycles,
            wearPerCyclePct = wearPerCycle,
            sessionsAnalyzed = validCharging.size,
            totalChargedPct = totalChargedPct,
            totalChargedMah = totalChargedMah,
            lastFullChargeMs = lastFullChargeMs,
            pixelHealth = pixelHealth,
            lastUnplugSummary = chargingSessions.firstOrNull()
        )
    }

    fun estimateTimeToFullMs(level: Int, estimatedCapacityMah: Int, currentMa: Float): Long {
        if (level >= 100 || currentMa <= 40f) return 0L
        val remainingMah = estimatedCapacityMah * ((100 - level) / 100f)
        val hours = remainingMah / abs(currentMa)
        val taperFactor = if (level < 80) 1.12f else 1.35f
        return (hours * taperFactor * 3_600_000L).toLong().coerceAtLeast(0L)
    }

    fun estimateRemainingDischargeMs(level: Int, estimatedCapacityMah: Int, avgDrainMa: Float): Long {
        if (level <= 0 || abs(avgDrainMa) <= 15f) return 0L
        val remainingMah = estimatedCapacityMah * (level / 100f)
        val hours = remainingMah / abs(avgDrainMa)
        return (hours * 3_600_000L).toLong().coerceAtLeast(0L)
    }

    fun formatTemperature(tempC: Float, useFahrenheit: Boolean): String {
        return if (useFahrenheit) {
            val f = tempC * 9f / 5f + 32f
            String.format(java.util.Locale.US, "%.1f°F", f)
        } else {
            String.format(java.util.Locale.US, "%.1f°C", tempC)
        }
    }

    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "0m"
        val totalMinutes = ms / 60_000L
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours >= 24L -> "${hours / 24}d ${hours % 24}h"
            hours > 0L -> "${hours}h ${minutes}m"
            else -> "${minutes}m"
        }
    }
}
