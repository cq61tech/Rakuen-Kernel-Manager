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

data class LiveTelemetry(
    val kernelVersion: String = "Unknown",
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
    val zramCompAlgo: String = "zstd",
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
            echo "LV=$(zcat /proc/config.gz 2>/dev/null | grep '^CONFIG_LOCALVERSION=' | head -n 1 | cut -d= -f2- | tr -d '"')"
        """.trimIndent()
        val map = mutableMapOf<String, String>()
        Shell.cmd(script).exec().out.forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) map[line.substring(0, idx)] = line.substring(idx + 1).trim()
        }
        val uname = map["UNAME"].orEmpty().ifBlank { "Unknown" }
        val lv = map["LV"].orEmpty()
        val baseVer = uname.substringBefore("-")
        val realDisplay = if (lv.isNotBlank()) "$baseVer$lv" else uname
        val isRakuen = lv.contains("rakuen", ignoreCase = true) || uname.contains("rakuen", ignoreCase = true)
        KernelCheckResult(isRakuen = isRakuen, detectedVersion = realDisplay)
    }

    private fun runCmd(cmd: String): String {
        val res = Shell.cmd(cmd).exec()
        return res.out.joinToString("\n").trim()
    }

    suspend fun readTelemetry(): LiveTelemetry = withContext(Dispatchers.IO) {
        val script = """
            echo "KVER=$(uname -r 2>/dev/null)"
            echo "LV=$(zcat /proc/config.gz 2>/dev/null | grep '^CONFIG_LOCALVERSION=' | head -n 1 | cut -d= -f2- | tr -d '"')"
            echo "LCUR=$(cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq 2>/dev/null)"
            echo "LMAX=$(cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_max_freq 2>/dev/null)"
            echo "BCUR=$(cat /sys/devices/system/cpu/cpu4/cpufreq/scaling_cur_freq 2>/dev/null)"
            echo "BMAX=$(cat /sys/devices/system/cpu/cpu4/cpufreq/scaling_max_freq 2>/dev/null)"
            echo "ONL=$(cat /sys/devices/system/cpu/online 2>/dev/null)"
            echo "MAXCPU=$(cat /sys/power/cpuhotplug/max_online_cpu 2>/dev/null | grep -oE '[0-9]+' | tail -n 1)"
            echo "BGOV=$(cat /sys/devices/system/cpu/cpu4/cpufreq/scaling_governor 2>/dev/null)"
            echo "UP=$(head -n 1 /sys/devices/system/cpu/cpufreq/policy4/schedutil/freqvar_up_rate_limit 2>/dev/null | grep -oE 'ratio:[0-9]+' | cut -d: -f2)"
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

        val rawUname = map["KVER"].orEmpty().ifBlank { "Linux 4.9" }
        val lv = map["LV"].orEmpty()
        val displayKernel = if (lv.isNotBlank()) "${rawUname.substringBefore("-")}$lv" else rawUname

        val memTotal = map["MEMT"]?.toIntOrNull() ?: 0
        val memAvail = map["MEMA"]?.toIntOrNull() ?: 0
        val rawIo = map["IOSCH"].orEmpty()
        val ioList = rawIo.split(" ").map { it.replace("[", "").replace("]", "") }.filter { it.isNotBlank() }
        val activeIo = Regex("\\[([^]]+)]").find(rawIo)?.groupValues?.getOrNull(1) ?: ioList.firstOrNull().orEmpty()
        val rawZram = map["ZRAM"].orEmpty()
        val activeZram = Regex("\\[([^]]+)]").find(rawZram)?.groupValues?.getOrNull(1) ?: rawZram.ifBlank { "zstd" }
        val rawSoc = map["STEMP"]?.toIntOrNull() ?: 0
        val socC = if (rawSoc > 1000) rawSoc / 1000 else rawSoc
        val rawBat = map["BTEMP"]?.toIntOrNull() ?: 0
        val batC = rawBat / 10f

        LiveTelemetry(
            kernelVersion = displayKernel,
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
            runCmd("echo 0 > $MALI/dvfs_max_lock 2>/dev/null; echo 598000 > /sys/kernel/gpu/gpu_max_clock 2>/dev/null")
        } else {
            runCmd("echo 572000 > $MALI/dvfs_max_lock 2>/dev/null")
        }
    }

    suspend fun setGpuDvfs(highspeedLoad: Int, pollingMs: Int) = withContext(Dispatchers.IO) {
        runCmd(
            "echo ${highspeedLoad.coerceIn(50, 99)} > $MALI/highspeed_load 2>/dev/null; " +
                "echo ${pollingMs.coerceIn(10, 100)} > $MALI/polling_speed 2>/dev/null"
        )
    }

    suspend fun setIoScheduler(scheduler: String) = withContext(Dispatchers.IO) {
        runCmd(
            "for b in /sys/block/sda /sys/block/sdb /sys/block/sdc /sys/block/mmcblk0; do " +
                "[ -f \"\$b/queue/scheduler\" ] && echo $scheduler > \"\$b/queue/scheduler\" 2>/dev/null; done"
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

    suspend fun fetchLatestKernelRelease(): String = withContext(Dispatchers.IO) {
        try {
            val conn = (URL("https://api.github.com/repos/cq61tech/rakuen-9810-kernel/releases/latest")
                .openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "RakuenKernelManager")
            }
            val code = conn.responseCode
            if (code == 200) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val tag = json.optString("tag_name", "")
                val name = json.optString("name", tag)
                if (tag.isNotBlank()) "$tag ($name)" else "OK"
            } else {
                "HTTP $code"
            }
        } catch (e: Exception) {
            e.localizedMessage ?: "Error"
        }
    }
}
