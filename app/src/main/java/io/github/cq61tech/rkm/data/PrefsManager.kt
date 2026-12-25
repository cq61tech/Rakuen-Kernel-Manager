package io.github.cq61tech.rkm.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val language: String = "system",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useMonet: Boolean = true,
    val pureBlack: Boolean = false,
    val floatingDock: Boolean = false,
    val dockWidthPercent: Int = 90,
    val dockHeightDp: Int = 72,
    val dockOpacityPercent: Int = 100,
    val dockFontSizeSp: Int = 12,
    val dockBottomOffsetDp: Int = 12,
    val dockHideOnScroll: Boolean = true,
    val dockShowLabels: Boolean = true,
    val hideCqStorePrompt: Boolean = false,
    val applyOnBoot: Boolean = false,
    val savedGpuUnlock598: Boolean = false,
    val savedSchedutilUpLimit: Int = 1000,
    val savedIoScheduler: String = "cfq",
    val savedSwappiness: Int = 100,
    val savedVfsCachePressure: Int = 60,
    val savedWatermarkScale: Int = 20,
    val savedMaxOnlineCpus: Int = 8,
    val ledConfigJson: String = "",
    val powerToolsJson: String = "",
    val hardwareConfigJson: String = "",
    val keysConfigJson: String = "",
    val susfsBypassKernelCheck: Boolean = false
)

class PrefsManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("rkm_prefs", Context.MODE_PRIVATE)

    init {
        migrateLegacyDefaultsIfNeeded()
    }

    private fun migrateLegacyDefaultsIfNeeded() {
        if (prefs.getInt("prefs_schema_ver", 0) >= 1) return
        val ed = prefs.edit()
        if (prefs.getString("saved_io_sched", "") == "deadline") {
            ed.putString("saved_io_sched", "cfq")
        }
        if (prefs.getInt("saved_up_limit", 1000) == 5000) {
            ed.putInt("saved_up_limit", 1000)
        }
        val hwRaw = prefs.getString("hardware_config_json", "").orEmpty()
        if (hwRaw.isNotBlank()) {
            try {
                val obj = JSONObject(hwRaw)
                if (obj.optString("zramAlgo") == "zstd") {
                    obj.put("zramAlgo", "lz4")
                    ed.putString("hardware_config_json", obj.toString())
                }
            } catch (_: Exception) {
            }
        }
        ed.putInt("prefs_schema_ver", 1).apply()
    }

    fun load(): AppSettings = AppSettings(
        language = prefs.getString("language", "system") ?: "system",
        themeMode = ThemeMode.entries.getOrElse(prefs.getInt("theme_mode", 0)) { ThemeMode.SYSTEM },
        useMonet = prefs.getBoolean("use_monet", true),
        pureBlack = prefs.getBoolean("pure_black", false),
        floatingDock = prefs.getBoolean("floating_dock", false),
        dockWidthPercent = prefs.getInt("dock_width", 90),
        dockHeightDp = prefs.getInt("dock_height", 72),
        dockOpacityPercent = prefs.getInt("dock_opacity", 100),
        dockFontSizeSp = prefs.getInt("dock_font", 12),
        dockBottomOffsetDp = prefs.getInt("dock_offset", 12),
        dockHideOnScroll = prefs.getBoolean("dock_hide_scroll", true),
        dockShowLabels = prefs.getBoolean("dock_show_labels", true),
        hideCqStorePrompt = prefs.getBoolean("hide_cq_store", false),
        applyOnBoot = prefs.getBoolean("apply_on_boot", false),
        savedGpuUnlock598 = prefs.getBoolean("saved_gpu_598", false),
        savedSchedutilUpLimit = prefs.getInt("saved_up_limit", 1000),
        savedIoScheduler = prefs.getString("saved_io_sched", "cfq") ?: "cfq",
        savedSwappiness = prefs.getInt("saved_swappiness", 100),
        savedVfsCachePressure = prefs.getInt("saved_vfs", 60),
        savedWatermarkScale = prefs.getInt("saved_watermark", 20),
        savedMaxOnlineCpus = prefs.getInt("saved_max_cpu", 8),
        ledConfigJson = prefs.getString("led_config_json", "") ?: "",
        powerToolsJson = prefs.getString("power_tools_json", "") ?: "",
        hardwareConfigJson = prefs.getString("hardware_config_json", "") ?: "",
        keysConfigJson = prefs.getString("keys_config_json", "") ?: "",
        susfsBypassKernelCheck = prefs.getBoolean("susfs_bypass_kernel_check", false)
    )

    fun save(s: AppSettings) {
        prefs.edit()
            .putString("language", s.language)
            .putInt("theme_mode", s.themeMode.ordinal)
            .putBoolean("use_monet", s.useMonet)
            .putBoolean("pure_black", s.pureBlack)
            .putBoolean("floating_dock", s.floatingDock)
            .putInt("dock_width", s.dockWidthPercent)
            .putInt("dock_height", s.dockHeightDp)
            .putInt("dock_opacity", s.dockOpacityPercent)
            .putInt("dock_font", s.dockFontSizeSp)
            .putInt("dock_offset", s.dockBottomOffsetDp)
            .putBoolean("dock_hide_scroll", s.dockHideOnScroll)
            .putBoolean("dock_show_labels", s.dockShowLabels)
            .putBoolean("hide_cq_store", s.hideCqStorePrompt)
            .putBoolean("apply_on_boot", s.applyOnBoot)
            .putBoolean("saved_gpu_598", s.savedGpuUnlock598)
            .putInt("saved_up_limit", s.savedSchedutilUpLimit)
            .putString("saved_io_sched", s.savedIoScheduler)
            .putInt("saved_swappiness", s.savedSwappiness)
            .putInt("saved_vfs", s.savedVfsCachePressure)
            .putInt("saved_watermark", s.savedWatermarkScale)
            .putInt("saved_max_cpu", s.savedMaxOnlineCpus)
            .putString("led_config_json", s.ledConfigJson)
            .putString("power_tools_json", s.powerToolsJson)
            .putString("hardware_config_json", s.hardwareConfigJson)
            .putString("keys_config_json", s.keysConfigJson)
            .putBoolean("susfs_bypass_kernel_check", s.susfsBypassKernelCheck)
            .apply()
    }
}
