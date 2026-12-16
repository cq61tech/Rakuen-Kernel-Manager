package io.github.cq61tech.rkm.data

import org.json.JSONArray
import org.json.JSONObject

enum class KernelProfile(val id: String) {
    DEFAULT("default"),
    BATTERY("battery"),
    BALANCED("balanced"),
    PERFORMANCE("performance");

    companion object {
        fun fromId(id: String?): KernelProfile = entries.firstOrNull { it.id == id } ?: PERFORMANCE
    }
}

data class AppProfileRule(
    val packageName: String,
    val appLabel: String,
    val profile: KernelProfile = KernelProfile.PERFORMANCE,
    val enabled: Boolean = true
)

data class PowerToolsConfig(
    val blockedWakelocks: List<String> = emptyList(),
    val applyWakelocksOnBoot: Boolean = false,
    val savedTcpAlgo: String = "",
    val applyTcpOnBoot: Boolean = false,
    val appProfilesEnabled: Boolean = false,
    val applyAppProfilesOnBoot: Boolean = false,
    val appRules: List<AppProfileRule> = emptyList()
) {
    fun needsService(): Boolean = appProfilesEnabled && appRules.any { it.enabled }

    fun toJson(): String {
        val root = JSONObject()
        val wlArr = JSONArray()
        blockedWakelocks.forEach { wlArr.put(it) }
        root.put("blockedWakelocks", wlArr)
        root.put("applyWakelocksOnBoot", applyWakelocksOnBoot)
        root.put("savedTcpAlgo", savedTcpAlgo)
        root.put("applyTcpOnBoot", applyTcpOnBoot)
        root.put("appProfilesEnabled", appProfilesEnabled)
        root.put("applyAppProfilesOnBoot", applyAppProfilesOnBoot)

        val rulesArr = JSONArray()
        appRules.forEach { r ->
            rulesArr.put(
                JSONObject()
                    .put("pkg", r.packageName)
                    .put("label", r.appLabel)
                    .put("profile", r.profile.id)
                    .put("enabled", r.enabled)
            )
        }
        root.put("appRules", rulesArr)
        return root.toString()
    }

    companion object {
        fun fromJson(raw: String?): PowerToolsConfig {
            if (raw.isNullOrBlank()) return PowerToolsConfig()
            return try {
                val root = JSONObject(raw)
                val wls = mutableListOf<String>()
                val wlArr = root.optJSONArray("blockedWakelocks")
                if (wlArr != null) {
                    for (i in 0 until wlArr.length()) {
                        val v = wlArr.optString(i, "").trim()
                        if (v.isNotEmpty() && v !in wls) wls.add(v)
                    }
                }
                val rules = mutableListOf<AppProfileRule>()
                val rulesArr = root.optJSONArray("appRules")
                if (rulesArr != null) {
                    for (i in 0 until rulesArr.length()) {
                        val o = rulesArr.optJSONObject(i) ?: continue
                        val pkg = o.optString("pkg", "").trim()
                        if (pkg.isEmpty()) continue
                        rules.add(
                            AppProfileRule(
                                packageName = pkg,
                                appLabel = o.optString("label", pkg),
                                profile = KernelProfile.fromId(o.optString("profile")),
                                enabled = o.optBoolean("enabled", true)
                            )
                        )
                    }
                }
                PowerToolsConfig(
                    blockedWakelocks = wls,
                    applyWakelocksOnBoot = root.optBoolean("applyWakelocksOnBoot", false),
                    savedTcpAlgo = root.optString("savedTcpAlgo", ""),
                    applyTcpOnBoot = root.optBoolean("applyTcpOnBoot", false),
                    appProfilesEnabled = root.optBoolean("appProfilesEnabled", false),
                    applyAppProfilesOnBoot = root.optBoolean("applyAppProfilesOnBoot", false),
                    appRules = rules
                )
            } catch (_: Exception) {
                PowerToolsConfig()
            }
        }
    }
}
