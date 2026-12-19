package io.github.cq61tech.rkm.data

import org.json.JSONObject

enum class KeyActionType(val labelEn: String, val labelTr: String) {
    NONE("None", "Yok"),
    LAUNCH_APP("Launch App", "Uygulama Ac"),
    FLASHLIGHT("Toggle Flashlight", "El Feneri Ac/Kapa"),
    SCREENSHOT("Take Screenshot", "Ekran Goruntusu"),
    CAMERA("Open Camera", "Kamerayi Ac"),
    MEDIA_PLAY_PAUSE("Media Play / Pause", "Medya Oynat / Durdur"),
    MEDIA_NEXT("Next Track", "Sonraki Sarki"),
    MEDIA_PREV("Previous Track", "Onceki Sarki"),
    TOGGLE_RINGER("Cycle Sound / Vibrate / Mute", "Sesli / Titresim / Sessiz"),
    LOCK_SCREEN("Lock Screen", "Ekrani Kilitle"),
    WAKE_SLEEP("Power (Wake / Sleep)", "Guc (Uyandir / Uyut)"),
    HOME("Home", "Ana Ekran"),
    BACK("Back", "Geri"),
    RECENTS("Recents", "Son Uygulamalar"),
    LAST_APP("Switch to Last App", "Onceki Uygulamaya Gec"),
    NOTIFICATIONS("Notification Shade", "Bildirim Paneli"),
    QUICK_SETTINGS("Quick Settings", "Hizli Ayarlar"),
    CYCLE_PROFILE("Cycle RKM Profile", "RKM Profil Degistir"),
    TOGGLE_THERMAL("Toggle Thermal Disabler", "Termal Limit Ac/Kapa"),
    SHELL_COMMAND("Custom Root Shell Command", "Ozel Root Komutu")
}

data class DirectKeyOption(
    val code: Int,
    val labelEn: String,
    val labelTr: String
)

val DIRECT_BIXBY_KEYS = listOf(
    DirectKeyOption(212, "Camera", "Kamera"),
    DirectKeyOption(164, "Play / Pause", "Oynat / Durdur"),
    DirectKeyOption(163, "Next Track", "Sonraki Sarki"),
    DirectKeyOption(165, "Prev Track", "Onceki Sarki"),
    DirectKeyOption(113, "Mute", "Sessiz"),
    DirectKeyOption(115, "Volume Up", "Ses Ac"),
    DirectKeyOption(114, "Volume Down", "Ses Kis"),
    DirectKeyOption(158, "Back", "Geri"),
    DirectKeyOption(172, "Home", "Ana Ekran"),
    DirectKeyOption(139, "Menu", "Menu"),
    DirectKeyOption(99, "Screenshot", "Ekran Goruntusu"),
    DirectKeyOption(116, "Power", "Guc"),
    DirectKeyOption(142, "Sleep", "Uyut"),
    DirectKeyOption(143, "Wakeup", "Uyandir"),
    DirectKeyOption(217, "Search", "Arama")
)

data class KeyActionConfig(
    val type: KeyActionType = KeyActionType.NONE,
    val packageName: String = "",
    val appLabel: String = "",
    val shellCommand: String = ""
) {
    fun toJsonObj(): JSONObject = JSONObject().apply {
        put("type", type.name)
        put("pkg", packageName)
        put("app", appLabel)
        put("cmd", shellCommand)
    }

    fun summary(isTr: Boolean): String = when (type) {
        KeyActionType.LAUNCH_APP -> if (appLabel.isNotBlank()) appLabel else packageName.ifBlank { if (isTr) "Uygulama Sec" else "Pick App" }
        KeyActionType.SHELL_COMMAND -> if (shellCommand.isNotBlank()) shellCommand.take(28) else (if (isTr) "Komut Gir" else "Set Command")
        else -> if (isTr) type.labelTr else type.labelEn
    }

    companion object {
        fun fromJsonObj(o: JSONObject?): KeyActionConfig {
            if (o == null) return KeyActionConfig()
            val t = runCatching { KeyActionType.valueOf(o.optString("type", "NONE")) }
                .getOrDefault(KeyActionType.NONE)
            return KeyActionConfig(
                type = t,
                packageName = o.optString("pkg", ""),
                appLabel = o.optString("app", ""),
                shellCommand = o.optString("cmd", "")
            )
        }
    }
}

data class KeysStudioConfig(
    val homeMode: Int = 0, // 0:stock, 1:oneui_home+haptic, 2:haptic_only, 3:rkm_remap
    val homeAodWake: Boolean = true,
    val homePressEnabled: Boolean = true,
    val homeReleaseEnabled: Boolean = true,
    val homePressIntensity: Int = 9000,
    val homeReleaseIntensity: Int = 7500,
    val homePressDuration: Int = 14,
    val homeReleaseDuration: Int = 10,
    val homePressFreq: Int = 1850,
    val homeReleaseFreq: Int = 2200,
    val homeOverdrive: Boolean = true,
    val pressureLevel: Int = 3,
    val homeSingleAction: KeyActionConfig = KeyActionConfig(KeyActionType.HOME),
    val homeDoubleAction: KeyActionConfig = KeyActionConfig(KeyActionType.NONE),
    val homeLongAction: KeyActionConfig = KeyActionConfig(KeyActionType.NONE),
    val bixbyMode: Int = 0, // 0:stock, 1:direct_keycode, 2:rkm_intercept
    val bixbyKeycode: Int = 212,
    val bixbyHaptic: Boolean = true,
    val bixbyScreenOff: Boolean = true,
    val bixbyHapticIntensity: Int = 6500,
    val bixbyHapticDuration: Int = 10,
    val bixbySingleAction: KeyActionConfig = KeyActionConfig(KeyActionType.FLASHLIGHT),
    val bixbyDoubleAction: KeyActionConfig = KeyActionConfig(KeyActionType.CAMERA),
    val bixbyLongAction: KeyActionConfig = KeyActionConfig(KeyActionType.SCREENSHOT),
    val bixbyScreenOffAction: KeyActionConfig = KeyActionConfig(KeyActionType.FLASHLIGHT),
    val doubleTapMs: Int = 260,
    val longPressMs: Int = 450,
    val applyKeysOnBoot: Boolean = false
) {
    fun needsBackgroundService(): Boolean = bixbyMode == 2 || homeMode == 3

    fun toJson(): String = JSONObject().apply {
        put("homeMode", homeMode)
        put("homeAodWake", homeAodWake)
        put("homePressEnabled", homePressEnabled)
        put("homeReleaseEnabled", homeReleaseEnabled)
        put("homePressIntensity", homePressIntensity)
        put("homeReleaseIntensity", homeReleaseIntensity)
        put("homePressDuration", homePressDuration)
        put("homeReleaseDuration", homeReleaseDuration)
        put("homePressFreq", homePressFreq)
        put("homeReleaseFreq", homeReleaseFreq)
        put("homeOverdrive", homeOverdrive)
        put("pressureLevel", pressureLevel)
        put("homeSingle", homeSingleAction.toJsonObj())
        put("homeDouble", homeDoubleAction.toJsonObj())
        put("homeLong", homeLongAction.toJsonObj())
        put("bixbyMode", bixbyMode)
        put("bixbyKeycode", bixbyKeycode)
        put("bixbyHaptic", bixbyHaptic)
        put("bixbyScreenOff", bixbyScreenOff)
        put("bixbyHapticIntensity", bixbyHapticIntensity)
        put("bixbyHapticDuration", bixbyHapticDuration)
        put("bixbySingle", bixbySingleAction.toJsonObj())
        put("bixbyDouble", bixbyDoubleAction.toJsonObj())
        put("bixbyLong", bixbyLongAction.toJsonObj())
        put("bixbyScreenOffAction", bixbyScreenOffAction.toJsonObj())
        put("doubleTapMs", doubleTapMs)
        put("longPressMs", longPressMs)
        put("applyKeysOnBoot", applyKeysOnBoot)
    }.toString()

    companion object {
        fun fromJson(raw: String): KeysStudioConfig {
            if (raw.isBlank()) return KeysStudioConfig()
            return try {
                val o = JSONObject(raw)
                KeysStudioConfig(
                    homeMode = o.optInt("homeMode", 0).coerceIn(0, 3),
                    homeAodWake = o.optBoolean("homeAodWake", true),
                    homePressEnabled = o.optBoolean("homePressEnabled", true),
                    homeReleaseEnabled = o.optBoolean("homeReleaseEnabled", true),
                    homePressIntensity = o.optInt("homePressIntensity", 9000).coerceIn(0, 10000),
                    homeReleaseIntensity = o.optInt("homeReleaseIntensity", 7500).coerceIn(0, 10000),
                    homePressDuration = o.optInt("homePressDuration", 14).coerceIn(1, 80),
                    homeReleaseDuration = o.optInt("homeReleaseDuration", 10).coerceIn(1, 80),
                    homePressFreq = o.optInt("homePressFreq", 1850),
                    homeReleaseFreq = o.optInt("homeReleaseFreq", 2200),
                    homeOverdrive = o.optBoolean("homeOverdrive", true),
                    pressureLevel = o.optInt("pressureLevel", 3).coerceIn(1, 5),
                    homeSingleAction = KeyActionConfig.fromJsonObj(o.optJSONObject("homeSingle"))
                        .let { if (o.has("homeSingle")) it else KeyActionConfig(KeyActionType.HOME) },
                    homeDoubleAction = KeyActionConfig.fromJsonObj(o.optJSONObject("homeDouble")),
                    homeLongAction = KeyActionConfig.fromJsonObj(o.optJSONObject("homeLong")),
                    bixbyMode = o.optInt("bixbyMode", 0).coerceIn(0, 2),
                    bixbyKeycode = o.optInt("bixbyKeycode", 212).coerceIn(1, 767),
                    bixbyHaptic = o.optBoolean("bixbyHaptic", true),
                    bixbyScreenOff = o.optBoolean("bixbyScreenOff", true),
                    bixbyHapticIntensity = o.optInt("bixbyHapticIntensity", 6500).coerceIn(0, 10000),
                    bixbyHapticDuration = o.optInt("bixbyHapticDuration", 10).coerceIn(1, 60),
                    bixbySingleAction = KeyActionConfig.fromJsonObj(o.optJSONObject("bixbySingle"))
                        .let { if (o.has("bixbySingle")) it else KeyActionConfig(KeyActionType.FLASHLIGHT) },
                    bixbyDoubleAction = KeyActionConfig.fromJsonObj(o.optJSONObject("bixbyDouble"))
                        .let { if (o.has("bixbyDouble")) it else KeyActionConfig(KeyActionType.CAMERA) },
                    bixbyLongAction = KeyActionConfig.fromJsonObj(o.optJSONObject("bixbyLong"))
                        .let { if (o.has("bixbyLong")) it else KeyActionConfig(KeyActionType.SCREENSHOT) },
                    bixbyScreenOffAction = KeyActionConfig.fromJsonObj(o.optJSONObject("bixbyScreenOffAction"))
                        .let { if (o.has("bixbyScreenOffAction")) it else KeyActionConfig(KeyActionType.FLASHLIGHT) },
                    doubleTapMs = o.optInt("doubleTapMs", 260).coerceIn(150, 500),
                    longPressMs = o.optInt("longPressMs", 450).coerceIn(250, 1000),
                    applyKeysOnBoot = o.optBoolean("applyKeysOnBoot", false)
                )
            } catch (_: Exception) {
                KeysStudioConfig()
            }
        }
    }
}
