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
import android.graphics.Color as AndroidColor
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.cq61tech.rkm.MainActivity
import io.github.cq61tech.rkm.R
import io.github.cq61tech.rkm.data.LedAutomationRule
import io.github.cq61tech.rkm.data.LedMode
import io.github.cq61tech.rkm.data.LedRgb
import io.github.cq61tech.rkm.data.LedRuleAction
import io.github.cq61tech.rkm.data.LedStudioConfig
import io.github.cq61tech.rkm.data.LedTrigger
import io.github.cq61tech.rkm.data.PrefsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class LedEngineService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var effectJob: Job? = null
    private var tempWatcherJob: Job? = null

    @Volatile private var config: LedStudioConfig = LedStudioConfig()
    @Volatile private var batteryPct: Int = 50
    @Volatile private var isCharging: Boolean = false
    @Volatile private var isScreenOn: Boolean = true
    @Volatile private var currentTempC: Int = 35
    @Volatile private var activeSignature: String = ""

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                    if (level >= 0) batteryPct = (level * 100) / scale
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        status == BatteryManager.BATTERY_STATUS_FULL
                    val batTemp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) / 10
                    if (batTemp > currentTempC) currentTempC = batTemp
                    evaluateAndApply()
                }
                Intent.ACTION_SCREEN_ON -> {
                    isScreenOn = true
                    evaluateAndApply()
                }
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenOn = false
                    evaluateAndApply()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenOn = pm?.isInteractive ?: true

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        val sticky = if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(stateReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(stateReceiver, filter)
        }
        sticky?.let {
            val level = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = it.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            if (level >= 0) batteryPct = (level * 100) / scale
            val status = it.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            effectJob?.cancel()
            tempWatcherJob?.cancel()
            val fade = config.notificationFadeMs
            scope.launch { LedBridge.turnOffAndReleaseSync(fade) }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }

        reloadConfig()
        return START_STICKY
    }

    private fun reloadConfig() {
        val raw = PrefsManager(this).load().ledConfigJson
        config = LedStudioConfig.fromJson(raw)
        activeSignature = ""

        if (!config.needsBackgroundService()) {
            effectJob?.cancel()
            tempWatcherJob?.cancel()
            scope.launch { LedBridge.applyStaticOrHwConfigSync(config) }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        startTempWatcherIfNeeded()
        evaluateAndApply()
    }

    private fun startTempWatcherIfNeeded() {
        tempWatcherJob?.cancel()
        val hasTempRule = config.automationEnabled &&
            config.rules.any { it.enabled && it.trigger == LedTrigger.TEMP_ABOVE }
        if (!hasTempRule) return

        tempWatcherJob = scope.launch {
            while (isActive) {
                currentTempC = LedBridge.readMaxTempC()
                evaluateAndApply()
                delay(5000)
            }
        }
    }

    private fun findMatchingRule(cfg: LedStudioConfig): LedAutomationRule? {
        if (!cfg.automationEnabled) return null
        return cfg.rules.firstOrNull { rule ->
            if (!rule.enabled) return@firstOrNull false
            when (rule.trigger) {
                LedTrigger.BATTERY_BELOW -> batteryPct <= rule.threshold
                LedTrigger.BATTERY_ABOVE -> batteryPct >= rule.threshold
                LedTrigger.CHARGING -> isCharging
                LedTrigger.DISCHARGING -> !isCharging
                LedTrigger.TEMP_ABOVE -> currentTempC >= rule.threshold
                LedTrigger.SCREEN_OFF -> !isScreenOn
                LedTrigger.SCREEN_ON -> isScreenOn
            }
        }
    }

    private fun evaluateAndApply() {
        val cfg = config
        val rule = findMatchingRule(cfg)

        val sig = if (rule != null) {
            "RULE:${rule.id}:${rule.action.id}:${rule.color}:${rule.speedMs}:${cfg.brightnessPercent}"
        } else if (cfg.enabled) {
            "MAIN:${cfg.mode.id}:${cfg.color}:${cfg.brightnessPercent}:${cfg.animSpeedMs}:${cfg.customSmoothBlend}:${cfg.customSteps}:${cfg.hwOnMs}:${cfg.hwOffMs}:${cfg.hwRampUpMs}:${cfg.hwRampDownMs}:${cfg.dualModeR}:${cfg.dualModeG}:${cfg.dualModeB}"
        } else {
            "IDLE:${cfg.notificationFadeMs}"
        }

        if (sig == activeSignature) return
        activeSignature = sig

        effectJob?.cancel()
        effectJob = scope.launch {
            LedBridge.setNotificationFadeSync(cfg.notificationFadeMs)

            if (rule != null) {
                applyRuleEffect(cfg, rule)
                return@launch
            }

            if (!cfg.enabled) {
                LedBridge.turnOffAndReleaseSync(cfg.notificationFadeMs)
                return@launch
            }

            LedBridge.setOverrideSync(cfg.overrideSystem)
            when (cfg.mode) {
                LedMode.SOLID, LedMode.HW_BREATHE, LedMode.HW_DUAL -> {
                    LedBridge.applyStaticOrHwConfigSync(cfg)
                }
                LedMode.PARTY -> runPartyLoop(cfg.animSpeedMs, cfg.brightnessPercent)
                LedMode.RAINBOW -> runRainbowLoop(cfg.animSpeedMs, cfg.brightnessPercent)
                LedMode.CUSTOM -> runCustomLoop(
                    steps = cfg.customSteps,
                    stepMs = cfg.animSpeedMs,
                    smooth = cfg.customSmoothBlend,
                    brightness = cfg.brightnessPercent
                )
            }
        }
    }

    private suspend fun applyRuleEffect(cfg: LedStudioConfig, rule: LedAutomationRule) {
        if (rule.action == LedRuleAction.OFF) {
            LedBridge.setOverrideSync(true)
            LedBridge.setRgbFastSync(0, 0, 0)
            return
        }
        LedBridge.setOverrideSync(true)
        val scaled = rule.color.scaled(cfg.brightnessPercent)
        when (rule.action) {
            LedRuleAction.SOLID -> LedBridge.setRgbFastSync(scaled.r, scaled.g, scaled.b)
            LedRuleAction.HW_BREATHE -> LedBridge.setHwBreatheSync(scaled, 600, 600, 800, 800)
            LedRuleAction.PARTY -> runPartyLoop(rule.speedMs, cfg.brightnessPercent)
            LedRuleAction.RAINBOW -> runRainbowLoop(rule.speedMs, cfg.brightnessPercent)
            LedRuleAction.STROBE -> {
                while (scope.isActive) {
                    LedBridge.setRgbFastSync(scaled.r, scaled.g, scaled.b)
                    delay(rule.speedMs.toLong().coerceAtLeast(35L))
                    LedBridge.setRgbFastSync(0, 0, 0)
                    delay(rule.speedMs.toLong().coerceAtLeast(35L))
                }
            }
            LedRuleAction.OFF -> Unit
        }
    }

    private suspend fun runPartyLoop(speedMs: Int, brightness: Int) {
        val palette = listOf(
            LedRgb(255, 0, 0),
            LedRgb(0, 255, 0),
            LedRgb(0, 0, 255),
            LedRgb(255, 0, 255),
            LedRgb(0, 255, 255),
            LedRgb(255, 220, 0),
            LedRgb(255, 255, 255)
        )
        var i = 0
        val wait = speedMs.toLong().coerceIn(30L, 1500L)
        while (scope.isActive) {
            val c = palette[i % palette.size].scaled(brightness)
            LedBridge.setRgbFastSync(c.r, c.g, c.b)
            i++
            delay(wait)
        }
    }

    private suspend fun runRainbowLoop(speedMs: Int, brightness: Int) {
        var hue = 0f
        val hsv = floatArrayOf(0f, 1f, 1f)
        val wait = (speedMs / 2L).coerceIn(25L, 250L)
        while (scope.isActive) {
            hsv[0] = hue
            val argb = AndroidColor.HSVToColor(hsv)
            val c = LedRgb(
                AndroidColor.red(argb),
                AndroidColor.green(argb),
                AndroidColor.blue(argb)
            ).scaled(brightness)
            LedBridge.setRgbFastSync(c.r, c.g, c.b)
            hue = (hue + 6f) % 360f
            delay(wait)
        }
    }

    private suspend fun runCustomLoop(
        steps: List<LedRgb>,
        stepMs: Int,
        smooth: Boolean,
        brightness: Int
    ) {
        if (steps.isEmpty()) return
        if (steps.size == 1) {
            val c = steps[0].scaled(brightness)
            LedBridge.setRgbFastSync(c.r, c.g, c.b)
            return
        }
        var idx = 0
        val hold = stepMs.toLong().coerceIn(30L, 2000L)
        while (scope.isActive) {
            val from = steps[idx % steps.size]
            val to = steps[(idx + 1) % steps.size]
            if (!smooth) {
                val c = from.scaled(brightness)
                LedBridge.setRgbFastSync(c.r, c.g, c.b)
                delay(hold)
            } else {
                val frames = 10
                val frameDelay = (hold / frames).coerceAtLeast(25L)
                for (f in 0 until frames) {
                    val t = f.toFloat() / frames
                    val r = (from.r + (to.r - from.r) * t).toInt()
                    val g = (from.g + (to.g - from.g) * t).toInt()
                    val b = (from.b + (to.b - from.b) * t).toInt()
                    val c = LedRgb(r, g, b).scaled(brightness)
                    LedBridge.setRgbFastSync(c.r, c.g, c.b)
                    delay(frameDelay)
                }
            }
            idx++
        }
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Rakuen LED Studio Engine",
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
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Rakuen LED Studio")
            .setContentText("Custom RGB LED & automation active")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(pi)
            .build()
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(stateReceiver)
        } catch (_: Exception) {
        }
        effectJob?.cancel()
        tempWatcherJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "rkm_led_studio"
        private const val NOTIF_ID = 9810
        private const val ACTION_STOP = "io.github.cq61tech.rkm.STOP_LED_ENGINE"

        fun sync(context: Context, cfg: LedStudioConfig) {
            if (cfg.needsBackgroundService()) {
                val intent = Intent(context, LedEngineService::class.java)
                ContextCompat.startForegroundService(context, intent)
            } else {
                val stopIntent = Intent(context, LedEngineService::class.java).apply {
                    action = ACTION_STOP
                }
                context.stopService(stopIntent)
            }
        }
    }
}
