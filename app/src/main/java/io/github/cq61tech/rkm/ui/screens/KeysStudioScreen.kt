package io.github.cq61tech.rkm.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.cq61tech.rkm.data.AppSettings
import io.github.cq61tech.rkm.data.DIRECT_BIXBY_KEYS
import io.github.cq61tech.rkm.data.KeyActionConfig
import io.github.cq61tech.rkm.data.KeyActionType
import io.github.cq61tech.rkm.data.KeysStudioConfig
import io.github.cq61tech.rkm.root.KeyRemapService
import io.github.cq61tech.rkm.root.KeysBridge
import io.github.cq61tech.rkm.root.LiveKeysState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private data class LaunchableApp(val label: String, val pkg: String)

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.keysStudioItems(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onShowMessage: (String) -> Unit
) {
    item {
        KeysStudioContent(
            settings = settings,
            onUpdateSettings = onUpdateSettings,
            onShowMessage = onShowMessage
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeysStudioContent(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isTr = remember(settings.language) {
        settings.language == "tr" || (settings.language == "system" && Locale.getDefault().language == "tr")
    }

    var cfg by remember(settings.keysConfigJson) {
        mutableStateOf(KeysStudioConfig.fromJson(settings.keysConfigJson))
    }
    var live by remember { mutableStateOf(LiveKeysState()) }
    var editingSlot by remember { mutableStateOf<String?>(null) }
    var pickingAppForSlot by remember { mutableStateOf<String?>(null) }
    var editingCmdForSlot by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        live = KeysBridge.readLiveState()
    }

    fun commit(next: KeysStudioConfig, toast: String? = null) {
        cfg = next
        onUpdateSettings(settings.copy(keysConfigJson = next.toJson()))
        scope.launch {
            KeysBridge.applyConfig(next)
            KeyRemapService.sync(context, next)
            if (toast != null) onShowMessage(toast)
        }
    }

    fun getSlotAction(slot: String): KeyActionConfig = when (slot) {
        "bixby_single" -> cfg.bixbySingleAction
        "bixby_double" -> cfg.bixbyDoubleAction
        "bixby_long" -> cfg.bixbyLongAction
        "bixby_off" -> cfg.bixbyScreenOffAction
        "home_single" -> cfg.homeSingleAction
        "home_double" -> cfg.homeDoubleAction
        "home_long" -> cfg.homeLongAction
        else -> KeyActionConfig()
    }

    fun setSlotAction(slot: String, act: KeyActionConfig) {
        val next = when (slot) {
            "bixby_single" -> cfg.copy(bixbySingleAction = act)
            "bixby_double" -> cfg.copy(bixbyDoubleAction = act)
            "bixby_long" -> cfg.copy(bixbyLongAction = act)
            "bixby_off" -> cfg.copy(bixbyScreenOffAction = act)
            "home_single" -> cfg.copy(homeSingleAction = act)
            "home_double" -> cfg.copy(homeDoubleAction = act)
            "home_long" -> cfg.copy(homeLongAction = act)
            else -> cfg
        }
        commit(next)
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (!live.supported) {
            KeysTweakCard(title = if (isTr) "Kernel v1.2.4+ Gerekli" else "Kernel v1.2.4+ Required") {
                Text(
                    text = if (isTr) {
                        "/sys/kernel/rakuen_keys bulunamadi. Ekran alti tik-tik haptic motoru ve Bixby kernel yakalamasi icin Rakuen9810Kernel v1.2.4 veya uzerini kur."
                    } else {
                        "/sys/kernel/rakuen_keys was not found. Flash Rakuen9810Kernel v1.2.4+ to enable Force Home haptic engine and kernel Bixby interception."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        // === EKRAN ALTI BASINCLI HOME (ONE UI TIK-TIK) ===
        KeysTweakCard(title = if (isTr) "Ekran Alti Basinc Home (Tik-Tik)" else "Under-Display Pressure Home") {
            Text(
                text = if (isTr) "Calisma Modu" else "Operating Mode",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
            val homeModes = if (isTr) {
                listOf("Stok AOSP", "One UI Home + Tik-Tik", "Sadece Tik-Tik", "RKM Tam Remap")
            } else {
                listOf("Stock AOSP", "One UI Home + Click", "Haptic Only", "RKM Full Remap")
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                homeModes.forEachIndexed { idx, label ->
                    FilterChip(
                        selected = cfg.homeMode == idx,
                        onClick = { commit(cfg.copy(homeMode = idx), label) },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = if (isTr) "Hazir Haptic Profilleri" else "Haptic Presets",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = {
                        commit(
                            cfg.copy(
                                homeMode = if (cfg.homeMode == 0) 1 else cfg.homeMode,
                                homePressEnabled = true, homeReleaseEnabled = true,
                                homePressIntensity = 9000, homeReleaseIntensity = 7500,
                                homePressDuration = 14, homeReleaseDuration = 10,
                                homePressFreq = 1850, homeReleaseFreq = 2200,
                                homeOverdrive = true
                            ),
                            "One UI Classic"
                        )
                        scope.launch { KeysBridge.testHomeHaptic(3) }
                    },
                    label = { Text(if (isTr) "One UI Klasik" else "One UI Classic") }
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        commit(
                            cfg.copy(
                                homeMode = if (cfg.homeMode == 0) 1 else cfg.homeMode,
                                homePressEnabled = true, homeReleaseEnabled = true,
                                homePressIntensity = 10000, homeReleaseIntensity = 8800,
                                homePressDuration = 18, homeReleaseDuration = 12,
                                homePressFreq = 1600, homeReleaseFreq = 1950,
                                homeOverdrive = true
                            ),
                            if (isTr) "Mekanik Sert" else "Heavy Click"
                        )
                        scope.launch { KeysBridge.testHomeHaptic(3) }
                    },
                    label = { Text(if (isTr) "Mekanik Sert" else "Heavy Click") }
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        commit(
                            cfg.copy(
                                homeMode = if (cfg.homeMode == 0) 1 else cfg.homeMode,
                                homePressEnabled = true, homeReleaseEnabled = true,
                                homePressIntensity = 8200, homeReleaseIntensity = 6500,
                                homePressDuration = 9, homeReleaseDuration = 7,
                                homePressFreq = 2300, homeReleaseFreq = 2650,
                                homeOverdrive = true
                            ),
                            "Taptic Crisp"
                        )
                        scope.launch { KeysBridge.testHomeHaptic(3) }
                    },
                    label = { Text("Taptic Crisp") }
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        commit(
                            cfg.copy(
                                homeMode = if (cfg.homeMode == 0) 1 else cfg.homeMode,
                                homePressEnabled = true, homeReleaseEnabled = true,
                                homePressIntensity = 5500, homeReleaseIntensity = 4200,
                                homePressDuration = 10, homeReleaseDuration = 8,
                                homePressFreq = 1950, homeReleaseFreq = 2150,
                                homeOverdrive = false
                            ),
                            if (isTr) "Yumusak" else "Soft"
                        )
                        scope.launch { KeysBridge.testHomeHaptic(3) }
                    },
                    label = { Text(if (isTr) "Yumusak" else "Soft") }
                )
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = { scope.launch { KeysBridge.testHomeHaptic(1) } }
                ) { Text(if (isTr) "Basma" else "Press") }
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = { scope.launch { KeysBridge.testHomeHaptic(2) } }
                ) { Text(if (isTr) "Birakma" else "Release") }
                FilledTonalButton(
                    modifier = Modifier.weight(1.2f),
                    onClick = { scope.launch { KeysBridge.testHomeHaptic(3) } }
                ) { Text(if (isTr) "Tik-Tik Test" else "Test Click") }
            }

            Spacer(Modifier.height(14.dp))
            KeysSliderHeader(
                if (isTr) "Basinc Hassasiyeti (1=Hassas, 5=Sert)" else "Pressure Sensitivity (1=Light, 5=Firm)",
                "${cfg.pressureLevel} / 5"
            )
            Slider(
                value = cfg.pressureLevel.toFloat(),
                onValueChange = { cfg = cfg.copy(pressureLevel = it.roundToInt()) },
                valueRange = 1f..5f,
                steps = 3,
                onValueChangeFinished = { commit(cfg, "Pressure: ${cfg.pressureLevel}/5") }
            )

            ToggleRow(
                title = if (isTr) "Ekran Kapaliyken (AOD) Uyan" else "Wake Screen When Off (AOD)",
                checked = cfg.homeAodWake,
                onCheckedChange = { commit(cfg.copy(homeAodWake = it)) }
            )
            ToggleRow(
                title = if (isTr) "Overdrive Vurusu (Daha Keskin Tik)" else "Overdrive Boost (Snappier Click)",
                checked = cfg.homeOverdrive,
                onCheckedChange = { commit(cfg.copy(homeOverdrive = it)) }
            )

            HorizontalDivider(Modifier.padding(vertical = 10.dp))

            // Basma (Press) Haptic
            ToggleRow(
                title = if (isTr) "Basma Titresimi (1. Tik)" else "Press Haptic (1st Click)",
                checked = cfg.homePressEnabled,
                onCheckedChange = { commit(cfg.copy(homePressEnabled = it)) }
            )
            if (cfg.homePressEnabled) {
                KeysSliderHeader(if (isTr) "Basma Siddeti" else "Press Intensity", "${cfg.homePressIntensity / 100}%")
                Slider(
                    value = cfg.homePressIntensity.toFloat(),
                    onValueChange = { cfg = cfg.copy(homePressIntensity = (it / 200f).roundToInt() * 200) },
                    valueRange = 1000f..10000f,
                    onValueChangeFinished = { commit(cfg) }
                )
                KeysSliderHeader(if (isTr) "Basma Suresi" else "Press Duration", "${cfg.homePressDuration} ms")
                Slider(
                    value = cfg.homePressDuration.toFloat(),
                    onValueChange = { cfg = cfg.copy(homePressDuration = it.roundToInt()) },
                    valueRange = 4f..45f,
                    onValueChangeFinished = { commit(cfg) }
                )
                KeysSliderHeader(
                    if (isTr) "Basma Tonu (Frekans)" else "Press Pitch (Frequency)",
                    "${cfg.homePressFreq / 10.0} Hz"
                )
                Slider(
                    value = cfg.homePressFreq.coerceIn(1200, 3500).toFloat(),
                    onValueChange = { cfg = cfg.copy(homePressFreq = (it / 50f).roundToInt() * 50) },
                    valueRange = 1200f..3500f,
                    onValueChangeFinished = { commit(cfg) }
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 10.dp))

            // Birakma (Release) Haptic
            ToggleRow(
                title = if (isTr) "Birakma Titresimi (2. Tik)" else "Release Haptic (2nd Click)",
                checked = cfg.homeReleaseEnabled,
                onCheckedChange = { commit(cfg.copy(homeReleaseEnabled = it)) }
            )
            if (cfg.homeReleaseEnabled) {
                KeysSliderHeader(if (isTr) "Birakma Siddeti" else "Release Intensity", "${cfg.homeReleaseIntensity / 100}%")
                Slider(
                    value = cfg.homeReleaseIntensity.toFloat(),
                    onValueChange = { cfg = cfg.copy(homeReleaseIntensity = (it / 200f).roundToInt() * 200) },
                    valueRange = 1000f..10000f,
                    onValueChangeFinished = { commit(cfg) }
                )
                KeysSliderHeader(if (isTr) "Birakma Suresi" else "Release Duration", "${cfg.homeReleaseDuration} ms")
                Slider(
                    value = cfg.homeReleaseDuration.toFloat(),
                    onValueChange = { cfg = cfg.copy(homeReleaseDuration = it.roundToInt()) },
                    valueRange = 4f..45f,
                    onValueChangeFinished = { commit(cfg) }
                )
                KeysSliderHeader(
                    if (isTr) "Birakma Tonu (Frekans)" else "Release Pitch (Frequency)",
                    "${cfg.homeReleaseFreq / 10.0} Hz"
                )
                Slider(
                    value = cfg.homeReleaseFreq.coerceIn(1200, 3500).toFloat(),
                    onValueChange = { cfg = cfg.copy(homeReleaseFreq = (it / 50f).roundToInt() * 50) },
                    valueRange = 1200f..3500f,
                    onValueChangeFinished = { commit(cfg) }
                )
            }

            if (cfg.homeMode == 3) {
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                Text(
                    text = if (isTr) "Ekran Alti Home Eylemleri" else "Force Home Actions",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                ActionSlotRow(
                    label = if (isTr) "Tek Basma" else "Single Press",
                    value = cfg.homeSingleAction.summary(isTr),
                    onClick = { editingSlot = "home_single" }
                )
                ActionSlotRow(
                    label = if (isTr) "Cift Basma" else "Double Press",
                    value = cfg.homeDoubleAction.summary(isTr),
                    onClick = { editingSlot = "home_double" }
                )
                ActionSlotRow(
                    label = if (isTr) "Uzun Basma" else "Long Press",
                    value = cfg.homeLongAction.summary(isTr),
                    onClick = { editingSlot = "home_long" }
                )
            }
        }

        // === BIXBY TUSU REMAP ===
        KeysTweakCard(title = if (isTr) "Bixby Tusu Remap" else "Bixby Key Remapper") {
            val bixbyModes = if (isTr) {
                listOf("Stok", "Dogrudan Kernel Tusu (0ms)", "RKM Tam Ozgurluk")
            } else {
                listOf("Stock", "Direct Kernel Key (0ms)", "RKM Full Freedom")
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                bixbyModes.forEachIndexed { idx, label ->
                    FilterChip(
                        selected = cfg.bixbyMode == idx,
                        onClick = { commit(cfg.copy(bixbyMode = idx), label) },
                        label = { Text(label) }
                    )
                }
            }

            if (cfg.bixbyMode == 1) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (isTr) "Arka plan servisi gerekmeden 0 ms gecikmeyle donanim tusuna cevir:" else "Instant hardware keycode remap with zero background service:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DIRECT_BIXBY_KEYS.forEach { opt ->
                        FilterChip(
                            selected = cfg.bixbyKeycode == opt.code,
                            onClick = { commit(cfg.copy(bixbyKeycode = opt.code), if (isTr) opt.labelTr else opt.labelEn) },
                            label = { Text(if (isTr) opt.labelTr else opt.labelEn) }
                        )
                    }
                }
            }

            if (cfg.bixbyMode == 2) {
                Spacer(Modifier.height(10.dp))
                ActionSlotRow(
                    label = if (isTr) "Tek Basma" else "Single Press",
                    value = cfg.bixbySingleAction.summary(isTr),
                    onClick = { editingSlot = "bixby_single" }
                )
                ActionSlotRow(
                    label = if (isTr) "Cift Basma" else "Double Press",
                    value = cfg.bixbyDoubleAction.summary(isTr),
                    onClick = { editingSlot = "bixby_double" }
                )
                ActionSlotRow(
                    label = if (isTr) "Uzun Basma" else "Long Press",
                    value = cfg.bixbyLongAction.summary(isTr),
                    onClick = { editingSlot = "bixby_long" }
                )
                ActionSlotRow(
                    label = if (isTr) "Ekran Kapaliyken" else "Screen Off Press",
                    value = cfg.bixbyScreenOffAction.summary(isTr),
                    onClick = { editingSlot = "bixby_off" }
                )

                Spacer(Modifier.height(8.dp))
                ToggleRow(
                    title = if (isTr) "Ekran Kapaliyken Bixby Calissin" else "Allow Bixby While Screen Off",
                    checked = cfg.bixbyScreenOff,
                    onCheckedChange = { commit(cfg.copy(bixbyScreenOff = it)) }
                )

                KeysSliderHeader(if (isTr) "Cift Basma Penceresi" else "Double-Tap Window", "${cfg.doubleTapMs} ms")
                Slider(
                    value = cfg.doubleTapMs.toFloat(),
                    onValueChange = { cfg = cfg.copy(doubleTapMs = (it / 20f).roundToInt() * 20) },
                    valueRange = 160f..500f,
                    onValueChangeFinished = { commit(cfg) }
                )
                KeysSliderHeader(if (isTr) "Uzun Basma Suresi" else "Long-Press Delay", "${cfg.longPressMs} ms")
                Slider(
                    value = cfg.longPressMs.toFloat(),
                    onValueChange = { cfg = cfg.copy(longPressMs = (it / 25f).roundToInt() * 25) },
                    valueRange = 250f..950f,
                    onValueChangeFinished = { commit(cfg) }
                )
            }

            if (cfg.bixbyMode != 0) {
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                ToggleRow(
                    title = if (isTr) "Bixby Haptic Geri Bildirimi" else "Bixby Haptic Feedback",
                    checked = cfg.bixbyHaptic,
                    onCheckedChange = { commit(cfg.copy(bixbyHaptic = it)) }
                )
                if (cfg.bixbyHaptic) {
                    KeysSliderHeader(if (isTr) "Bixby Titresim Siddeti" else "Bixby Haptic Intensity", "${cfg.bixbyHapticIntensity / 100}%")
                    Slider(
                        value = cfg.bixbyHapticIntensity.toFloat(),
                        onValueChange = { cfg = cfg.copy(bixbyHapticIntensity = (it / 200f).roundToInt() * 200) },
                        valueRange = 1000f..10000f,
                        onValueChangeFinished = { commit(cfg) }
                    )
                    KeysSliderHeader(if (isTr) "Bixby Titresim Suresi" else "Bixby Haptic Duration", "${cfg.bixbyHapticDuration} ms")
                    Slider(
                        value = cfg.bixbyHapticDuration.toFloat(),
                        onValueChange = { cfg = cfg.copy(bixbyHapticDuration = it.roundToInt()) },
                        valueRange = 4f..40f,
                        onValueChangeFinished = { commit(cfg) }
                    )
                }
            }
        }

        // === BOOT PERSISTENCE ===
        KeysTweakCard(title = if (isTr) "Acilista Uygula" else "Apply on Boot") {
            ToggleRow(
                title = if (isTr) "Tus & Haptic Ayarlarini Acilista Geri Yukle" else "Restore Keys & Haptics on Boot",
                checked = cfg.applyKeysOnBoot,
                onCheckedChange = { commit(cfg.copy(applyKeysOnBoot = it)) }
            )
        }
    }

    // Action Picker Dialog
    editingSlot?.let { slot ->
        val current = getSlotAction(slot)
        AlertDialog(
            onDismissRequest = { editingSlot = null },
            title = { Text(if (isTr) "Eylem Sec" else "Select Action") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                    items(KeyActionType.entries) { type ->
                        val selected = current.type == type
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editingSlot = null
                                    when (type) {
                                        KeyActionType.LAUNCH_APP -> pickingAppForSlot = slot
                                        KeyActionType.SHELL_COMMAND -> editingCmdForSlot = slot
                                        else -> setSlotAction(slot, KeyActionConfig(type = type))
                                    }
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isTr) type.labelTr else type.labelEn,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { editingSlot = null }) {
                    Text(if (isTr) "Kapat" else "Close")
                }
            }
        )
    }

    // App Picker Dialog
    pickingAppForSlot?.let { slot ->
        var query by remember { mutableStateOf("") }
        var apps by remember { mutableStateOf<List<LaunchableApp>>(emptyList()) }
        LaunchedEffect(slot) {
            apps = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                pm.queryIntentActivities(intent, 0)
                    .map { ri ->
                        LaunchableApp(
                            label = ri.loadLabel(pm).toString(),
                            pkg = ri.activityInfo.packageName
                        )
                    }
                    .distinctBy { it.pkg }
                    .sortedBy { it.label.lowercase() }
            }
        }
        val filtered = remember(apps, query) {
            if (query.isBlank()) apps
            else apps.filter {
                it.label.contains(query, ignoreCase = true) || it.pkg.contains(query, ignoreCase = true)
            }
        }
        AlertDialog(
            onDismissRequest = { pickingAppForSlot = null },
            title = { Text(if (isTr) "Uygulama Sec" else "Pick Application") },
            text = {
                Column {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        placeholder = { Text(if (isTr) "Uygulama ara..." else "Search app...") }
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        items(filtered, key = { it.pkg }) { app ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        setSlotAction(
                                            slot,
                                            KeyActionConfig(
                                                type = KeyActionType.LAUNCH_APP,
                                                packageName = app.pkg,
                                                appLabel = app.label
                                            )
                                        )
                                        pickingAppForSlot = null
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp)
                            ) {
                                Text(app.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(app.pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickingAppForSlot = null }) {
                    Text(if (isTr) "Iptal" else "Cancel")
                }
            }
        )
    }

    // Custom Root Command Dialog
    editingCmdForSlot?.let { slot ->
        var cmdText by remember(slot) { mutableStateOf(getSlotAction(slot).shellCommand) }
        AlertDialog(
            onDismissRequest = { editingCmdForSlot = null },
            title = { Text(if (isTr) "Ozel Root Shell Komutu" else "Custom Root Shell Command") },
            text = {
                OutlinedTextField(
                    value = cmdText,
                    onValueChange = { cmdText = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("input keyevent 85") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    setSlotAction(
                        slot,
                        KeyActionConfig(type = KeyActionType.SHELL_COMMAND, shellCommand = cmdText.trim())
                    )
                    editingCmdForSlot = null
                }) { Text(if (isTr) "Kaydet" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingCmdForSlot = null }) {
                    Text(if (isTr) "Iptal" else "Cancel")
                }
            }
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ActionSlotRow(
    label: String,
    value: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun KeysTweakCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun KeysSliderHeader(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
    }
}
