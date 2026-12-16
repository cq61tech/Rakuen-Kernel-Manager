package io.github.cq61tech.rkm.root

import android.content.Context
import com.topjohnwu.superuser.Shell
import io.github.cq61tech.rkm.data.AppSettings
import io.github.cq61tech.rkm.data.KernelProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WakelockState(
    val supported: Boolean = false,
    val activeList: List<String> = emptyList(),
    val defaultList: List<String> = emptyList()
)

data class TcpState(
    val current: String = "",
    val available: List<String> = emptyList()
)

data class LogStatus(
    val hasRamoops: Boolean = false,
    val ramoopsSizeLabel: String = ""
)

data class ExportedLogResult(
    val shareFile: File,
    val downloadPath: String,
    val sizeBytes: Long
)

enum class LogExportKind { RAMOOPS, DMESG, FULL }

object PowerToolsBridge {
    private const val BOEFFLA_DIR = "/sys/class/misc/boeffla_wakelock_blocker"
    private const val BOEFFLA_NODE = "$BOEFFLA_DIR/wakelock_blocker"
    private const val BOEFFLA_DEFAULT = "$BOEFFLA_DIR/wakelock_blocker_default"
    private const val TCP_AVAIL = "/proc/sys/net/ipv4/tcp_available_congestion_control"
    private const val TCP_CUR = "/proc/sys/net/ipv4/tcp_congestion_control"
    private val pkgRegex = Regex("""([a-zA-Z0-9_]+(?:\.[a-zA-Z0-9_]+)+)/""")

    private fun parseSemicolon(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(";").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    private fun sanitizeToken(s: String): String =
        s.trim().replace(Regex("[^a-zA-Z0-9_.:-]"), "")

    suspend fun readWakelockState(): WakelockState = withContext(Dispatchers.IO) {
        val out = Shell.cmd(
            "if [ -e $BOEFFLA_NODE ]; then echo OK=1; else echo OK=0; fi",
            "printf 'ACT='; cat $BOEFFLA_NODE 2>/dev/null; echo ''",
            "printf 'DEF='; cat $BOEFFLA_DEFAULT 2>/dev/null; echo ''"
        ).exec().out

        val supported = out.any { it.trim() == "OK=1" }
        val actLine = out.firstOrNull { it.startsWith("ACT=") }?.removePrefix("ACT=")
        val defLine = out.firstOrNull { it.startsWith("DEF=") }?.removePrefix("DEF=")
        WakelockState(
            supported = supported,
            activeList = parseSemicolon(actLine),
            defaultList = parseSemicolon(defLine)
        )
    }

    fun applyBlockedWakelocksSync(list: List<String>): Boolean {
        val clean = list.map(::sanitizeToken).filter { it.isNotEmpty() }.distinct().joinToString(";")
        return Shell.cmd("printf '%s' '$clean' > $BOEFFLA_NODE 2>/dev/null").exec().isSuccess
    }

    suspend fun applyBlockedWakelocks(list: List<String>): Boolean = withContext(Dispatchers.IO) {
        applyBlockedWakelocksSync(list)
    }

    suspend fun readTcpState(): TcpState = withContext(Dispatchers.IO) {
        val out = Shell.cmd(
            "printf 'CUR='; cat $TCP_CUR 2>/dev/null; echo ''",
            "printf 'AVL='; cat $TCP_AVAIL 2>/dev/null; echo ''"
        ).exec().out
        val cur = out.firstOrNull { it.startsWith("CUR=") }?.removePrefix("CUR=")?.trim().orEmpty()
        val avlRaw = out.firstOrNull { it.startsWith("AVL=") }?.removePrefix("AVL=")?.trim().orEmpty()
        val avl = avlRaw.split(Regex("\\s+")).filter { it.isNotBlank() }.distinct()
        TcpState(current = cur, available = avl)
    }

    fun setTcpAlgoSync(algo: String): Boolean {
        val safe = sanitizeToken(algo)
        if (safe.isEmpty()) return false
        return Shell.cmd("echo '$safe' > $TCP_CUR 2>/dev/null").exec().isSuccess
    }

    suspend fun setTcpAlgo(algo: String): Boolean = withContext(Dispatchers.IO) {
        setTcpAlgoSync(algo)
    }

    fun readForegroundPackageSync(): String {
        val out = Shell.cmd(
            "dumpsys activity activities 2>/dev/null | grep -E 'topResumedActivity|mResumedActivity' | head -n 3; " +
                "dumpsys window 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp' | head -n 2"
        ).exec().out
        for (line in out) {
            val m = pkgRegex.find(line) ?: continue
            val pkg = m.groupValues[1]
            if (pkg.isNotEmpty() && pkg != "com.android.systemui") {
                return pkg
            }
        }
        return ""
    }

    suspend fun applyKernelProfile(profile: KernelProfile, fallback: AppSettings) = withContext(Dispatchers.IO) {
        when (profile) {
            KernelProfile.DEFAULT -> {
                KernelBridge.setMaxOnlineCpus(fallback.savedMaxOnlineCpus)
                KernelBridge.setSchedutilUpLimit(fallback.savedSchedutilUpLimit)
                KernelBridge.setGpuUnlock598(fallback.savedGpuUnlock598)
                KernelBridge.setGpuDvfs(78, 20)
            }
            KernelProfile.BATTERY -> {
                KernelBridge.setMaxOnlineCpus(6)
                KernelBridge.setSchedutilUpLimit(4000)
                KernelBridge.setGpuUnlock598(false)
                KernelBridge.setGpuDvfs(90, 40)
            }
            KernelProfile.BALANCED -> {
                KernelBridge.setMaxOnlineCpus(8)
                KernelBridge.setSchedutilUpLimit(1000)
                KernelBridge.setGpuUnlock598(false)
                KernelBridge.setGpuDvfs(80, 20)
            }
            KernelProfile.PERFORMANCE -> {
                KernelBridge.setMaxOnlineCpus(8)
                KernelBridge.setSchedutilUpLimit(500)
                KernelBridge.setGpuUnlock598(true)
                KernelBridge.setGpuDvfs(65, 15)
            }
        }
    }

    suspend fun readLogStatus(): LogStatus = withContext(Dispatchers.IO) {
        val out = Shell.cmd(
            "f=\$(ls /sys/fs/pstore/console-ramoops* 2>/dev/null | head -n 1); " +
                "if [ -n \"\$f\" ] && [ -s \"\$f\" ]; then wc -c < \"\$f\"; else echo 0; fi"
        ).exec().out
        val bytes = out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
        val label = when {
            bytes <= 0L -> ""
            bytes >= 1024L -> "${bytes / 1024L} KB"
            else -> "$bytes B"
        }
        LogStatus(hasRamoops = bytes > 0L, ramoopsSizeLabel = label)
    }

    suspend fun exportLogs(context: Context, kind: LogExportKind): ExportedLogResult = withContext(Dispatchers.IO) {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val prefix = when (kind) {
            LogExportKind.RAMOOPS -> "rakuen_ramoops"
            LogExportKind.DMESG -> "rakuen_dmesg"
            LogExportKind.FULL -> "rakuen_full_report"
        }
        val fileName = "${prefix}_${stamp}.txt"
        val cacheLogsDir = File(context.cacheDir, "logs").apply { mkdirs() }
        val shareFile = File(cacheLogsDir, fileName)

        val sb = StringBuilder()
        val header = Shell.cmd(
            "echo \"=== RAKUEN KERNEL LOG ($prefix) ===\"",
            "echo \"Date: $(date)\"",
            "echo \"Kernel: $(uname -a)\"",
            "echo \"ROM: $(getprop ro.build.display.id)\"",
            "echo \"Android: $(getprop ro.build.version.release)\"",
            "echo \"Bootloader: $(getprop ro.bootloader)\"",
            "echo \"TCP: $(cat $TCP_CUR 2>/dev/null)\""
        ).exec().out
        header.forEach { sb.appendLine(it) }
        sb.appendLine()

        if (kind == LogExportKind.RAMOOPS || kind == LogExportKind.FULL) {
            sb.appendLine("=== CONSOLE-RAMOOPS ===")
            val ram = Shell.cmd(
                "f=\$(ls /sys/fs/pstore/console-ramoops* 2>/dev/null | head -n 1); " +
                    "if [ -n \"\$f\" ]; then cat \"\$f\" 2>/dev/null; else echo '(not found)'; fi"
            ).exec().out
            ram.forEach { sb.appendLine(it) }
            sb.appendLine()
        }

        if (kind == LogExportKind.DMESG || kind == LogExportKind.FULL) {
            sb.appendLine("=== DMESG ===")
            val dm = Shell.cmd("dmesg 2>/dev/null | tail -n 2500").exec().out
            dm.forEach { sb.appendLine(it) }
            sb.appendLine()
        }

        shareFile.writeText(sb.toString())

        val dlDir = "/storage/emulated/0/Download/RakuenLogs"
        val dlPath = "$dlDir/$fileName"
        Shell.cmd(
            "mkdir -p \"$dlDir\" && cp \"${shareFile.absolutePath}\" \"$dlPath\" && chmod 664 \"$dlPath\""
        ).exec()

        ExportedLogResult(
            shareFile = shareFile,
            downloadPath = dlPath,
            sizeBytes = shareFile.length()
        )
    }
}
