package io.github.cq61tech.rkm.data

import org.json.JSONArray
import org.json.JSONObject

enum class LedMode(val id: String) {
    SOLID("solid"),
    HW_BREATHE("hw_breathe"),
    HW_DUAL("hw_dual"),
    PARTY("party"),
    RAINBOW("rainbow"),
    CUSTOM("custom");

    companion object {
        fun fromId(id: String?): LedMode = entries.firstOrNull { it.id == id } ?: SOLID
    }
}

enum class LedTrigger(val id: String, val hasThreshold: Boolean) {
    BATTERY_BELOW("bat_below", true),
    BATTERY_ABOVE("bat_above", true),
    CHARGING("charging", false),
    DISCHARGING("discharging", false),
    TEMP_ABOVE("temp_above", true),
    SCREEN_OFF("screen_off", false),
    SCREEN_ON("screen_on", false);

    companion object {
        fun fromId(id: String?): LedTrigger = entries.firstOrNull { it.id == id } ?: BATTERY_BELOW
    }
}

enum class LedRuleAction(val id: String) {
    SOLID("solid"),
    HW_BREATHE("hw_breathe"),
    PARTY("party"),
    STROBE("strobe"),
    RAINBOW("rainbow"),
    OFF("off");

    companion object {
        fun fromId(id: String?): LedRuleAction = entries.firstOrNull { it.id == id } ?: SOLID
    }
}

data class LedRgb(
    val r: Int = 180,
    val g: Int = 0,
    val b: Int = 255
) {
    fun scaled(brightnessPercent: Int): LedRgb {
        val factor = brightnessPercent.coerceIn(5, 100) / 100f
        fun scaleCh(v: Int): Int {
            if (v <= 0) return 0
            return (v * factor).toInt().coerceIn(1, 255)
        }
        return LedRgb(scaleCh(r), scaleCh(g), scaleCh(b))
    }
}

data class LedAutomationRule(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val trigger: LedTrigger = LedTrigger.BATTERY_BELOW,
    val threshold: Int = 5,
    val action: LedRuleAction = LedRuleAction.SOLID,
    val color: LedRgb = LedRgb(0, 255, 80),
    val speedMs: Int = 180
)

data class LedStudioConfig(
    val enabled: Boolean = false,
    val overrideSystem: Boolean = true,
    val mode: LedMode = LedMode.SOLID,
    val color: LedRgb = LedRgb(180, 0, 255),
    val brightnessPercent: Int = 100,
    val hwOnMs: Int = 600,
    val hwOffMs: Int = 600,
    val hwRampUpMs: Int = 800,
    val hwRampDownMs: Int = 800,
    // Dual channel modes: 0 = OFF, 1 = ALWAYS_ON, 2 = BREATHE
    val dualModeR: Int = 2,
    val dualModeG: Int = 0,
    val dualModeB: Int = 1,
    val animSpeedMs: Int = 90,
    val customSmoothBlend: Boolean = true,
    val customSteps: List<LedRgb> = listOf(
        LedRgb(180, 0, 255),
        LedRgb(0, 230, 255),
        LedRgb(255, 0, 140)
    ),
    val notificationFadeMs: Int = 0,
    val automationEnabled: Boolean = false,
    val applyLedOnBoot: Boolean = false,
    val rules: List<LedAutomationRule> = defaultRules()
) {
    fun needsBackgroundService(): Boolean {
        if (automationEnabled && rules.any { it.enabled }) return true
        if (!enabled) return false
        return mode == LedMode.PARTY || mode == LedMode.RAINBOW || mode == LedMode.CUSTOM
    }

    fun toJson(): String {
        val root = JSONObject()
        root.put("enabled", enabled)
        root.put("overrideSystem", overrideSystem)
        root.put("mode", mode.id)
        root.put("r", color.r)
        root.put("g", color.g)
        root.put("b", color.b)
        root.put("brightnessPercent", brightnessPercent)
        root.put("hwOnMs", hwOnMs)
        root.put("hwOffMs", hwOffMs)
        root.put("hwRampUpMs", hwRampUpMs)
        root.put("hwRampDownMs", hwRampDownMs)
        root.put("dualModeR", dualModeR)
        root.put("dualModeG", dualModeG)
        root.put("dualModeB", dualModeB)
        root.put("animSpeedMs", animSpeedMs)
        root.put("customSmoothBlend", customSmoothBlend)
        root.put("notificationFadeMs", notificationFadeMs)
        root.put("automationEnabled", automationEnabled)
        root.put("applyLedOnBoot", applyLedOnBoot)

        val stepsArr = JSONArray()
        customSteps.forEach { s ->
            stepsArr.put(JSONObject().put("r", s.r).put("g", s.g).put("b", s.b))
        }
        root.put("customSteps", stepsArr)

        val rulesArr = JSONArray()
        rules.forEach { rule ->
            rulesArr.put(
                JSONObject()
                    .put("id", rule.id)
                    .put("name", rule.name)
                    .put("enabled", rule.enabled)
                    .put("trigger", rule.trigger.id)
                    .put("threshold", rule.threshold)
                    .put("action", rule.action.id)
                    .put("r", rule.color.r)
                    .put("g", rule.color.g)
                    .put("b", rule.color.b)
                    .put("speedMs", rule.speedMs)
            )
        }
        root.put("rules", rulesArr)
        return root.toString()
    }

    companion object {
        fun defaultRules(): List<LedAutomationRule> = listOf(
            LedAutomationRule(
                id = "rule_low_bat",
                name = "Battery <= 5% -> Green",
                enabled = false,
                trigger = LedTrigger.BATTERY_BELOW,
                threshold = 5,
                action = LedRuleAction.SOLID,
                color = LedRgb(0, 255, 60),
                speedMs = 200
            ),
            LedAutomationRule(
                id = "rule_full_bat",
                name = "Battery >= 95% -> Cyan Breathe",
                enabled = false,
                trigger = LedTrigger.BATTERY_ABOVE,
                threshold = 95,
                action = LedRuleAction.HW_BREATHE,
                color = LedRgb(0, 235, 255),
                speedMs = 400
            ),
            LedAutomationRule(
                id = "rule_hot_soc",
                name = "Temp >= 45C -> Red Strobe",
                enabled = false,
                trigger = LedTrigger.TEMP_ABOVE,
                threshold = 45,
                action = LedRuleAction.STROBE,
                color = LedRgb(255, 20, 0),
                speedMs = 120
            )
        )

        fun fromJson(raw: String?): LedStudioConfig {
            if (raw.isNullOrBlank()) return LedStudioConfig()
            return try {
                val root = JSONObject(raw)
                val steps = mutableListOf<LedRgb>()
                val stepsArr = root.optJSONArray("customSteps")
                if (stepsArr != null) {
                    for (i in 0 until stepsArr.length()) {
                        val o = stepsArr.optJSONObject(i) ?: continue
                        steps.add(
                            LedRgb(
                                r = o.optInt("r", 255).coerceIn(0, 255),
                                g = o.optInt("g", 0).coerceIn(0, 255),
                                b = o.optInt("b", 255).coerceIn(0, 255)
                            )
                        )
                    }
                }
                val rules = mutableListOf<LedAutomationRule>()
                val rulesArr = root.optJSONArray("rules")
                if (rulesArr != null) {
                    for (i in 0 until rulesArr.length()) {
                        val o = rulesArr.optJSONObject(i) ?: continue
                        rules.add(
                            LedAutomationRule(
                                id = o.optString("id", "rule_$i"),
                                name = o.optString("name", "Rule ${i + 1}"),
                                enabled = o.optBoolean("enabled", true),
                                trigger = LedTrigger.fromId(o.optString("trigger")),
                                threshold = o.optInt("threshold", 15),
                                action = LedRuleAction.fromId(o.optString("action")),
                                color = LedRgb(
                                    r = o.optInt("r", 0).coerceIn(0, 255),
                                    g = o.optInt("g", 255).coerceIn(0, 255),
                                    b = o.optInt("b", 80).coerceIn(0, 255)
                                ),
                                speedMs = o.optInt("speedMs", 180).coerceIn(30, 2000)
                            )
                        )
                    }
                }

                LedStudioConfig(
                    enabled = root.optBoolean("enabled", false),
                    overrideSystem = root.optBoolean("overrideSystem", true),
                    mode = LedMode.fromId(root.optString("mode")),
                    color = LedRgb(
                        r = root.optInt("r", 180).coerceIn(0, 255),
                        g = root.optInt("g", 0).coerceIn(0, 255),
                        b = root.optInt("b", 255).coerceIn(0, 255)
                    ),
                    brightnessPercent = root.optInt("brightnessPercent", 100).coerceIn(5, 100),
                    hwOnMs = root.optInt("hwOnMs", 600).coerceIn(50, 3250),
                    hwOffMs = root.optInt("hwOffMs", 600).coerceIn(50, 8000),
                    hwRampUpMs = root.optInt("hwRampUpMs", 800).coerceIn(0, 2200),
                    hwRampDownMs = root.optInt("hwRampDownMs", 800).coerceIn(0, 2200),
                    dualModeR = root.optInt("dualModeR", 2).coerceIn(0, 2),
                    dualModeG = root.optInt("dualModeG", 0).coerceIn(0, 2),
                    dualModeB = root.optInt("dualModeB", 1).coerceIn(0, 2),
                    animSpeedMs = root.optInt("animSpeedMs", 90).coerceIn(25, 1500),
                    customSmoothBlend = root.optBoolean("customSmoothBlend", true),
                    customSteps = if (steps.isEmpty()) LedStudioConfig().customSteps else steps,
                    notificationFadeMs = root.optInt("notificationFadeMs", 0).coerceIn(0, 2200),
                    automationEnabled = root.optBoolean("automationEnabled", false),
                    applyLedOnBoot = root.optBoolean("applyLedOnBoot", false),
                    rules = if (rulesArr == null) defaultRules() else rules
                )
            } catch (_: Exception) {
                LedStudioConfig()
            }
        }
    }
}
