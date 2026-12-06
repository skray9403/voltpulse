package com.skray9403.voltpulse

import com.skray9403.voltpulse.data.BatteryAnalyticsCalculator
import com.skray9403.voltpulse.data.ChargeSession
import com.skray9403.voltpulse.data.ChargerType
import com.skray9403.voltpulse.data.HealthConfidence
import com.skray9403.voltpulse.data.PixelHardwareHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryAnalyticsCalculatorTest {

    @Test
    fun chargeScoreRewardsCoolPartialChargeAndPenalizesHotFullCharge() {
        val cool80 = BatteryAnalyticsCalculator.computeChargeScore(
            endLevel = 80,
            peakTempC = 34f,
            peakWatts = 18f
        )
        val hot100 = BatteryAnalyticsCalculator.computeChargeScore(
            endLevel = 100,
            peakTempC = 44f,
            peakWatts = 50f
        )
        assertEquals(100, cool80)
        assertTrue("Hot 100% charge should score significantly lower ($hot100)", hot100 < 55)
    }

    @Test
    fun pixelHardwareSohTakesPriorityWhenAvailable() {
        val pixelHal = PixelHardwareHealth(
            stateOfHealthPct = 91,
            cycleCount = 142,
            chargingPolicyLabel = "Adaptive Charging",
            hasBatteryStatsPermission = true
        )
        val report = BatteryAnalyticsCalculator.estimateHealthReport(
            designCapacityMah = 4500,
            sessions = emptyList(),
            systemCycleCount = 142,
            pixelHealth = pixelHal
        )
        assertTrue(report.isHardwareReported)
        assertEquals(91f, report.healthPercent, 0.01f)
        assertEquals(4095, report.estimatedCapacityMah)
        assertEquals(HealthConfidence.VERIFIED, report.confidence)
        assertEquals(142f, report.cycleCount, 0.01f)
    }

    @Test
    fun nonPixelPhoneFallsBackAutomaticallyToSessionEstimation() {
        val sessions = List(4) { idx ->
            ChargeSession(
                id = idx.toLong(),
                isCharging = true,
                startTimeMs = 0L,
                endTimeMs = 3_600_000L,
                startLevel = 20,
                endLevel = 80,
                deltaMah = 2700f,
                avgCurrentMa = 2700f,
                peakCurrentMa = 3200f,
                peakWatts = 18f,
                peakTempC = 35f,
                minTempC = 28f,
                chargerType = ChargerType.AC,
                chargeScore = 100
            )
        }
        val report = BatteryAnalyticsCalculator.estimateHealthReport(
            designCapacityMah = 5000,
            sessions = sessions,
            systemCycleCount = null,
            pixelHealth = PixelHardwareHealth()
        )
        assertFalse(report.isHardwareReported)
        assertEquals(4500, report.estimatedCapacityMah)
        assertEquals(90f, report.healthPercent, 0.2f)
        assertEquals(HealthConfidence.ESTIMATED, report.confidence)
    }

    @Test
    fun durationFormattingCoversMinutesHoursAndDays() {
        assertEquals("45m", BatteryAnalyticsCalculator.formatDuration(45 * 60_000L))
        assertEquals("2h 15m", BatteryAnalyticsCalculator.formatDuration(135 * 60_000L))
        assertEquals("1d 2h", BatteryAnalyticsCalculator.formatDuration(26 * 3_600_000L))
    }
}
