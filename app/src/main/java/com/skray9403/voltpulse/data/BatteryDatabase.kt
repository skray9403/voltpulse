package com.skray9403.voltpulse.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

class BatteryDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION
) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE telemetry_samples (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                timestamp_ms INTEGER NOT NULL,
                level INTEGER NOT NULL,
                current_ma REAL NOT NULL,
                power_watts REAL NOT NULL,
                voltage_mv INTEGER NOT NULL,
                temperature_c REAL NOT NULL,
                is_charging INTEGER NOT NULL,
                is_screen_on INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_samples_ts ON telemetry_samples(timestamp_ms)")

        db.execSQL(
            """
            CREATE TABLE charge_sessions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                is_charging INTEGER NOT NULL,
                start_time_ms INTEGER NOT NULL,
                end_time_ms INTEGER NOT NULL,
                start_level INTEGER NOT NULL,
                end_level INTEGER NOT NULL,
                delta_mah REAL NOT NULL,
                avg_current_ma REAL NOT NULL,
                peak_current_ma REAL NOT NULL,
                peak_watts REAL NOT NULL,
                peak_temp_c REAL NOT NULL,
                min_temp_c REAL NOT NULL,
                charger_type TEXT NOT NULL,
                charge_score INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_sessions_end ON charge_sessions(end_time_ms)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun insertSample(sample: TelemetrySample) {
        val values = ContentValues().apply {
            put("timestamp_ms", sample.timestampMs)
            put("level", sample.level)
            put("current_ma", sample.currentMa)
            put("power_watts", sample.powerWatts)
            put("voltage_mv", sample.voltageMv)
            put("temperature_c", sample.temperatureC)
            put("is_charging", if (sample.isCharging) 1 else 0)
            put("is_screen_on", if (sample.isScreenOn) 1 else 0)
        }
        writableDatabase.insert("telemetry_samples", null, values)
        val cutoff = System.currentTimeMillis() - 30L * 24L * 3_600_000L
        writableDatabase.delete("telemetry_samples", "timestamp_ms < ?", arrayOf(cutoff.toString()))
    }

    fun getRecentSamples(windowMs: Long = 24L * 3_600_000L, limit: Int = 360): List<TelemetrySample> {
        val since = System.currentTimeMillis() - windowMs
        val list = mutableListOf<TelemetrySample>()
        readableDatabase.rawQuery(
            """
            SELECT id, timestamp_ms, level, current_ma, power_watts, voltage_mv, temperature_c, is_charging, is_screen_on
            FROM telemetry_samples
            WHERE timestamp_ms >= ?
            ORDER BY timestamp_ms ASC
            """.trimIndent(),
            arrayOf(since.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    TelemetrySample(
                        id = cursor.getLong(0),
                        timestampMs = cursor.getLong(1),
                        level = cursor.getInt(2),
                        currentMa = cursor.getFloat(3),
                        powerWatts = cursor.getFloat(4),
                        voltageMv = cursor.getInt(5),
                        temperatureC = cursor.getFloat(6),
                        isCharging = cursor.getInt(7) == 1,
                        isScreenOn = cursor.getInt(8) == 1
                    )
                )
            }
        }
        if (list.size <= limit) return list
        val step = (list.size.toFloat() / limit.toFloat()).coerceAtLeast(1f)
        return List(limit) { i -> list[(i * step).toInt().coerceAtMost(list.lastIndex)] }
    }

    fun insertSession(session: ChargeSession): Long {
        val values = ContentValues().apply {
            put("is_charging", if (session.isCharging) 1 else 0)
            put("start_time_ms", session.startTimeMs)
            put("end_time_ms", session.endTimeMs)
            put("start_level", session.startLevel)
            put("end_level", session.endLevel)
            put("delta_mah", session.deltaMah)
            put("avg_current_ma", session.avgCurrentMa)
            put("peak_current_ma", session.peakCurrentMa)
            put("peak_watts", session.peakWatts)
            put("peak_temp_c", session.peakTempC)
            put("min_temp_c", session.minTempC)
            put("charger_type", session.chargerType.name)
            put("charge_score", session.chargeScore)
        }
        return writableDatabase.insert("charge_sessions", null, values)
    }

    fun getAllSessions(limit: Int = 250): List<ChargeSession> {
        val list = mutableListOf<ChargeSession>()
        readableDatabase.rawQuery(
            """
            SELECT id, is_charging, start_time_ms, end_time_ms, start_level, end_level,
                   delta_mah, avg_current_ma, peak_current_ma, peak_watts, peak_temp_c,
                   min_temp_c, charger_type, charge_score
            FROM charge_sessions
            ORDER BY end_time_ms DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val charger = runCatching { ChargerType.valueOf(cursor.getString(12)) }
                    .getOrDefault(ChargerType.NONE)
                list.add(
                    ChargeSession(
                        id = cursor.getLong(0),
                        isCharging = cursor.getInt(1) == 1,
                        startTimeMs = cursor.getLong(2),
                        endTimeMs = cursor.getLong(3),
                        startLevel = cursor.getInt(4),
                        endLevel = cursor.getInt(5),
                        deltaMah = cursor.getFloat(6),
                        avgCurrentMa = cursor.getFloat(7),
                        peakCurrentMa = cursor.getFloat(8),
                        peakWatts = cursor.getFloat(9),
                        peakTempC = cursor.getFloat(10),
                        minTempC = cursor.getFloat(11),
                        chargerType = charger,
                        chargeScore = cursor.getInt(13)
                    )
                )
            }
        }
        return list
    }

    fun get10DayHistoryBars(): List<DailyHistoryBar> {
        val sessions = getAllSessions(500)
        val dayFmt = SimpleDateFormat("EE", Locale.US)
        val cal = Calendar.getInstance()
        val result = mutableListOf<DailyHistoryBar>()
        for (offset in 9 downTo 0) {
            cal.timeInMillis = System.currentTimeMillis()
            cal.add(Calendar.DAY_OF_YEAR, -offset)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            val start = cal.timeInMillis
            val end = start + 24L * 3_600_000L

            val daySessions = sessions.filter { it.endTimeMs in start until end }
            val charged = daySessions.filter { it.isCharging }.sumOf { abs(it.levelDelta) }
            val discharged = daySessions.filter { !it.isCharging }.sumOf { abs(it.levelDelta) }
            result.add(
                DailyHistoryBar(
                    dayLabel = dayFmt.format(cal.time).take(2),
                    chargedPct = charged,
                    dischargedPct = discharged
                )
            )
        }
        return result
    }

    fun exportCsv(): String {
        val sb = StringBuilder()
        sb.appendLine("# COMPLETED SESSIONS")
        sb.appendLine("type,start_ms,end_ms,start_pct,end_pct,delta_mah,avg_ma,peak_watts,peak_temp_c,charger,score")
        getAllSessions(500).forEach { s ->
            sb.appendLine(
                String.format(
                    Locale.US,
                    "%s,%d,%d,%d,%d,%.1f,%.1f,%.2f,%.1f,%s,%d",
                    if (s.isCharging) "CHARGE" else "DISCHARGE",
                    s.startTimeMs,
                    s.endTimeMs,
                    s.startLevel,
                    s.endLevel,
                    s.deltaMah,
                    s.avgCurrentMa,
                    s.peakWatts,
                    s.peakTempC,
                    s.chargerType.name,
                    s.chargeScore
                )
            )
        }
        sb.appendLine()
        sb.appendLine("# LIVE TELEMETRY SAMPLES (LAST 24H)")
        sb.appendLine("timestamp_ms,level_pct,current_ma,power_watts,voltage_mv,temp_c,is_charging,screen_on")
        getRecentSamples(windowMs = 24L * 3_600_000L, limit = 2000).forEach { t ->
            sb.appendLine(
                String.format(
                    Locale.US,
                    "%d,%d,%.1f,%.2f,%d,%.1f,%b,%b",
                    t.timestampMs,
                    t.level,
                    t.currentMa,
                    t.powerWatts,
                    t.voltageMv,
                    t.temperatureC,
                    t.isCharging,
                    t.isScreenOn
                )
            )
        }
        return sb.toString()
    }

    fun exportBackupJson(): String {
        val root = JSONObject()
        root.put("app", "VoltPulse")
        root.put("exportedAtMs", System.currentTimeMillis())
        val sessionsArr = JSONArray()
        getAllSessions(500).forEach { s ->
            sessionsArr.put(
                JSONObject().apply {
                    put("isCharging", s.isCharging)
                    put("startTimeMs", s.startTimeMs)
                    put("endTimeMs", s.endTimeMs)
                    put("startLevel", s.startLevel)
                    put("endLevel", s.endLevel)
                    put("deltaMah", s.deltaMah)
                    put("avgCurrentMa", s.avgCurrentMa)
                    put("peakCurrentMa", s.peakCurrentMa)
                    put("peakWatts", s.peakWatts)
                    put("peakTempC", s.peakTempC)
                    put("minTempC", s.minTempC)
                    put("chargerType", s.chargerType.name)
                    put("chargeScore", s.chargeScore)
                }
            )
        }
        root.put("sessions", sessionsArr)
        return root.toString(2)
    }

    companion object {
        private const val DB_NAME = "voltpulse_telemetry.db"
        private const val DB_VERSION = 1
    }
}
