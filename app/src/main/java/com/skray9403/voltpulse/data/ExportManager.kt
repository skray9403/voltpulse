package com.skray9403.voltpulse.data

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ExportManager(
    private val context: Context,
    private val database: BatteryDatabase
) {
    private val exportDir: File
        get() = File(context.cacheDir, "exports").apply { mkdirs() }

    fun exportCsvAndShare() {
        val file = File(exportDir, "voltpulse_sessions.csv")
        file.writeText(database.exportCsv())
        shareFile(file, "text/csv", "Export VoltPulse CSV")
    }

    fun exportJsonBackupAndShare() {
        val file = File(exportDir, "voltpulse_backup.json")
        file.writeText(database.exportBackupJson())
        shareFile(file, "application/json", "Export VoltPulse Backup")
    }

    fun exportPdfReportAndShare(health: BatteryHealthReport, snapshot: BatterySnapshot) {
        val file = File(exportDir, "voltpulse_battery_report.pdf")
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.BLACK
            textSize = 22f
            isFakeBoldText = true
        }
        val bodyPaint = Paint().apply {
            color = Color.DKGRAY
            textSize = 13f
        }
        val headerPaint = Paint().apply {
            color = Color.rgb(18, 108, 76)
            textSize = 15f
            isFakeBoldText = true
        }

        val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        var y = 60f
        canvas.drawText("VoltPulse Battery Diagnostics Report", 40f, y, titlePaint)
        y += 26f
        canvas.drawText("Generated: ${df.format(Date())}", 40f, y, bodyPaint)
        y += 36f

        canvas.drawText("Battery Health Summary", 40f, y, headerPaint)
        y += 22f
        canvas.drawText("Estimated Health: ${"%.1f".format(health.healthPercent)}% (${health.confidence.label})", 40f, y, bodyPaint)
        y += 20f
        canvas.drawText("Estimated Capacity: ${health.estimatedCapacityMah} mAh / Design: ${health.designCapacityMah} mAh", 40f, y, bodyPaint)
        y += 20f
        canvas.drawText("Cycle Count: ${"%.1f".format(health.cycleCount)}  |  Current Level: ${snapshot.level}%", 40f, y, bodyPaint)
        y += 20f
        canvas.drawText("Live Telemetry: ${"%.0f".format(snapshot.currentNowMa)} mA | ${"%.2f".format(snapshot.powerWatts)} W | ${snapshot.voltageMv} mV | ${"%.1f".format(snapshot.temperatureC)}°C", 40f, y, bodyPaint)
        y += 36f

        canvas.drawText("Recent Sessions", 40f, y, headerPaint)
        y += 22f
        database.getAllSessions(18).forEach { s ->
            if (y > 790f) return@forEach
            val type = if (s.isCharging) "CHARGE" else "DISCHARGE"
            val line = "$type  ${s.startLevel}% -> ${s.endLevel}%  |  ${"%.0f".format(s.deltaMah)} mAh  |  Peak ${"%.1f".format(s.peakWatts)}W / ${"%.1f".format(s.peakTempC)}°C  |  Score ${s.chargeScore}"
            canvas.drawText(line, 40f, y, bodyPaint)
            y += 18f
        }

        doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        shareFile(file, "application/pdf", "Export VoltPulse PDF Report")
    }

    private fun shareFile(file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}
