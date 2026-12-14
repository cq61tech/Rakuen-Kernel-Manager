package io.github.cq61tech.rkm.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PowerSettingsNew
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.cq61tech.rkm.data.AppSettings
import io.github.cq61tech.rkm.data.LedAutomationRule
import io.github.cq61tech.rkm.data.LedMode
import io.github.cq61tech.rkm.data.LedRgb
import io.github.cq61tech.rkm.data.LedRuleAction
import io.github.cq61tech.rkm.data.LedStudioConfig
import io.github.cq61tech.rkm.data.LedTrigger
import io.github.cq61tech.rkm.root.LedBridge
import io.github.cq61tech.rkm.root.LedEngineService
import io.github.cq61tech.rkm.root.LedHardwareCaps
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val quickSwatches = listOf(
    "Purple" to LedRgb(180, 0, 255),
    "Magenta" to LedRgb(255, 0, 140),
    "Cyan" to LedRgb(0, 240, 255),
    "Blue" to LedRgb(0, 90, 255),
    "Green" to LedRgb(0, 255, 70),
    "Red" to LedRgb(255, 0, 0),
    "Orange" to LedRgb(255, 95, 0),
    "Yellow" to LedRgb(255, 220, 0),
    "Ice" to LedRgb(150, 225, 255),
    "White" to LedRgb(255, 255, 255)
)

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.ledStudioItems(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onShowMessage: (String) -> Unit
) {
    item(key = "led_studio_root") {
        LedStudioBody(
            settings = settings,
            onUpdateSettings = onUpdateSettings,
            onShowMessage = onShowMessage
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LedStudioBody(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var config by remember(settings.ledConfigJson) {
        mutableStateOf(LedStudioConfig.fromJson(settings.ledConfigJson))
    }
    var caps by remember { mutableStateOf(LedHardwareCaps()) }
    var showAddRuleDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        caps = LedBridge.detectCapabilities()
    }

    fun commit(next: LedStudioConfig, applyNow: Boolean = true) {
        config = next
        onUpdateSettings(settings.copy(ledConfigJson = next.toJson()))
        if (applyNow) {
            if (next.needsBackgroundService()) {
                LedEngineService.sync(context, next)
            } else {
                LedEngineService.sync(context, next)
                scope.launch { LedBridge.applyOnce(next) }
            }
        }
    }

    if (showAddRuleDialog) {
        AddLedRuleDialog(
            initialColor = config.color,
            onDismiss = { showAddRuleDialog = false },
            onAdd = { newRule ->
                showAddRuleDialog = false
                val next = config.copy(
                    automationEnabled = true,
                    rules = config.rules + newRule
                )
                commit(next)
                onShowMessage("Rule added: ${newRule.name}")
            }
        )
    }

    val previewColor = Color(config.color.r, config.color.g, config.color.b)

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1) Hero Live Preview + Master Toggle
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    colors = if (config.enabled) {
                                        listOf(
                                            previewColor,
                                            previewColor.copy(alpha = 0.45f),
                                            Color.Transparent
                                        )
                                    } else {
                                        listOf(
                                            MaterialTheme.colorScheme.surfaceContainerHighest,
                                            MaterialTheme.colorScheme.surfaceContainerLow
                                        )
                                    }
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    if (config.enabled) previewColor
                                    else MaterialTheme.colorScheme.outlineVariant
                                )
                                .border(2.dp, Color.White.copy(alpha = 0.5f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Lightbulb,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(Modifier.width(16.dp))

                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "MAX77705 RGB Studio",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            shape = CircleShape,
                            color = if (caps.hasRakuenDriver) {
                                Color(0xFF22C55E).copy(alpha = 0.18f)
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            }
                        ) {
                            Text(
                                text = if (caps.hasRakuenDriver) {
                                    "Kernel HW Driver Ready (v1.2.2+)"
                                } else {
                                    "Legacy RGB Fallback (Flash v1.2.2 for HW lock/fade)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (caps.hasRakuenDriver) Color(0xFF22C55E) else MaterialTheme.colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Switch(
                        checked = config.enabled,
                        onCheckedChange = { on ->
                            commit(config.copy(enabled = on))
                            onShowMessage(if (on) "LED Studio ON" else "LED Studio OFF")
                        }
                    )
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            val next = config.copy(enabled = true)
                            commit(next)
                            onShowMessage("LED applied (${next.mode.id})")
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Apply Now")
                    }
                    OutlinedButton(
                        onClick = {
                            val next = config.copy(enabled = false, automationEnabled = false)
                            commit(next, applyNow = false)
                            LedEngineService.sync(context, next)
                            scope.launch { LedBridge.releaseToSystem(next.notificationFadeMs) }
                            onShowMessage("Released LED back to Android")
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.PowerSettingsNew, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Off / System")
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Lock LED from Android (Override)", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            "Stops Android charging/notification HAL from overwriting your color",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.overrideSystem,
                        onCheckedChange = { commit(config.copy(overrideSystem = it)) }
                    )
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Apply LED on Boot", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            "Restores your LED scene and automation rules automatically after reboot",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.applyLedOnBoot,
                        onCheckedChange = { commit(config.copy(applyLedOnBoot = it), applyNow = false) }
                    )
                }
            }
        }

        // 2) Effect Mode Picker
        LedSectionCard(title = "Effect Mode") {
            val modeLabels = listOf(
                LedMode.SOLID to "Solid RGB",
                LedMode.HW_BREATHE to "HW Breathe (0% CPU)",
                LedMode.HW_DUAL to "HW Dual Morph",
                LedMode.PARTY to "Party Mode",
                LedMode.RAINBOW to "Rainbow Flow",
                LedMode.CUSTOM to "Custom Combo"
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                modeLabels.forEach { (mode, label) ->
                    FilterChip(
                        selected = config.mode == mode,
                        onClick = { commit(config.copy(enabled = true, mode = mode)) },
                        label = { Text(label) }
                    )
                }
            }
        }

        // 3) Free RGB Color Mixer
        LedSectionCard(title = "Color Mixer & Brightness") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                quickSwatches.forEach { (_, rgb) ->
                    val swatchColor = Color(rgb.r, rgb.g, rgb.b)
                    val selected = config.color == rgb
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.35f),
                                shape = CircleShape
                            )
                            .clickable {
                                commit(config.copy(enabled = true, color = rgb))
                            }
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            RgbSliderRow("Red (R)", config.color.r, Color(0xFFEF4444)) { v ->
                config = config.copy(color = config.color.copy(r = v))
            }
            RgbSliderRow("Green (G)", config.color.g, Color(0xFF22C55E)) { v ->
                config = config.copy(color = config.color.copy(g = v))
            }
            RgbSliderRow("Blue (B)", config.color.b, Color(0xFF3B82F6)) { v ->
                config = config.copy(color = config.color.copy(b = v))
            }

            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Master Brightness", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${config.brightnessPercent}%",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = config.brightnessPercent.toFloat(),
                onValueChange = { config = config.copy(brightnessPercent = it.roundToInt()) },
                valueRange = 5f..100f,
                onValueChangeFinished = { commit(config.copy(enabled = true)) }
            )

            Button(
                onClick = {
                    commit(config.copy(enabled = true))
                    onShowMessage("RGB(${config.color.r}, ${config.color.g}, ${config.color.b}) applied")
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Rounded.Palette, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Push Color (${config.color.r}, ${config.color.g}, ${config.color.b})")
            }
        }

        // 4) Mode-Specific Controls
        when (config.mode) {
            LedMode.HW_BREATHE -> {
                LedSectionCard(title = "Hardware Breathe Timing (Works Screen-Off)") {
                    TimingSlider("On time", "${config.hwOnMs} ms", config.hwOnMs.toFloat(), 100f..3000f) { v ->
                        config = config.copy(hwOnMs = (v / 100f).roundToInt() * 100)
                    }
                    TimingSlider("Off time", "${config.hwOffMs} ms", config.hwOffMs.toFloat(), 100f..5000f) { v ->
                        config = config.copy(hwOffMs = (v / 100f).roundToInt() * 100)
                    }
                    TimingSlider("Ramp Up (Fade In)", "${config.hwRampUpMs} ms", config.hwRampUpMs.toFloat(), 0f..2200f) { v ->
                        config = config.copy(hwRampUpMs = (v / 100f).roundToInt() * 100)
                    }
                    TimingSlider("Ramp Down (Fade Out)", "${config.hwRampDownMs} ms", config.hwRampDownMs.toFloat(), 0f..2200f) { v ->
                        config = config.copy(hwRampDownMs = (v / 100f).roundToInt() * 100)
                    }
                    Button(
                        onClick = { commit(config.copy(enabled = true, mode = LedMode.HW_BREATHE)) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Apply Hardware Breathe")
                    }
                }
            }

            LedMode.HW_DUAL -> {
                LedSectionCard(title = "Hardware Dual-Color Morph (Screen-Off Safe)") {
                    Text(
                        "Keep one channel Solid and another Breathing to morph between two colors with 0% CPU wakeups.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(onClick = {
                            commit(
                                config.copy(
                                    enabled = true,
                                    mode = LedMode.HW_DUAL,
                                    color = LedRgb(220, 0, 255),
                                    dualModeR = 2,
                                    dualModeG = 0,
                                    dualModeB = 1
                                )
                            )
                        }) { Text("Blue ↔ Purple") }
                        FilledTonalButton(onClick = {
                            commit(
                                config.copy(
                                    enabled = true,
                                    mode = LedMode.HW_DUAL,
                                    color = LedRgb(0, 255, 255),
                                    dualModeR = 0,
                                    dualModeG = 1,
                                    dualModeB = 2
                                )
                            )
                        }) { Text("Green ↔ Cyan") }
                        FilledTonalButton(onClick = {
                            commit(
                                config.copy(
                                    enabled = true,
                                    mode = LedMode.HW_DUAL,
                                    color = LedRgb(255, 220, 0),
                                    dualModeR = 1,
                                    dualModeG = 2,
                                    dualModeB = 0
                                )
                            )
                        }) { Text("Red ↔ Yellow") }
                    }
                    Spacer(Modifier.height(12.dp))
                    ChannelModePicker("Red Channel", config.dualModeR) {
                        commit(config.copy(enabled = true, mode = LedMode.HW_DUAL, dualModeR = it))
                    }
                    ChannelModePicker("Green Channel", config.dualModeG) {
                        commit(config.copy(enabled = true, mode = LedMode.HW_DUAL, dualModeG = it))
                    }
                    ChannelModePicker("Blue Channel", config.dualModeB) {
                        commit(config.copy(enabled = true, mode = LedMode.HW_DUAL, dualModeB = it))
                    }
                }
            }

            LedMode.PARTY, LedMode.RAINBOW -> {
                LedSectionCard(title = if (config.mode == LedMode.PARTY) "Party Speed" else "Rainbow Flow Speed") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Step interval", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${config.animSpeedMs} ms",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = config.animSpeedMs.toFloat(),
                        onValueChange = { config = config.copy(animSpeedMs = (it / 10f).roundToInt() * 10) },
                        valueRange = 30f..600f,
                        onValueChangeFinished = { commit(config.copy(enabled = true)) }
                    )
                }
            }

            LedMode.CUSTOM -> {
                LedSectionCard(title = "Custom Color Sequence") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(onClick = {
                            commit(
                                config.copy(
                                    enabled = true,
                                    mode = LedMode.CUSTOM,
                                    customSmoothBlend = false,
                                    animSpeedMs = 110,
                                    customSteps = listOf(LedRgb(255, 0, 0), LedRgb(0, 60, 255))
                                )
                            )
                        }) { Text("Police Strobe") }
                        FilledTonalButton(onClick = {
                            commit(
                                config.copy(
                                    enabled = true,
                                    mode = LedMode.CUSTOM,
                                    customSmoothBlend = true,
                                    animSpeedMs = 350,
                                    customSteps = listOf(
                                        LedRgb(190, 0, 255),
                                        LedRgb(0, 240, 255),
                                        LedRgb(255, 0, 140)
                                    )
                                )
                            )
                        }) { Text("Cyberpunk") }
                        FilledTonalButton(onClick = {
                            commit(
                                config.copy(
                                    enabled = true,
                                    mode = LedMode.CUSTOM,
                                    customSmoothBlend = true,
                                    animSpeedMs = 260,
                                    customSteps = listOf(
                                        LedRgb(255, 20, 0),
                                        LedRgb(255, 110, 0),
                                        LedRgb(255, 220, 0)
                                    )
                                )
                            )
                        }) { Text("Fire") }
                    }

                    Spacer(Modifier.height(12.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        config.customSteps.forEachIndexed { index, step ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(Color(step.r, step.g, step.b))
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("#${index + 1}", style = MaterialTheme.typography.labelMedium)
                                    if (config.customSteps.size > 1) {
                                        IconButton(
                                            onClick = {
                                                val nextList = config.customSteps.toMutableList().apply { removeAt(index) }
                                                commit(config.copy(customSteps = nextList))
                                            },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(Icons.Rounded.Delete, null, Modifier.size(15.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            val nextList = config.customSteps + config.color
                            commit(config.copy(enabled = true, mode = LedMode.CUSTOM, customSteps = nextList))
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Current Color (${config.color.r}, ${config.color.g}, ${config.color.b})")
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Smooth color blending", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = config.customSmoothBlend,
                            onCheckedChange = { commit(config.copy(customSmoothBlend = it)) }
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Step speed", style = MaterialTheme.typography.bodyMedium)
                        Text("${config.animSpeedMs} ms", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = config.animSpeedMs.toFloat(),
                        onValueChange = { config = config.copy(animSpeedMs = (it / 20f).roundToInt() * 20) },
                        valueRange = 40f..1200f,
                        onValueChangeFinished = { commit(config.copy(enabled = true)) }
                    )
                }
            }

            LedMode.SOLID -> Unit
        }

        // 5) ElementalX-style System Notification Fade
        LedSectionCard(title = "System Notification Fade (When Override OFF)") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Hardware fade ramp", style = MaterialTheme.typography.bodyMedium)
                Text(
                    if (config.notificationFadeMs == 0) "Stock (Instant)" else "${config.notificationFadeMs} ms",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = config.notificationFadeMs.toFloat(),
                onValueChange = { config = config.copy(notificationFadeMs = (it / 100f).roundToInt() * 100) },
                valueRange = 0f..2200f,
                onValueChangeFinished = {
                    commit(config, applyNow = false)
                    scope.launch { LedBridge.setNotificationFadeSync(config.notificationFadeMs) }
                    onShowMessage("Notification fade: ${config.notificationFadeMs} ms")
                }
            )
        }

        // 6) Automation Engine
        LedSectionCard(title = "LED Automation Rules") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Enable Automation Engine", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Triggers custom LED colors/effects on battery %, charging, temperature, or screen state",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.automationEnabled,
                    onCheckedChange = { on ->
                        commit(config.copy(automationEnabled = on))
                        onShowMessage(if (on) "Automation ON" else "Automation OFF")
                    }
                )
            }

            Spacer(Modifier.height(12.dp))

            config.rules.forEach { rule ->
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
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(rule.color.r, rule.color.g, rule.color.b))
                                .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(rule.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${triggerLabel(rule.trigger, rule.threshold)} · ${rule.action.id}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { checked ->
                                val nextRules = config.rules.map {
                                    if (it.id == rule.id) it.copy(enabled = checked) else it
                                }
                                commit(config.copy(rules = nextRules))
                            }
                        )
                        IconButton(onClick = {
                            val nextRules = config.rules.filterNot { it.id == rule.id }
                            commit(config.copy(rules = nextRules))
                        }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete rule", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { showAddRuleDialog = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Rounded.Bolt, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Add New Automation Rule")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddLedRuleDialog(
    initialColor: LedRgb,
    onDismiss: () -> Unit,
    onAdd: (LedAutomationRule) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var trigger by remember { mutableStateOf(LedTrigger.BATTERY_BELOW) }
    var threshold by remember { mutableIntStateOf(5) }
    var action by remember { mutableStateOf(LedRuleAction.SOLID) }
    var color by remember { mutableStateOf(initialColor) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New LED Automation Rule", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Rule name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("When:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val triggers = listOf(
                        LedTrigger.BATTERY_BELOW to "Bat <=",
                        LedTrigger.BATTERY_ABOVE to "Bat >=",
                        LedTrigger.CHARGING to "Charging",
                        LedTrigger.DISCHARGING to "Unplugged",
                        LedTrigger.TEMP_ABOVE to "Temp >=",
                        LedTrigger.SCREEN_OFF to "Screen Off",
                        LedTrigger.SCREEN_ON to "Screen On"
                    )
                    triggers.forEach { (t, lbl) ->
                        FilterChip(
                            selected = trigger == t,
                            onClick = {
                                trigger = t
                                threshold = when (t) {
                                    LedTrigger.BATTERY_BELOW -> 5
                                    LedTrigger.BATTERY_ABOVE -> 95
                                    LedTrigger.TEMP_ABOVE -> 45
                                    else -> threshold
                                }
                            },
                            label = { Text(lbl) }
                        )
                    }
                }

                if (trigger.hasThreshold) {
                    val unit = if (trigger == LedTrigger.TEMP_ABOVE) "°C" else "%"
                    val range = if (trigger == LedTrigger.TEMP_ABOVE) 30f..65f else 1f..100f
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Threshold")
                        Text("$threshold$unit", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = threshold.toFloat().coerceIn(range.start, range.endInclusive),
                        onValueChange = { threshold = it.roundToInt() },
                        valueRange = range
                    )
                }

                Text("Action:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val actions = listOf(
                        LedRuleAction.SOLID to "Solid",
                        LedRuleAction.HW_BREATHE to "HW Breathe",
                        LedRuleAction.STROBE to "Strobe",
                        LedRuleAction.PARTY to "Party",
                        LedRuleAction.RAINBOW to "Rainbow",
                        LedRuleAction.OFF to "LED Off"
                    )
                    actions.forEach { (a, lbl) ->
                        FilterChip(
                            selected = action == a,
                            onClick = { action = a },
                            label = { Text(lbl) }
                        )
                    }
                }

                if (action != LedRuleAction.OFF && action != LedRuleAction.PARTY && action != LedRuleAction.RAINBOW) {
                    Text("Color:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickSwatches.forEach { (_, rgb) ->
                            val selected = color == rgb
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(rgb.r, rgb.g, rgb.b))
                                    .border(
                                        if (selected) 3.dp else 1.dp,
                                        if (selected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.4f),
                                        CircleShape
                                    )
                                    .clickable { color = rgb }
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        confirmButton = {
            Button(onClick = {
                val finalName = name.trim().ifBlank {
                    "${triggerLabel(trigger, threshold)} -> ${action.id}"
                }
                onAdd(
                    LedAutomationRule(
                        id = "rule_${System.currentTimeMillis()}",
                        name = finalName,
                        enabled = true,
                        trigger = trigger,
                        threshold = threshold,
                        action = action,
                        color = color,
                        speedMs = 150
                    )
                )
            }) {
                Text("Save Rule")
            }
        }
    )
}

private fun triggerLabel(trigger: LedTrigger, threshold: Int): String = when (trigger) {
    LedTrigger.BATTERY_BELOW -> "Battery <= $threshold%"
    LedTrigger.BATTERY_ABOVE -> "Battery >= $threshold%"
    LedTrigger.CHARGING -> "Charging"
    LedTrigger.DISCHARGING -> "Unplugged"
    LedTrigger.TEMP_ABOVE -> "Temp >= ${threshold}°C"
    LedTrigger.SCREEN_OFF -> "Screen Off"
    LedTrigger.SCREEN_ON -> "Screen On"
}

@Composable
private fun LedSectionCard(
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
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun RgbSliderRow(
    label: String,
    value: Int,
    accent: Color,
    onChange: (Int) -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text("$value", style = MaterialTheme.typography.bodyMedium, color = accent, fontWeight = FontWeight.Bold)
    }
    Slider(
        value = value.toFloat(),
        onValueChange = { onChange(it.roundToInt()) },
        valueRange = 0f..255f,
        colors = SliderDefaults.colors(
            thumbColor = accent,
            activeTrackColor = accent
        )
    )
}

@Composable
private fun TimingSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(valueText, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
    }
    Slider(value = value, onValueChange = onChange, valueRange = range)
}

@Composable
private fun ChannelModePicker(
    label: String,
    selectedMode: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0 to "Off", 1 to "Solid", 2 to "Breathe").forEach { (m, txt) ->
                FilterChip(
                    selected = selectedMode == m,
                    onClick = { onSelect(m) },
                    label = { Text(txt) }
                )
            }
        }
    }
}
