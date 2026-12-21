package io.github.cq61tech.rkm.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.cq61tech.rkm.data.AppSettings
import io.github.cq61tech.rkm.data.LedStudioConfig
import io.github.cq61tech.rkm.data.PowerToolsConfig
import io.github.cq61tech.rkm.data.HardwareControlsConfig
import io.github.cq61tech.rkm.data.KeysStudioConfig
import androidx.compose.material.icons.rounded.TouchApp
import io.github.cq61tech.rkm.data.RkmStrings
import io.github.cq61tech.rkm.root.KernelBridge
import io.github.cq61tech.rkm.root.LiveTelemetry
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt

enum class KernelCategory { CPU, GPU, LED_STUDIO, HARDWARE, KEYS_STUDIO, POWER_TOOLS, IO, MEMORY, BOOT_OTA }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KernelScreen(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    strings: RkmStrings,
    bottomPadding: Dp,
    onShowMessage: (String) -> Unit
) {
    var selectedCategory by remember { mutableStateOf<KernelCategory?>(null) }
    var backProgress by remember { mutableFloatStateOf(0f) }
    var telemetry by remember { mutableStateOf(LiveTelemetry()) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(selectedCategory) {
        telemetry = KernelBridge.readTelemetry()
    }

    PredictiveBackHandler(enabled = selectedCategory != null) { progress ->
        try {
            progress.collect { event ->
                backProgress = event.progress
            }
            selectedCategory = null
            backProgress = 0f
        } catch (_: CancellationException) {
            backProgress = 0f
        }
    }

    AnimatedContent(
        targetState = selectedCategory,
        transitionSpec = {
            val slideSpring = spring<IntOffset>(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
            if (targetState != null) {
                (slideInHorizontally(slideSpring) { it / 4 } +
                    fadeIn(tween(220)) +
                    scaleIn(initialScale = 0.96f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow))) togetherWith
                    (slideOutHorizontally(slideSpring) { -it / 6 } +
                        fadeOut(tween(180)) +
                        scaleOut(targetScale = 0.96f, animationSpec = tween(180)))
            } else {
                (slideInHorizontally(slideSpring) { -it / 5 } +
                    fadeIn(tween(220)) +
                    scaleIn(initialScale = 0.96f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow))) togetherWith
                    (slideOutHorizontally(slideSpring) { it / 4 } +
                        fadeOut(tween(180)) +
                        scaleOut(targetScale = 0.94f, animationSpec = tween(180)))
            }
        },
        label = "kernelCategoryTransition"
    ) { category ->
        if (category == null) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = bottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        text = strings.kernelTitle,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = strings.kernelSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                }

                item {
                    CategoryCard(
                        title = strings.catCpu,
                        subtitle = strings.catCpuDesc,
                        icon = Icons.Rounded.Speed,
                        badge = "${telemetry.bigMaxMhz} MHz"
                    ) { selectedCategory = KernelCategory.CPU }
                }
                item {
                    CategoryCard(
                        title = strings.catGpu,
                        subtitle = strings.catGpuDesc,
                        icon = Icons.Rounded.DeveloperBoard,
                        badge = "${strings.lockLabel}: ${telemetry.gpuMaxLockMhz}"
                    ) { selectedCategory = KernelCategory.GPU }
                }
                item {
                    val ledCfg = remember(settings.ledConfigJson) { LedStudioConfig.fromJson(settings.ledConfigJson) }
                    CategoryCard(
                        title = strings.catLed,
                        subtitle = strings.catLedDesc,
                        icon = Icons.Rounded.Lightbulb,
                        badge = if (ledCfg.enabled || ledCfg.automationEnabled) "ON" else "OFF"
                    ) { selectedCategory = KernelCategory.LED_STUDIO }
                }
                item {
                    val hwCfg = remember(settings.hardwareConfigJson) { HardwareControlsConfig.fromJson(settings.hardwareConfigJson) }
                    CategoryCard(
                        title = strings.catHardware,
                        subtitle = strings.catHardwareDesc,
                        icon = Icons.Rounded.Build,
                        badge = if (hwCfg.thermalDisable || hwCfg.chargeLimitEnabled) "ON" else "HW"
                    ) { selectedCategory = KernelCategory.HARDWARE }
                }
                if (!KernelBridge.isOneUi()) {
                item {
                    val keysCfg = remember(settings.keysConfigJson) { KeysStudioConfig.fromJson(settings.keysConfigJson) }
                    CategoryCard(
                        title = strings.catKeys,
                        subtitle = strings.catKeysDesc,
                        icon = Icons.Rounded.TouchApp,
                        badge = if (keysCfg.homeMode != 0 || keysCfg.bixbyMode != 0) "ON" else "KEYS"
                    ) { selectedCategory = KernelCategory.KEYS_STUDIO }
                }
                }
                item {
                    val toolsCfg = remember(settings.powerToolsJson) { PowerToolsConfig.fromJson(settings.powerToolsJson) }
                    CategoryCard(
                        title = strings.catTools,
                        subtitle = strings.catToolsDesc,
                        icon = Icons.Rounded.Tune,
                        badge = if (toolsCfg.appProfilesEnabled || toolsCfg.blockedWakelocks.isNotEmpty()) "ON" else "TOOLS"
                    ) { selectedCategory = KernelCategory.POWER_TOOLS }
                }
                item {
                    CategoryCard(
                        title = strings.catIo,
                        subtitle = strings.catIoDesc,
                        icon = Icons.Rounded.Storage,
                        badge = telemetry.ioScheduler
                    ) { selectedCategory = KernelCategory.IO }
                }
                item {
                    CategoryCard(
                        title = strings.catMemory,
                        subtitle = strings.catMemoryDesc,
                        icon = Icons.Rounded.Memory,
                        badge = telemetry.zramCompAlgo
                    ) { selectedCategory = KernelCategory.MEMORY }
                }
                item {
                    CategoryCard(
                        title = strings.catBootOta,
                        subtitle = strings.catBootOtaDesc,
                        icon = Icons.Rounded.SystemUpdate,
                        badge = if (settings.applyOnBoot) "Boot ON" else "Boot OFF"
                    ) { selectedCategory = KernelCategory.BOOT_OTA }
                }
            }
        } else {
            val scale = 1f - (backProgress * 0.08f)
            val alpha = 1f - (backProgress * 0.25f)
            val shiftX = backProgress * 48f

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = shiftX
                        this.alpha = alpha
                    }
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = bottomPadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        val title = when (category) {
                            KernelCategory.CPU -> strings.catCpu
                            KernelCategory.GPU -> strings.catGpu
                            KernelCategory.LED_STUDIO -> strings.catLed
                            KernelCategory.HARDWARE -> strings.catHardware
                            KernelCategory.KEYS_STUDIO -> strings.catKeys
                            KernelCategory.POWER_TOOLS -> strings.catTools
                            KernelCategory.IO -> strings.catIo
                            KernelCategory.MEMORY -> strings.catMemory
                            KernelCategory.BOOT_OTA -> strings.catBootOta
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {
                                backProgress = 0f
                                selectedCategory = null
                            }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                            }
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    when (category) {
                        KernelCategory.CPU -> {
                            item {
                                var maxCores by remember(telemetry.maxOnlineCpus) {
                                    mutableIntStateOf(telemetry.maxOnlineCpus)
                                }
                                var upLimit by remember(telemetry.schedutilUpLimit) {
                                    mutableIntStateOf(telemetry.schedutilUpLimit)
                                }

                                TweakCard(title = "Exynos Hotplug & Schedutil") {
                                    SliderHeader("Max Online CPUs", "$maxCores ${strings.coresUnit}")
                                    Slider(
                                        value = maxCores.toFloat(),
                                        onValueChange = { maxCores = it.roundToInt() },
                                        valueRange = 4f..8f,
                                        steps = 3,
                                        onValueChangeFinished = {
                                            onUpdateSettings(settings.copy(savedMaxOnlineCpus = maxCores))
                                            scope.launch {
                                                KernelBridge.setMaxOnlineCpus(maxCores)
                                                telemetry = KernelBridge.readTelemetry()
                                                onShowMessage("Max CPUs: $maxCores")
                                            }
                                        }
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    SliderHeader("schedutil up_rate_limit", "$upLimit us")
                                    Slider(
                                        value = upLimit.toFloat(),
                                        onValueChange = { upLimit = (it / 500f).roundToInt() * 500 },
                                        valueRange = 500f..5000f,
                                        onValueChangeFinished = {
                                            onUpdateSettings(settings.copy(savedSchedutilUpLimit = upLimit))
                                            scope.launch {
                                                KernelBridge.setSchedutilUpLimit(upLimit)
                                                telemetry = KernelBridge.readTelemetry()
                                                onShowMessage("up_rate_limit: $upLimit us")
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        KernelCategory.GPU -> {
                            item {
                                var hsl by remember(telemetry.gpuHighspeedLoad) {
                                    mutableIntStateOf(telemetry.gpuHighspeedLoad)
                                }
                                var poll by remember(telemetry.gpuPollingMs) {
                                    mutableIntStateOf(telemetry.gpuPollingMs)
                                }

                                TweakCard(title = "Mali-G72 MP18") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(strings.gpuUnlock598, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                strings.gpuUnlock598Desc,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Switch(
                                            checked = settings.savedGpuUnlock598,
                                            onCheckedChange = { enabled ->
                                                onUpdateSettings(settings.copy(savedGpuUnlock598 = enabled))
                                                scope.launch {
                                                    KernelBridge.setGpuUnlock598(enabled)
                                                    telemetry = KernelBridge.readTelemetry()
                                                    onShowMessage(if (enabled) "598 MHz" else "572 MHz")
                                                }
                                            }
                                        )
                                    }
                                    Spacer(Modifier.height(16.dp))
                                    SliderHeader("highspeed_load", "$hsl%")
                                    Slider(
                                        value = hsl.toFloat(),
                                        onValueChange = { hsl = it.roundToInt() },
                                        valueRange = 55f..95f,
                                        onValueChangeFinished = {
                                            scope.launch {
                                                KernelBridge.setGpuDvfs(hsl, poll)
                                                onShowMessage("GPU DVFS: $hsl% / ${poll}ms")
                                            }
                                        }
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    SliderHeader("polling_speed", "$poll ms")
                                    Slider(
                                        value = poll.toFloat(),
                                        onValueChange = { poll = (it / 5f).roundToInt() * 5 },
                                        valueRange = 10f..60f,
                                        onValueChangeFinished = {
                                            scope.launch {
                                                KernelBridge.setGpuDvfs(hsl, poll)
                                                onShowMessage("GPU DVFS: $hsl% / ${poll}ms")
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        KernelCategory.LED_STUDIO -> {
                            ledStudioItems(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings,
                                onShowMessage = onShowMessage
                            )
                        }

                        KernelCategory.HARDWARE -> {
                            hardwareControlsItems(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings,
                                onShowMessage = onShowMessage
                            )
                        }

                        KernelCategory.KEYS_STUDIO -> {
                            if (!KernelBridge.isOneUi()) {
                            keysStudioItems(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings,
                                onShowMessage = onShowMessage
                            )
                            }
                        }

                        KernelCategory.POWER_TOOLS -> {
                            powerToolsItems(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings,
                                onShowMessage = onShowMessage
                            )
                        }

                        KernelCategory.IO -> {
                            item {
                                TweakCard(title = "Block Scheduler") {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val scheds = telemetry.availableIoSchedulers.ifEmpty {
                                            listOf("deadline", "cfq", "noop")
                                        }
                                        scheds.forEach { sched ->
                                            FilterChip(
                                                selected = sched == telemetry.ioScheduler,
                                                onClick = {
                                                    onUpdateSettings(settings.copy(savedIoScheduler = sched))
                                                    scope.launch {
                                                        KernelBridge.setIoScheduler(sched)
                                                        telemetry = KernelBridge.readTelemetry()
                                                        onShowMessage("I/O: $sched")
                                                    }
                                                },
                                                label = { Text(sched) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        KernelCategory.MEMORY -> {
                            item {
                                var swap by remember(telemetry.swappiness) { mutableIntStateOf(telemetry.swappiness) }
                                var vfs by remember(telemetry.vfsCachePressure) { mutableIntStateOf(telemetry.vfsCachePressure) }
                                var wmark by remember(telemetry.watermarkScale) { mutableIntStateOf(telemetry.watermarkScale) }

                                TweakCard(title = "VM & ZRAM (${telemetry.zramCompAlgo})") {
                                    SliderHeader("vm.swappiness", "$swap")
                                    Slider(
                                        value = swap.toFloat(),
                                        onValueChange = { swap = it.roundToInt() },
                                        valueRange = 10f..140f,
                                        onValueChangeFinished = {
                                            onUpdateSettings(settings.copy(savedSwappiness = swap))
                                            scope.launch { KernelBridge.setVmTuning(swap, vfs, wmark) }
                                        }
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    SliderHeader("vfs_cache_pressure", "$vfs")
                                    Slider(
                                        value = vfs.toFloat(),
                                        onValueChange = { vfs = it.roundToInt() },
                                        valueRange = 20f..150f,
                                        onValueChangeFinished = {
                                            onUpdateSettings(settings.copy(savedVfsCachePressure = vfs))
                                            scope.launch { KernelBridge.setVmTuning(swap, vfs, wmark) }
                                        }
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    SliderHeader("watermark_scale_factor", "$wmark")
                                    Slider(
                                        value = wmark.toFloat(),
                                        onValueChange = { wmark = it.roundToInt() },
                                        valueRange = 10f..100f,
                                        onValueChangeFinished = {
                                            onUpdateSettings(settings.copy(savedWatermarkScale = wmark))
                                            scope.launch { KernelBridge.setVmTuning(swap, vfs, wmark) }
                                        }
                                    )
                                }
                            }
                        }

                        KernelCategory.BOOT_OTA -> {
                            item {
                                var releaseInfo by remember { mutableStateOf("") }

                                TweakCard(title = strings.catBootOta) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(strings.applyOnBoot, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                strings.applyOnBootDesc,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Switch(
                                            checked = settings.applyOnBoot,
                                            onCheckedChange = {
                                                onUpdateSettings(settings.copy(applyOnBoot = it))
                                            }
                                        )
                                    }
                                    Spacer(Modifier.height(20.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(onClick = {
                                            scope.launch {
                                                releaseInfo = KernelBridge.fetchLatestKernelRelease()
                                            }
                                        }) {
                                            Text(strings.checkUpdates)
                                        }
                                        FilledTonalButton(onClick = {
                                            context.startActivity(
                                                Intent(
                                                    Intent.ACTION_VIEW,
                                                    Uri.parse("https://github.com/cq61tech/rakuen-9810-kernel/releases")
                                                )
                                            )
                                        }) {
                                            Icon(Icons.Rounded.OpenInNew, null, Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(strings.openReleases)
                                        }
                                    }
                                    if (releaseInfo.isNotBlank()) {
                                        Spacer(Modifier.height(12.dp))
                                        Text(
                                            text = "${strings.latestRelease}: $releaseInfo",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    badge: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = badge,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TweakCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
private fun SliderHeader(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
    }
}
