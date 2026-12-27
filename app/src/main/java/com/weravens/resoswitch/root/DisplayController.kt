package com.weravens.resoswitch.root

import android.content.ComponentName
import android.content.Context
import com.weravens.resoswitch.core.DisplayOutputParser
import com.weravens.resoswitch.core.ValidationAndMath
import com.weravens.resoswitch.data.model.DisplayInfo
import com.weravens.resoswitch.data.model.GraphicsBackend
import com.weravens.resoswitch.data.model.GraphicsStatus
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

    suspend fun getGraphicsStatus(): GraphicsStatus {
        val res = rootShell.exec(
            "echo \"HWUI=$(getprop debug.hwui.renderer)\"; " +
                "echo \"RE=$(getprop debug.renderengine.backend)\"; " +
                "echo \"ANGLE_ALL=$(settings get global angle_gl_driver_all_angle)\"; " +
                "echo \"ANGLE_PKGS=$(settings get global angle_gl_driver_selection_pkgs)\"; " +
                "echo \"ANGLE_VALS=$(settings get global angle_gl_driver_selection_values)\"; " +
                "echo \"SF_RE=$(dumpsys SurfaceFlinger 2>/dev/null | grep -m1 -E 'RE Vulkan|RE GLES')\"; " +
                "echo \"ANGLE_LOAD=$(dumpsys gpu 2>/dev/null | grep -m1 'angleLoadingCount')\"; " +
                "echo \"ANGLE_INUSE=$(dumpsys gpu 2>/dev/null | grep -c 'angleInUse = 1' || true)\"",
            silent = true
        )
        val map = mutableMapOf<String, String>()
        res.out.forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                map[line.substring(0, idx).trim()] = line.substring(idx + 1).trim()
            }
        }
        val angleAll = map["ANGLE_ALL"] == "1"
        val anglePkgs = DisplayOutputParser.parseAnglePackages(
            map["ANGLE_PKGS"].orEmpty(),
            map["ANGLE_VALS"].orEmpty()
        )
        val sfBackend = DisplayOutputParser.parseSurfaceFlingerBackend(map["SF_RE"].orEmpty())
        val angleLoadCount = DisplayOutputParser.parseIntAfterEquals(map["ANGLE_LOAD"].orEmpty())
        val angleInUseCount = map["ANGLE_INUSE"]?.toIntOrNull() ?: 0
        return GraphicsStatus(
            hwuiRenderer = map["HWUI"].orEmpty(),
            renderEngineBackend = map["RE"].orEmpty(),
            surfaceFlingerBackend = sfBackend,
            angleGlobalEnabled = angleAll,
            anglePackages = anglePkgs,
            angleLoadingCount = angleLoadCount,
            angleInUseCount = angleInUseCount
        )
    }

    suspend fun applyGraphicsBackend(backend: GraphicsBackend): ShellResult {
        val (hwui, re) = when (backend) {
            GraphicsBackend.DEFAULT -> "" to ""
            GraphicsBackend.OPENGL -> "skiagl" to "skiaglthreaded"
            GraphicsBackend.VULKAN -> "skiavk" to "skiavkthreaded"
        }
        val propRes = rootShell.execBatch(
            listOf(
                "setprop debug.hwui.renderer \"$hwui\"",
                "setprop debug.renderengine.backend \"$re\""
            )
        )
        if (!propRes.isSuccess) return propRes

        // Detach from ResoSwitch/libsu session so `stop` killing Zygote does not abort `start`.
        return rootShell.exec(
            "if command -v setsid >/dev/null 2>&1; then " +
                "setsid sh -c 'sleep 1; stop; sleep 2; start' </dev/null >/dev/null 2>&1 & " +
                "else nohup sh -c 'sleep 1; stop; sleep 2; start' </dev/null >/dev/null 2>&1 & fi"
        )
    }

    suspend fun setGlobalAngle(enabled: Boolean): ShellResult {
        val cmd = if (enabled) {
            "settings put global angle_gl_driver_all_angle 1"
        } else {
            "settings put global angle_gl_driver_all_angle 0"
        }
        return rootShell.exec(cmd)
    }

    suspend fun setAppAngle(packageName: String, enableAngle: Boolean): ShellResult {
        if (!ValidationAndMath.isValidPackageName(packageName)) {
            return ShellResult(-1, emptyList(), listOf("Nama paket tidak valid: $packageName"))
        }
        val pkgsRes = rootShell.exec("settings get global angle_gl_driver_selection_pkgs", silent = true)
        val valsRes = rootShell.exec("settings get global angle_gl_driver_selection_values", silent = true)
        val (mergedPkgs, mergedVals) = DisplayOutputParser.updateAngleSelection(
            rawPkgs = pkgsRes.outText,
            rawValues = valsRes.outText,
            targetPkg = packageName,
            enableAngle = enableAngle
        )
        return if (mergedPkgs.isEmpty()) {
            rootShell.execBatch(
                listOf(
                    "settings delete global angle_gl_driver_selection_pkgs",
                    "settings delete global angle_gl_driver_selection_values"
                )
            )
        } else {
            rootShell.execBatch(
                listOf(
                    "settings put global angle_gl_driver_selection_pkgs '$mergedPkgs'",
                    "settings put global angle_gl_driver_selection_values '$mergedVals'"
                )
            )
        }
    }

    suspend fun resetAllAngle(): ShellResult {
        return rootShell.execBatch(
            listOf(
                "settings delete global angle_gl_driver_all_angle",
                "settings delete global angle_gl_driver_selection_pkgs",
                "settings delete global angle_gl_driver_selection_values"
            )
        )
    }
}
