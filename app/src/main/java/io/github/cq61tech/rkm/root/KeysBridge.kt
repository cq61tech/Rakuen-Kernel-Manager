package io.github.cq61tech.rkm.root

import com.topjohnwu.superuser.Shell
import io.github.cq61tech.rkm.data.KeysStudioConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LiveKeysState(
    val supported: Boolean = false,
    val homeMode: Int = 0,
    val bixbyMode: Int = 0,
    val pressureLevel: Int = 3
)

object KeysBridge {
    private const val KEYS_DIR = "/sys/kernel/rakuen_keys"
    private const val TSP_CMD = "/sys/class/sec/tsp/cmd"
    private const val TSP_RES = "/sys/class/sec/tsp/cmd_result"
    private const val THERMAL_DISABLE = "/sys/kernel/rakuen_thermal/disable"
    private const val MALI = "/sys/devices/platform/17500000.mali"

    private val intRegex = Regex("""-?\d+""")
    @Volatile private var profileIndex = 0

    suspend fun readLiveState(): LiveKeysState = withContext(Dispatchers.IO) {
        if (KernelBridge.isOneUi()) return@withContext LiveKeysState(supported = false)
        val out = Shell.cmd(
            "echo \"OK=\$([ -d $KEYS_DIR ] && echo 1 || echo 0)\"",
            "echo \"HM=\$(cat $KEYS_DIR/home_mode 2>/dev/null)\"",
            "echo \"BM=\$(cat $KEYS_DIR/bixby_mode 2>/dev/null)\"",
            "if [ -w $TSP_CMD ]; then echo get_pressure_user_level > $TSP_CMD 2>/dev/null; echo \"PL=\$(cat $TSP_RES 2>/dev/null)\"; fi"
        ).exec().out

        val map = out.associate { line ->
            val idx = line.indexOf('=')
            if (idx > 0) line.substring(0, idx) to line.substring(idx + 1).trim() else "" to ""
        }
        val plRaw = map["PL"].orEmpty()
        val plNum = intRegex.findAll(plRaw).lastOrNull()?.value?.toIntOrNull()?.coerceIn(1, 5) ?: 3
        LiveKeysState(
            supported = map["OK"] == "1",
            homeMode = map["HM"]?.toIntOrNull()?.coerceIn(0, 3) ?: 0,
            bixbyMode = map["BM"]?.toIntOrNull()?.coerceIn(0, 2) ?: 0,
            pressureLevel = plNum
        )
    }

    fun applyConfigSync(cfg: KeysStudioConfig) {
        if (KernelBridge.isOneUi()) return
        val pFreq = if (cfg.homePressFreq == 0) 0 else cfg.homePressFreq.coerceIn(1200, 3500)
        val rFreq = if (cfg.homeReleaseFreq == 0) 0 else cfg.homeReleaseFreq.coerceIn(1200, 3500)
        val cmds = listOf(
            "if [ -d $KEYS_DIR ]; then " +
                "echo ${cfg.homeMode} > $KEYS_DIR/home_mode; " +
                "echo ${if (cfg.homeAodWake) 1 else 0} > $KEYS_DIR/home_aod_wake; " +
                "echo ${if (cfg.homePressEnabled) 1 else 0} > $KEYS_DIR/home_haptic_press_en; " +
                "echo ${if (cfg.homeReleaseEnabled) 1 else 0} > $KEYS_DIR/home_haptic_release_en; " +
                "echo ${cfg.homePressIntensity.coerceIn(0, 10000)} > $KEYS_DIR/home_press_intensity; " +
                "echo ${cfg.homeReleaseIntensity.coerceIn(0, 10000)} > $KEYS_DIR/home_release_intensity; " +
                "echo ${cfg.homePressDuration.coerceIn(1, 80)} > $KEYS_DIR/home_press_duration; " +
                "echo ${cfg.homeReleaseDuration.coerceIn(1, 80)} > $KEYS_DIR/home_release_duration; " +
                "echo $pFreq > $KEYS_DIR/home_press_freq; " +
                "echo $rFreq > $KEYS_DIR/home_release_freq; " +
                "echo ${if (cfg.homeOverdrive) 1 else 0} > $KEYS_DIR/home_overdrive; " +
                "echo ${cfg.bixbyMode} > $KEYS_DIR/bixby_mode; " +
                "echo ${cfg.bixbyKeycode.coerceIn(1, 767)} > $KEYS_DIR/bixby_keycode; " +
                "echo ${if (cfg.bixbyHaptic) 1 else 0} > $KEYS_DIR/bixby_haptic; " +
                "echo ${if (cfg.bixbyScreenOff) 1 else 0} > $KEYS_DIR/bixby_screen_off; " +
                "echo ${cfg.bixbyHapticIntensity.coerceIn(0, 10000)} > $KEYS_DIR/bixby_haptic_intensity; " +
                "echo ${cfg.bixbyHapticDuration.coerceIn(1, 60)} > $KEYS_DIR/bixby_haptic_duration; " +
                "fi",
            "if [ -w $TSP_CMD ]; then echo set_pressure_user_level,${cfg.pressureLevel.coerceIn(1, 5)} > $TSP_CMD 2>/dev/null; fi"
        )
        Shell.cmd(*cmds.toTypedArray()).exec()
    }

    suspend fun applyConfig(cfg: KeysStudioConfig) = withContext(Dispatchers.IO) {
        applyConfigSync(cfg)
    }

    suspend fun testHomeHaptic(mode: Int) = withContext(Dispatchers.IO) {
        Shell.cmd("[ -e $KEYS_DIR/home_test ] && echo ${mode.coerceIn(1, 3)} > $KEYS_DIR/home_test").exec()
    }

    fun findInputDeviceSync(deviceName: String): String? {
        val out = Shell.cmd(
            "for d in /sys/class/input/event*; do " +
                "n=\$(cat \"\$d/device/name\" 2>/dev/null); " +
                "if [ \"\$n\" = \"$deviceName\" ]; then echo \"/dev/input/\$(basename \"\$d\")\"; break; fi; " +
                "done"
        ).exec().out
        return out.firstOrNull { it.startsWith("/dev/input/event") }?.trim()
    }

    fun toggleThermalDisablerSync(): Boolean {
        val cur = Shell.cmd("cat $THERMAL_DISABLE 2>/dev/null").exec().out.firstOrNull()?.trim() == "1"
        val next = !cur
        Shell.cmd("[ -e $THERMAL_DISABLE ] && echo ${if (next) 1 else 0} > $THERMAL_DISABLE").exec()
        return next
    }

    fun cyclePerformanceProfileSync(): String {
        profileIndex = (profileIndex + 1) % 3
        return when (profileIndex) {
            1 -> {
                Shell.cmd(
                    "echo 8 > /sys/power/cpuhotplug/max_online_cpu 2>/dev/null",
                    "echo 500 > /sys/devices/system/cpu/cpufreq/policy4/schedutil/up_rate_limit_us 2>/dev/null",
                    "echo 598000 > $MALI/dvfs_max_lock 2>/dev/null"
                ).exec()
                "Performance"
            }
            2 -> {
                Shell.cmd(
                    "echo 6 > /sys/power/cpuhotplug/max_online_cpu 2>/dev/null",
                    "echo 3500 > /sys/devices/system/cpu/cpufreq/policy4/schedutil/up_rate_limit_us 2>/dev/null",
                    "echo 455000 > $MALI/dvfs_max_lock 2>/dev/null"
                ).exec()
                "Battery"
            }
            else -> {
                Shell.cmd(
                    "echo 8 > /sys/power/cpuhotplug/max_online_cpu 2>/dev/null",
                    "echo 1000 > /sys/devices/system/cpu/cpufreq/policy4/schedutil/up_rate_limit_us 2>/dev/null",
                    "echo 572000 > $MALI/dvfs_max_lock 2>/dev/null"
                ).exec()
                "Balanced"
            }
        }
    }
}
