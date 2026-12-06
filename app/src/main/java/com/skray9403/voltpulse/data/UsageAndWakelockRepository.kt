package com.skray9403.voltpulse.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

data class UsageSnapshot(
    val hasUsagePermission: Boolean,
    val apps: List<AppDrainEntry>,
    val hasDumpPermission: Boolean,
    val wakelocks: List<WakelockEntry>
)

class UsageAndWakelockRepository(private val context: Context) {
    private val appContext = context.applicationContext

    fun hasUsageAccess(): Boolean {
        val appOps = appContext.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            appContext.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasDumpPermission(): Boolean {
        return appContext.checkSelfPermission(android.Manifest.permission.DUMP) ==
            PackageManager.PERMISSION_GRANTED
    }

    suspend fun loadUsageAndWakelocks(estimatedCapacityMah: Int): UsageSnapshot = withContext(Dispatchers.IO) {
        val usageGranted = hasUsageAccess()
        val apps = if (usageGranted) queryForegroundApps(estimatedCapacityMah) else emptyList()
        val dumpGranted = hasDumpPermission()
        val wakelocks = if (dumpGranted) queryWakelocksViaDumpsys() else emptyList()
        UsageSnapshot(
            hasUsagePermission = usageGranted,
            apps = apps,
            hasDumpPermission = dumpGranted,
            wakelocks = wakelocks
        )
    }

    private fun queryForegroundApps(estimatedCapacityMah: Int): List<AppDrainEntry> {
        val usm = appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val pm = appContext.packageManager
        val end = System.currentTimeMillis()
        val start = end - 24L * 3_600_000L

        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
            .orEmpty()
            .filter { it.totalTimeInForeground > 15_000L }

        val launches = mutableMapOf<String, Int>()
        val events = usm.queryEvents(start, end)
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                launches[event.packageName] = (launches[event.packageName] ?: 0) + 1
            }
        }

        val aggregated = stats.groupBy { it.packageName }
            .mapValues { (_, list) -> list.sumOf { it.totalTimeInForeground } }
        val totalForegroundMs = aggregated.values.sum().coerceAtLeast(1L)
        // Approximate 24h active discharge budget proportional to foreground screen time
        val estimated24hActiveMah = (estimatedCapacityMah * 0.65f)

        return aggregated.entries
            .sortedByDescending { it.value }
            .take(25)
            .map { (pkg, fgMs) ->
                val share = (fgMs.toFloat() / totalForegroundMs.toFloat()).coerceIn(0f, 1f)
                val label = runCatching {
                    val info = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(info).toString()
                }.getOrDefault(pkg.substringAfterLast('.'))
                AppDrainEntry(
                    packageName = pkg,
                    appName = label,
                    foregroundTimeMs = fgMs,
                    launchCount = launches[pkg] ?: 1,
                    estimatedMah = estimated24hActiveMah * share,
                    sharePercent = share * 100f
                )
            }
    }

    private fun queryWakelocksViaDumpsys(): List<WakelockEntry> {
        return runCatching {
            val proc = Runtime.getRuntime().exec(arrayOf("dumpsys", "batterystats", "--charged"))
            val entries = mutableListOf<WakelockEntry>()
            val regex = Regex("""Wake lock\s+([^\s:]+).*?(\d+)ms.*?(\d+)\s+times""")
            BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                var line = reader.readLine()
                while (line != null && entries.size < 20) {
                    val match = regex.find(line)
                    if (match != null) {
                        val name = match.groupValues[1]
                        val ms = match.groupValues[2].toLongOrNull() ?: 0L
                        val count = match.groupValues[3].toIntOrNull() ?: 1
                        if (ms > 0L) {
                            entries.add(
                                WakelockEntry(
                                    name = name,
                                    packageName = "system",
                                    durationMs = ms,
                                    count = count
                                )
                            )
                        }
                    }
                    line = reader.readLine()
                }
            }
            entries.sortedByDescending { it.durationMs }
        }.getOrDefault(emptyList())
    }
}
