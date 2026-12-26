package com.weravens.resoswitch.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class ResolutionMode {
    DISABLED,
    NATIVE_DOWNSCALE,
    DYNAMIC_DISPLAY
}

@Serializable
enum class DetectionMethod {
    ROOT_POLLING,
    ACCESSIBILITY
}

enum class GraphicsBackend(val label: String) {
    DEFAULT("Default ROM"),
    OPENGL("OpenGL ES"),
    VULKAN("Vulkan")
}

data class GraphicsStatus(
    val hwuiRenderer: String = "",
    val renderEngineBackend: String = "",
    val surfaceFlingerBackend: String = "",
    val angleGlobalEnabled: Boolean = false,
    val anglePackages: List<String> = emptyList(),
    val angleLoadingCount: Int = 0,
    val angleInUseCount: Int = 0
) {
    val activeBackend: GraphicsBackend
        get() = when {
            hwuiRenderer.equals("skiavk", ignoreCase = true) ||
                renderEngineBackend.contains("vk", ignoreCase = true) -> GraphicsBackend.VULKAN
            hwuiRenderer.equals("skiagl", ignoreCase = true) ||
                renderEngineBackend.contains("gl", ignoreCase = true) -> GraphicsBackend.OPENGL
            else -> GraphicsBackend.DEFAULT
        }
}

@Serializable
data class AppProfile(
    val packageName: String,
    val mode: ResolutionMode = ResolutionMode.DISABLED,
    val downscalePercent: Int = 75,
    val nativeUpscale: Boolean = false,
    val applyGameOverlay: Boolean = false,
    val targetFps: Int = 0,
    val customWidth: Int = 720,
    val customHeight: Int = 1600,
    val autoDpi: Boolean = true,
    val customDpi: Int = 320,
    val keepAspectRatio: Boolean = true,
    val useAngle: Boolean = false,
    val updatedAtMillis: Long = 0L
)

@Serializable
data class AppSettings(
    val watcherEnabled: Boolean = false,
    val detectionMethod: DetectionMethod = DetectionMethod.ROOT_POLLING,
    val pollingIntervalMs: Long = 750L,
    val switchDebounceMs: Long = 350L,
    val resetOnScreenOff: Boolean = true,
    val resetOnBoot: Boolean = true,
    val startWatcherOnBoot: Boolean = false,
    val autoForceStopOnNativeApply: Boolean = true
)

data class DisplayInfo(
    val physicalWidth: Int,
    val physicalHeight: Int,
    val overrideWidth: Int? = null,
    val overrideHeight: Int? = null,
    val physicalDensity: Int,
    val overrideDensity: Int? = null
) {
    val activeWidth: Int get() = overrideWidth ?: physicalWidth
    val activeHeight: Int get() = overrideHeight ?: physicalHeight
    val activeDensity: Int get() = overrideDensity ?: physicalDensity
    val hasOverride: Boolean get() = overrideWidth != null || overrideHeight != null || overrideDensity != null
    val isPortraitNatural: Boolean get() = physicalHeight >= physicalWidth
}

data class ResolutionPreset(
    val label: String,
    val subtitle: String,
    val width: Int,
    val height: Int,
    val dpi: Int
)

data class RootStatus(
    val isGranted: Boolean = false,
    val suVersion: String = "Belum terdeteksi",
    val managerHint: String = "Tidak terdeteksi",
    val androidRelease: String = "",
    val sdkInt: Int = 0
)

data class CommandLogEntry(
    val timestampMillis: Long,
    val command: String,
    val exitCode: Int,
    val output: String,
    val error: String
)

enum class DiagnosticLevel {
    PASS,
    WARN,
    FAIL
}

data class DiagnosticItem(
    val title: String,
    val detail: String,
    val level: DiagnosticLevel
)

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean,
    val isGame: Boolean
)

@Serializable
data class BackupBundle(
    val version: Int = 1,
    val profiles: List<AppProfile> = emptyList(),
    val settings: AppSettings = AppSettings()
)
