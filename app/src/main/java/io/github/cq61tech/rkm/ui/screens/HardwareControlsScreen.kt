package io.github.cq61tech.rkm.ui.screens

import io.github.cq61tech.rkm.root.KernelBridge

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.cq61tech.rkm.data.AppSettings
import io.github.cq61tech.rkm.data.HardwareControlsConfig
import io.github.cq61tech.rkm.root.ChargeLimitService
import io.github.cq61tech.rkm.root.HardwareBridge
import io.github.cq61tech.rkm.root.LiveHardwareState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private fun isTrHardware(langPref: String): Boolean = when (langPref) {
    "tr" -> true
    "en", "ru" -> false
    else -> Locale.getDefault().language.lowercase() == "tr"
}

fun LazyListScope.hardwareControlsItems(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onShowMessage: (String) -> Unit
) {
    item(key = "hardware_controls_root") {
        HardwareControlsBody(
            settings = settings,
            onUpdateSettings = onUpdateSettings,
            onShowMessage = onShowMessage
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HardwareControlsBody(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val tr = remember(settings.language) { isTrHardware(settings.language) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var cfg by remember(settings.hardwareConfigJson) {
        mutableStateOf(HardwareControlsConfig.fromJson(settings.hardwareConfigJson))
    }
    var live by remember { mutableStateOf(LiveHardwareState()) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var zramBusy by remember { mutableStateOf(false) }

    fun saveCfg(next: HardwareControlsConfig) {
        cfg = next
        onUpdateSettings(settings.copy(hardwareConfigJson = next.toJson()))
    }

    LaunchedEffect(Unit) {
        val st = HardwareBridge.readLiveState()
        live = st
        val synced = cfg.copy(
            thermalDisable = st.thermalDisabled,
            bigMarginPct = st.bigMarginPct,
            litMarginPct = st.litMarginPct,
            g3dMarginPct = st.g3dMarginPct,
            mifMarginPct = st.mifMarginPct,
            ioWaitBoost = st.ioWaitBoost,
            dynFsync = st.dynFsync,
            zramAlgo = st.zramCurrent,
            usbFastCharge = st.usbFastCharge,
            fastChargeMa = st.fastChargeMa,
            siopLevel = st.siopLevel,
            vibIntensity = st.vibIntensity,
            forceTouchIntensity = st.forceTouchIntensity,
            mdnieR = st.mdnieR,
            mdnieG = st.mdnieG,
            mdnieB = st.mdnieB,
            mdnieBypass = st.mdnieBypass,
            mdnieHdr = st.mdnieHdr,
            mdnieNightOn = st.mdnieNightOn,
            mdnieNightLevel = st.mdnieNightLevel
        )
        cfg = synced
    }

    LaunchedEffect(selectedTab, live.hasThermalDisabler) {
        if (selectedTab == 0 && live.hasThermalDisabler) {
            while (isActive) {
                val rt = HardwareBridge.readRealTemp()
                if (rt.isNotBlank()) {
                    live = live.copy(realTempText = rt)
                }
                delay(2000L)
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val isOneUi = remember { KernelBridge.isOneUi() }
        val tabs = if (tr) {
            listOf("Termal & Voltaj", "Şarj", if (isOneUi) "Ekran" else "Titreşim & Ekran")
        } else {
            listOf("Thermal & Volt", "Charge", if (isOneUi) "Display" else "Haptic & Display")
        }
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { idx, title ->
                SegmentedButton(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size)
                ) {
                    Text(title, maxLines = 1)
                }
            }
        }

        when (selectedTab) {
            0 -> {
                // Thermal Limit Disabler
                HwCard(title = if (tr) "Termal Limit" else "Thermal Limit") {
                    HwSwitchRow(
                        label = if (tr) "Thermal Limit Disabler" else "Thermal Limit Disabler",
                        subtitle = if (live.hasThermalDisabler) {
                            if (tr) "Frekans kısmayı kaldırır; ağır yükte cihaz hızla ısınır."
                            else "Removes thermal throttling; device heats up fast under load."
                        } else {
                            if (tr) "Rakuen9810Kernel v1.2.3+ gerektirir" else "Requires Rakuen9810Kernel v1.2.3+"
                        },
                        checked = cfg.thermalDisable,
                        enabled = live.hasThermalDisabler
                    ) { on ->
                        saveCfg(cfg.copy(thermalDisable = on))
                        scope.launch(Dispatchers.IO) { HardwareBridge.setThermalDisableSync(on) }
                        onShowMessage(if (on) "Thermal Limit: OFF" else "Thermal Limit: ON")
                    }

                    if (live.realTempText.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = (if (tr) "Gerçek sıcaklık: " else "Real temp: ") + live.realTempText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // CPU & GPU Voltage Margin
                HwCard(title = if (tr) "Voltaj Kontrolü (Undervolt / Overvolt)" else "Voltage Margin (Undervolt / Overvolt)") {
                    if (!live.hasVoltageControl) {
                        Text(
                            if (tr) "percent_margin düğümü bulunamadı" else "percent_margin sysfs not found",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        HwIntSlider(
                            label = "CPU BIG",
                            valueText = formatPct(cfg.bigMarginPct),
                            value = cfg.bigMarginPct,
                            range = -15..5,
                            onChange = { cfg = cfg.copy(bigMarginPct = it) },
                            onFinished = {
                                saveCfg(cfg)
                                scope.launch(Dispatchers.IO) {
                                    HardwareBridge.setVoltageMarginSync("big_margin_percent", cfg.bigMarginPct)
                                }
                            }
                        )
                        HwIntSlider(
                            label = "CPU LITTLE",
                            valueText = formatPct(cfg.litMarginPct),
                            value = cfg.litMarginPct,
                            range = -15..5,
                            onChange = { cfg = cfg.copy(litMarginPct = it) },
                            onFinished = {
                                saveCfg(cfg)
                                scope.launch(Dispatchers.IO) {
                                    HardwareBridge.setVoltageMarginSync("lit_margin_percent", cfg.litMarginPct)
                                }
                            }
                        )
                        HwIntSlider(
                            label = "GPU (G3D)",
                            valueText = formatPct(cfg.g3dMarginPct),
                            value = cfg.g3dMarginPct,
                            range = -15..5,
                            onChange = { cfg = cfg.copy(g3dMarginPct = it) },
                            onFinished = {
                                saveCfg(cfg)
                                scope.launch(Dispatchers.IO) {
                                    HardwareBridge.setVoltageMarginSync("g3d_margin_percent", cfg.g3dMarginPct)
                                }
                            }
                        )
                        HwIntSlider(
                            label = "MIF (RAM Bus)",
                            valueText = formatPct(cfg.mifMarginPct),
                            value = cfg.mifMarginPct,
                            range = -15..5,
                            onChange = { cfg = cfg.copy(mifMarginPct = it) },
                            onFinished = {
                                saveCfg(cfg)
                                scope.launch(Dispatchers.IO) {
                                    HardwareBridge.setVoltageMarginSync("mif_margin_percent", cfg.mifMarginPct)
                                }
                            }
                        )

                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                val reset = cfg.copy(
                                    bigMarginPct = 0,
                                    litMarginPct = 0,
                                    g3dMarginPct = 0,
                                    mifMarginPct = 0
                                )
                                saveCfg(reset)
                                scope.launch(Dispatchers.IO) {
                                    HardwareBridge.setVoltageMarginSync("big_margin_percent", 0)
                                    HardwareBridge.setVoltageMarginSync("lit_margin_percent", 0)
                                    HardwareBridge.setVoltageMarginSync("g3d_margin_percent", 0)
                                    HardwareBridge.setVoltageMarginSync("mif_margin_percent", 0)
                                }
                                onShowMessage(if (tr) "Voltajlar sıfırlandı" else "Voltages reset to 0%")
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (tr) "Stok Voltaja Dön (0%)" else "Reset to Stock (0%)")
                        }

                        Spacer(Modifier.height(8.dp))
                        HwSwitchRow(
                            label = if (tr) "Voltajları açılışta uygula" else "Apply voltages on boot",
                            subtitle = if (tr) "Kararlı olduğundan emin olduktan sonra aç" else "Enable only after stability testing",
                            checked = cfg.applyVoltageOnBoot
                        ) { saveCfg(cfg.copy(applyVoltageOnBoot = it)) }
                    }
                }

                // Schedutil, Dynamic Fsync, ZRAM
                HwCard(title = if (tr) "Zamanlayıcı & Bellek" else "Scheduler & Memory") {
                    HwSwitchRow(
                        label = "Schedutil iowait_boost",
                        subtitle = if (tr) "Kapatmak depolama beklerken pil tasarrufu sağlar" else "Disable to avoid unnecessary CPU spikes on I/O wait",
                        checked = cfg.ioWaitBoost
                    ) { on ->
                        saveCfg(cfg.copy(ioWaitBoost = on))
                        scope.launch(Dispatchers.IO) { HardwareBridge.setIoWaitBoostSync(on) }
                    }

                    Spacer(Modifier.height(8.dp))
                    HwSwitchRow(
                        label = "Dynamic Fsync",
                        subtitle = if (live.hasDynFsync) {
                            if (tr) "Ekran açıkken yazma hızını artırır, uykuda diske işler"
                            else "Defers fsync while screen is on, flushes on suspend"
                        } else {
                            if (tr) "Rakuen9810Kernel v1.2.3+ gerektirir" else "Requires Rakuen9810Kernel v1.2.3+"
                        },
                        checked = cfg.dynFsync,
                        enabled = live.hasDynFsync
                    ) { on ->
                        saveCfg(cfg.copy(dynFsync = on))
                        scope.launch(Dispatchers.IO) { HardwareBridge.setDynFsyncSync(on) }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = (if (tr) "ZRAM Sıkıştırma: " else "ZRAM Algorithm: ") + live.zramCurrent,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(8.dp))
                    val zramList = live.zramAvailable.ifEmpty { listOf("zstd", "lz4", "lzo", "deflate") }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        zramList.forEach { algo ->
                            FilterChip(
                                selected = live.zramCurrent == algo,
                                enabled = !zramBusy,
                                onClick = {
                                    zramBusy = true
                                    scope.launch(Dispatchers.IO) {
                                        val ok = HardwareBridge.setZramAlgoSync(algo)
                                        val updated = HardwareBridge.readLiveState()
                                        live = updated
                                        zramBusy = false
                                        if (ok) {
                                            saveCfg(cfg.copy(zramAlgo = updated.zramCurrent))
                                            onShowMessage("ZRAM: ${updated.zramCurrent}")
                                        }
                                    }
                                },
                                label = { Text(algo) }
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    HwSwitchRow(
                        label = if (tr) "Donanım ayarlarını açılışta uygula" else "Apply hardware settings on boot",
                        subtitle = null,
                        checked = cfg.applyHardwareOnBoot
                    ) { saveCfg(cfg.copy(applyHardwareOnBoot = it)) }
                }
            }

            1 -> {
                HwCard(title = if (tr) "Şarj Limiti & Akım" else "Charge Limit & Current") {
                    HwSwitchRow(
                        label = if (tr) "Otomatik Şarj Limiti" else "Auto Charge Limit",
                        subtitle = if (tr) "Seçilen yüzdeye gelince şarjı keser" else "Pauses charging at target battery %",
                        checked = cfg.chargeLimitEnabled
                    ) { on ->
                        val next = cfg.copy(chargeLimitEnabled = on)
                        saveCfg(next)
                        ChargeLimitService.sync(context, next)
                    }

                    if (cfg.chargeLimitEnabled) {
                        Spacer(Modifier.height(6.dp))
                        HwIntSlider(
                            label = if (tr) "Durdurma Yüzdesi" else "Stop at",
                            valueText = "%${cfg.chargeLimitPercent}",
                            value = cfg.chargeLimitPercent,
                            range = 60..95,
                            onChange = { cfg = cfg.copy(chargeLimitPercent = it) },
                            onFinished = {
                                saveCfg(cfg)
                                ChargeLimitService.sync(context, cfg)
                            }
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    HwSwitchRow(
                        label = if (tr) "Şarjı Şimdi Durdur (Bypass)" else "Pause Charging Now (Bypass)",
                        subtitle = if (tr) "Kablo takılıyken pil dolumunu durdurur" else "Stops battery charging while plugged in",
                        checked = live.slateMode
                    ) { on ->
                        live = live.copy(slateMode = on)
                        scope.launch(Dispatchers.IO) { HardwareBridge.setSlateModeSync(on) }
                    }

                    Spacer(Modifier.height(8.dp))
                    HwSwitchRow(
                        label = if (tr) "USB Hızlı Şarj (Force Fast Charge)" else "USB Force Fast Charge",
                        subtitle = if (tr) "PC USB portunda 500 mA sınırını kaldırır" else "Raises PC USB charging limit above 500 mA",
                        checked = cfg.usbFastCharge
                    ) { on ->
                        saveCfg(cfg.copy(usbFastCharge = on))
                        scope.launch(Dispatchers.IO) { HardwareBridge.setUsbFastChargeSync(on) }
                    }

                    Spacer(Modifier.height(10.dp))
                    HwIntSlider(
                        label = if (tr) "Hızlı Şarj Akımı" else "Fast Charge Current",
                        valueText = "${cfg.fastChargeMa} mA",
                        value = cfg.fastChargeMa,
                        range = 1000..2600,
                        step = 100,
                        onChange = { cfg = cfg.copy(fastChargeMa = it) },
                        onFinished = {
                            saveCfg(cfg)
                            scope.launch(Dispatchers.IO) { HardwareBridge.setFastChargeMaSync(cfg.fastChargeMa) }
                        }
                    )

                    HwIntSlider(
                        label = "SIOP Level",
                        valueText = "${cfg.siopLevel}%",
                        value = cfg.siopLevel,
                        range = 10..100,
                        step = 5,
                        onChange = { cfg = cfg.copy(siopLevel = it) },
                        onFinished = {
                            saveCfg(cfg)
                            scope.launch(Dispatchers.IO) { HardwareBridge.setSiopLevelSync(cfg.siopLevel) }
                        }
                    )
                }
            }

            else -> {
                if (!isOneUi) {
                HwCard(title = if (tr) "Titreşim Motoru" else "Haptic Motor") {
                    HwIntSlider(
                        label = if (tr) "Titreşim Şiddeti" else "Vibration Intensity",
                        valueText = "${cfg.vibIntensity / 100}%",
                        value = cfg.vibIntensity,
                        range = 0..10000,
                        step = 200,
                        onChange = { cfg = cfg.copy(vibIntensity = it) },
                        onFinished = {
                            saveCfg(cfg)
                            scope.launch(Dispatchers.IO) {
                                HardwareBridge.setVibIntensitySync(cfg.vibIntensity)
                                HardwareBridge.testVibrationSync()
                            }
                        }
                    )

                    HwIntSlider(
                        label = if (tr) "Ana Tuş (Force Touch)" else "Home Force Touch",
                        valueText = "${cfg.forceTouchIntensity / 100}%",
                        value = cfg.forceTouchIntensity,
                        range = 0..10000,
                        step = 200,
                        onChange = { cfg = cfg.copy(forceTouchIntensity = it) },
                        onFinished = {
                            saveCfg(cfg)
                            scope.launch(Dispatchers.IO) {
                                HardwareBridge.setForceTouchIntensitySync(cfg.forceTouchIntensity)
                            }
                        }
                    )

                    Spacer(Modifier.height(6.dp))
                    FilledTonalButton(
                        onClick = { scope.launch(Dispatchers.IO) { HardwareBridge.testVibrationSync() } },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(if (tr) "Titreşimi Test Et" else "Test Vibration")
                    }
                }
                }

                HwCard(title = if (tr) "Ekran Renkleri (mDNIe)" else "Display Color (mDNIe)") {
                    HwColorSlider("R", cfg.mdnieR, Color(0xFFEF4444), { cfg = cfg.copy(mdnieR = it) }) {
                        saveCfg(cfg)
                        scope.launch(Dispatchers.IO) { HardwareBridge.setMdnieRgbSync(cfg.mdnieR, cfg.mdnieG, cfg.mdnieB) }
                    }
                    HwColorSlider("G", cfg.mdnieG, Color(0xFF22C55E), { cfg = cfg.copy(mdnieG = it) }) {
                        saveCfg(cfg)
                        scope.launch(Dispatchers.IO) { HardwareBridge.setMdnieRgbSync(cfg.mdnieR, cfg.mdnieG, cfg.mdnieB) }
                    }
                    HwColorSlider("B", cfg.mdnieB, Color(0xFF3B82F6), { cfg = cfg.copy(mdnieB = it) }) {
                        saveCfg(cfg)
                        scope.launch(Dispatchers.IO) { HardwareBridge.setMdnieRgbSync(cfg.mdnieR, cfg.mdnieG, cfg.mdnieB) }
                    }

                    OutlinedButton(
                        onClick = {
                            val reset = cfg.copy(mdnieR = 255, mdnieG = 255, mdnieB = 255)
                            saveCfg(reset)
                            scope.launch(Dispatchers.IO) { HardwareBridge.setMdnieRgbSync(255, 255, 255) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(if (tr) "Renkleri Sıfırla (255/255/255)" else "Reset RGB (255/255/255)")
                    }

                    Spacer(Modifier.height(10.dp))
                    HwSwitchRow(
                        label = "mDNIe Bypass",
                        subtitle = null,
                        checked = cfg.mdnieBypass
                    ) { on ->
                        saveCfg(cfg.copy(mdnieBypass = on))
                        scope.launch(Dispatchers.IO) { HardwareBridge.setMdnieBypassSync(on) }
                    }
                    HwSwitchRow(
                        label = "mDNIe HDR",
                        subtitle = null,
                        checked = cfg.mdnieHdr
                    ) { on ->
                        saveCfg(cfg.copy(mdnieHdr = on))
                        scope.launch(Dispatchers.IO) { HardwareBridge.setMdnieHdrSync(on) }
                    }
                    HwSwitchRow(
                        label = if (tr) "Donanımsal Gece Modu" else "Hardware Night Mode",
                        subtitle = null,
                        checked = cfg.mdnieNightOn
                    ) { on ->
                        val lvl = if (on && cfg.mdnieNightLevel == 0) 4 else cfg.mdnieNightLevel
                        saveCfg(cfg.copy(mdnieNightOn = on, mdnieNightLevel = lvl))
                        scope.launch(Dispatchers.IO) { HardwareBridge.setMdnieNightModeSync(on, lvl) }
                    }
                    if (cfg.mdnieNightOn) {
                        HwIntSlider(
                            label = if (tr) "Sıcaklık Yoğunluğu" else "Warmth Level",
                            valueText = "${cfg.mdnieNightLevel}/10",
                            value = cfg.mdnieNightLevel,
                            range = 0..10,
                            onChange = { cfg = cfg.copy(mdnieNightLevel = it) },
                            onFinished = {
                                saveCfg(cfg)
                                scope.launch(Dispatchers.IO) {
                                    HardwareBridge.setMdnieNightModeSync(true, cfg.mdnieNightLevel)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun formatPct(v: Int): String = if (v > 0) "+$v%" else "$v%"

@Composable
private fun HwCard(title: String, content: @Composable () -> Unit) {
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
private fun HwSwitchRow(
    label: String,
    subtitle: String?,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun HwIntSlider(
    label: String,
    valueText: String,
    value: Int,
    range: IntRange,
    step: Int = 1,
    onChange: (Int) -> Unit,
    onFinished: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(valueText, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
    }
    Slider(
        value = value.toFloat().coerceIn(range.first.toFloat(), range.last.toFloat()),
        onValueChange = { raw ->
            val snapped = ((raw / step).roundToInt() * step).coerceIn(range.first, range.last)
            onChange(snapped)
        },
        onValueChangeFinished = onFinished,
        valueRange = range.first.toFloat()..range.last.toFloat()
    )
}

@Composable
private fun HwColorSlider(
    label: String,
    value: Int,
    accent: Color,
    onChange: (Int) -> Unit,
    onFinished: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
        Text("$value", color = accent, fontWeight = FontWeight.Bold)
    }
    Slider(
        value = value.toFloat().coerceIn(128f, 255f),
        onValueChange = { onChange(it.roundToInt()) },
        onValueChangeFinished = onFinished,
        valueRange = 128f..255f,
        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
    )
}
