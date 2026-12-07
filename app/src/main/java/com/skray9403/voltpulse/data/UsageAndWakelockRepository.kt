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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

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

    suspend fun loadUsageAndWakelocks(
        estimatedCapacityMah: Int,
        windowDays: Int = 1
    ): UsageSnapshot = withContext(Dispatchers.IO) {
        val usageGranted = hasUsageAccess()
        val apps = if (usageGranted) queryForegroundApps(estimatedCapacityMah, windowDays) else emptyList()
        val dumpGranted = hasDumpPermission()
        val wakelocks = if (dumpGranted) queryWakelocksWithAttribution() else emptyList()
        UsageSnapshot(
            hasUsagePermission = usageGranted,
            apps = apps,
            hasDumpPermission = dumpGranted,
            wakelocks = wakelocks
        )
    }

    /**
     * Revokes WAKE_LOCK AppOp for [packageName] directly if root (su) is available;
     * otherwise returns the exact ADB / Shizuku command for the user.
     */
    suspend fun revokeWakelock(packageName: String): WakelockActionResult = withContext(Dispatchers.IO) {
        val cmd = "cmd appops set $packageName WAKE_LOCK ignore"
        val adb = "adb shell $cmd"
        if (tryRunAsRoot(cmd)) {
            WakelockActionResult(
                executedDirectly = true,
                message = "Revoked WAKE_LOCK permission for $packageName via root.",
                adbCommand = adb
            )
        } else {
            WakelockActionResult(
                executedDirectly = false,
                message = "Stock Android blocks apps from revoking another app's WAKE_LOCK directly. Command copied—run via ADB/Shizuku, or use Android App Settings → Battery → Restricted.",
                adbCommand = adb
            )
        }
    }

    suspend fun restoreWakelock(packageName: String): WakelockActionResult = withContext(Dispatchers.IO) {
        val cmd = "cmd appops set $packageName WAKE_LOCK allow"
        val adb = "adb shell $cmd"
        if (tryRunAsRoot(cmd)) {
            WakelockActionResult(
                executedDirectly = true,
                message = "Restored WAKE_LOCK permission for $packageName.",
                adbCommand = adb
            )
        } else {
            WakelockActionResult(
                executedDirectly = false,
                message = "Restore command copied—run via ADB/Shizuku or set Battery back to Optimized in App Settings.",
                adbCommand = adb
            )
        }
    }

    suspend fun forceStopPackage(packageName: String): WakelockActionResult = withContext(Dispatchers.IO) {
        val cmd = "am force-stop $packageName"
        val adb = "adb shell $cmd"
        if (tryRunAsRoot(cmd)) {
            WakelockActionResult(
                executedDirectly = true,
                message = "Force-stopped $packageName and released its active wakelocks.",
                adbCommand = adb
            )
        } else {
            WakelockActionResult(
                executedDirectly = false,
                message = "Force-stop command copied—run via ADB/Shizuku, or tap Force Stop in Android App Settings.",
                adbCommand = adb
            )
        }
    }

    private fun tryRunAsRoot(shellCmd: String): Boolean {
        return runCatching {
            val proc = Runtime.getRuntime().exec(arrayOf("su", "-c", shellCmd))
            val exit = proc.waitFor()
            exit == 0
        }.getOrDefault(false)
    }

    private fun queryForegroundApps(estimatedCapacityMah: Int, windowDays: Int): List<AppDrainEntry> {
        val usm = appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val pm = appContext.packageManager
        val end = System.currentTimeMillis()
        val start = end - windowDays.toLong() * 24L * 3_600_000L
        val interval = when {
            windowDays >= 28 -> UsageStatsManager.INTERVAL_MONTHLY
            windowDays >= 7 -> UsageStatsManager.INTERVAL_WEEKLY
            else -> UsageStatsManager.INTERVAL_DAILY
        }

        val stats = usm.queryUsageStats(interval, start, end)
            .orEmpty()
            .filter { it.totalTimeInForeground > 15_000L }

        val launches = mutableMapOf<String, Int>()
        val eventStart = end - minOf(windowDays, 7).toLong() * 24L * 3_600_000L
        val events = usm.queryEvents(eventStart, end)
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
        val estimatedBudgetMah = estimatedCapacityMah * 0.65f * windowDays.toFloat()

        return aggregated.entries
            .sortedByDescending { it.value }
            .take(30)
            .map { (pkg, fgMs) ->
                val share = (fgMs.toFloat() / totalForegroundMs.toFloat()).coerceIn(0f, 1f)
                val estMah = estimatedBudgetMah * share
                val hours = (fgMs / 3_600_000f).coerceAtLeast(1f / 60f)
                val drainPctPerHr = ((estMah / estimatedCapacityMah.coerceAtLeast(1500)) * 100f) / hours
                val label = resolveAppLabel(pm, pkg)
                AppDrainEntry(
                    packageName = pkg,
                    appName = label,
                    foregroundTimeMs = fgMs,
                    launchCount = launches[pkg] ?: 1,
                    estimatedMah = estMah,
                    sharePercent = share * 100f,
                    drainPctPerHr = drainPctPerHr.coerceIn(0.1f, 60f)
                )
            }
    }

    private fun queryWakelocksWithAttribution(): List<WakelockEntry> {
        val active = queryActivePowerWakelocks()
        val historical = queryBatterystatsWakelocks()
        val merged = LinkedHashMap<String, WakelockEntry>()

        active.forEach { wl ->
            val key = "${wl.packageName}|${wl.name}"
            merged[key] = wl
        }
        historical.forEach { wl ->
            val key = "${wl.packageName}|${wl.name}"
            val existing = merged[key]
            if (existing != null) {
                merged[key] = existing.copy(
                    durationMs = maxOf(existing.durationMs, wl.durationMs),
                    count = maxOf(existing.count, wl.count)
                )
            } else {
                merged[key] = wl
            }
        }

        return merged.values
            .sortedWith(compareByDescending<WakelockEntry> { it.isActiveNow }.thenByDescending { it.durationMs })
            .take(30)
    }

    /**
     * Parses live currently-held wakelocks from `dumpsys power`.
     * Example: PARTIAL_WAKE_LOCK 'GCoreFlp' ACQ=-12m3s45ms (uid=10123 pid=5678 ws=WorkSource{10234 com.example.app})
     */
    private fun queryActivePowerWakelocks(): List<WakelockEntry> {
        return runCatching {
            val pm = appContext.packageManager
            val proc = Runtime.getRuntime().exec(arrayOf("dumpsys", "power"))
            val entries = mutableListOf<WakelockEntry>()
            val lineRegex = Regex("""WAKE_LOCK\s+'([^']+)'.*?ACQ=-([^\s(]+).*?uid=(\d+)""")
            val wsRegex = Regex("""WorkSource\{\d+\s+([^\s},]+)""")
            var inWakeLocksSection = false

            BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                var line = reader.readLine()
                while (line != null && entries.size < 20) {
                    if (line.trim().startsWith("Wake Locks:")) {
                        inWakeLocksSection = true
                    } else if (inWakeLocksSection && line.isNotBlank() && !line.startsWith(" ")) {
                        inWakeLocksSection = false
                    }
                    if (inWakeLocksSection) {
                        val match = lineRegex.find(line)
                        if (match != null) {
                            val tag = match.groupValues[1]
                            val durMs = parseAndroidDurationMs(match.groupValues[2])
                            val uid = match.groupValues[3].toIntOrNull() ?: -1
                            val wsPkg = wsRegex.find(line)?.groupValues?.getOrNull(1)
                            val (pkg, appLabel) = resolvePackageAndLabel(pm, uid, wsPkg)
                            entries.add(
                                WakelockEntry(
                                    name = tag,
                                    packageName = pkg,
                                    appName = appLabel,
                                    uid = uid,
                                    durationMs = durMs.coerceAtLeast(1_000L),
                                    count = 1,
                                    isActiveNow = true
                                )
                            )
                        }
                    }
                    line = reader.readLine()
                }
            }
            entries
        }.getOrDefault(emptyList())
    }

    /**
     * Parses partial wakelocks with UID attribution from `dumpsys batterystats --charged`.
     * Example: Wake lock u0a234 *alarm*: 12m 34s 567ms (42 times) realtime
     */
    private fun queryBatterystatsWakelocks(): List<WakelockEntry> {
        return runCatching {
            val pm = appContext.packageManager
            val proc = Runtime.getRuntime().exec(arrayOf("dumpsys", "batterystats", "--charged"))
            val entries = mutableListOf<WakelockEntry>()
            val regex = Regex("""Wake lock\s+([a-zA-Z0-9_]+)\s+([^:]+):\s+([0-9dhms\s]+?)\s*\((\d+)\s+times\)""")
            val fallbackRegex = Regex("""Wake lock\s+([^\s:]+):\s+([0-9dhms\s]+?)\s*\((\d+)\s+times\)""")

            BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                var line = reader.readLine()
                while (line != null && entries.size < 30) {
                    val m = regex.find(line)
                    if (m != null) {
                        val uidTag = m.groupValues[1]
                        val name = m.groupValues[2].trim()
                        val durMs = parseAndroidDurationMs(m.groupValues[3])
                        val count = m.groupValues[4].toIntOrNull() ?: 1
                        if (durMs > 0L) {
                            val uid = parseUidTag(uidTag)
                            val (pkg, label) = resolvePackageAndLabel(pm, uid, null)
                            entries.add(
                                WakelockEntry(
                                    name = name,
                                    packageName = pkg,
                                    appName = label,
                                    uid = uid,
                                    durationMs = durMs,
                                    count = count,
                                    isActiveNow = false
                                )
                            )
                        }
                    } else {
                        val fm = fallbackRegex.find(line)
                        if (fm != null) {
                            val name = fm.groupValues[1].trim()
                            val durMs = parseAndroidDurationMs(fm.groupValues[2])
                            val count = fm.groupValues[3].toIntOrNull() ?: 1
                            if (durMs > 0L) {
                                entries.add(
                                    WakelockEntry(
                                        name = name,
                                        packageName = "android",
                                        appName = "Android System",
                                        uid = 1000,
                                        durationMs = durMs,
                                        count = count,
                                        isActiveNow = false
                                    )
                                )
                            }
                        }
                    }
                    line = reader.readLine()
                }
            }
            entries.sortedByDescending { it.durationMs }
        }.getOrDefault(emptyList())
    }

    private fun parseUidTag(tag: String): Int {
        tag.toIntOrNull()?.let { return it }
        val userApp = Regex("""u(\d+)a(\d+)""").matchEntire(tag)
        if (userApp != null) {
            val userId = userApp.groupValues[1].toIntOrNull() ?: 0
            val appId = userApp.groupValues[2].toIntOrNull() ?: 0
            return userId * 100_000 + 10_000 + appId
        }
        val isolated = Regex("""u(\d+)i(\d+)""").matchEntire(tag)
        if (isolated != null) {
            val userId = isolated.groupValues[1].toIntOrNull() ?: 0
            val isoId = isolated.groupValues[2].toIntOrNull() ?: 0
            return userId * 100_000 + 99_000 + isoId
        }
        return -1
    }

    private fun resolvePackageAndLabel(pm: PackageManager, uid: Int, hintPkg: String?): Pair<String, String> {
        if (!hintPkg.isNullOrBlank() && hintPkg.contains('.')) {
            return hintPkg to resolveAppLabel(pm, hintPkg)
        }
        if (uid == 1000) return "android" to "Android System"
        if (uid == 1001) return "com.android.phone" to "Phone / Radio"
        if (uid > 0) {
            val pkgs = runCatching { pm.getPackagesForUid(uid) }.getOrNull()
            val primaryPkg = pkgs?.firstOrNull()
            if (!primaryPkg.isNullOrBlank()) {
                return primaryPkg to resolveAppLabel(pm, primaryPkg)
            }
        }
        return "android" to if (uid > 0) "UID $uid" else "Android System"
    }

    private fun resolveAppLabel(pm: PackageManager, packageName: String): String {
        return runCatching {
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        }.getOrDefault(packageName.substringAfterLast('.'))
    }

    private fun parseAndroidDurationMs(raw: String): Long {
        var total = 0L
        Regex("""(\d+)\s*(d|h|ms|m|s)""").findAll(raw).forEach { m ->
            val v = m.groupValues[1].toLongOrNull() ?: 0L
            when (m.groupValues[2]) {
                "d" -> total += v * 86_400_000L
                "h" -> total += v * 3_600_000L
                "m" -> total += v * 60_000L
                "s" -> total += v * 1_000L
                "ms" -> total += v
            }
        }
        return total
    }

    /**
     * Queries Android UsageStatsManager for per-app 7-day daily breakdown and 30-day cumulative usage.
     */
    suspend fun loadAppHistoricalUsage(
        packageName: String,
        estimatedCapacityMah: Int
    ): AppHistoricalUsage = withContext(Dispatchers.IO) {
        val usm = appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        val dayFmt = SimpleDateFormat("EEE", Locale.getDefault())
        val mahPerHour = (estimatedCapacityMah.coerceAtLeast(2500) * 0.14f)

        val dailyPoints = mutableListOf<AppDailyUsagePoint>()
        var total7dMs = 0L

        for (daysAgo in 6 downTo 0) {
            val dayStart = Calendar.getInstance().apply {
                timeInMillis = end
                add(Calendar.DAY_OF_YEAR, -daysAgo)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val dayEnd = if (daysAgo == 0) end else dayStart + 86_400_000L - 1L
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, dayStart, dayEnd).orEmpty()
            val fgMs = stats
                .filter { it.packageName == packageName && it.lastTimeStamp >= dayStart && it.firstTimeStamp <= dayEnd }
                .sumOf { it.totalTimeInForeground }
                .coerceAtMost(86_400_000L)
            total7dMs += fgMs
            val estMah = (fgMs / 3_600_000f) * mahPerHour
            cal.timeInMillis = dayStart
            dailyPoints.add(
                AppDailyUsagePoint(
                    dayLabel = dayFmt.format(cal.time).take(2),
                    foregroundMs = fgMs,
                    estimatedMah = estMah
                )
            )
        }

        val start30d = end - 30L * 86_400_000L
        val stats30d = usm.queryUsageStats(UsageStatsManager.INTERVAL_MONTHLY, start30d, end).orEmpty()
        val total30dMs = stats30d
            .filter { it.packageName == packageName }
            .sumOf { it.totalTimeInForeground }
            .coerceAtLeast(total7dMs)

        AppHistoricalUsage(
            packageName = packageName,
            dailyPoints = dailyPoints,
            total7dMs = total7dMs,
            total7dMah = (total7dMs / 3_600_000f) * mahPerHour,
            total30dMs = total30dMs,
            total30dMah = (total30dMs / 3_600_000f) * mahPerHour,
            avgDailyMs = total7dMs / 7L
        )
    }
}
