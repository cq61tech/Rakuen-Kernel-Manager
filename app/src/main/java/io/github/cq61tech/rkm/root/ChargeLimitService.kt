package io.github.cq61tech.rkm.root

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.cq61tech.rkm.MainActivity
import io.github.cq61tech.rkm.R
import io.github.cq61tech.rkm.data.HardwareControlsConfig
import io.github.cq61tech.rkm.data.PrefsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class ChargeLimitService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var limitPercent: Int = 85
    @Volatile private var pausedByLimit: Boolean = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Intent.ACTION_BATTERY_CHANGED) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            if (level < 0) return
            val pct = (level * 100) / scale
            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0

            if (!plugged) {
                if (pausedByLimit) {
                    pausedByLimit = false
                    scope.launch { HardwareBridge.setSlateModeSync(false) }
                }
                return
            }

            if (pct >= limitPercent && !pausedByLimit) {
                pausedByLimit = true
                scope.launch { HardwareBridge.setSlateModeSync(true) }
            } else if (pct <= (limitPercent - 3).coerceAtLeast(50) && pausedByLimit) {
                pausedByLimit = false
                scope.launch { HardwareBridge.setSlateModeSync(false) }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(batteryReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(batteryReceiver, filter)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            if (pausedByLimit) {
                pausedByLimit = false
                scope.launch { HardwareBridge.setSlateModeSync(false) }
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val cfg = HardwareControlsConfig.fromJson(PrefsManager(this).load().hardwareConfigJson)
        if (!cfg.chargeLimitEnabled) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        limitPercent = cfg.chargeLimitPercent

        val notif = buildNotification(limitPercent)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        return START_STICKY
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Rakuen Şarj Limiti",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(limit: Int): Notification {
        val pi = PendingIntent.getActivity(
            this,
            2,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Rakuen Şarj Limiti")
            .setContentText("%$limit")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(pi)
            .build()
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(batteryReceiver)
        } catch (_: Exception) {
        }
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "rkm_charge_limit"
        private const val NOTIF_ID = 9812
        private const val ACTION_STOP = "io.github.cq61tech.rkm.STOP_CHARGE_LIMIT"

        fun sync(context: Context, cfg: HardwareControlsConfig) {
            if (cfg.chargeLimitEnabled) {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, ChargeLimitService::class.java)
                )
            } else {
                context.stopService(
                    Intent(context, ChargeLimitService::class.java).apply { action = ACTION_STOP }
                )
            }
        }
    }
}
