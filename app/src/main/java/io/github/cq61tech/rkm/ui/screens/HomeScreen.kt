package io.github.cq61tech.rkm.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.cq61tech.rkm.BuildConfig
import io.github.cq61tech.rkm.data.RkmStrings
import io.github.cq61tech.rkm.root.GitHubReleaseInfo
import io.github.cq61tech.rkm.root.KernelBridge
import io.github.cq61tech.rkm.root.LiveTelemetry
import io.github.cq61tech.rkm.ui.components.SkyQuoteBanner
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    strings: RkmStrings,
    bottomPadding: Dp,
    onShowMessage: (String) -> Unit
) {
    var telemetry by remember { mutableStateOf(LiveTelemetry()) }
    var kernelRelease by remember { mutableStateOf<GitHubReleaseInfo?>(null) }
    var appRelease by remember { mutableStateOf<GitHubReleaseInfo?>(null) }
    var checkingUpdates by remember { mutableStateOf(true) }
    var showUpdatesDialog by remember { mutableStateOf(false) }
    var showPowerDialog by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun openUrl(url: String) {
        if (url.isBlank()) return
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    fun refreshReleases(currentTelemetry: LiveTelemetry) {
        scope.launch {
            checkingUpdates = true
            val kJob = async {
                KernelBridge.fetchLatestRelease(
                    repo = KernelBridge.KERNEL_REPO,
                    preferredKeywords = listOf(currentTelemetry.kernelEdition, currentTelemetry.kernelVariant)
                )
            }
            val aJob = async {
                KernelBridge.fetchLatestRelease(
                    repo = KernelBridge.MANAGER_REPO,
                    preferredKeywords = listOf(".apk")
                )
            }
            kernelRelease = kJob.await()
            appRelease = aJob.await()
            checkingUpdates = false
        }
    }

    LaunchedEffect(Unit) {
        val initial = KernelBridge.readTelemetry()
        telemetry = initial
        refreshReleases(initial)
        while (true) {
            delay(2000)
            if (!listState.isScrollInProgress) {
                telemetry = KernelBridge.readTelemetry()
            }
        }
    }

    val hasKernelUpdate = kernelRelease?.let {
        it.error == null && it.tagName.isNotBlank() && KernelBridge.isNewerVersion(telemetry.kernelTag, it.tagName)
    } == true

    val hasAppUpdate = appRelease?.let {
        it.error == null && it.tagName.isNotBlank() && KernelBridge.isNewerVersion(BuildConfig.VERSION_NAME, it.tagName)
    } == true

    val anyUpdate = hasKernelUpdate || hasAppUpdate

    if (showPowerDialog) {
        AlertDialog(
            onDismissRequest = { showPowerDialog = false },
            icon = { Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null) },
            title = { Text(strings.powerMenuTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            showPowerDialog = false
                            scope.launch { KernelBridge.rebootDevice("system") }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.rebootSystem)
                    }
                    FilledTonalButton(
                        onClick = {
                            showPowerDialog = false
                            scope.launch { KernelBridge.rebootDevice("recovery") }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.rebootRecovery)
                    }
                    OutlinedButton(
                        onClick = {
                            showPowerDialog = false
                            scope.launch { KernelBridge.rebootDevice("download") }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.rebootDownload)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPowerDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showUpdatesDialog) {
        AlertDialog(
            onDismissRequest = { showUpdatesDialog = false },
            icon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null) },
            title = { Text(strings.updatesDialogTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (checkingUpdates) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text(strings.checkingUpdates, style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    ReleaseDialogBlock(
                        title = "Rakuen9810Kernel",
                        currentTag = telemetry.kernelTag,
                        info = kernelRelease,
                        hasUpdate = hasKernelUpdate,
                        strings = strings,
                        onDownload = { url -> openUrl(url) }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    ReleaseDialogBlock(
                        title = "Rakuen Kernel Manager",
                        currentTag = "v${BuildConfig.VERSION_NAME}",
                        info = appRelease,
                        hasUpdate = hasAppUpdate,
                        strings = strings,
                        onDownload = { url -> openUrl(url) }
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { refreshReleases(telemetry) }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.refresh)
                }
            },
            confirmButton = {
                TextButton(onClick = { showUpdatesDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "topbar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeveloperBoard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Rakuen KM",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showUpdatesDialog = true }) {
                        Box {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = strings.updatesDialogTitle,
                                tint = if (anyUpdate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            if (anyUpdate) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .align(Alignment.TopEnd)
                                        .clip(CircleShape)
                                        .background(Color(0xFF22C55E))
                                )
                            }
                        }
                    }
                    IconButton(onClick = { showPowerDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = strings.powerMenuTitle
                        )
                    }
                }
            }
        }

        item(key = "banner") {
            SkyQuoteBanner(quote = strings.skyQuote)
        }

        item(key = "working_hero") {
            val badgeText = listOf(telemetry.kernelEdition, telemetry.kernelVariant)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
                .ifBlank { "EXYNOS 9810" }
            val linuxBase = telemetry.kernelVersion.substringBefore("-")

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showUpdatesDialog = true },
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF22C55E).copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF22C55E)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = strings.workingTitle,
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        Spacer(Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = strings.workingTitle,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Verified,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = badgeText,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(4.dp))

                            Text(
                                text = "${strings.versionLabel}: ${telemetry.kernelTag} ($linuxBase)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }

                    if (anyUpdate) {
                        Spacer(Modifier.height(14.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val nextLabel = buildString {
                                    if (hasKernelUpdate) append("Kernel ${kernelRelease?.tagName}")
                                    if (hasKernelUpdate && hasAppUpdate) append(" · ")
                                    if (hasAppUpdate) append("RKM ${appRelease?.tagName}")
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.SystemUpdate,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "${strings.updateAvailable}: $nextLabel",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.OpenInNew,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "update_tiles") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val kernelLatestText = when {
                    checkingUpdates && kernelRelease == null -> strings.checkingUpdates
                    kernelRelease?.error != null -> kernelRelease?.error.orEmpty()
                    hasKernelUpdate -> "${strings.updateAvailable}: ${kernelRelease?.tagName}"
                    !kernelRelease?.tagName.isNullOrBlank() -> "${strings.upToDate} (${kernelRelease?.tagName})"
                    else -> strings.upToDate
                }
                val appLatestText = when {
                    checkingUpdates && appRelease == null -> strings.checkingUpdates
                    appRelease?.error != null -> appRelease?.error.orEmpty()
                    hasAppUpdate -> "${strings.updateAvailable}: ${appRelease?.tagName}"
                    !appRelease?.tagName.isNullOrBlank() -> "${strings.upToDate} (${appRelease?.tagName})"
                    else -> strings.upToDate
                }

                SummaryPillTile(
                    label = strings.kernelReleaseLabel,
                    value = telemetry.kernelTag,
                    sub = kernelLatestText,
                    highlight = hasKernelUpdate,
                    modifier = Modifier.weight(1f),
                    onClick = { showUpdatesDialog = true }
                )

                SummaryPillTile(
                    label = strings.managerVersionLabel,
                    value = "v${BuildConfig.VERSION_NAME}",
                    sub = appLatestText,
                    highlight = hasAppUpdate,
                    modifier = Modifier.weight(1f),
                    onClick = { showUpdatesDialog = true }
                )
            }
        }

        item(key = "system_details") {
            val rootSummary = when {
                telemetry.susfsEnabled -> "BakaSU + SuSFS (Supported)"
                telemetry.ksuEnabled -> "BakaSU (Active)"
                else -> "Vanilla"
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    InfoDetailRow(
                        icon = Icons.Rounded.Layers,
                        title = strings.managerVersionLabel,
                        value = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                    )
                    InfoDetailRow(
                        icon = Icons.Rounded.DeveloperBoard,
                        title = strings.kernelStatus,
                        value = telemetry.kernelVersion
                    )
                    InfoDetailRow(
                        icon = Icons.Rounded.PhoneAndroid,
                        title = strings.deviceLabel,
                        value = "${telemetry.deviceCodename} · Exynos 9810"
                    )
                    InfoDetailRow(
                        icon = Icons.Rounded.Security,
                        title = strings.rootSusfsLabel,
                        value = rootSummary
                    )
                    InfoDetailRow(
                        icon = Icons.Rounded.Speed,
                        title = strings.tickIoLabel,
                        value = "${telemetry.tickRateHz} Hz · ${telemetry.ioScheduler} · ZRAM ${telemetry.zramCompAlgo}"
                    )
                    InfoDetailRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = strings.audioCodecLabel,
                        value = if (telemetry.audioCodecReady) strings.codecOnline else strings.codecOffline,
                        valueColor = if (telemetry.audioCodecReady) Color(0xFF22C55E) else MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        item(key = "profiles") {
            SectionCard(title = strings.quickProfiles, icon = Icons.Rounded.Bolt) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProfileButton(
                        label = strings.profileBalanced,
                        icon = Icons.Rounded.Balance,
                        modifier = Modifier.weight(1f)
                    ) {
                        scope.launch {
                            KernelBridge.applyProfile("balanced")
                            telemetry = KernelBridge.readTelemetry()
                            onShowMessage("${strings.profileBalanced}: ${strings.applied}")
                        }
                    }
                    ProfileButton(
                        label = strings.profilePerformance,
                        icon = Icons.Rounded.Bolt,
                        modifier = Modifier.weight(1f)
                    ) {
                        scope.launch {
                            KernelBridge.applyProfile("performance")
                            telemetry = KernelBridge.readTelemetry()
                            onShowMessage("${strings.profilePerformance}: ${strings.applied}")
                        }
                    }
                    ProfileButton(
                        label = strings.profileBattery,
                        icon = Icons.Rounded.BatteryChargingFull,
                        modifier = Modifier.weight(1f)
                    ) {
                        scope.launch {
                            KernelBridge.applyProfile("battery")
                            telemetry = KernelBridge.readTelemetry()
                            onShowMessage("${strings.profileBattery}: ${strings.applied}")
                        }
                    }
                }
            }
        }

        item(key = "cpu") {
            SectionCard(title = "CPU", icon = Icons.Rounded.Speed) {
                MetricBarRow(
                    label = "Big (CPU 4-7)",
                    valueText = "${telemetry.bigCurMhz} / ${telemetry.bigMaxMhz} MHz",
                    fraction = (telemetry.bigCurMhz / 2886f).coerceIn(0f, 1f)
                )
                Spacer(Modifier.height(12.dp))
                MetricBarRow(
                    label = "LITTLE (CPU 0-3)",
                    valueText = "${telemetry.littleCurMhz} / ${telemetry.littleMaxMhz} MHz",
                    fraction = (telemetry.littleCurMhz / 1950f).coerceIn(0f, 1f)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "CPUs: ${telemetry.onlineCpus}  |  Governor: ${telemetry.bigGovernor}  |  Up: ${telemetry.schedutilUpLimit} us",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item(key = "gpu_thermals") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "GPU",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${telemetry.gpuCurMhz} MHz",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${strings.lockLabel}: ${telemetry.gpuMaxLockMhz}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Thermostat,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                strings.thermals,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${telemetry.socTempC}°C",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${strings.batteryShort}: ${"%.1f".format(telemetry.batteryTempC)}°C",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "ram") {
            SectionCard(title = "RAM & ZRAM", icon = Icons.Rounded.Memory) {
                val ramFraction = if (telemetry.ramTotalMb > 0) {
                    (telemetry.ramUsedMb.toFloat() / telemetry.ramTotalMb).coerceIn(0f, 1f)
                } else 0f
                MetricBarRow(
                    label = strings.memoryLabel,
                    valueText = "${telemetry.ramUsedMb} / ${telemetry.ramTotalMb} MB",
                    fraction = ramFraction
                )
            }
        }
    }
}

@Composable
private fun SummaryPillTile(
    label: String,
    value: String,
    sub: String,
    highlight: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (highlight) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun InfoDetailRow(
    icon: ImageVector,
    title: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = valueColor
            )
        }
    }
}

@Composable
private fun ReleaseDialogBlock(
    title: String,
    currentTag: String,
    info: GitHubReleaseInfo?,
    hasUpdate: Boolean,
    strings: RkmStrings,
    onDownload: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        val latestDisplay = when {
            info == null -> strings.checkingUpdates
            info.error != null -> info.error
            info.tagName.isNotBlank() -> info.tagName
            else -> "-"
        }
        Text(
            text = "$currentTag  →  $latestDisplay" + if (!info?.publishedAt.isNullOrBlank()) "  (${info?.publishedAt})" else "",
            style = MaterialTheme.typography.bodySmall,
            color = if (hasUpdate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (hasUpdate) FontWeight.SemiBold else FontWeight.Normal
        )
        if (!info?.body.isNullOrBlank()) {
            val preview = info!!.body
                .lines()
                .filter { it.isNotBlank() }
                .take(4)
                .joinToString("\n")
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp),
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!info?.assetUrl.isNullOrBlank()) {
                Button(
                    onClick = { onDownload(info!!.assetUrl) },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.downloadUpdate, style = MaterialTheme.typography.labelMedium)
                }
            }
            if (!info?.htmlUrl.isNullOrBlank()) {
                OutlinedButton(
                    onClick = { onDownload(info!!.htmlUrl) },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.openReleases, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun ProfileButton(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(horizontal = 8.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun MetricBarRow(
    label: String,
    valueText: String,
    fraction: Float
) {
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "metricBar"
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Text(
            valueText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
    }
    Spacer(Modifier.height(6.dp))
    LinearProgressIndicator(
        progress = { animatedFraction },
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp),
        strokeCap = StrokeCap.Round
    )
}
