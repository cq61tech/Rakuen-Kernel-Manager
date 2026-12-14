package io.github.cq61tech.rkm.root

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.cq61tech.rkm.data.LedStudioConfig
import io.github.cq61tech.rkm.data.LedTrigger
import io.github.cq61tech.rkm.data.PrefsManager

class LedNotificationListener : NotificationListenerService() {

    private var lastTriggerAt = 0L

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val item = sbn ?: return
        val pkg = item.packageName ?: return
        if (pkg == packageName || item.isOngoing) return

        val now = System.currentTimeMillis()
        if (now - lastTriggerAt < 900L) return

        val cfg = LedStudioConfig.fromJson(PrefsManager(this).load().ledConfigJson)
        if (!cfg.automationEnabled) return

        val matched = cfg.rules.firstOrNull { rule ->
            if (!rule.enabled || rule.trigger != LedTrigger.NOTIFICATION) return@firstOrNull false
            val filter = rule.appFilter.trim()
            filter.isEmpty() || pkg.contains(filter, ignoreCase = true)
        } ?: return

        lastTriggerAt = now
        LedEngineService.triggerNotificationFlash(this, matched.id)
    }
}
