package com.weravens.resoswitch.root

import android.os.Build
import com.weravens.resoswitch.core.ValidationAndMath
import com.weravens.resoswitch.data.model.DiagnosticItem
import com.weravens.resoswitch.data.model.DiagnosticLevel

class NativeDownscaleEngine(
    private val rootShell: RootShell,
    private val displayController: DisplayController
) {

    suspend fun applyNativeDownscale(
        packageName: String,
        percent: Int,
        upscale: Boolean = false,
        applyGameOverlay: Boolean,
        targetFps: Int,
        forceStop: Boolean
    ): ShellResult {
        if (!ValidationAndMath.isValidPackageName(packageName)) {
            return ShellResult(-1, emptyList(), listOf("Nama paket tidak valid: $packageName"))
        }

        val normalized = ValidationAndMath.normalizeDownscalePercent(percent)
        val targetChange = ValidationAndMath.downscaleChangeFor(normalized)
        val gatekeeperName = if (upscale) "DOWNSCALED_INVERSE" else "DOWNSCALED"
        val gatekeeperId = if (upscale) {
            ValidationAndMath.CHANGE_ID_DOWNSCALED_INVERSE
        } else {
            ValidationAndMath.CHANGE_ID_DOWNSCALED
        }

        val resetSymbolicCmds = buildList {
            add("am compat reset DOWNSCALED $packageName")
            add("am compat reset DOWNSCALED_INVERSE $packageName")
            ValidationAndMath.DOWNSCALE_CHANGES.values.forEach { change ->
                add("am compat reset ${change.name} $packageName")
            }
        }

        val applySymbolicCmds = resetSymbolicCmds + listOf(
            "am compat enable $gatekeeperName $packageName",
            "am compat enable ${targetChange.name} $packageName"
        )

        var compatResult = rootShell.execBatch(applySymbolicCmds)
        val combinedErr = (compatResult.errText + "\n" + compatResult.outText).lowercase()
        val needsNumericFallback = !compatResult.isSuccess ||
            combinedErr.contains("unknown change") ||
            combinedErr.contains("not found") ||
            combinedErr.contains("illegalargument")

        if (needsNumericFallback) {
            val resetIdCmds = buildList {
                add("am compat reset ${ValidationAndMath.CHANGE_ID_DOWNSCALED} $packageName")
                add("am compat reset ${ValidationAndMath.CHANGE_ID_DOWNSCALED_INVERSE} $packageName")
                ValidationAndMath.DOWNSCALE_CHANGES.values.forEach { change ->
                    add("am compat reset ${change.changeId} $packageName")
                }
            }
            val applyIdCmds = resetIdCmds + listOf(
                "am compat enable $gatekeeperId $packageName",
                "am compat enable ${targetChange.changeId} $packageName"
            )
            compatResult = rootShell.execBatch(applyIdCmds)
        }

        val extraCommands = mutableListOf<String>()
        if (!upscale && applyGameOverlay) {
            val scale = ValidationAndMath.formatGameOverlayScale(normalized)
            val overlaySpec = if (targetFps > 0) {
                "mode=2,downscaleFactor=$scale,fps=$targetFps"
            } else {
                "mode=2,downscaleFactor=$scale"
            }
            extraCommands += "device_config put game_overlay $packageName \"$overlaySpec\""
            extraCommands += "cmd game mode performance $packageName 2>/dev/null || cmd game mode 2 $packageName 2>/dev/null || true"
            extraCommands += "cmd game set --mode performance --downscale $scale $packageName 2>/dev/null || true"
        } else {
            extraCommands += "device_config delete game_overlay $packageName 2>/dev/null || true"
        }

        if (forceStop) {
            extraCommands += "am force-stop $packageName"
        }

        val extraResult = rootShell.execBatch(extraCommands)
        return if (!compatResult.isSuccess) {
            compatResult
        } else if (!extraResult.isSuccess) {
            extraResult
        } else {
            ShellResult(
                exitCode = 0,
                out = compatResult.out + extraResult.out,
                err = compatResult.err + extraResult.err
            )
        }
    }

    suspend fun resetNativeDownscale(
        packageName: String,
        forceStop: Boolean
    ): ShellResult {
        if (!ValidationAndMath.isValidPackageName(packageName)) {
            return ShellResult(-1, emptyList(), listOf("Nama paket tidak valid: $packageName"))
        }

        val commands = buildList {
            add("am compat reset DOWNSCALED $packageName 2>/dev/null || am compat reset ${ValidationAndMath.CHANGE_ID_DOWNSCALED} $packageName")
            add("am compat reset DOWNSCALED_INVERSE $packageName 2>/dev/null || am compat reset ${ValidationAndMath.CHANGE_ID_DOWNSCALED_INVERSE} $packageName")
            ValidationAndMath.DOWNSCALE_CHANGES.values.forEach { change ->
                add("am compat reset ${change.name} $packageName 2>/dev/null || am compat reset ${change.changeId} $packageName 2>/dev/null || true")
            }
            add("device_config delete game_overlay $packageName 2>/dev/null || true")
            add("cmd game mode standard $packageName 2>/dev/null || true")
            if (forceStop) {
                add("am force-stop $packageName")
            }
        }
        return rootShell.execBatch(commands)
    }

    suspend fun runDiagnostics(): List<DiagnosticItem> {
        val items = mutableListOf<DiagnosticItem>()

        val rootStatus = rootShell.checkRootStatus(forceRefresh = true)
        items += if (rootStatus.isGranted) {
            DiagnosticItem(
                title = "Akses Root (${rootStatus.managerHint})",
                detail = rootStatus.suVersion,
                level = DiagnosticLevel.PASS
            )
        } else {
            DiagnosticItem(
                title = "Akses Root",
                detail = "Belum diberikan. Buka KernelSU Manager dan izinkan Superuser untuk ResoSwitch.",
                level = DiagnosticLevel.FAIL
            )
        }

        items += DiagnosticItem(
            title = "Versi Android",
            detail = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})" + when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                    " — mendukung Native Downscale & Upscale (DOWNSCALED_INVERSE)"
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                    " — mendukung Native Downscale (Upscale butuh Android 14+)"
                else ->
                    " — hanya Dynamic Display"
            },
            level = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) DiagnosticLevel.PASS else DiagnosticLevel.WARN
        )

        val displayInfo = displayController.getDisplayInfo()
        items += if (displayInfo != null) {
            DiagnosticItem(
                title = "Kontrol Layar (wm size / density)",
                detail = "Fisik: ${displayInfo.physicalWidth}×${displayInfo.physicalHeight} @ ${displayInfo.physicalDensity} DPI" +
                    if (displayInfo.hasOverride) " | Override: ${displayInfo.activeWidth}×${displayInfo.activeHeight} @ ${displayInfo.activeDensity} DPI" else "",
                level = DiagnosticLevel.PASS
            )
        } else {
            DiagnosticItem(
                title = "Kontrol Layar (wm size / density)",
                detail = "Gagal membaca output wm size / wm density.",
                level = DiagnosticLevel.FAIL
            )
        }

        val compatCheck = rootShell.exec("am compat list --help 2>&1 || am compat 2>&1 | head -n 5", silent = true)
        val compatCombined = (compatCheck.outText + " " + compatCheck.errText).lowercase()
        items += if (compatCombined.contains("enable") || compatCombined.contains("compat")) {
            DiagnosticItem(
                title = "Perintah am compat",
                detail = "Tersedia untuk Native Downscale (DOWNSCALED) & Upscale (DOWNSCALED_INVERSE).",
                level = DiagnosticLevel.PASS
            )
        } else {
            DiagnosticItem(
                title = "Perintah am compat",
                detail = "Tidak merespons seperti diharapkan. Beberapa ROM membatasi perubahan compat.",
                level = DiagnosticLevel.WARN
            )
        }

        val gameCheck = rootShell.exec("cmd game help 2>&1 | head -n 4; which device_config 2>/dev/null || true", silent = true)
        val gameCombined = (gameCheck.outText + " " + gameCheck.errText).lowercase()
        items += if (gameCombined.contains("game") || gameCombined.contains("device_config")) {
            DiagnosticItem(
                title = "Game Mode & game_overlay",
                detail = "cmd game / device_config tersedia untuk optimasi FPS & skala game.",
                level = DiagnosticLevel.PASS
            )
        } else {
            DiagnosticItem(
                title = "Game Mode & game_overlay",
                detail = "cmd game atau device_config tidak terdeteksi; am compat tetap dapat digunakan.",
                level = DiagnosticLevel.WARN
            )
        }

        val fgPkg = displayController.getForegroundPackageViaRoot()
        items += if (fgPkg != null) {
            DiagnosticItem(
                title = "Deteksi Aplikasi Aktif (dumpsys)",
                detail = "Berhasil mendeteksi foreground: $fgPkg",
                level = DiagnosticLevel.PASS
            )
        } else {
            DiagnosticItem(
                title = "Deteksi Aplikasi Aktif (dumpsys)",
                detail = "Tidak dapat membaca foreground app saat ini. Coba gunakan mode Accessibility Service.",
                level = DiagnosticLevel.WARN
            )
        }

        val gfx = displayController.getGraphicsStatus()
        val hwuiText = gfx.hwuiRenderer.ifBlank { "default ROM" }
        val reText = gfx.renderEngineBackend.ifBlank { "default ROM" }
        val sfText = gfx.surfaceFlingerBackend.ifBlank { "-" }
        val angleText = when {
            gfx.angleGlobalEnabled -> "Global Aktif"
            gfx.anglePackages.isNotEmpty() -> "Per-App (${gfx.anglePackages.size})"
            else -> "Nonaktif"
        }
        items += DiagnosticItem(
            title = "Renderer Sistem & ANGLE",
            detail = "${gfx.activeBackend.label} | HWUI: $hwuiText | RE: $reText | SF: $sfText | ANGLE: $angleText (loaded=${gfx.angleLoadingCount}, inUse=${gfx.angleInUseCount})",
            level = DiagnosticLevel.PASS
        )

        return items
    }
}
