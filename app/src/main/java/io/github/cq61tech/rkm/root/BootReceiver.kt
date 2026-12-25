package io.github.cq61tech.rkm.root

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.cq61tech.rkm.data.HardwareControlsConfig
import io.github.cq61tech.rkm.data.KeysStudioConfig
import io.github.cq61tech.rkm.data.LedStudioConfig
import io.github.cq61tech.rkm.data.PowerToolsConfig
import io.github.cq61tech.rkm.data.PrefsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED) {
            return
        }
        val settings = PrefsManager(context).load()
        val ledCfg = LedStudioConfig.fromJson(settings.ledConfigJson)
        val toolsCfg = PowerToolsConfig.fromJson(settings.powerToolsJson)
        val hwCfg = HardwareControlsConfig.fromJson(settings.hardwareConfigJson)
        val keysCfg = KeysStudioConfig.fromJson(settings.keysConfigJson)

        val shouldRun = settings.applyOnBoot ||
            ledCfg.applyLedOnBoot ||
            toolsCfg.applyWakelocksOnBoot ||
            toolsCfg.applyTcpOnBoot ||
            toolsCfg.applyAppProfilesOnBoot ||
            hwCfg.applyHardwareOnBoot ||
            hwCfg.applyVoltageOnBoot ||
            hwCfg.chargeLimitEnabled ||
            keysCfg.applyKeysOnBoot
        if (!shouldRun) return

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (KernelBridge.checkRoot() && (KernelBridge.checkKernel().isRakuen || settings.susfsBypassKernelCheck)) {
                    if (settings.applyOnBoot) {
                        KernelBridge.setMaxOnlineCpus(settings.savedMaxOnlineCpus)
                        KernelBridge.setSchedutilUpLimit(settings.savedSchedutilUpLimit)
                        KernelBridge.setGpuUnlock598(settings.savedGpuUnlock598)
                        if (settings.savedIoScheduler.isNotBlank()) {
                            KernelBridge.setIoScheduler(settings.savedIoScheduler)
                        }
                        KernelBridge.setVmTuning(
                            settings.savedSwappiness,
                            settings.savedVfsCachePressure,
                            settings.savedWatermarkScale
                        )
                    }
                    if (ledCfg.applyLedOnBoot) {
                        LedBridge.setNotificationFadeSync(ledCfg.notificationFadeMs)
                        if (ledCfg.needsBackgroundService()) {
                            LedEngineService.sync(context, ledCfg)
                        } else {
                            LedBridge.applyStaticOrHwConfigSync(ledCfg)
                        }
                    }
                    if (toolsCfg.applyWakelocksOnBoot && toolsCfg.blockedWakelocks.isNotEmpty()) {
                        PowerToolsBridge.applyBlockedWakelocksSync(toolsCfg.blockedWakelocks)
                    }
                    if (toolsCfg.applyTcpOnBoot && toolsCfg.savedTcpAlgo.isNotBlank()) {
                        PowerToolsBridge.setTcpAlgoSync(toolsCfg.savedTcpAlgo)
                    }
                    if (toolsCfg.applyAppProfilesOnBoot && toolsCfg.needsService()) {
                        AppProfileService.sync(context, toolsCfg)
                    }
                    HardwareBridge.applyBootConfigSync(hwCfg)
                    if (hwCfg.chargeLimitEnabled) {
                        ChargeLimitService.sync(context, hwCfg)
                    }
                    if (keysCfg.applyKeysOnBoot && !KernelBridge.isOneUi()) {
                        KeysBridge.applyConfigSync(keysCfg)
                        if (keysCfg.needsBackgroundService()) {
                            KeyRemapService.sync(context, keysCfg)
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
