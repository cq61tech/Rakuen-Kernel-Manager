package io.github.cq61tech.rkm.root

import com.topjohnwu.superuser.Shell
import io.github.cq61tech.rkm.data.LedMode
import io.github.cq61tech.rkm.data.LedRgb
import io.github.cq61tech.rkm.data.LedStudioConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LedHardwareCaps(
    val hasSecLed: Boolean = false,
    val hasRakuenDriver: Boolean = false
)

object LedBridge {
    private const val LED_DIR = "/sys/class/sec/led"
    private const val NODE_OVERRIDE = "$LED_DIR/rakuen_override"
    private const val NODE_FADE = "$LED_DIR/rakuen_fade"
    private const val NODE_RGB = "$LED_DIR/rakuen_rgb"
    private const val NODE_HW_EFFECT = "$LED_DIR/rakuen_hw_effect"
    private const val NODE_DUAL_EFFECT = "$LED_DIR/rakuen_dual_effect"

    @Volatile
    private var cachedRakuenDriver: Boolean? = null

    suspend fun detectCapabilities(): LedHardwareCaps = withContext(Dispatchers.IO) {
        val out = Shell.cmd(
            "echo \"SEC=$([ -d $LED_DIR ] && echo 1 || echo 0)\"",
            "echo \"RAKUEN=$([ -e $NODE_RGB ] && echo 1 || echo 0)\""
        ).exec().out
        val hasSec = out.any { it.trim() == "SEC=1" }
        val hasRakuen = out.any { it.trim() == "RAKUEN=1" }
        cachedRakuenDriver = hasRakuen
        LedHardwareCaps(hasSecLed = hasSec, hasRakuenDriver = hasRakuen)
    }

    private fun isRakuenDriver(): Boolean {
        cachedRakuenDriver?.let { return it }
        val ok = Shell.cmd("[ -e $NODE_RGB ] && echo 1 || echo 0").exec().out.firstOrNull()?.trim() == "1"
        cachedRakuenDriver = ok
        return ok
    }

    fun grantAudioPermissionSync(pkg: String) {
        Shell.cmd(
            "pm grant $pkg android.permission.RECORD_AUDIO 2>/dev/null; " +
                "appops set $pkg RECORD_AUDIO allow 2>/dev/null"
        ).exec()
    }

    fun allowNotificationListenerSync(pkg: String) {
        val comp = "$pkg/$pkg.root.LedNotificationListener"
        Shell.cmd(
            "cmd notification allow_listener $comp 2>/dev/null"
        ).exec()
    }

    fun setOverrideSync(enabled: Boolean) {
        if (isRakuenDriver()) {
            Shell.cmd("echo ${if (enabled) 1 else 0} > $NODE_OVERRIDE 2>/dev/null").exec()
        }
    }

    fun setNotificationFadeSync(fadeMs: Int) {
        if (isRakuenDriver()) {
            val v = fadeMs.coerceIn(0, 2200)
            Shell.cmd("echo $v > $NODE_FADE 2>/dev/null").exec()
        }
    }

    fun setRgbFastSync(r: Int, g: Int, b: Int) {
        val rr = r.coerceIn(0, 255)
        val gg = g.coerceIn(0, 255)
        val bb = b.coerceIn(0, 255)
        if (isRakuenDriver()) {
            Shell.cmd("echo \"$rr $gg $bb\" > $NODE_RGB 2>/dev/null").exec()
        } else {
            Shell.cmd(
                "echo $rr > $LED_DIR/led_r 2>/dev/null; " +
                    "echo $gg > $LED_DIR/led_g 2>/dev/null; " +
                    "echo $bb > $LED_DIR/led_b 2>/dev/null"
            ).exec()
        }
    }

    fun setHwBreatheSync(
        color: LedRgb,
        onMs: Int,
        offMs: Int,
        rampUpMs: Int,
        rampDownMs: Int
    ) {
        if (isRakuenDriver()) {
            Shell.cmd(
                "echo \"${color.r} ${color.g} ${color.b} " +
                    "${onMs.coerceIn(50, 3250)} ${offMs.coerceIn(50, 8000)} " +
                    "${rampUpMs.coerceIn(0, 2200)} ${rampDownMs.coerceIn(0, 2200)}\" " +
                    "> $NODE_HW_EFFECT 2>/dev/null"
            ).exec()
        } else {
            val hex = (color.r shl 16) or (color.g shl 8) or color.b
            Shell.cmd(
                String.format(
                    "echo \"0x%06x %d %d\" > $LED_DIR/led_blink 2>/dev/null",
                    hex,
                    onMs.coerceIn(100, 3250),
                    offMs.coerceIn(100, 8000)
                )
            ).exec()
        }
    }

    fun setHwDualSync(
        color: LedRgb,
        modeR: Int,
        modeG: Int,
        modeB: Int,
        onMs: Int,
        offMs: Int,
        rampUpMs: Int,
        rampDownMs: Int
    ) {
        if (isRakuenDriver()) {
            Shell.cmd(
                "echo \"${color.r} ${color.g} ${color.b} " +
                    "${modeR.coerceIn(0, 2)} ${modeG.coerceIn(0, 2)} ${modeB.coerceIn(0, 2)} " +
                    "${onMs.coerceIn(50, 3250)} ${offMs.coerceIn(50, 8000)} " +
                    "${rampUpMs.coerceIn(0, 2200)} ${rampDownMs.coerceIn(0, 2200)}\" " +
                    "> $NODE_DUAL_EFFECT 2>/dev/null"
            ).exec()
        } else {
            setRgbFastSync(color.r, color.g, color.b)
        }
    }

    fun turnOffAndReleaseSync(keepFadeMs: Int) {
        if (isRakuenDriver()) {
            Shell.cmd(
                "echo \"0 0 0\" > $NODE_RGB 2>/dev/null; " +
                    "echo 0 > $NODE_OVERRIDE 2>/dev/null; " +
                    "echo ${keepFadeMs.coerceIn(0, 2200)} > $NODE_FADE 2>/dev/null"
            ).exec()
        } else {
            Shell.cmd(
                "echo 0 > $LED_DIR/led_r 2>/dev/null; " +
                    "echo 0 > $LED_DIR/led_g 2>/dev/null; " +
                    "echo 0 > $LED_DIR/led_b 2>/dev/null; " +
                    "echo 0 > $LED_DIR/led_pattern 2>/dev/null"
            ).exec()
        }
    }

    fun applyStaticOrHwConfigSync(cfg: LedStudioConfig) {
        setNotificationFadeSync(cfg.notificationFadeMs)
        if (!cfg.enabled) {
            turnOffAndReleaseSync(cfg.notificationFadeMs)
            return
        }
        setOverrideSync(cfg.overrideSystem)
        val scaled = cfg.color.scaled(cfg.brightnessPercent)
        when (cfg.mode) {
            LedMode.SOLID -> setRgbFastSync(scaled.r, scaled.g, scaled.b)
            LedMode.HW_BREATHE -> setHwBreatheSync(
                scaled,
                cfg.hwOnMs,
                cfg.hwOffMs,
                cfg.hwRampUpMs,
                cfg.hwRampDownMs
            )
            LedMode.HW_DUAL -> setHwDualSync(
                scaled,
                cfg.dualModeR,
                cfg.dualModeG,
                cfg.dualModeB,
                cfg.hwOnMs,
                cfg.hwOffMs,
                cfg.hwRampUpMs,
                cfg.hwRampDownMs
            )
            else -> setRgbFastSync(scaled.r, scaled.g, scaled.b)
        }
    }

    fun readMaxTempC(): Int {
        val out = Shell.cmd(
            "cat /sys/class/thermal/thermal_zone0/temp 2>/dev/null",
            "cat /sys/class/power_supply/battery/temp 2>/dev/null"
        ).exec().out
        val rawSoc = out.getOrNull(0)?.trim()?.toIntOrNull() ?: 0
        val socC = if (rawSoc > 1000) rawSoc / 1000 else rawSoc
        val rawBat = out.getOrNull(1)?.trim()?.toIntOrNull() ?: 0
        val batC = rawBat / 10
        return maxOf(socC, batC)
    }

    suspend fun applyOnce(cfg: LedStudioConfig) = withContext(Dispatchers.IO) {
        applyStaticOrHwConfigSync(cfg)
    }

    suspend fun releaseToSystem(fadeMs: Int) = withContext(Dispatchers.IO) {
        turnOffAndReleaseSync(fadeMs)
    }
}
