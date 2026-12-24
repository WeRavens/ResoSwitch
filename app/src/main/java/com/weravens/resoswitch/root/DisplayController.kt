package com.weravens.resoswitch.root

import android.content.ComponentName
import android.content.Context
import com.weravens.resoswitch.core.DisplayOutputParser
import com.weravens.resoswitch.core.ValidationAndMath
import com.weravens.resoswitch.data.model.DisplayInfo
import com.weravens.resoswitch.service.AppMonitorAccessibilityService

class DisplayController(private val rootShell: RootShell) {

    suspend fun getDisplayInfo(): DisplayInfo? {
        val sizeRes = rootShell.exec("wm size -d 0 2>/dev/null || wm size", silent = true)
        val densityRes = rootShell.exec("wm density -d 0 2>/dev/null || wm density", silent = true)
        return DisplayOutputParser.parseWmOutput(sizeRes.outText, densityRes.outText)
    }

    suspend fun applyDisplayOverride(
        width: Int,
        height: Int,
        density: Int?
    ): ShellResult {
        val safeW = ValidationAndMath.clampWidth(width)
        val safeH = ValidationAndMath.clampHeight(height)
        val commands = mutableListOf(
            "wm size ${safeW}x${safeH}"
        )
        if (density != null) {
            val safeDpi = ValidationAndMath.clampDpi(density)
            commands += "wm density $safeDpi"
        } else {
            commands += "wm density reset"
        }
        return rootShell.execBatch(commands)
    }

    suspend fun resetDisplay(): ShellResult {
        return rootShell.execBatch(listOf("wm size reset", "wm density reset"))
    }

    suspend fun getForegroundPackageViaRoot(): String? {
        val windowRes = rootShell.exec(
            "dumpsys window displays | grep -E 'mFocusedApp|mCurrentFocus'",
            silent = true
        )
        val fromWindow = DisplayOutputParser.parseForegroundPackage(windowRes.outText)
        if (fromWindow != null) return fromWindow

        val activityRes = rootShell.exec(
            "dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity|ResumedActivity' | head -n 5",
            silent = true
        )
        return DisplayOutputParser.parseForegroundPackage(activityRes.outText)
    }

    suspend fun enableAccessibilityViaRoot(context: Context): ShellResult {
        val pkg = context.packageName
        if (!ValidationAndMath.isValidPackageName(pkg)) {
            return ShellResult(-1, emptyList(), listOf("Nama paket aplikasi tidak valid"))
        }
        val component = ComponentName(context, AppMonitorAccessibilityService::class.java).flattenToString()
        val currentRes = rootShell.exec("settings get secure enabled_accessibility_services", silent = true)
        val rawExisting = currentRes.outText.trim()
        val existingList = if (rawExisting.isEmpty() || rawExisting.equals("null", ignoreCase = true)) {
            mutableListOf()
        } else {
            rawExisting.split(":").map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        }

        if (existingList.none { it.equals(component, ignoreCase = true) }) {
            existingList.add(component)
        }
        val merged = existingList.joinToString(":")

        return rootShell.execBatch(
            listOf(
                "appops set $pkg ACCESS_RESTRICTED_SETTINGS allow 2>/dev/null || true",
                "settings put secure enabled_accessibility_services '$merged'",
                "settings put secure accessibility_enabled 1"
            )
        )
    }
}
