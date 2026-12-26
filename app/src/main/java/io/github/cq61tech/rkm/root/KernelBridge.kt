package io.github.cq61tech.rkm.root

import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class KernelCheckResult(
    val isRakuen: Boolean,
    val detectedVersion: String
)

data class GitHubReleaseInfo(
    val tagName: String = "",
    val title: String = "",
    val body: String = "",
    val htmlUrl: String = "",
    val publishedAt: String = "",
    val assetUrl: String = "",
    val assetName: String = "",
    val error: String? = null
)

data class LiveTelemetry(
    val kernelVersion: String = "Unknown",
    val localVersion: String = "",
    val kernelTag: String = "v1.2",
    val kernelEdition: String = "",
    val kernelVariant: String = "",
    val deviceCodename: String = "Exynos 9810",
    val tickRateHz: Int = 250,
    val ksuEnabled: Boolean = false,
    val susfsEnabled: Boolean = false,
    val audioCodecReady: Boolean = true,
    val littleCurMhz: Int = 0,
    val littleMaxMhz: Int = 0,
    val bigCurMhz: Int = 0,
    val bigMaxMhz: Int = 0,
    val onlineCpus: String = "0-7",
    val maxOnlineCpus: Int = 8,
    val gpuCurMhz: Int = 0,
    val gpuMaxLockMhz: String = "N/A",
    val gpuHighspeedLoad: Int = 78,
    val gpuPollingMs: Int = 20,
    val socTempC: Int = 0,
    val batteryTempC: Float = 0f,
    val ramUsedMb: Int = 0,
    val ramTotalMb: Int = 0,
    val zramCompAlgo: String = "none",
    val ioScheduler: String = "deadline",
    val availableIoSchedulers: List<String> = emptyList(),
    val swappiness: Int = 100,
    val vfsCachePressure: Int = 60,
    val watermarkScale: Int = 20,
    val bigGovernor: String = "schedutil",
    val schedutilUpLimit: Int = 1000
)

object KernelBridge {

    private const val MALI = "/sys/devices/platform/17500000.mali"
    const val KERNEL_REPO = "cq61tech/rakuen-9810-kernel"
    const val MANAGER_REPO = "cq61tech/Rakuen-Kernel-Manager"

    suspend fun checkRoot(): Boolean = withContext(Dispatchers.IO) {
        try {
            Shell.getShell().isRoot
        } catch (_: Exception) {
            false
        }
    }

    suspend fun checkKernel(): KernelCheckResult = withContext(Dispatchers.IO) {
        val script = """
            echo "UNAME=$(uname -r 2>/dev/null)"
            echo "PV=$(cut -d' ' -f3 /proc/version 2>/dev/null)"
            echo "LV=$(zcat /proc/config.gz 2>/dev/null | grep '^CONFIG_LOCALVERSION=' | head -n 1 | cut -d= -f2- | tr -d '"')"
            echo "LED_NODE=$([ -e /sys/class/sec/led/rakuen_rgb ] && echo 1 || echo 0)"
            echo "ONEUI=$(getprop ro.build.version.oneui 2>/dev/null)"
        """.trimIndent()
        val map = mutableMapOf<String, String>()
        Shell.cmd(script).exec().out.forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) map[line.substring(0, idx)] = line.substring(idx + 1).trim()
        }
        val uname = map["UNAME"].orEmpty().ifBlank { "Unknown" }
        val pv = map["PV"].orEmpty()
        val cfgLv = map["LV"].orEmpty()
        val lv = cfgLv.ifBlank {
            if (pv.contains("-")) "-" + pv.substringAfter("-") else ""
        }
        val baseVer = if (pv.isNotBlank()) pv.substringBefore("-") else uname.substringBefore("-")
        val realDisplay = when {
            pv.contains("rakuen", ignoreCase = true) -> pv
            lv.isNotBlank() -> "$baseVer$lv"
            else -> uname
        }
        val isRakuen = lv.contains("rakuen", ignoreCase = true) ||
            pv.contains("rakuen", ignoreCase = true) ||
            uname.contains("rakuen", ignoreCase = true) ||
            map["LED_NODE"] == "1"
        cachedOneUi = (map["ONEUI"].orEmpty().trim().toIntOrNull() ?: 0) > 0
        KernelCheckResult(isRakuen = isRakuen, detectedVersion = realDisplay)
    }

    @Volatile private var cachedOneUi: Boolean? = null

    fun isOneUi(): Boolean {
        cachedOneUi?.let { return it }
        val v = runCmd("getprop ro.build.version.oneui 2>/dev/null").trim()
        val detected = v.isNotBlank() && (v.toIntOrNull() ?: 0) > 0
        cachedOneUi = detected
        return detected
    }

    private fun runCmd(cmd: String): String {
        val res = Shell.cmd(cmd).exec()
        return res.out.joinToString("\n").trim()
    }

    private fun parseKernelTag(
        lv: String,
        pvLine: String = "",
        ledStudio: Boolean = false,
        keysNode: Boolean = false
    ): String {
        val tagRegex = Regex("v\\d+(?:\\.\\d+)+", RegexOption.IGNORE_CASE)
        val explicit = tagRegex.find(lv)?.value ?: tagRegex.find(pvLine)?.value
        if (!explicit.isNullOrBlank()) return explicit.lowercase()
        if (lv.contains("OneUI", ignoreCase = true) || pvLine.contains("OneUI", ignoreCase = true)) {
            if (ledStudio) return "v1.2.6"
            if (pvLine.contains("Dec 22 2026") || pvLine.contains("Dec 23 2026") || pvLine.contains("Dec 24 2026")) {
                return "v1.2.4"
            }
            return "v1.2"
        }
        if (
            lv.contains("Modern", ignoreCase = true) ||
            lv.contains("Legacy", ignoreCase = true) ||
            pvLine.contains("Modern", ignoreCase = true) ||
            pvLine.contains("Legacy", ignoreCase = true)
        ) {
            if (keysNode) return "v1.2.4"
            return "v1.2"
        }
        if (lv.contains("Rakuen", ignoreCase = true) || pvLine.contains("Rakuen", ignoreCase = true)) {
            return "v1.0/v1.1"
        }
        return "Custom"
    }

    private fun parseEdition(lv: String): String = when {
        lv.contains("OneUI8", ignoreCase = true) -> "ONEUI8"
        lv.contains("OneUI7", ignoreCase = true) -> "ONEUI7"
        lv.contains("Modern", ignoreCase = true) -> "MODERN"
        lv.contains("Legacy", ignoreCase = true) -> "LEGACY"
        else -> ""
    }

    private fun parseVariant(lv: String, ksu: Boolean, susfs: Boolean): String = when {
        lv.contains("SuSFS", ignoreCase = true) || susfs -> "SUSFS"
        lv.contains("BakaSU", ignoreCase = true) || ksu -> "BAKASU"
        lv.contains("Vanilla", ignoreCase = true) -> "VANILLA"
        else -> ""
    }

    fun isNewerVersion(current: String, latest: String): Boolean {
        val curParts = Regex("\\d+").findAll(current).map { it.value.toIntOrNull() ?: 0 }.toList()
        val latParts = Regex("\\d+").findAll(latest).map { it.value.toIntOrNull() ?: 0 }.toList()
        if (curParts.isEmpty() || latParts.isEmpty()) return false
        val maxLen = maxOf(curParts.size, latParts.size)
        for (i in 0 until maxLen) {
            val c = curParts.getOrElse(i) { 0 }
            val l = latParts.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return false
    }

    suspend fun readTelemetry(): LiveTelemetry = withContext(Dispatchers.IO) {
        val script = """
            echo "KVER=$(uname -r 2>/dev/null)"
            echo "PV=$(cut -d' ' -f3 /proc/version 2>/dev/null)"
            echo "PVLINE=$(cat /proc/version 2>/dev/null)"
            echo "LED_STUDIO=$([ -e /sys/class/sec/led/rakuen_override ] && echo 1 || echo 0)"
            echo "KEYS_NODE=$([ -d /sys/kernel/rakuen_keys ] && echo 1 || echo 0)"
            echo "LV=$(zcat /proc/config.gz 2>/dev/null | grep '^CONFIG_LOCALVERSION=' | head -n 1 | cut -d= -f2- | tr -d '"')"
            echo "DEV=$(getprop ro.product.device 2>/dev/null)"
            echo "HZ=$(zcat /proc/config.gz 2>/dev/null | grep -E '^CONFIG_HZ=[0-9]+' | head -n 1 | cut -d= -f2)"
            echo "KSU=$(zcat /proc/config.gz 2>/dev/null | grep -c '^CONFIG_KSU=y')"
            echo "SUSFS=$(zcat /proc/config.gz 2>/dev/null | grep -c '^CONFIG_KSU_SUSFS=y')"
            echo "KSUD=$([ -x /data/adb/ksud ] && echo 1 || echo 0)"
            echo "KSU_DIR=$([ -d /data/adb/ksu ] && echo 1 || echo 0)"
            if [ -e /proc/susfs_version ]; then
              echo "SUS_MOD=1"
            elif [ -d /data/adb/modules/brene ] && [ ! -e /data/adb/modules/brene/disable ]; then
              echo "SUS_MOD=1"
            else
              echo "SUS_MOD=0"
            fi
            echo "CODEC=$([ -e /sys/bus/spi/devices/spi2.0/driver ] && echo 1 || echo 0)"
            echo "LCUR=$(cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq 2>/dev/null)"
            echo "LMAX=$(cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_max_freq 2>/dev/null)"
            echo "BCUR=$(cat /sys/devices/system/cpu/cpu4/cpufreq/scaling_cur_freq 2>/dev/null)"
            echo "BMAX=$(cat /sys/devices/system/cpu/cpu4/cpufreq/scaling_max_freq 2>/dev/null)"
            echo "ONL=$(cat /sys/devices/system/cpu/online 2>/dev/null)"
            echo "MAXCPU=$(cat /sys/power/cpuhotplug/max_online_cpu 2>/dev/null | grep -oE '[0-9]+' | tail -n 1)"
            echo "BGOV=$(cat /sys/devices/system/cpu/cpu4/cpufreq/scaling_governor 2>/dev/null)"
            echo "UP=$(cat /sys/devices/system/cpu/cpufreq/policy4/schedutil/up_rate_limit_us 2>/dev/null)"
            echo "GCUR=$(cat $MALI/clock 2>/dev/null)"
            echo "GLOCK=$(cat $MALI/dvfs_max_lock 2>/dev/null)"
            echo "GHSL=$(cat $MALI/highspeed_load 2>/dev/null)"
            echo "GPOLL=$(cat $MALI/polling_speed 2>/dev/null)"
            echo "STEMP=$(cat /sys/class/thermal/thermal_zone0/temp 2>/dev/null)"
            echo "BTEMP=$(cat /sys/class/power_supply/battery/temp 2>/dev/null)"
            echo "MEMT=$(awk '/MemTotal/{print int($2/1024)}' /proc/meminfo 2>/dev/null)"
            echo "MEMA=$(awk '/MemAvailable/{print int($2/1024)}' /proc/meminfo 2>/dev/null)"
            echo "ZRAM=$(cat /sys/block/zram0/comp_algorithm 2>/dev/null)"
            if [ -f /sys/block/sda/queue/scheduler ]; then
              echo "IOSCH=$(cat /sys/block/sda/queue/scheduler 2>/dev/null)"
            else
              echo "IOSCH=$(cat /sys/block/mmcblk0/queue/scheduler 2>/dev/null)"
            fi
            echo "SWAP=$(cat /proc/sys/vm/swappiness 2>/dev/null)"
            echo "VFS=$(cat /proc/sys/vm/vfs_cache_pressure 2>/dev/null)"
            echo "WMARK=$(cat /proc/sys/vm/watermark_scale_factor 2>/dev/null)"
        """.trimIndent()

        val map = mutableMapOf<String, String>()
        Shell.cmd(script).exec().out.forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                map[line.substring(0, idx)] = line.substring(idx + 1).trim()
            }
        }

        val rawUname = map["KVER"].orEmpty().ifBlank { "4.9.337" }
        val pv = map["PV"].orEmpty()
        val cfgLv = map["LV"].orEmpty()
        val lv = cfgLv.ifBlank {
            if (pv.contains("-")) "-" + pv.substringAfter("-") else ""
        }
        val displayKernel = when {
            pv.contains("rakuen", ignoreCase = true) -> pv
            lv.isNotBlank() -> "${rawUname.substringBefore("-")}$lv"
            else -> rawUname
        }
        val susfsOn = (map["SUSFS"]?.toIntOrNull() ?: 0) > 0 ||
            lv.contains("SuSFS", ignoreCase = true) ||
            pv.contains("SuSFS", ignoreCase = true) ||
            map["SUS_MOD"] == "1"
        val ksuOn = susfsOn ||
            (map["KSU"]?.toIntOrNull() ?: 0) > 0 ||
            lv.contains("BakaSU", ignoreCase = true) ||
            pv.contains("BakaSU", ignoreCase = true) ||
            map["KSUD"] == "1" ||
            map["KSU_DIR"] == "1"

        val memTotal = map["MEMT"]?.toIntOrNull() ?: 0
        val memAvail = map["MEMA"]?.toIntOrNull() ?: 0
        val rawIo = map["IOSCH"].orEmpty()
        val ioList = rawIo.split(" ").map { it.replace("[", "").replace("]", "") }.filter { it.isNotBlank() }
        val activeIo = Regex("\\[([^]]+)]").find(rawIo)?.groupValues?.getOrNull(1) ?: ioList.firstOrNull().orEmpty()
        val rawZram = map["ZRAM"].orEmpty()
        val activeZram = Regex("\\[([^]]+)]").find(rawZram)?.groupValues?.getOrNull(1) ?: rawZram.ifBlank { "none" }
        val rawSoc = map["STEMP"]?.toIntOrNull() ?: 0
        val socC = if (rawSoc > 1000) rawSoc / 1000 else rawSoc
        val rawBat = map["BTEMP"]?.toIntOrNull() ?: 0
        val batC = rawBat / 10f

        LiveTelemetry(
            kernelVersion = displayKernel,
            localVersion = lv,
            kernelTag = parseKernelTag(
                lv = lv,
                pvLine = map["PVLINE"].orEmpty(),
                ledStudio = map["LED_STUDIO"] == "1",
                keysNode = map["KEYS_NODE"] == "1"
            ),
            kernelEdition = parseEdition(lv),
            kernelVariant = parseVariant(lv, ksuOn, susfsOn),
            deviceCodename = map["DEV"].orEmpty().ifBlank { "Exynos 9810" },
            tickRateHz = map["HZ"]?.toIntOrNull() ?: 250,
            ksuEnabled = ksuOn,
            susfsEnabled = susfsOn,
            audioCodecReady = map["CODEC"] != "0",
            littleCurMhz = (map["LCUR"]?.toIntOrNull() ?: 0) / 1000,
            littleMaxMhz = (map["LMAX"]?.toIntOrNull() ?: 0) / 1000,
            bigCurMhz = (map["BCUR"]?.toIntOrNull() ?: 0) / 1000,
            bigMaxMhz = (map["BMAX"]?.toIntOrNull() ?: 0) / 1000,
            onlineCpus = map["ONL"].orEmpty().ifBlank { "0-7" },
            maxOnlineCpus = map["MAXCPU"]?.toIntOrNull() ?: 8,
            gpuCurMhz = (map["GCUR"]?.toIntOrNull() ?: 0) / 1000,
            gpuMaxLockMhz = map["GLOCK"].orEmpty().ifBlank { "-1" },
            gpuHighspeedLoad = map["GHSL"]?.toIntOrNull() ?: 78,
            gpuPollingMs = map["GPOLL"]?.toIntOrNull() ?: 20,
            socTempC = socC,
            batteryTempC = batC,
            ramUsedMb = (memTotal - memAvail).coerceAtLeast(0),
            ramTotalMb = memTotal,
            zramCompAlgo = activeZram,
            ioScheduler = activeIo.ifBlank { "deadline" },
            availableIoSchedulers = ioList,
            swappiness = map["SWAP"]?.toIntOrNull() ?: 100,
            vfsCachePressure = map["VFS"]?.toIntOrNull() ?: 60,
            watermarkScale = map["WMARK"]?.toIntOrNull() ?: 20,
            bigGovernor = map["BGOV"].orEmpty().ifBlank { "schedutil" },
            schedutilUpLimit = map["UP"]?.toIntOrNull() ?: 1000
        )
    }

    suspend fun setMaxOnlineCpus(count: Int) = withContext(Dispatchers.IO) {
        runCmd("echo ${count.coerceIn(4, 8)} > /sys/power/cpuhotplug/max_online_cpu")
    }

    suspend fun setSchedutilUpLimit(us: Int) = withContext(Dispatchers.IO) {
        val v = us.coerceIn(500, 10000)
        runCmd(
            "echo $v > /sys/devices/system/cpu/cpufreq/policy4/schedutil/up_rate_limit_us 2>/dev/null; " +
                "echo $v > /sys/devices/system/cpu/cpufreq/policy0/schedutil/up_rate_limit_us 2>/dev/null"
        )
    }

    suspend fun setGpuUnlock598(unlock: Boolean) = withContext(Dispatchers.IO) {
        if (unlock) {
            runCmd(
                "MAX_G=$(tr ' ' '\\n' < $MALI/dvfs_table 2>/dev/null | grep -E '^[0-9]+$' | sort -n | tail -n 1); " +
                    "echo -1 > $MALI/dvfs_max_lock 2>/dev/null; " +
                    "[ -n \"\$MAX_G\" ] && [ -e /sys/kernel/gpu/gpu_max_clock ] && echo \"\$MAX_G\" > /sys/kernel/gpu/gpu_max_clock 2>/dev/null"
            )
        } else {
            runCmd(
                "echo 572000 > $MALI/dvfs_max_lock 2>/dev/null; " +
                    "[ -e /sys/kernel/gpu/gpu_max_clock ] && echo 572000 > /sys/kernel/gpu/gpu_max_clock 2>/dev/null"
            )
        }
    }

    suspend fun setGpuDvfs(highspeedLoad: Int, pollingMs: Int) = withContext(Dispatchers.IO) {
        runCmd(
            "echo ${highspeedLoad.coerceIn(50, 99)} > $MALI/highspeed_load 2>/dev/null; " +
                "echo ${pollingMs.coerceIn(10, 100)} > $MALI/polling_speed 2>/dev/null"
        )
    }

    suspend fun setIoScheduler(scheduler: String) = withContext(Dispatchers.IO) {
        val safe = scheduler.trim().replace(Regex("[^a-z0-9_-]"), "")
        if (safe.isEmpty()) return@withContext ""
        runCmd(
            "for b in /sys/block/sda /sys/block/sdb /sys/block/sdc /sys/block/mmcblk0; do " +
                "if [ -f \"\$b/queue/scheduler\" ] && tr ' ' '\\n' < \"\$b/queue/scheduler\" | tr -d '[]' | grep -qx '$safe'; then " +
                "echo '$safe' > \"\$b/queue/scheduler\" 2>/dev/null; fi; done"
        )
    }

    suspend fun setVmTuning(swappiness: Int, vfs: Int, watermark: Int) = withContext(Dispatchers.IO) {
        runCmd(
            "echo ${swappiness.coerceIn(10, 160)} > /proc/sys/vm/swappiness; " +
                "echo ${vfs.coerceIn(10, 200)} > /proc/sys/vm/vfs_cache_pressure; " +
                "echo ${watermark.coerceIn(10, 200)} > /proc/sys/vm/watermark_scale_factor"
        )
    }

    suspend fun applyProfile(mode: String) = withContext(Dispatchers.IO) {
        when (mode) {
            "performance" -> {
                setMaxOnlineCpus(8)
                setSchedutilUpLimit(1000)
                setGpuUnlock598(true)
                setGpuDvfs(70, 20)
            }
            "battery" -> {
                setMaxOnlineCpus(6)
                setSchedutilUpLimit(4000)
                setGpuUnlock598(false)
                setGpuDvfs(90, 50)
            }
            else -> {
                setMaxOnlineCpus(8)
                setSchedutilUpLimit(1000)
                setGpuUnlock598(true)
                setGpuDvfs(78, 20)
            }
        }
    }

    suspend fun rebootDevice(mode: String) = withContext(Dispatchers.IO) {
        when (mode) {
            "recovery" -> runCmd("svc power reboot recovery || reboot recovery")
            "download" -> runCmd("svc power reboot download || reboot download")
            else -> runCmd("svc power reboot || reboot")
        }
    }

    suspend fun fetchLatestRelease(
        repo: String,
        preferredKeywords: List<String> = emptyList()
    ): GitHubReleaseInfo = withContext(Dispatchers.IO) {
        try {
            val conn = (URL("https://api.github.com/repos/$repo/releases/latest")
                .openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 7000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "RakuenKernelManager")
            }
            val code = conn.responseCode
            if (code == 200) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val tag = json.optString("tag_name", "")
                val name = json.optString("name", tag).ifBlank { tag }
                val notes = json.optString("body", "").trim()
                val htmlUrl = json.optString("html_url", "https://github.com/$repo/releases")
                val published = json.optString("published_at", "").take(10)

                var chosenUrl = ""
                var chosenName = ""
                val assets = json.optJSONArray("assets")
                if (assets != null && assets.length() > 0) {
                    var bestScore = -1
                    for (i in 0 until assets.length()) {
                        val item = assets.optJSONObject(i) ?: continue
                        val aName = item.optString("name", "")
                        val aUrl = item.optString("browser_download_url", "")
                        if (aUrl.isBlank()) continue
                        var score = 0
                        preferredKeywords.forEach { kw ->
                            if (kw.isNotBlank() && aName.contains(kw, ignoreCase = true)) score += 2
                        }
                        if (aName.endsWith(".apk", ignoreCase = true) || aName.endsWith(".zip", ignoreCase = true)) {
                            score += 1
                        }
                        if (score > bestScore) {
                            bestScore = score
                            chosenUrl = aUrl
                            chosenName = aName
                        }
                    }
                }

                GitHubReleaseInfo(
                    tagName = tag,
                    title = name,
                    body = notes,
                    htmlUrl = htmlUrl,
                    publishedAt = published,
                    assetUrl = chosenUrl,
                    assetName = chosenName
                )
            } else {
                GitHubReleaseInfo(
                    htmlUrl = "https://github.com/$repo/releases",
                    error = "HTTP $code"
                )
            }
        } catch (e: Exception) {
            GitHubReleaseInfo(
                htmlUrl = "https://github.com/$repo/releases",
                error = e.localizedMessage ?: "Network error"
            )
        }
    }

    suspend fun fetchLatestKernelRelease(): String {
        val info = fetchLatestRelease(KERNEL_REPO)
        return when {
            info.error != null -> info.error
            info.tagName.isNotBlank() -> "${info.tagName} (${info.title})"
            else -> "OK"
        }
    }
}
