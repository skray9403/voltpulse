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
data class BatteryHealthReport(
    val designCapacityMah: Int = 4500,
    val estimatedCapacityMah: Int = 4500,
    val healthPercent: Float = 100f,
    val confidence: HealthConfidence = HealthConfidence.LEARNING,
    val cycleCount: Float = 0f,
    val wearPerCyclePct: Float = 0f,
    val sessionsAnalyzed: Int = 0,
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
    val sharePercent: Float
)

@Immutable
data class WakelockEntry(
    val name: String,
    val packageName: String,
    val durationMs: Long,
    val count: Int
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
    val chargingScreenEnabled: Boolean = false
)

object BatteryAnalyticsCalculator {

    /**
     * Computes a 0..100 charge session score modeled on Battery Guru's health scoring:
     * penalizes charging above 85% / 95%, elevated thermal stress (>38°C / >42°C), and extreme trickle heat.
     */
    fun computeChargeScore(
        endLevel: Int,
        peakTempC: Float,
        peakWatts: Float
    ): Int {
        var score = 100f
        if (endLevel > 85) {
            score -= (endLevel - 85) * 1.1f
        }
        if (endLevel >= 98) {
            score -= 6f
        }
        if (peakTempC > 37f) {
            score -= (peakTempC - 37f) * 3.5f
        }
        if (peakTempC > 43f) {
            score -= 10f
        }
        if (peakWatts > 45f && peakTempC > 40f) {
            score -= 6f
        }
        return score.roundToInt().coerceIn(0, 100)
    }

    /**
     * Estimates full battery capacity from charging sessions with >= 15% delta and valid mAh integration.
     */
    fun estimateHealthReport(
        designCapacityMah: Int,
        sessions: List<ChargeSession>,
        systemCycleCount: Int?
    ): BatteryHealthReport {
        val validCharging = sessions.filter {
            it.isCharging && it.levelDelta >= 15 && it.deltaMah > 100f
        }
        val totalChargedPct = sessions
            .filter { it.isCharging && it.levelDelta > 0 }
            .sumOf { it.levelDelta }
        val calculatedCycles = totalChargedPct / 100f
        val effectiveCycles = systemCycleCount?.toFloat() ?: calculatedCycles

        if (validCharging.isEmpty()) {
            return BatteryHealthReport(
                designCapacityMah = designCapacityMah,
                estimatedCapacityMah = designCapacityMah,
                healthPercent = 100f,
                confidence = HealthConfidence.LEARNING,
                cycleCount = effectiveCycles,
                wearPerCyclePct = 0f,
                sessionsAnalyzed = 0,
                lastUnplugSummary = sessions.firstOrNull { it.isCharging }
            )
        }

        // Weighted average giving higher weight to wider percentage spans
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
            cycleCount = effectiveCycles,
            wearPerCyclePct = wearPerCycle,
            sessionsAnalyzed = validCharging.size,
            lastUnplugSummary = sessions.firstOrNull { it.isCharging }
        )
    }

    fun estimateTimeToFullMs(
        level: Int,
        estimatedCapacityMah: Int,
        currentMa: Float
    ): Long {
        if (level >= 100 || currentMa <= 40f) return 0L
        val remainingMah = estimatedCapacityMah * ((100 - level) / 100f)
        val hours = remainingMah / abs(currentMa)
        // Account for CC-CV taper above 80%
        val taperFactor = if (level < 80) 1.12f else 1.35f
        return (hours * taperFactor * 3_600_000L).toLong().coerceAtLeast(0L)
    }

    fun estimateRemainingDischargeMs(
        level: Int,
        estimatedCapacityMah: Int,
        avgDrainMa: Float
    ): Long {
        if (level <= 0 || abs(avgDrainMa) <= 15f) return 0L
        val remainingMah = estimatedCapacityMah * (level / 100f)
        val hours = remainingMah / abs(avgDrainMa)
        return (hours * 3_600_000L).toLong().coerceAtLeast(0L)
    }

    fun formatTemperature(tempC: Float, useFahrenheit: Boolean): String {
        return if (useFahrenheit) {
            val f = tempC * 9f / 5f + 32f
            String.format("%.1f°F", f)
        } else {
            String.format("%.1f°C", tempC)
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
