package io.github.cq61tech.rkm.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lightbulb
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import io.github.cq61tech.rkm.data.LedAudioStyle
import io.github.cq61tech.rkm.data.LedAutomationRule
import io.github.cq61tech.rkm.data.LedMode
import io.github.cq61tech.rkm.data.LedRgb
import io.github.cq61tech.rkm.data.LedRuleAction
import io.github.cq61tech.rkm.data.LedStudioConfig
import io.github.cq61tech.rkm.data.LedTrigger
import io.github.cq61tech.rkm.root.LedBridge
import io.github.cq61tech.rkm.root.LedEngineService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private val colorSwatches = listOf(
    LedRgb(180, 0, 255),
    LedRgb(255, 0, 150),
    LedRgb(255, 0, 0),
    LedRgb(255, 75, 0),
    LedRgb(255, 190, 0),
    LedRgb(140, 255, 0),
    LedRgb(0, 255, 70),
    LedRgb(0, 240, 255),
    LedRgb(0, 120, 255),
    LedRgb(35, 0, 255),
    LedRgb(255, 130, 210),
    LedRgb(160, 230, 255),
    LedRgb(255, 220, 160),
    LedRgb(255, 255, 255)
)

private val appPresets = listOf(
    "Tümü" to "",
    "WhatsApp" to "com.whatsapp",
    "Instagram" to "com.instagram.android",
    "Telegram" to "org.telegram",
    "TikTok" to "musically",
    "YouTube" to "youtube"
)

private fun isTurkish(langPref: String): Boolean {
    return when (langPref) {
        "tr" -> true
        "en", "ru" -> false
        else -> Locale.getDefault().language.lowercase() == "tr"
    }
}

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
    val tr = remember(settings.language) { isTurkish(settings.language) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var config by remember(settings.ledConfigJson) {
        mutableStateOf(LedStudioConfig.fromJson(settings.ledConfigJson))
    }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddRuleDialog by remember { mutableStateOf(false) }

    fun commit(next: LedStudioConfig, applyNow: Boolean = true) {
        config = next
        onUpdateSettings(settings.copy(ledConfigJson = next.toJson()))
        if (next.hasActiveNotificationRule()) {
            scope.launch(Dispatchers.IO) {
                LedBridge.allowNotificationListenerSync(context.packageName)
            }
        }
        if (next.enabled && next.mode == LedMode.AUDIO) {
            scope.launch(Dispatchers.IO) {
                LedBridge.grantAudioPermissionSync(context.packageName)
            }
        }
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
            tr = tr,
            initialColor = config.color,
            onDismiss = { showAddRuleDialog = false },
            onAdd = { newRule ->
                showAddRuleDialog = false
                val next = config.copy(
                    automationEnabled = true,
                    rules = config.rules + newRule
                )
                commit(next)
                onShowMessage(newRule.name)
            }
        )
    }

    val previewColor = Color(config.color.r, config.color.g, config.color.b)

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1) Compact Header Bar
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = if (config.enabled) {
                                    listOf(previewColor, previewColor.copy(alpha = 0.35f), Color.Transparent)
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
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(
                                if (config.enabled) previewColor else MaterialTheme.colorScheme.outlineVariant
                            )
                            .border(1.5.dp, Color.White.copy(alpha = 0.6f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Lightbulb,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Spacer(Modifier.width(14.dp))

                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (config.enabled) modeLabel(config.mode, tr) else (if (tr) "Kapalı" else "Off"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "R:${config.color.r}  G:${config.color.g}  B:${config.color.b}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(onClick = {
                    val next = config.copy(enabled = false, automationEnabled = false)
                    commit(next, applyNow = false)
                    LedEngineService.sync(context, next)
                    scope.launch { LedBridge.releaseToSystem(next.notificationFadeMs) }
                    onShowMessage(if (tr) "Sisteme bırakıldı" else "Released to system")
                }) {
                    Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null)
                }

                Switch(
                    checked = config.enabled,
                    onCheckedChange = { on -> commit(config.copy(enabled = on)) }
                )
            }
        }

        // 2) 3 Clean Tabs
        val tabTitles = if (tr) {
            listOf("Işık", "Otomasyon", "Seçenekler")
        } else {
            listOf("Light", "Automation", "Options")
        }
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            tabTitles.forEachIndexed { idx, title ->
                SegmentedButton(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabTitles.size)
                ) {
                    Text(title, maxLines = 1)
                }
            }
        }

        when (selectedTab) {
            0 -> {
                // Effects
                LedCard(title = if (tr) "Efekt" else "Effect") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LedMode.entries.forEach { mode ->
                            FilterChip(
                                selected = config.mode == mode,
                                onClick = { commit(config.copy(enabled = true, mode = mode)) },
                                label = { Text(modeLabel(mode, tr)) }
                            )
                        }
                    }
                }

                // Mode-specific compact controls
                when (config.mode) {
                    LedMode.AUDIO -> {
                        LedCard(title = if (tr) "Ritim Ayarı" else "Rhythm") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val styles = listOf(
                                    LedAudioStyle.SPECTRUM to (if (tr) "Spektrum" else "Spectrum"),
                                    LedAudioStyle.BASS_PULSE to (if (tr) "Bas Vuruşu" else "Bass Pulse"),
                                    LedAudioStyle.BEAT_SHIFT to (if (tr) "Vuruşta Renk" else "Beat Shift")
                                )
                                styles.forEach { (st, lbl) ->
                                    FilterChip(
                                        selected = config.audioStyle == st,
                                        onClick = { commit(config.copy(enabled = true, mode = LedMode.AUDIO, audioStyle = st)) },
                                        label = { Text(lbl) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            ValueSlider(
                                label = if (tr) "Hassasiyet" else "Sensitivity",
                                valueText = "${config.audioSensitivity}%",
                                value = config.audioSensitivity.toFloat(),
                                range = 15f..100f,
                                onChange = { config = config.copy(audioSensitivity = it.roundToInt()) },
                                onFinished = { commit(config.copy(enabled = true, mode = LedMode.AUDIO)) }
                            )
                        }
                    }

                    LedMode.HW_BREATHE -> {
                        LedCard(title = if (tr) "Nefes Hızı" else "Breathe Timing") {
                            ValueSlider(
                                label = if (tr) "Açık" else "On",
                                valueText = "${config.hwOnMs} ms",
                                value = config.hwOnMs.toFloat(),
                                range = 100f..3000f,
                                onChange = { config = config.copy(hwOnMs = (it / 100f).roundToInt() * 100) },
                                onFinished = { commit(config.copy(enabled = true, mode = LedMode.HW_BREATHE)) }
                            )
                            ValueSlider(
                                label = if (tr) "Kapalı" else "Off",
                                valueText = "${config.hwOffMs} ms",
                                value = config.hwOffMs.toFloat(),
                                range = 100f..4000f,
                                onChange = { config = config.copy(hwOffMs = (it / 100f).roundToInt() * 100) },
                                onFinished = { commit(config.copy(enabled = true, mode = LedMode.HW_BREATHE)) }
                            )
                            ValueSlider(
                                label = if (tr) "Yumuşaklık" else "Fade",
                                valueText = "${config.hwRampUpMs} ms",
                                value = config.hwRampUpMs.toFloat(),
                                range = 0f..2200f,
                                onChange = {
                                    val v = (it / 100f).roundToInt() * 100
                                    config = config.copy(hwRampUpMs = v, hwRampDownMs = v)
                                },
                                onFinished = { commit(config.copy(enabled = true, mode = LedMode.HW_BREATHE)) }
                            )
                        }
                    }

                    LedMode.HW_DUAL -> {
                        LedCard(title = if (tr) "Çift Renk Geçişi" else "Dual Morph") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(onClick = {
                                    commit(config.copy(enabled = true, mode = LedMode.HW_DUAL, color = LedRgb(220, 0, 255), dualModeR = 2, dualModeG = 0, dualModeB = 1))
                                }) { Text(if (tr) "Mavi / Mor" else "Blue / Purple") }
                                FilledTonalButton(onClick = {
                                    commit(config.copy(enabled = true, mode = LedMode.HW_DUAL, color = LedRgb(0, 255, 255), dualModeR = 0, dualModeG = 1, dualModeB = 2))
                                }) { Text(if (tr) "Yeşil / Turkuaz" else "Green / Cyan") }
                                FilledTonalButton(onClick = {
                                    commit(config.copy(enabled = true, mode = LedMode.HW_DUAL, color = LedRgb(255, 220, 0), dualModeR = 1, dualModeG = 2, dualModeB = 0))
                                }) { Text(if (tr) "Kırmızı / Sarı" else "Red / Yellow") }
                            }
                            Spacer(Modifier.height(10.dp))
                            ChannelRow("R", config.dualModeR, tr) { commit(config.copy(enabled = true, mode = LedMode.HW_DUAL, dualModeR = it)) }
                            ChannelRow("G", config.dualModeG, tr) { commit(config.copy(enabled = true, mode = LedMode.HW_DUAL, dualModeG = it)) }
                            ChannelRow("B", config.dualModeB, tr) { commit(config.copy(enabled = true, mode = LedMode.HW_DUAL, dualModeB = it)) }
                        }
                    }

                    LedMode.POLICE -> {
                        LedCard(title = if (tr) "Çakar" else "Strobe") {
                            Text(if (tr) "İkinci Renk" else "Second Color", style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.height(8.dp))
                            SwatchGrid(config.secondaryColor) { rgb ->
                                commit(config.copy(enabled = true, mode = LedMode.POLICE, secondaryColor = rgb))
                            }
                            Spacer(Modifier.height(10.dp))
                            ValueSlider(
                                label = if (tr) "Hız" else "Speed",
                                valueText = "${config.animSpeedMs} ms",
                                value = config.animSpeedMs.toFloat(),
                                range = 40f..250f,
                                onChange = { config = config.copy(animSpeedMs = (it / 10f).roundToInt() * 10) },
                                onFinished = { commit(config.copy(enabled = true, mode = LedMode.POLICE)) }
                            )
                        }
                    }

                    LedMode.HEARTBEAT, LedMode.CANDLE, LedMode.PARTY, LedMode.RAINBOW -> {
                        LedCard(title = if (tr) "Hız" else "Speed") {
                            ValueSlider(
                                label = if (tr) "Aralık" else "Interval",
                                valueText = "${config.animSpeedMs} ms",
                                value = config.animSpeedMs.toFloat(),
                                range = 30f..500f,
                                onChange = { config = config.copy(animSpeedMs = (it / 10f).roundToInt() * 10) },
                                onFinished = { commit(config.copy(enabled = true)) }
                            )
                        }
                    }

                    LedMode.CUSTOM -> {
                        LedCard(title = if (tr) "Renk Sırası" else "Color Sequence") {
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
                                            Text("${index + 1}", style = MaterialTheme.typography.labelMedium)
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
                                    commit(config.copy(enabled = true, mode = LedMode.CUSTOM, customSteps = config.customSteps + config.color))
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.Add, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (tr) "Seçili Rengi Ekle" else "Add Current Color")
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(if (tr) "Yumuşak geçiş" else "Smooth blend", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = config.customSmoothBlend,
                                    onCheckedChange = { commit(config.copy(customSmoothBlend = it)) }
                                )
                            }
                            ValueSlider(
                                label = if (tr) "Hız" else "Speed",
                                valueText = "${config.animSpeedMs} ms",
                                value = config.animSpeedMs.toFloat(),
                                range = 40f..1000f,
                                onChange = { config = config.copy(animSpeedMs = (it / 20f).roundToInt() * 20) },
                                onFinished = { commit(config.copy(enabled = true)) }
                            )
                        }
                    }

                    LedMode.SOLID -> Unit
                }

                // Color & Brightness
                LedCard(title = if (tr) "Renk & Parlaklık" else "Color & Brightness") {
                    SwatchGrid(config.color) { rgb ->
                        commit(config.copy(enabled = true, color = rgb))
                    }
                    Spacer(Modifier.height(12.dp))
                    RgbSlider("R", config.color.r, Color(0xFFEF4444), {
                        config = config.copy(color = config.color.copy(r = it))
                    }) { commit(config.copy(enabled = true)) }
                    RgbSlider("G", config.color.g, Color(0xFF22C55E), {
                        config = config.copy(color = config.color.copy(g = it))
                    }) { commit(config.copy(enabled = true)) }
                    RgbSlider("B", config.color.b, Color(0xFF3B82F6), {
                        config = config.copy(color = config.color.copy(b = it))
                    }) { commit(config.copy(enabled = true)) }

                    ValueSlider(
                        label = if (tr) "Parlaklık" else "Brightness",
                        valueText = "${config.brightnessPercent}%",
                        value = config.brightnessPercent.toFloat(),
                        range = 5f..100f,
                        onChange = { config = config.copy(brightnessPercent = it.roundToInt()) },
                        onFinished = { commit(config.copy(enabled = true)) }
                    )
                }
            }

            1 -> {
                LedCard(title = if (tr) "Otomasyon" else "Automation") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (tr) "Kuralları etkinleştir" else "Enable rules",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Switch(
                            checked = config.automationEnabled,
                            onCheckedChange = { on -> commit(config.copy(automationEnabled = on)) }
                        )
                    }

                    Spacer(Modifier.height(10.dp))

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
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(rule.color.r, rule.color.g, rule.color.b))
                                        .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(rule.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "${triggerText(rule.trigger, rule.threshold, rule.appFilter, tr)} · ${actionText(rule.action, tr)}",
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
                                    commit(config.copy(rules = config.rules.filterNot { it.id == rule.id }))
                                }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { showAddRuleDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (tr) "Yeni Kural Ekle" else "Add Rule")
                    }
                }
            }

            else -> {
                LedCard(title = if (tr) "Genel" else "General") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (tr) "Sistemin müdahalesini engelle" else "Lock LED from Android",
                            style = MaterialTheme.typography.bodyLarge
                        )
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
                        Text(
                            if (tr) "Açılışta uygula" else "Apply on boot",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Switch(
                            checked = config.applyLedOnBoot,
                            onCheckedChange = { commit(config.copy(applyLedOnBoot = it), applyNow = false) }
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    ValueSlider(
                        label = if (tr) "Bildirim yumuşatma" else "Notification fade",
                        valueText = if (config.notificationFadeMs == 0) (if (tr) "Kapalı" else "Off") else "${config.notificationFadeMs} ms",
                        value = config.notificationFadeMs.toFloat(),
                        range = 0f..2200f,
                        onChange = { config = config.copy(notificationFadeMs = (it / 100f).roundToInt() * 100) },
                        onFinished = {
                            commit(config, applyNow = false)
                            scope.launch { LedBridge.setNotificationFadeSync(config.notificationFadeMs) }
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddLedRuleDialog(
    tr: Boolean,
    initialColor: LedRgb,
    onDismiss: () -> Unit,
    onAdd: (LedAutomationRule) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var trigger by remember { mutableStateOf(LedTrigger.NOTIFICATION) }
    var threshold by remember { mutableIntStateOf(5) }
    var appFilter by remember { mutableStateOf("") }
    var action by remember { mutableStateOf(LedRuleAction.FLASH) }
    var color by remember { mutableStateOf(initialColor) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (tr) "Yeni Kural" else "New Rule", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (tr) "Ad (isteğe bağlı)" else "Name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(if (tr) "Tetikleyici" else "Trigger", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val triggers = listOf(
                        LedTrigger.NOTIFICATION to (if (tr) "Bildirim" else "Notification"),
                        LedTrigger.BATTERY_BELOW to (if (tr) "Pil <=" else "Bat <="),
                        LedTrigger.BATTERY_ABOVE to (if (tr) "Pil >=" else "Bat >="),
                        LedTrigger.CHARGING to (if (tr) "Şarjda" else "Charging"),
                        LedTrigger.DISCHARGING to (if (tr) "Şarjda değil" else "Unplugged"),
                        LedTrigger.TEMP_ABOVE to (if (tr) "Sıcaklık >=" else "Temp >="),
                        LedTrigger.SCREEN_OFF to (if (tr) "Ekran kapalı" else "Screen off"),
                        LedTrigger.SCREEN_ON to (if (tr) "Ekran açık" else "Screen on")
                    )
                    triggers.forEach { (t, lbl) ->
                        FilterChip(
                            selected = trigger == t,
                            onClick = {
                                trigger = t
                                if (t == LedTrigger.NOTIFICATION) action = LedRuleAction.FLASH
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

                if (trigger == LedTrigger.NOTIFICATION) {
                    Text(if (tr) "Uygulama" else "App", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        appPresets.forEach { (label, pkg) ->
                            val chipText = if (!tr && pkg.isEmpty()) "All" else label
                            FilterChip(
                                selected = appFilter == pkg,
                                onClick = { appFilter = pkg },
                                label = { Text(chipText) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = appFilter,
                        onValueChange = { appFilter = it },
                        label = { Text(if (tr) "Veya paket adı (boş = tümü)" else "Or package name (blank = all)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (trigger.hasThreshold) {
                    val unit = if (trigger == LedTrigger.TEMP_ABOVE) "°C" else "%"
                    val range = if (trigger == LedTrigger.TEMP_ABOVE) 30f..65f else 1f..100f
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (tr) "Eşik" else "Threshold")
                        Text("$threshold$unit", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = threshold.toFloat().coerceIn(range.start, range.endInclusive),
                        onValueChange = { threshold = it.roundToInt() },
                        valueRange = range
                    )
                }

                Text(if (tr) "Eylem" else "Action", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LedRuleAction.entries.forEach { a ->
                        FilterChip(
                            selected = action == a,
                            onClick = { action = a },
                            label = { Text(actionText(a, tr)) }
                        )
                    }
                }

                if (action != LedRuleAction.OFF && action != LedRuleAction.PARTY && action != LedRuleAction.RAINBOW) {
                    Text(if (tr) "Renk" else "Color", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    SwatchGrid(color, sizeDp = 28) { color = it }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (tr) "İptal" else "Cancel") }
        },
        confirmButton = {
            Button(onClick = {
                val finalName = name.trim().ifBlank {
                    "${triggerText(trigger, threshold, appFilter, tr)} -> ${actionText(action, tr)}"
                }
                onAdd(
                    LedAutomationRule(
                        id = "rule_${System.currentTimeMillis()}",
                        name = finalName,
                        enabled = true,
                        trigger = trigger,
                        threshold = threshold,
                        appFilter = if (trigger == LedTrigger.NOTIFICATION) appFilter.trim() else "",
                        action = action,
                        color = color,
                        speedMs = if (action == LedRuleAction.FLASH) 80 else 140
                    )
                )
            }) {
                Text(if (tr) "Kaydet" else "Save")
            }
        }
    )
}

private fun modeLabel(mode: LedMode, tr: Boolean): String = when (mode) {
    LedMode.SOLID -> if (tr) "Sabit" else "Solid"
    LedMode.HW_BREATHE -> if (tr) "Nefes" else "Breathe"
    LedMode.HW_DUAL -> if (tr) "Çift Renk" else "Dual Morph"
    LedMode.AUDIO -> if (tr) "Ritim (Ses)" else "Audio Rhythm"
    LedMode.HEARTBEAT -> if (tr) "Nabız" else "Heartbeat"
    LedMode.CANDLE -> if (tr) "Mum / Ateş" else "Candle"
    LedMode.POLICE -> if (tr) "Çakar" else "Strobe"
    LedMode.PARTY -> if (tr) "Parti" else "Party"
    LedMode.RAINBOW -> if (tr) "Gökkuşağı" else "Rainbow"
    LedMode.CUSTOM -> if (tr) "Özel" else "Custom"
}

private fun actionText(action: LedRuleAction, tr: Boolean): String = when (action) {
    LedRuleAction.FLASH -> if (tr) "Flaş" else "Flash"
    LedRuleAction.SOLID -> if (tr) "Sabit" else "Solid"
    LedRuleAction.HW_BREATHE -> if (tr) "Nefes" else "Breathe"
    LedRuleAction.STROBE -> if (tr) "Çakar" else "Strobe"
    LedRuleAction.PARTY -> if (tr) "Parti" else "Party"
    LedRuleAction.RAINBOW -> if (tr) "Gökkuşağı" else "Rainbow"
    LedRuleAction.OFF -> if (tr) "Kapat" else "Off"
}

private fun triggerText(trigger: LedTrigger, threshold: Int, appFilter: String, tr: Boolean): String = when (trigger) {
    LedTrigger.NOTIFICATION -> {
        val who = appFilter.ifBlank { if (tr) "Tümü" else "All" }
        if (tr) "Bildirim ($who)" else "Notification ($who)"
    }
    LedTrigger.BATTERY_BELOW -> if (tr) "Pil <= %$threshold" else "Bat <= $threshold%"
    LedTrigger.BATTERY_ABOVE -> if (tr) "Pil >= %$threshold" else "Bat >= $threshold%"
    LedTrigger.CHARGING -> if (tr) "Şarjda" else "Charging"
    LedTrigger.DISCHARGING -> if (tr) "Şarjda değil" else "Unplugged"
    LedTrigger.TEMP_ABOVE -> "${threshold}°C+"
    LedTrigger.SCREEN_OFF -> if (tr) "Ekran kapalı" else "Screen off"
    LedTrigger.SCREEN_ON -> if (tr) "Ekran açık" else "Screen on"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwatchGrid(selected: LedRgb, sizeDp: Int = 32, onPick: (LedRgb) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        colorSwatches.forEach { rgb ->
            val isSel = selected == rgb
            Box(
                modifier = Modifier
                    .size(sizeDp.dp)
                    .clip(CircleShape)
                    .background(Color(rgb.r, rgb.g, rgb.b))
                    .border(
                        width = if (isSel) 3.dp else 1.dp,
                        color = if (isSel) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.35f),
                        shape = CircleShape
                    )
                    .clickable { onPick(rgb) }
            )
        }
    }
}

@Composable
private fun LedCard(title: String, content: @Composable () -> Unit) {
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

@Composable
private fun RgbSlider(
    label: String,
    value: Int,
    accent: Color,
    onChange: (Int) -> Unit,
    onFinished: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
        Text("$value", style = MaterialTheme.typography.bodyMedium, color = accent, fontWeight = FontWeight.Bold)
    }
    Slider(
        value = value.toFloat(),
        onValueChange = { onChange(it.roundToInt()) },
        onValueChangeFinished = onFinished,
        valueRange = 0f..255f,
        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
    )
}

@Composable
private fun ValueSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(valueText, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
    }
    Slider(
        value = value,
        onValueChange = onChange,
        onValueChangeFinished = onFinished,
        valueRange = range
    )
}

@Composable
private fun ChannelRow(label: String, selectedMode: Int, tr: Boolean, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val labels = if (tr) listOf(0 to "Kapalı", 1 to "Sabit", 2 to "Nefes")
            else listOf(0 to "Off", 1 to "Solid", 2 to "Breathe")
            labels.forEach { (m, txt) ->
                FilterChip(
                    selected = selectedMode == m,
                    onClick = { onSelect(m) },
                    label = { Text(txt) }
                )
            }
        }
    }
}
