package com.skray9403.voltpulse.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.skray9403.voltpulse.MainActivity
import com.skray9403.voltpulse.R
import com.skray9403.voltpulse.VoltPulseApp
import com.skray9403.voltpulse.data.AlarmConfig
import com.skray9403.voltpulse.data.BatteryAlarmEvent
import com.skray9403.voltpulse.data.BatteryAnalyticsCalculator
import com.skray9403.voltpulse.data.BatterySnapshot
import com.skray9403.voltpulse.data.NotificationPriorityMode
import com.skray9403.voltpulse.data.SleepMetrics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class BatteryMonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var notificationManager: NotificationManager
    private lateinit var overlayController: FloatingOverlayController

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        overlayController = FloatingOverlayController(this)
        createChannels()

        val app = application as VoltPulseApp
        app.monitorEngine.start()

        startForeground(
            NOTIFICATION_ID_LIVE,
            buildLiveNotification(
                app.monitorEngine.snapshot.value,
                app.monitorEngine.sleepMetrics.value,
                app.settingsStore.config.value
            )
        )

        scope.launch {
            app.monitorEngine.snapshot.collectLatest { snap ->
                val cfg = app.settingsStore.config.value
                if (cfg.persistentNotification) {
                    notificationManager.notify(
                        NOTIFICATION_ID_LIVE,
                        buildLiveNotification(snap, app.monitorEngine.sleepMetrics.value, cfg)
                    )
                }
                if (cfg.floatingOverlay) {
                    overlayController.showOrUpdate(snap, cfg.useFahrenheit)
                } else {
                    overlayController.hide()
                }
            }
        }

        scope.launch {
            app.monitorEngine.alarmEvents.collect { event ->
                postAlarmNotification(event)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        overlayController.hide()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val liveChannel = NotificationChannel(
                CHANNEL_LIVE,
                "Live Battery Monitor",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent real-time current, power, and temperature monitoring"
                setShowBadge(false)
            }
            val alarmChannel = NotificationChannel(
                CHANNEL_ALARMS,
                "Battery Alarms & Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Charge limit, full charge, low battery, and temperature alarms"
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(liveChannel)
            notificationManager.createNotificationChannel(alarmChannel)
        }
    }

    private fun buildLiveNotification(
        snap: BatterySnapshot,
        sleep: SleepMetrics,
        cfg: AlarmConfig
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val sign = if (snap.currentNowMa > 0) "+" else ""
        val tempStr = BatteryAnalyticsCalculator.formatTemperature(snap.temperatureC, cfg.useFahrenheit)
        val title = "${snap.level}% • ${snap.chargingSpeedLabel} • $tempStr"

        val parts = mutableListOf(
            "${sign}${"%.0f".format(snap.currentNowMa)} mA • ${"%.1f".format(snap.powerWatts)} W • ${snap.voltageMv} mV"
        )
        if (cfg.showScreenStats) {
            parts += "SoT ${BatteryAnalyticsCalculator.formatDuration(sleep.screenOnMs)}"
        }
        if (cfg.showSleepStats) {
            parts += "Deep Sleep ${(sleep.deepSleepRatio * 100).toInt()}%"
        }

        val priority = when (cfg.notificationPriority) {
            NotificationPriorityMode.HIGH -> NotificationCompat.PRIORITY_HIGH
            NotificationPriorityMode.DEFAULT -> NotificationCompat.PRIORITY_DEFAULT
            NotificationPriorityMode.MINIMAL -> NotificationCompat.PRIORITY_MIN
        }
        val visibility = if (cfg.showOnSecureLockscreen) {
            NotificationCompat.VISIBILITY_PUBLIC
        } else {
            NotificationCompat.VISIBILITY_SECRET
        }

        return NotificationCompat.Builder(this, CHANNEL_LIVE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(parts.joinToString(" • "))
            .setPriority(priority)
            .setVisibility(visibility)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .build()
    }

    private fun postAlarmNotification(event: BatteryAlarmEvent) {
        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ALARMS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(event.title)
            .setContentText(event.message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        notificationManager.notify(event.title.hashCode(), notification)
    }

    companion object {
        const val CHANNEL_LIVE = "voltpulse_live"
        const val CHANNEL_ALARMS = "voltpulse_alarms"
        private const val NOTIFICATION_ID_LIVE = 4001

        fun start(context: Context) {
            val intent = Intent(context, BatteryMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
