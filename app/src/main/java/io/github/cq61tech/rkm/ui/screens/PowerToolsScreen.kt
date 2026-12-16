package io.github.cq61tech.rkm.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.cq61tech.rkm.data.AppProfileRule
import io.github.cq61tech.rkm.data.AppSettings
import io.github.cq61tech.rkm.data.KernelProfile
import io.github.cq61tech.rkm.data.PowerToolsConfig
import io.github.cq61tech.rkm.root.AppProfileService
import io.github.cq61tech.rkm.root.ExportedLogResult
import io.github.cq61tech.rkm.root.LogExportKind
import io.github.cq61tech.rkm.root.LogStatus
import io.github.cq61tech.rkm.root.PowerToolsBridge
import io.github.cq61tech.rkm.root.TcpState
import io.github.cq61tech.rkm.root.WakelockState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private val exynosCommonWakelocks = listOf(
    "wlan_rx_wake",
    "wlan_ctrl_wake",
    "wlan_wake",
    "SSP_wakelock",
    "NETLINK",
    "bluetooth_timer",
    "tsp_wakelock",
    "mmc0_detect"
)

private data class InstalledAppEntry(
    val packageName: String,
    val label: String
)

private fun isTrLang(langPref: String): Boolean = when (langPref) {
    "tr" -> true
    "en", "ru" -> false
    else -> Locale.getDefault().language.lowercase() == "tr"
}

fun LazyListScope.powerToolsItems(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onShowMessage: (String) -> Unit
) {
    item(key = "power_tools_root") {
        PowerToolsBody(
            settings = settings,
            onUpdateSettings = onUpdateSettings,
            onShowMessage = onShowMessage
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PowerToolsBody(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val tr = remember(settings.language) { isTrLang(settings.language) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var config by remember(settings.powerToolsJson) {
        mutableStateOf(PowerToolsConfig.fromJson(settings.powerToolsJson))
    }
    var selectedTab by remember { mutableIntStateOf(0) }
    var wlState by remember { mutableStateOf(WakelockState()) }
    var tcpState by remember { mutableStateOf(TcpState()) }
    var logStatus by remember { mutableStateOf(LogStatus()) }
    var customWlInput by remember { mutableStateOf("") }
    var lastExport by remember { mutableStateOf<ExportedLogResult?>(null) }
    var showAppPicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        wlState = PowerToolsBridge.readWakelockState()
        tcpState = PowerToolsBridge.readTcpState()
        logStatus = PowerToolsBridge.readLogStatus()
        if (config.blockedWakelocks.isEmpty() && wlState.activeList.isNotEmpty()) {
            val synced = config.copy(blockedWakelocks = wlState.activeList)
            config = synced
            onUpdateSettings(settings.copy(powerToolsJson = synced.toJson()))
        }
    }

    fun saveConfig(next: PowerToolsConfig) {
        config = next
        onUpdateSettings(settings.copy(powerToolsJson = next.toJson()))
    }

    if (showAppPicker) {
        AppPickerDialog(
            tr = tr,
            existingPackages = config.appRules.map { it.packageName }.toSet(),
            onDismiss = { showAppPicker = false },
            onSelect = { app, profile ->
                showAppPicker = false
                val next = config.copy(
                    appProfilesEnabled = true,
                    appRules = config.appRules + AppProfileRule(
                        packageName = app.packageName,
                        appLabel = app.label,
                        profile = profile,
                        enabled = true
                    )
                )
                saveConfig(next)
                AppProfileService.sync(context, next)
                onShowMessage("${app.label}: ${profileLabel(profile, tr)}")
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val tabs = if (tr) {
            listOf("Wakelock", "Profiller", "TCP", "Loglar")
        } else {
            listOf("Wakelock", "Profiles", "TCP", "Logs")
        }
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size)
                ) {
                    Text(label, maxLines = 1)
                }
            }
        }

        when (selectedTab) {
            0 -> {
                ToolsCard(title = if (tr) "Boeffla Wakelock Engelleyici" else "Boeffla Wakelock Blocker") {
                    Text(
                        text = if (wlState.supported) {
                            if (tr) "Aktif engel: ${config.blockedWakelocks.size}" else "Blocked: ${config.blockedWakelocks.size}"
                        } else {
                            if (tr) "Kernelde Boeffla düğümü bulunamadı" else "Boeffla sysfs node not found"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))

                    val suggestions = remember(wlState.defaultList, config.blockedWakelocks) {
                        (exynosCommonWakelocks + wlState.defaultList + config.blockedWakelocks).distinct()
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        suggestions.forEach { wl ->
                            val active = wl in config.blockedWakelocks
                            FilterChip(
                                selected = active,
                                onClick = {
                                    val nextList = if (active) {
                                        config.blockedWakelocks - wl
                                    } else {
                                        config.blockedWakelocks + wl
                                    }
                                    val next = config.copy(blockedWakelocks = nextList)
                                    saveConfig(next)
                                    scope.launch {
                                        PowerToolsBridge.applyBlockedWakelocks(nextList)
                                        wlState = PowerToolsBridge.readWakelockState()
                                    }
                                },
                                label = { Text(wl) }
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customWlInput,
                            onValueChange = { customWlInput = it },
                            label = { Text(if (tr) "Wakelock adı" else "Wakelock name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(onClick = {
                            val clean = customWlInput.trim()
                            if (clean.isNotEmpty() && clean !in config.blockedWakelocks) {
                                val nextList = config.blockedWakelocks + clean
                                saveConfig(config.copy(blockedWakelocks = nextList))
                                customWlInput = ""
                                scope.launch {
                                    PowerToolsBridge.applyBlockedWakelocks(nextList)
                                    wlState = PowerToolsBridge.readWakelockState()
                                    onShowMessage("Engellendi: $clean")
                                }
                            }
                        }) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (tr) "Açılışta uygula" else "Apply on boot", style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = config.applyWakelocksOnBoot,
                            onCheckedChange = { saveConfig(config.copy(applyWakelocksOnBoot = it)) }
                        )
                    }
                }
            }

            1 -> {
                ToolsCard(title = if (tr) "Uygulama Bazlı Profiller" else "Per-App Profiles") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (tr) "Otomatik geçişi aç" else "Enable auto-switching",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Switch(
                            checked = config.appProfilesEnabled,
                            onCheckedChange = { on ->
                                val next = config.copy(appProfilesEnabled = on)
                                saveConfig(next)
                                AppProfileService.sync(context, next)
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (tr) "Açılışta başlat" else "Start on boot", style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = config.applyAppProfilesOnBoot,
                            onCheckedChange = { saveConfig(config.copy(applyAppProfilesOnBoot = it)) }
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    config.appRules.forEach { rule ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(rule.appLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${rule.packageName} · ${profileLabel(rule.profile, tr)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = rule.enabled,
                                    onCheckedChange = { checked ->
                                        val nextRules = config.appRules.map {
                                            if (it.packageName == rule.packageName) it.copy(enabled = checked) else it
                                        }
                                        val next = config.copy(appRules = nextRules)
                                        saveConfig(next)
                                        AppProfileService.sync(context, next)
                                    }
                                )
                                IconButton(onClick = {
                                    val next = config.copy(appRules = config.appRules.filterNot { it.packageName == rule.packageName })
                                    saveConfig(next)
                                    AppProfileService.sync(context, next)
                                }) {
                                    Icon(Icons.Rounded.Delete, null, Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { showAppPicker = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (tr) "Uygulama Ekle" else "Add App")
                    }
                }
            }

            2 -> {
                ToolsCard(title = if (tr) "TCP Algoritması" else "TCP Congestion Control") {
                    Text(
                        text = (if (tr) "Aktif: " else "Active: ") + tcpState.current.ifBlank { "-" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(10.dp))

                    val algos = tcpState.available.ifEmpty { listOf("bbr", "westwood", "cubic") }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        algos.forEach { algo ->
                            FilterChip(
                                selected = tcpState.current == algo,
                                onClick = {
                                    saveConfig(config.copy(savedTcpAlgo = algo))
                                    scope.launch {
                                        PowerToolsBridge.setTcpAlgo(algo)
                                        tcpState = PowerToolsBridge.readTcpState()
                                        onShowMessage("TCP: $algo")
                                    }
                                },
                                label = { Text(algo) }
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (tr) "Açılışta uygula" else "Apply on boot", style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = config.applyTcpOnBoot,
                            onCheckedChange = { saveConfig(config.copy(applyTcpOnBoot = it)) }
                        )
                    }
                }
            }

            else -> {
                ToolsCard(title = if (tr) "Çekirdek & Çökme Logları" else "Kernel & Crash Logs") {
                    Text(
                        text = if (logStatus.hasRamoops) {
                            if (tr) "Son çökme logu bulundu (${logStatus.ramoopsSizeLabel})"
                            else "Crash log available (${logStatus.ramoopsSizeLabel})"
                        } else {
                            if (tr) "console-ramoops-0 şu an boş"
                            else "console-ramoops-0 is currently empty"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                scope.launch {
                                    val res = PowerToolsBridge.exportLogs(context, LogExportKind.FULL)
                                    lastExport = res
                                    onShowMessage(if (tr) "Tam rapor kaydedildi" else "Full report saved")
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Rounded.Description, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (tr) "Tam Rapor (Ramoops + Dmesg)" else "Full Report (Ramoops + Dmesg)")
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    scope.launch {
                                        val res = PowerToolsBridge.exportLogs(context, LogExportKind.RAMOOPS)
                                        lastExport = res
                                        onShowMessage("ramoops kaydedildi")
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Ramoops")
                            }
                            FilledTonalButton(
                                onClick = {
                                    scope.launch {
                                        val res = PowerToolsBridge.exportLogs(context, LogExportKind.DMESG)
                                        lastExport = res
                                        onShowMessage("dmesg kaydedildi")
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Dmesg")
                            }
                        }
                    }

                    lastExport?.let { res ->
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Text(
                                    text = res.downloadPath,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { shareLogFile(context, res) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.Share, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (tr) "Logu Paylaş" else "Share Log")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppPickerDialog(
    tr: Boolean,
    existingPackages: Set<String>,
    onDismiss: () -> Unit,
    onSelect: (InstalledAppEntry, KernelProfile) -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var selectedProfile by remember { mutableStateOf(KernelProfile.PERFORMANCE) }
    var apps by remember { mutableStateOf<List<InstalledAppEntry>>(emptyList()) }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(intent, 0)
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == context.packageName || pkg in existingPackages) return@mapNotNull null
                    val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
                    InstalledAppEntry(pkg, label)
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
        }
    }

    val filtered = remember(apps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) apps
        else apps.filter { it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (tr) "Uygulama Seç" else "Select App", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(KernelProfile.PERFORMANCE, KernelProfile.BALANCED, KernelProfile.BATTERY).forEach { p ->
                        FilterChip(
                            selected = selectedProfile == p,
                            onClick = { selectedProfile = p },
                            label = { Text(profileLabel(p, tr)) }
                        )
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    label = { Text(if (tr) "Ara..." else "Search...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(app, selectedProfile) },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(app.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    app.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(if (tr) "Kapat" else "Close") }
        }
    )
}

private fun shareLogFile(context: Context, result: ExportedLogResult) {
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        result.shareFile
    )
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, result.shareFile.name)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(shareIntent, result.shareFile.name))
}

private fun profileLabel(profile: KernelProfile, tr: Boolean): String = when (profile) {
    KernelProfile.PERFORMANCE -> if (tr) "Performans" else "Performance"
    KernelProfile.BALANCED -> if (tr) "Dengeli" else "Balanced"
    KernelProfile.BATTERY -> if (tr) "Pil" else "Battery"
    KernelProfile.DEFAULT -> if (tr) "Varsayılan" else "Default"
}

@Composable
private fun ToolsCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}
