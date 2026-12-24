package com.weravens.resoswitch.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.weravens.resoswitch.ResoSwitchApp
import com.weravens.resoswitch.data.model.DetectionMethod

class AppMonitorAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val app = application as? ResoSwitchApp ?: return
        val settings = app.container.settingsRepository.settings.value
        if (!settings.watcherEnabled || settings.detectionMethod != DetectionMethod.ACCESSIBILITY) return
        app.container.switcherCoordinator.onForegroundPackageChanged(pkg)
    }

    override fun onInterrupt() {
        // No continuous feedback to interrupt
    }

    companion object {
        fun isEnabled(context: Context): Boolean {
            val expected = ComponentName(context, AppMonitorAccessibilityService::class.java).flattenToString()
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabledServices
                .split(":")
                .any { it.equals(expected, ignoreCase = true) }
        }
    }
}
