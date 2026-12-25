package io.github.cq61tech.rkm.root

import com.topjohnwu.superuser.Shell
import io.github.cq61tech.rkm.data.HardwareControlsConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LiveHardwareState(
    val hasThermalDisabler: Boolean = false,
    val thermalDisabled: Boolean = false,
    val realTempText: String = "",
    val hasVoltageControl: Boolean = false,
    val bigMarginPct: Int = 0,
    val litMarginPct: Int = 0,
    val g3dMarginPct: Int = 0,
    val mifMarginPct: Int = 0,
    val hasDynFsync: Boolean = false,
    val dynFsync: Boolean = false,
    val ioWaitBoost: Boolean = true,
    val zramCurrent: String = "none",
    val zramAvailable: List<String> = emptyList(),
    val slateMode: Boolean = false,
    val usbFastCharge: Boolean = false,
    val fastChargeMa: Int = 2100,
    val siopLevel: Int = 100,
    val vibIntensity: Int = 5000,
    val forceTouchIntensity: Int = 0,
    val mdnieR: Int = 255,
    val mdnieG: Int = 255,
    val mdnieB: Int = 255,
    val mdnieBypass: Boolean = false,
    val mdnieHdr: Boolean = false,
    val mdnieNightOn: Boolean = false,
    val mdnieNightLevel: Int = 0
)

object HardwareBridge {
    private const val THERMAL_DISABLE = "/sys/kernel/rakuen_thermal/disable"
    private const val THERMAL_REAL = "/sys/kernel/rakuen_thermal/real_temp"
    private const val VOLT_DIR = "/sys/power/percent_margin"
    private const val DYN_FSYNC = "/sys/kernel/dyn_fsync/Dyn_fsync_active"
    private const val IOWAIT_0 = "/sys/devices/system/cpu/cpufreq/policy0/schedutil/iowait_boost_enable"
    private const val IOWAIT_4 = "/sys/devices/system/cpu/cpufreq/policy4/schedutil/iowait_boost_enable"
    private const val ZRAM_ALGO = "/sys/block/zram0/comp_algorithm"
    private const val ZRAM_SIZE = "/sys/block/zram0/disksize"
    private const val ZRAM_RESET = "/sys/block/zram0/reset"
    private const val BAT_DIR = "/sys/class/power_supply/battery"
    private const val VIB_DIR = "/sys/class/timed_output/vibrator"
    private const val MDNIE_DIR = "/sys/class/mdnie/mdnie"

    private val intRegex = Regex("""-?\d+""")

    private fun extractInt(raw: String?, fallback: Int): Int {
        if (raw.isNullOrBlank()) return fallback
        return intRegex.find(raw)?.value?.toIntOrNull() ?: fallback
    }

    suspend fun readLiveState(): LiveHardwareState = withContext(Dispatchers.IO) {
        val out = Shell.cmd(
            "echo \"TH_OK=$([ -e $THERMAL_DISABLE ] && echo 1 || echo 0)\"",
            "echo \"TH_VAL=$(cat $THERMAL_DISABLE 2>/dev/null)\"",
            "echo \"TH_REAL=$(cat $THERMAL_REAL 2>/dev/null)\"",
            "echo \"V_OK=$([ -e $VOLT_DIR/big_margin_percent ] && echo 1 || echo 0)\"",
            "echo \"V_BIG=$(cat $VOLT_DIR/big_margin_percent 2>/dev/null)\"",
            "echo \"V_LIT=$(cat $VOLT_DIR/lit_margin_percent 2>/dev/null)\"",
            "echo \"V_G3D=$(cat $VOLT_DIR/g3d_margin_percent 2>/dev/null)\"",
            "echo \"V_MIF=$(cat $VOLT_DIR/mif_margin_percent 2>/dev/null)\"",
            "echo \"FS_OK=$([ -e $DYN_FSYNC ] && echo 1 || echo 0)\"",
            "echo \"FS_VAL=$(cat $DYN_FSYNC 2>/dev/null)\"",
            "echo \"IOW=$(cat $IOWAIT_0 2>/dev/null)\"",
            "echo \"ZRAM=$(cat $ZRAM_ALGO 2>/dev/null)\"",
            "echo \"SLATE=$(cat $BAT_DIR/batt_slate_mode 2>/dev/null)\"",
            "echo \"USBF=$(cat $BAT_DIR/batt_high_current_usb 2>/dev/null)\"",
            "echo \"FCMA=$(cat $BAT_DIR/batt_tune_fast_charge_current 2>/dev/null)\"",
            "echo \"SIOP=$(cat $BAT_DIR/siop_level 2>/dev/null)\"",
            "echo \"VIB=$(cat $VIB_DIR/intensity 2>/dev/null)\"",
            "echo \"FTVIB=$(cat $VIB_DIR/force_touch_intensity 2>/dev/null)\"",
            "echo \"MRGB=$(cat $MDNIE_DIR/sensorRGB 2>/dev/null)\"",
            "echo \"MBYP=$(cat $MDNIE_DIR/bypass 2>/dev/null)\"",
            "echo \"MHDR=$(cat $MDNIE_DIR/hdr 2>/dev/null)\"",
            "echo \"MNIGHT=$(cat $MDNIE_DIR/night_mode 2>/dev/null)\""
        ).exec().out

        fun getVal(key: String): String =
            out.firstOrNull { it.startsWith("$key=") }?.removePrefix("$key=")?.trim().orEmpty()

        val zramRaw = getVal("ZRAM")
        var zramCur = "none"
        val zramAvail = zramRaw.split(Regex("\\s+")).filter { it.isNotBlank() }.map { tok ->
            if (tok.startsWith("[") && tok.endsWith("]")) {
                val clean = tok.removePrefix("[").removeSuffix("]")
                zramCur = clean
                clean
            } else {
                tok
            }
        }

        val rgbParts = getVal("MRGB").split(Regex("\\s+")).mapNotNull { it.toIntOrNull() }
        val nightParts = getVal("MNIGHT").split(Regex("\\s+")).mapNotNull { it.toIntOrNull() }

        LiveHardwareState(
            hasThermalDisabler = getVal("TH_OK") == "1",
            thermalDisabled = extractInt(getVal("TH_VAL"), 0) == 1,
            realTempText = getVal("TH_REAL"),
            hasVoltageControl = getVal("V_OK") == "1",
            bigMarginPct = extractInt(getVal("V_BIG"), 0).coerceIn(-15, 5),
            litMarginPct = extractInt(getVal("V_LIT"), 0).coerceIn(-15, 5),
            g3dMarginPct = extractInt(getVal("V_G3D"), 0).coerceIn(-15, 5),
            mifMarginPct = extractInt(getVal("V_MIF"), 0).coerceIn(-15, 5),
            hasDynFsync = getVal("FS_OK") == "1",
            dynFsync = extractInt(getVal("FS_VAL"), 0) == 1,
            ioWaitBoost = extractInt(getVal("IOW"), 1) == 1,
            zramCurrent = zramCur,
            zramAvailable = zramAvail,
            slateMode = extractInt(getVal("SLATE"), 0) == 1,
            usbFastCharge = extractInt(getVal("USBF"), 0) == 1,
            fastChargeMa = extractInt(getVal("FCMA"), 2100).coerceIn(1000, 2600),
            siopLevel = extractInt(getVal("SIOP"), 100).coerceIn(10, 100),
            vibIntensity = extractInt(getVal("VIB"), 5000).coerceIn(0, 10000),
            forceTouchIntensity = extractInt(getVal("FTVIB"), 0).coerceIn(0, 10000),
            mdnieR = rgbParts.getOrNull(0)?.coerceIn(128, 255) ?: 255,
            mdnieG = rgbParts.getOrNull(1)?.coerceIn(128, 255) ?: 255,
            mdnieB = rgbParts.getOrNull(2)?.coerceIn(128, 255) ?: 255,
            mdnieBypass = extractInt(getVal("MBYP"), 0) == 1,
            mdnieHdr = extractInt(getVal("MHDR"), 0) == 1,
            mdnieNightOn = (nightParts.getOrNull(0) ?: 0) == 1,
            mdnieNightLevel = (nightParts.getOrNull(1) ?: 0).coerceIn(0, 10)
        )
    }

    suspend fun readRealTemp(): String = withContext(Dispatchers.IO) {
        Shell.cmd("cat $THERMAL_REAL 2>/dev/null").exec().out.firstOrNull()?.trim().orEmpty()
    }

    fun setThermalDisableSync(disable: Boolean) {
        Shell.cmd("echo ${if (disable) 1 else 0} > $THERMAL_DISABLE 2>/dev/null").exec()
    }

    fun setVoltageMarginSync(node: String, pct: Int) {
        val v = pct.coerceIn(-15, 5)
        Shell.cmd("echo $v > $VOLT_DIR/$node 2>/dev/null").exec()
    }

    fun setDynFsyncSync(enabled: Boolean) {
        Shell.cmd("echo ${if (enabled) 1 else 0} > $DYN_FSYNC 2>/dev/null").exec()
    }

    fun setIoWaitBoostSync(enabled: Boolean) {
        val v = if (enabled) 1 else 0
        Shell.cmd(
            "echo $v > $IOWAIT_0 2>/dev/null; " +
                "echo $v > $IOWAIT_4 2>/dev/null"
        ).exec()
    }

    fun setZramAlgoSync(algo: String): Boolean {
        val safe = algo.trim().replace(Regex("[^a-z0-9_-]"), "")
        if (safe.isEmpty()) return false
        val algoRaw = Shell.cmd("cat $ZRAM_ALGO 2>/dev/null").exec().out.joinToString(" ").trim()
        if (algoRaw.isBlank()) return false
        var activeAlgo = ""
        val available = algoRaw.split(Regex("\\s+")).filter { it.isNotBlank() }.map { tok ->
            if (tok.startsWith("[") && tok.endsWith("]")) {
                val clean = tok.removePrefix("[").removeSuffix("]")
                activeAlgo = clean
                clean
            } else {
                tok
            }
        }
        if (!available.contains(safe)) return false
        val sizeStr = Shell.cmd("cat $ZRAM_SIZE 2>/dev/null").exec().out.firstOrNull()?.trim().orEmpty()
        val size = sizeStr.toLongOrNull() ?: 0L
        if (size <= 0L) return false
        val swapActive = Shell.cmd("grep -q '/dev/block/zram0' /proc/swaps 2>/dev/null && echo 1 || echo 0")
            .exec().out.firstOrNull()?.trim() == "1"
        if (safe == activeAlgo && swapActive) return true
        return Shell.cmd(
            "swapoff /dev/block/zram0 2>/dev/null; " +
                "echo 1 > $ZRAM_RESET 2>/dev/null || exit 1; " +
                "OK=0; " +
                "if echo '$safe' > $ZRAM_ALGO 2>/dev/null; then OK=1; fi; " +
                "echo $size > $ZRAM_SIZE 2>/dev/null && " +
                "mkswap /dev/block/zram0 >/dev/null 2>&1 && " +
                "(swapon -p 32767 /dev/block/zram0 2>/dev/null || swapon /dev/block/zram0 2>/dev/null) || exit 1; " +
                "[ \"\$OK\" -eq 1 ]"
        ).exec().isSuccess
    }

    fun setSlateModeSync(pauseCharging: Boolean) {
        Shell.cmd("echo ${if (pauseCharging) 1 else 0} > $BAT_DIR/batt_slate_mode 2>/dev/null").exec()
    }

    fun setUsbFastChargeSync(enabled: Boolean) {
        Shell.cmd("echo ${if (enabled) 1 else 0} > $BAT_DIR/batt_high_current_usb 2>/dev/null").exec()
    }

    fun setFastChargeMaSync(ma: Int) {
        val v = ma.coerceIn(1000, 2600)
        Shell.cmd("echo $v > $BAT_DIR/batt_tune_fast_charge_current 2>/dev/null").exec()
    }

    fun setSiopLevelSync(level: Int) {
        val v = level.coerceIn(10, 100)
        Shell.cmd("echo $v > $BAT_DIR/siop_level 2>/dev/null").exec()
    }

    fun setVibIntensitySync(value: Int) {
        if (KernelBridge.isOneUi()) return
        val v = value.coerceIn(0, 10000)
        Shell.cmd("echo $v > $VIB_DIR/intensity 2>/dev/null").exec()
    }

    fun setForceTouchIntensitySync(value: Int) {
        if (KernelBridge.isOneUi()) return
        val v = value.coerceIn(0, 10000)
        Shell.cmd("echo $v > $VIB_DIR/force_touch_intensity 2>/dev/null").exec()
    }

    fun testVibrationSync() {
        if (KernelBridge.isOneUi()) return
        Shell.cmd("echo 45 > $VIB_DIR/enable 2>/dev/null").exec()
    }

    fun setMdnieRgbSync(r: Int, g: Int, b: Int) {
        Shell.cmd(
            "echo \"${r.coerceIn(128, 255)} ${g.coerceIn(128, 255)} ${b.coerceIn(128, 255)}\" " +
                "> $MDNIE_DIR/sensorRGB 2>/dev/null"
        ).exec()
    }

    fun setMdnieBypassSync(on: Boolean) {
        Shell.cmd("echo ${if (on) 1 else 0} > $MDNIE_DIR/bypass 2>/dev/null").exec()
    }

    fun setMdnieHdrSync(on: Boolean) {
        Shell.cmd("echo ${if (on) 1 else 0} > $MDNIE_DIR/hdr 2>/dev/null").exec()
    }

    fun setMdnieNightModeSync(on: Boolean, level: Int) {
        Shell.cmd("echo \"${if (on) 1 else 0} ${level.coerceIn(0, 10)}\" > $MDNIE_DIR/night_mode 2>/dev/null").exec()
    }

    fun applyBootConfigSync(cfg: HardwareControlsConfig) {
        if (cfg.applyHardwareOnBoot) {
            if (Shell.cmd("[ -e $THERMAL_DISABLE ] && echo 1 || echo 0").exec().out.firstOrNull()?.trim() == "1") {
                setThermalDisableSync(cfg.thermalDisable)
            }
            setIoWaitBoostSync(cfg.ioWaitBoost)
            setDynFsyncSync(cfg.dynFsync)
            setUsbFastChargeSync(cfg.usbFastCharge)
            setFastChargeMaSync(cfg.fastChargeMa)
            setSiopLevelSync(cfg.siopLevel)
            if (!KernelBridge.isOneUi()) {
                setVibIntensitySync(cfg.vibIntensity)
                setForceTouchIntensitySync(cfg.forceTouchIntensity)
            }
            setMdnieBypassSync(cfg.mdnieBypass)
            setMdnieHdrSync(cfg.mdnieHdr)
            setMdnieNightModeSync(cfg.mdnieNightOn, cfg.mdnieNightLevel)
            setMdnieRgbSync(cfg.mdnieR, cfg.mdnieG, cfg.mdnieB)
            if (cfg.zramAlgo.isNotBlank()) {
                setZramAlgoSync(cfg.zramAlgo)
            }
        }
        if (cfg.applyVoltageOnBoot) {
            setVoltageMarginSync("big_margin_percent", cfg.bigMarginPct)
            setVoltageMarginSync("lit_margin_percent", cfg.litMarginPct)
            setVoltageMarginSync("g3d_margin_percent", cfg.g3dMarginPct)
            setVoltageMarginSync("mif_margin_percent", cfg.mifMarginPct)
        }
    }
}
