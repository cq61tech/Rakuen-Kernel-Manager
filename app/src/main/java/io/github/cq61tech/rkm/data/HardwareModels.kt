package io.github.cq61tech.rkm.data

import org.json.JSONObject

data class HardwareControlsConfig(
    val thermalDisable: Boolean = false,
    val bigMarginPct: Int = 0,
    val litMarginPct: Int = 0,
    val g3dMarginPct: Int = 0,
    val mifMarginPct: Int = 0,
    val applyVoltageOnBoot: Boolean = false,
    val ioWaitBoost: Boolean = true,
    val dynFsync: Boolean = false,
    val zramAlgo: String = "zstd",
    val chargeLimitEnabled: Boolean = false,
    val chargeLimitPercent: Int = 85,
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
    val mdnieNightLevel: Int = 0,
    val applyHardwareOnBoot: Boolean = false
) {
    fun toJson(): String = JSONObject()
        .put("thermalDisable", thermalDisable)
        .put("bigMarginPct", bigMarginPct)
        .put("litMarginPct", litMarginPct)
        .put("g3dMarginPct", g3dMarginPct)
        .put("mifMarginPct", mifMarginPct)
        .put("applyVoltageOnBoot", applyVoltageOnBoot)
        .put("ioWaitBoost", ioWaitBoost)
        .put("dynFsync", dynFsync)
        .put("zramAlgo", zramAlgo)
        .put("chargeLimitEnabled", chargeLimitEnabled)
        .put("chargeLimitPercent", chargeLimitPercent)
        .put("usbFastCharge", usbFastCharge)
        .put("fastChargeMa", fastChargeMa)
        .put("siopLevel", siopLevel)
        .put("vibIntensity", vibIntensity)
        .put("forceTouchIntensity", forceTouchIntensity)
        .put("mdnieR", mdnieR)
        .put("mdnieG", mdnieG)
        .put("mdnieB", mdnieB)
        .put("mdnieBypass", mdnieBypass)
        .put("mdnieHdr", mdnieHdr)
        .put("mdnieNightOn", mdnieNightOn)
        .put("mdnieNightLevel", mdnieNightLevel)
        .put("applyHardwareOnBoot", applyHardwareOnBoot)
        .toString()

    companion object {
        fun fromJson(raw: String?): HardwareControlsConfig {
            if (raw.isNullOrBlank()) return HardwareControlsConfig()
            return try {
                val o = JSONObject(raw)
                HardwareControlsConfig(
                    thermalDisable = o.optBoolean("thermalDisable", false),
                    bigMarginPct = o.optInt("bigMarginPct", 0).coerceIn(-15, 5),
                    litMarginPct = o.optInt("litMarginPct", 0).coerceIn(-15, 5),
                    g3dMarginPct = o.optInt("g3dMarginPct", 0).coerceIn(-15, 5),
                    mifMarginPct = o.optInt("mifMarginPct", 0).coerceIn(-15, 5),
                    applyVoltageOnBoot = o.optBoolean("applyVoltageOnBoot", false),
                    ioWaitBoost = o.optBoolean("ioWaitBoost", true),
                    dynFsync = o.optBoolean("dynFsync", false),
                    zramAlgo = o.optString("zramAlgo", "zstd"),
                    chargeLimitEnabled = o.optBoolean("chargeLimitEnabled", false),
                    chargeLimitPercent = o.optInt("chargeLimitPercent", 85).coerceIn(60, 95),
                    usbFastCharge = o.optBoolean("usbFastCharge", false),
                    fastChargeMa = o.optInt("fastChargeMa", 2100).coerceIn(1000, 2600),
                    siopLevel = o.optInt("siopLevel", 100).coerceIn(10, 100),
                    vibIntensity = o.optInt("vibIntensity", 5000).coerceIn(0, 10000),
                    forceTouchIntensity = o.optInt("forceTouchIntensity", 0).coerceIn(0, 10000),
                    mdnieR = o.optInt("mdnieR", 255).coerceIn(128, 255),
                    mdnieG = o.optInt("mdnieG", 255).coerceIn(128, 255),
                    mdnieB = o.optInt("mdnieB", 255).coerceIn(128, 255),
                    mdnieBypass = o.optBoolean("mdnieBypass", false),
                    mdnieHdr = o.optBoolean("mdnieHdr", false),
                    mdnieNightOn = o.optBoolean("mdnieNightOn", false),
                    mdnieNightLevel = o.optInt("mdnieNightLevel", 0).coerceIn(0, 10),
                    applyHardwareOnBoot = o.optBoolean("applyHardwareOnBoot", false)
                )
            } catch (_: Exception) {
                HardwareControlsConfig()
            }
        }
    }
}
