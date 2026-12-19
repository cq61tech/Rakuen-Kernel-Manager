package io.github.cq61tech.rkm.root

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.topjohnwu.superuser.Shell
import io.github.cq61tech.rkm.MainActivity
import io.github.cq61tech.rkm.R
import io.github.cq61tech.rkm.data.KeyActionConfig
import io.github.cq61tech.rkm.data.KeyActionType
import io.github.cq61tech.rkm.data.KeysStudioConfig
import io.github.cq61tech.rkm.data.PrefsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.CopyOnWriteArrayList

class KeyRemapService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val activeProcesses = CopyOnWriteArrayList<Process>()
    private var readerJobs = mutableListOf<Job>()

    @Volatile private var currentConfig = KeysStudioConfig()
    @Volatile private var torchEnabled = false
    private var rearCameraId: String? = null

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == rearCameraId) {
                torchEnabled = enabled
            }
        }
    }

    private inner class GestureDetector(
        private val single: () -> KeyActionConfig,
        private val doubleTap: () -> KeyActionConfig,
        private val longPress: () -> KeyActionConfig,
        private val screenOff: () -> KeyActionConfig,
        private val allowScreenOff: () -> Boolean
    ) {
        private var longJob: Job? = null
        private var singleJob: Job? = null
        private var longFired = false
        private var screenOffConsumed = false
        private var pendingSingle = false

        fun onDown() {
            val pm = getSystemService(PowerManager::class.java)
            val screenOn = pm?.isInteractive ?: true
            if (!screenOn) {
                val offAct = screenOff()
                if (allowScreenOff() && offAct.type != KeyActionType.NONE) {
                    screenOffConsumed = true
                    executeAction(offAct)
                }
                return
            }

            screenOffConsumed = false
            longFired = false
            longJob?.cancel()

            val lp = longPress()
            if (lp.type != KeyActionType.NONE) {
                longJob = scope.launch {
                    delay(currentConfig.longPressMs.toLong())
                    longFired = true
                    pendingSingle = false
                    singleJob?.cancel()
                    executeAction(lp)
                }
            }
        }

        fun onUp() {
            longJob?.cancel()
            if (screenOffConsumed) {
                screenOffConsumed = false
                return
            }
            if (longFired) {
                longFired = false
                return
            }

            val dbl = doubleTap()
            val sgl = single()
            if (dbl.type == KeyActionType.NONE) {
                if (sgl.type != KeyActionType.NONE) {
                    executeAction(sgl)
                }
                return
            }

            if (pendingSingle) {
                pendingSingle = false
                singleJob?.cancel()
                executeAction(dbl)
            } else {
                pendingSingle = true
                singleJob?.cancel()
                singleJob = scope.launch {
                    delay(currentConfig.doubleTapMs.toLong())
                    if (pendingSingle) {
                        pendingSingle = false
                        if (sgl.type != KeyActionType.NONE) {
                            executeAction(sgl)
                        }
                    }
                }
            }
        }
    }

    private val bixbyDetector = GestureDetector(
        single = { currentConfig.bixbySingleAction },
        doubleTap = { currentConfig.bixbyDoubleAction },
        longPress = { currentConfig.bixbyLongAction },
        screenOff = { currentConfig.bixbyScreenOffAction },
        allowScreenOff = { currentConfig.bixbyScreenOff }
    )

    private val homeDetector = GestureDetector(
        single = { currentConfig.homeSingleAction },
        doubleTap = { currentConfig.homeDoubleAction },
        longPress = { currentConfig.homeLongAction },
        screenOff = { KeyActionConfig(KeyActionType.WAKE_SLEEP) },
        allowScreenOff = { currentConfig.homeAodWake }
    )

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val cm = getSystemService(CameraManager::class.java)
        try {
            rearCameraId = cm?.cameraIdList?.firstOrNull { id ->
                val c = cm.getCameraCharacteristics(id)
                val flash = c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                flash && facing
            } ?: cm?.cameraIdList?.firstOrNull()
            cm?.registerTorchCallback(torchCallback, mainHandler)
        } catch (_: Exception) {
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopReaders()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val cfg = KeysStudioConfig.fromJson(PrefsManager(this).load().keysConfigJson)
        currentConfig = cfg
        if (!cfg.needsBackgroundService()) {
            stopReaders()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notif = buildNotification(cfg)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }

        restartReaders(cfg)
        return START_STICKY
    }

    private fun stopReaders() {
        readerJobs.forEach { it.cancel() }
        readerJobs.clear()
        activeProcesses.forEach { runCatching { it.destroyForcibly() } }
        activeProcesses.clear()
    }

    private fun restartReaders(cfg: KeysStudioConfig) {
        stopReaders()
        if (cfg.bixbyMode == 2) {
            readerJobs += scope.launch {
                listenLoop("gpio_keys", "524b020") { token ->
                    if (token.endsWith("524b0201")) bixbyDetector.onDown()
                    else if (token.endsWith("524b0200")) bixbyDetector.onUp()
                }
            }
        }
        if (cfg.homeMode == 3) {
            readerJobs += scope.launch {
                listenLoop("sec_touchscreen", "524b010") { token ->
                    if (token.endsWith("524b0101")) homeDetector.onDown()
                    else if (token.endsWith("524b0100")) homeDetector.onUp()
                }
            }
        }
    }

    private suspend fun listenLoop(devName: String, hexFilter: String, onToken: (String) -> Unit) {
        while (scope.isActive) {
            val devPath = KeysBridge.findInputDeviceSync(devName)
            if (devPath == null) {
                delay(3000)
                continue
            }
            var proc: Process? = null
            try {
                proc = ProcessBuilder(
                    "su", "-c",
                    "exec getevent $devPath | grep --line-buffered -i '$hexFilter'"
                ).redirectErrorStream(true).start()
                activeProcesses.add(proc)
                BufferedReader(InputStreamReader(proc.inputStream)).use { br ->
                    while (scope.isActive) {
                        val line = br.readLine() ?: break
                        val lower = line.trim().lowercase()
                        if (lower.contains(hexFilter)) {
                            onToken(lower)
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                if (proc != null) {
                    activeProcesses.remove(proc)
                    runCatching { proc.destroyForcibly() }
                }
            }
            delay(1500)
        }
    }

    private fun executeAction(action: KeyActionConfig) {
        scope.launch {
            when (action.type) {
                KeyActionType.NONE -> Unit
                KeyActionType.LAUNCH_APP -> {
                    val pkg = action.packageName
                    if (pkg.isNotBlank()) {
                        val launch = packageManager.getLaunchIntentForPackage(pkg)
                        if (launch != null) {
                            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                            runCatching { startActivity(launch) }.onFailure {
                                Shell.cmd("monkey -p '$pkg' -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1").exec()
                            }
                        } else {
                            Shell.cmd("monkey -p '$pkg' -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1").exec()
                        }
                    }
                }
                KeyActionType.FLASHLIGHT -> toggleFlashlight()
                KeyActionType.SCREENSHOT -> Shell.cmd("input keyevent 120").exec()
                KeyActionType.CAMERA -> Shell.cmd("am start -a android.media.action.STILL_IMAGE_CAMERA >/dev/null 2>&1").exec()
                KeyActionType.MEDIA_PLAY_PAUSE -> Shell.cmd("input keyevent 85").exec()
                KeyActionType.MEDIA_NEXT -> Shell.cmd("input keyevent 87").exec()
                KeyActionType.MEDIA_PREV -> Shell.cmd("input keyevent 88").exec()
                KeyActionType.TOGGLE_RINGER -> cycleRinger()
                KeyActionType.LOCK_SCREEN -> Shell.cmd("input keyevent 223").exec()
                KeyActionType.WAKE_SLEEP -> Shell.cmd("input keyevent 26").exec()
                KeyActionType.HOME -> Shell.cmd("input keyevent 3").exec()
                KeyActionType.BACK -> Shell.cmd("input keyevent 4").exec()
                KeyActionType.RECENTS -> Shell.cmd("input keyevent 187").exec()
                KeyActionType.LAST_APP -> Shell.cmd("input keyevent 187; sleep 0.14; input keyevent 187").exec()
                KeyActionType.NOTIFICATIONS -> Shell.cmd("cmd statusbar expand-notifications").exec()
                KeyActionType.QUICK_SETTINGS -> Shell.cmd("cmd statusbar expand-settings").exec()
                KeyActionType.CYCLE_PROFILE -> {
                    val p = KeysBridge.cyclePerformanceProfileSync()
                    showToast("RKM Profile: $p")
                }
                KeyActionType.TOGGLE_THERMAL -> {
                    val disabled = KeysBridge.toggleThermalDisablerSync()
                    showToast(if (disabled) "Thermal Limit: OFF" else "Thermal Limit: ON")
                }
                KeyActionType.SHELL_COMMAND -> {
                    if (action.shellCommand.isNotBlank()) {
                        Shell.cmd(action.shellCommand).exec()
                    }
                }
            }
        }
    }

    private fun toggleFlashlight() {
        val cm = getSystemService(CameraManager::class.java) ?: return
        val id = rearCameraId ?: return
        runCatching {
            val next = !torchEnabled
            cm.setTorchMode(id, next)
            torchEnabled = next
        }
    }

    private fun cycleRinger() {
        val am = getSystemService(AudioManager::class.java) ?: return
        val next = when (am.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
            AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        runCatching { am.ringerMode = next }.onFailure {
            val fallback = if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                AudioManager.RINGER_MODE_VIBRATE
            } else {
                AudioManager.RINGER_MODE_NORMAL
            }
            runCatching { am.ringerMode = fallback }
        }
        val label = when (am.ringerMode) {
            AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
            AudioManager.RINGER_MODE_SILENT -> "Silent"
            else -> "Sound"
        }
        showToast("Ringer: $label")
    }

    private fun showToast(msg: String) {
        mainHandler.post {
            Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Key Remap Service",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(cfg: KeysStudioConfig): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val parts = mutableListOf<String>()
        if (cfg.bixbyMode == 2) parts += "Bixby"
        if (cfg.homeMode == 3) parts += "Force Home"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Rakuen Keys Active")
            .setContentText("Listening: ${parts.joinToString(" + ")}")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openIntent)
            .build()
    }

    override fun onDestroy() {
        runCatching { getSystemService(CameraManager::class.java)?.unregisterTorchCallback(torchCallback) }
        stopReaders()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "rkm_keys_remap"
        private const val NOTIF_ID = 4109
        private const val ACTION_SYNC = "io.github.cq61tech.rkm.KEYS_SYNC"
        private const val ACTION_STOP = "io.github.cq61tech.rkm.KEYS_STOP"

        fun sync(context: Context, cfg: KeysStudioConfig) {
            val intent = Intent(context, KeyRemapService::class.java).apply {
                action = if (cfg.needsBackgroundService()) ACTION_SYNC else ACTION_STOP
            }
            if (cfg.needsBackgroundService()) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.stopService(intent)
            }
        }
    }
}
