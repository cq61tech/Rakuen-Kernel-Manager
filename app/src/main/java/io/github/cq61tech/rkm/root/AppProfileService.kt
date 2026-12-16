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
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.cq61tech.rkm.MainActivity
import io.github.cq61tech.rkm.R
import io.github.cq61tech.rkm.data.KernelProfile
import io.github.cq61tech.rkm.data.PowerToolsConfig
import io.github.cq61tech.rkm.data.PrefsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AppProfileService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var watchJob: Job? = null

    @Volatile private var config: PowerToolsConfig = PowerToolsConfig()
    @Volatile private var isScreenOn: Boolean = true
    @Volatile private var appliedKey: String = "default"

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON -> isScreenOn = true
                Intent.ACTION_SCREEN_OFF -> isScreenOn = false
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenOn = pm?.isInteractive ?: true

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(screenReceiver, filter)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            watchJob?.cancel()
            restoreDefaultIfNeeded()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }

        reloadAndWatch()
        return START_STICKY
    }

    private fun reloadAndWatch() {
        val settings = PrefsManager(this).load()
        config = PowerToolsConfig.fromJson(settings.powerToolsJson)

        if (!config.needsService()) {
            watchJob?.cancel()
            restoreDefaultIfNeeded()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        watchJob?.cancel()
        watchJob = scope.launch {
            while (isActive) {
                if (isScreenOn) {
                    val pkg = PowerToolsBridge.readForegroundPackageSync()
                    if (pkg.isNotEmpty() && pkg != packageName) {
                        val rule = config.appRules.firstOrNull { it.enabled && it.packageName == pkg }
                        val targetProfile = rule?.profile ?: KernelProfile.DEFAULT
                        val targetKey = if (rule != null) "${rule.packageName}:${targetProfile.id}" else "default"
                        if (targetKey != appliedKey) {
                            appliedKey = targetKey
                            val curSettings = PrefsManager(this@AppProfileService).load()
                            PowerToolsBridge.applyKernelProfile(targetProfile, curSettings)
                        }
                    }
                    delay(2000L)
                } else {
                    delay(4000L)
                }
            }
        }
    }

    private fun restoreDefaultIfNeeded() {
        if (appliedKey != "default") {
            appliedKey = "default"
            val curSettings = PrefsManager(this).load()
            scope.launch {
                PowerToolsBridge.applyKernelProfile(KernelProfile.DEFAULT, curSettings)
            }
        }
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Rakuen Profiller",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(): Notification {
        val pi = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Rakuen Profiller")
            .setContentText("Aktif")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(pi)
            .build()
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: Exception) {
        }
        watchJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "rkm_app_profiles"
        private const val NOTIF_ID = 9811
        private const val ACTION_STOP = "io.github.cq61tech.rkm.STOP_APP_PROFILES"

        fun sync(context: Context, cfg: PowerToolsConfig) {
            if (cfg.needsService()) {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, AppProfileService::class.java)
                )
            } else {
                context.stopService(
                    Intent(context, AppProfileService::class.java).apply { action = ACTION_STOP }
                )
            }
        }
    }
}
