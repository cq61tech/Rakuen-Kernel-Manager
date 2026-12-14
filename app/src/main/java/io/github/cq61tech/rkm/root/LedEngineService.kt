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
import android.media.AudioManager
import android.media.audiofx.Visualizer
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.cq61tech.rkm.MainActivity
import io.github.cq61tech.rkm.R
import io.github.cq61tech.rkm.data.LedAudioStyle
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
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

class LedEngineService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var effectJob: Job? = null
    private var flashJob: Job? = null
    private var tempWatcherJob: Job? = null

    @Volatile private var config: LedStudioConfig = LedStudioConfig()
    @Volatile private var batteryPct: Int = 50
    @Volatile private var isCharging: Boolean = false
    @Volatile private var isScreenOn: Boolean = true
    @Volatile private var currentTempC: Int = 35
    @Volatile private var activeSignature: String = ""
    @Volatile private var isFlashingNotification: Boolean = false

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
                    if (!isFlashingNotification) evaluateAndApply()
                }
                Intent.ACTION_SCREEN_ON -> {
                    isScreenOn = true
                    if (!isFlashingNotification) evaluateAndApply()
                }
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenOn = false
                    if (!isFlashingNotification) evaluateAndApply()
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
            flashJob?.cancel()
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

        if (intent?.action == ACTION_NOTIF_FLASH) {
            val ruleId = intent.getStringExtra(EXTRA_RULE_ID).orEmpty()
            handleNotificationFlash(ruleId)
            return START_NOT_STICKY
        }

        reloadConfig()
        return START_STICKY
    }

    private fun handleNotificationFlash(ruleId: String) {
        val raw = PrefsManager(this).load().ledConfigJson
        config = LedStudioConfig.fromJson(raw)
        val rule = config.rules.firstOrNull { it.id == ruleId && it.enabled } ?: run {
            if (!config.needsBackgroundService()) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            return
        }

        flashJob?.cancel()
        effectJob?.cancel()
        isFlashingNotification = true

        flashJob = scope.launch {
            try {
                LedBridge.setOverrideSync(true)
                val scaled = rule.color.scaled(config.brightnessPercent)
                when (rule.action) {
                    LedRuleAction.FLASH, LedRuleAction.STROBE -> {
                        val onTime = rule.speedMs.toLong().coerceIn(45L, 300L)
                        val offTime = (onTime * 0.85f).toLong().coerceAtLeast(45L)
                        repeat(6) {
                            LedBridge.setRgbFastSync(scaled.r, scaled.g, scaled.b)
                            delay(onTime)
                            LedBridge.setRgbFastSync(0, 0, 0)
                            delay(offTime)
                        }
                    }
                    LedRuleAction.SOLID -> {
                        LedBridge.setRgbFastSync(scaled.r, scaled.g, scaled.b)
                        delay(2600L)
                    }
                    LedRuleAction.HW_BREATHE -> {
                        LedBridge.setHwBreatheSync(scaled, 400, 300, 500, 500)
                        delay(3000L)
                    }
                    LedRuleAction.PARTY -> {
                        val endAt = System.currentTimeMillis() + 2600L
                        val pal = listOf(
                            LedRgb(255, 0, 0),
                            LedRgb(0, 255, 80),
                            LedRgb(0, 120, 255),
                            LedRgb(255, 0, 220),
                            LedRgb(0, 240, 255)
                        )
                        var idx = 0
                        while (isActive && System.currentTimeMillis() < endAt) {
                            val c = pal[idx % pal.size].scaled(config.brightnessPercent)
                            LedBridge.setRgbFastSync(c.r, c.g, c.b)
                            idx++
                            delay(75L)
                        }
                    }
                    LedRuleAction.RAINBOW -> {
                        val endAt = System.currentTimeMillis() + 2600L
                        val hsv = floatArrayOf(0f, 1f, 1f)
                        while (isActive && System.currentTimeMillis() < endAt) {
                            val argb = AndroidColor.HSVToColor(hsv)
                            val c = LedRgb(
                                AndroidColor.red(argb),
                                AndroidColor.green(argb),
                                AndroidColor.blue(argb)
                            ).scaled(config.brightnessPercent)
                            LedBridge.setRgbFastSync(c.r, c.g, c.b)
                            hsv[0] = (hsv[0] + 15f) % 360f
                            delay(40L)
                        }
                    }
                    LedRuleAction.OFF -> {
                        LedBridge.setRgbFastSync(0, 0, 0)
                        delay(1500L)
                    }
                }
            } finally {
                isFlashingNotification = false
                activeSignature = ""
                if (config.needsBackgroundService()) {
                    evaluateAndApply()
                } else {
                    LedBridge.applyStaticOrHwConfigSync(config)
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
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
                if (!isFlashingNotification) evaluateAndApply()
                delay(5000)
            }
        }
    }

    private fun findMatchingRule(cfg: LedStudioConfig): LedAutomationRule? {
        if (!cfg.automationEnabled) return null
        return cfg.rules.firstOrNull { rule ->
            if (!rule.enabled || rule.trigger == LedTrigger.NOTIFICATION) return@firstOrNull false
            when (rule.trigger) {
                LedTrigger.BATTERY_BELOW -> batteryPct <= rule.threshold
                LedTrigger.BATTERY_ABOVE -> batteryPct >= rule.threshold
                LedTrigger.CHARGING -> isCharging
                LedTrigger.DISCHARGING -> !isCharging
                LedTrigger.TEMP_ABOVE -> currentTempC >= rule.threshold
                LedTrigger.SCREEN_OFF -> !isScreenOn
                LedTrigger.SCREEN_ON -> isScreenOn
                LedTrigger.NOTIFICATION -> false
            }
        }
    }

    private fun evaluateAndApply() {
        val cfg = config
        val rule = findMatchingRule(cfg)

        val sig = if (rule != null) {
            "RULE:${rule.id}:${rule.action.id}:${rule.color}:${rule.speedMs}:${cfg.brightnessPercent}"
        } else if (cfg.enabled) {
            "MAIN:${cfg.mode.id}:${cfg.color}:${cfg.secondaryColor}:${cfg.brightnessPercent}:${cfg.animSpeedMs}:${cfg.audioStyle.id}:${cfg.audioSensitivity}:${cfg.customSmoothBlend}:${cfg.customSteps}:${cfg.hwOnMs}:${cfg.hwOffMs}:${cfg.hwRampUpMs}:${cfg.hwRampDownMs}:${cfg.dualModeR}:${cfg.dualModeG}:${cfg.dualModeB}"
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
                LedMode.AUDIO -> runAudioRhythmLoop(cfg)
                LedMode.HEARTBEAT -> runHeartbeatLoop(cfg.color, cfg.animSpeedMs, cfg.brightnessPercent)
                LedMode.CANDLE -> runCandleLoop(cfg.color, cfg.animSpeedMs, cfg.brightnessPercent)
                LedMode.POLICE -> runPoliceLoop(cfg.color, cfg.secondaryColor, cfg.animSpeedMs, cfg.brightnessPercent)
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

    private suspend fun runAudioRhythmLoop(cfg: LedStudioConfig) {
        LedBridge.grantAudioPermissionSync(packageName)
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        var visualizer: Visualizer? = null

        try {
            val vis = Visualizer(0)
            visualizer = vis
            vis.enabled = false
            val range = Visualizer.getCaptureSizeRange()
            val capSize = 256.coerceIn(range[0], range[1])
            vis.captureSize = capSize
            vis.scalingMode = Visualizer.SCALING_MODE_NORMALIZED
            vis.enabled = true

            val fft = ByteArray(capSize)
            val wave = ByteArray(capSize)
            val gain = 0.6f + (cfg.audioSensitivity / 100f) * 2.2f
            val shiftColors = listOf(
                LedRgb(255, 0, 120),
                LedRgb(0, 240, 255),
                LedRgb(170, 0, 255),
                LedRgb(0, 255, 90),
                LedRgb(255, 110, 0),
                LedRgb(0, 100, 255)
            )

            var smoothBass = 0f
            var smoothMid = 0f
            var smoothHigh = 0f
            var avgEnergy = 0.15f
            var colorIdx = 0
            var lastBeatTime = 0L

            while (scope.isActive) {
                var bass = 0f
                var mid = 0f
                var high = 0f
                var gotAudio = false

                if (vis.getFft(fft) == Visualizer.SUCCESS) {
                    val bins = capSize / 2
                    for (k in 1 until bins) {
                        val re = fft[2 * k].toFloat()
                        val im = fft[2 * k + 1].toFloat()
                        val mag = hypot(re, im) / 128f
                        when {
                            k <= 3 -> bass += mag
                            k <= 14 -> mid += mag
                            k <= 42 -> high += mag
                        }
                    }
                    bass = ((bass / 3f) * gain).coerceIn(0f, 1f)
                    mid = ((mid / 11f) * gain).coerceIn(0f, 1f)
                    high = ((high / 28f) * gain).coerceIn(0f, 1f)
                    gotAudio = (bass + mid + high) > 0.03f
                }

                if (!gotAudio && vis.getWaveForm(wave) == Visualizer.SUCCESS) {
                    var sum = 0f
                    for (b in wave) {
                        sum += abs((b.toInt() and 0xFF) - 128)
                    }
                    val rms = ((sum / wave.size) / 64f * gain).coerceIn(0f, 1f)
                    if (rms > 0.03f) {
                        bass = rms
                        mid = rms * 0.7f
                        high = rms * 0.5f
                        gotAudio = true
                    }
                }

                val musicActive = audioManager?.isMusicActive ?: true
                if (!gotAudio && !musicActive) {
                    smoothBass *= 0.7f
                    smoothMid *= 0.7f
                    smoothHigh *= 0.7f
                } else {
                    smoothBass = smoothBass * 0.45f + bass * 0.55f
                    smoothMid = smoothMid * 0.50f + mid * 0.50f
                    smoothHigh = smoothHigh * 0.50f + high * 0.50f
                }

                val energy = (smoothBass * 0.6f + smoothMid * 0.25f + smoothHigh * 0.15f).coerceIn(0f, 1f)
                avgEnergy = avgEnergy * 0.90f + energy * 0.10f

                val outColor = if (energy < 0.035f) {
                    LedRgb(0, 0, 0)
                } else {
                    when (cfg.audioStyle) {
                        LedAudioStyle.SPECTRUM -> {
                            val r = (smoothBass * 255f + smoothHigh * 60f).toInt().coerceIn(0, 255)
                            val g = (smoothMid * 255f).toInt().coerceIn(0, 255)
                            val b = (smoothHigh * 255f + smoothBass * 80f).toInt().coerceIn(0, 255)
                            LedRgb(r, g, b)
                        }
                        LedAudioStyle.BASS_PULSE -> {
                            val boost = (energy * 1.25f).coerceIn(0.08f, 1f)
                            LedRgb(
                                (cfg.color.r * boost).toInt().coerceIn(0, 255),
                                (cfg.color.g * boost).toInt().coerceIn(0, 255),
                                (cfg.color.b * boost).toInt().coerceIn(0, 255)
                            )
                        }
                        LedAudioStyle.BEAT_SHIFT -> {
                            val now = System.currentTimeMillis()
                            if (smoothBass > avgEnergy * 1.32f && smoothBass > 0.22f && now - lastBeatTime > 210L) {
                                colorIdx = (colorIdx + 1) % shiftColors.size
                                lastBeatTime = now
                            }
                            val base = shiftColors[colorIdx]
                            val boost = (0.25f + energy * 0.95f).coerceIn(0.15f, 1f)
                            LedRgb(
                                (base.r * boost).toInt().coerceIn(0, 255),
                                (base.g * boost).toInt().coerceIn(0, 255),
                                (base.b * boost).toInt().coerceIn(0, 255)
                            )
                        }
                    }
                }

                val scaled = if (outColor == LedRgb(0, 0, 0)) outColor else outColor.scaled(cfg.brightnessPercent)
                LedBridge.setRgbFastSync(scaled.r, scaled.g, scaled.b)
                delay(36L)
            }
        } catch (_: Exception) {
            // Visualizer baslatilamazsa sessizce yumusak nabiza dus
            runHeartbeatLoop(cfg.color, 180, cfg.brightnessPercent)
        } finally {
            try {
                visualizer?.enabled = false
                visualizer?.release()
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun runHeartbeatLoop(base: LedRgb, speedMs: Int, brightness: Int) {
        val unit = (speedMs.toLong().coerceIn(40L, 400L) / 2L).coerceAtLeast(35L)
        while (scope.isActive) {
            val steps = listOf(0.15f, 0.55f, 1.0f, 0.35f, 0.12f, 0.85f, 0.45f, 0.12f, 0f)
            for (s in steps) {
                val c = if (s <= 0.01f) LedRgb(0, 0, 0) else LedRgb(
                    (base.r * s).toInt(),
                    (base.g * s).toInt(),
                    (base.b * s).toInt()
                ).scaled(brightness)
                LedBridge.setRgbFastSync(c.r, c.g, c.b)
                delay(unit)
            }
            delay(unit * 5L)
        }
    }

    private suspend fun runCandleLoop(base: LedRgb, speedMs: Int, brightness: Int) {
        val wait = speedMs.toLong().coerceIn(35L, 250L)
        while (scope.isActive) {
            val flicker = 0.35f + Random.nextFloat() * 0.65f
            val warmShift = 0.85f + Random.nextFloat() * 0.15f
            val c = LedRgb(
                (base.r * flicker).toInt().coerceIn(0, 255),
                (base.g * flicker * warmShift).toInt().coerceIn(0, 255),
                (base.b * flicker * 0.8f).toInt().coerceIn(0, 255)
            ).scaled(brightness)
            LedBridge.setRgbFastSync(c.r, c.g, c.b)
            delay(wait)
        }
    }

    private suspend fun runPoliceLoop(c1: LedRgb, c2: LedRgb, speedMs: Int, brightness: Int) {
        val flash = speedMs.toLong().coerceIn(35L, 250L)
        val a = c1.scaled(brightness)
        val b = c2.scaled(brightness)
        while (scope.isActive) {
            repeat(2) {
                LedBridge.setRgbFastSync(a.r, a.g, a.b)
                delay(flash)
                LedBridge.setRgbFastSync(0, 0, 0)
                delay(flash / 2)
            }
            delay(flash)
            repeat(2) {
                LedBridge.setRgbFastSync(b.r, b.g, b.b)
                delay(flash)
                LedBridge.setRgbFastSync(0, 0, 0)
                delay(flash / 2)
            }
            delay(flash)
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
            LedRuleAction.FLASH, LedRuleAction.STROBE -> {
                val wait = rule.speedMs.toLong().coerceAtLeast(40L)
                while (scope.isActive) {
                    LedBridge.setRgbFastSync(scaled.r, scaled.g, scaled.b)
                    delay(wait)
                    LedBridge.setRgbFastSync(0, 0, 0)
                    delay(wait)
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
            "Rakuen LED",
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
            .setContentTitle("Rakuen LED")
            .setContentText("Aktif")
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
        flashJob?.cancel()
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
        private const val ACTION_NOTIF_FLASH = "io.github.cq61tech.rkm.NOTIF_FLASH"
        private const val EXTRA_RULE_ID = "rule_id"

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

        fun triggerNotificationFlash(context: Context, ruleId: String) {
            val intent = Intent(context, LedEngineService::class.java).apply {
                action = ACTION_NOTIF_FLASH
                putExtra(EXTRA_RULE_ID, ruleId)
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
