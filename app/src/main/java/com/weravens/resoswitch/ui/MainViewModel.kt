package com.weravens.resoswitch.ui

import android.app.Application
import android.graphics.drawable.Drawable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.weravens.resoswitch.ResoSwitchApp
import com.weravens.resoswitch.core.ValidationAndMath
import com.weravens.resoswitch.data.model.AppProfile
import com.weravens.resoswitch.data.model.AppSettings
import com.weravens.resoswitch.data.model.CommandLogEntry
import com.weravens.resoswitch.data.model.DetectionMethod
import com.weravens.resoswitch.data.model.DiagnosticItem
import com.weravens.resoswitch.data.model.DisplayInfo
import com.weravens.resoswitch.data.model.GraphicsBackend
import com.weravens.resoswitch.data.model.GraphicsStatus
import com.weravens.resoswitch.data.model.InstalledAppInfo
import com.weravens.resoswitch.data.model.ResolutionMode
import com.weravens.resoswitch.data.model.RootStatus
import com.weravens.resoswitch.data.repository.RuntimeSnapshot
import com.weravens.resoswitch.data.repository.RuntimeStateHolder
import com.weravens.resoswitch.service.AppMonitorAccessibilityService
import com.weravens.resoswitch.service.DynamicResolutionService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class TestCountdownState(
    val remainingSeconds: Int,
    val totalSeconds: Int = 10,
    val targetSummary: String
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val container = ResoSwitchApp.containerFrom(application)

    private val _rootStatus = MutableStateFlow(RootStatus())
    val rootStatus: StateFlow<RootStatus> = _rootStatus.asStateFlow()

    private val _displayInfo = MutableStateFlow<DisplayInfo?>(null)
    val displayInfo: StateFlow<DisplayInfo?> = _displayInfo.asStateFlow()

    private val _graphicsStatus = MutableStateFlow(GraphicsStatus())
    val graphicsStatus: StateFlow<GraphicsStatus> = _graphicsStatus.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _isLoadingApps = MutableStateFlow(false)
    val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

    private val _diagnostics = MutableStateFlow<List<DiagnosticItem>>(emptyList())
    val diagnostics: StateFlow<List<DiagnosticItem>> = _diagnostics.asStateFlow()

    private val _isRunningDiagnostics = MutableStateFlow(false)
    val isRunningDiagnostics: StateFlow<Boolean> = _isRunningDiagnostics.asStateFlow()

    private val _accessibilityEnabled = MutableStateFlow(false)
    val accessibilityEnabled: StateFlow<Boolean> = _accessibilityEnabled.asStateFlow()

    private val _testCountdown = MutableStateFlow<TestCountdownState?>(null)
    val testCountdown: StateFlow<TestCountdownState?> = _testCountdown.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    val profiles: StateFlow<Map<String, AppProfile>> = container.profileRepository.profiles
    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
    val runtimeState: StateFlow<RuntimeSnapshot> = RuntimeStateHolder.state
    val logs: StateFlow<List<CommandLogEntry>> = container.rootShell.logs

    private var countdownJob: Job? = null

    init {
        refreshAll(forceRootRefresh = true)
        loadApps()
    }

    fun refreshAll(forceRootRefresh: Boolean = true) {
        viewModelScope.launch {
            _accessibilityEnabled.value = AppMonitorAccessibilityService.isEnabled(getApplication())
            val root = container.rootShell.checkRootStatus(forceRefresh = forceRootRefresh)
            _rootStatus.value = root
            if (root.isGranted) {
                val info = container.displayController.getDisplayInfo()
                _displayInfo.value = info
                RuntimeStateHolder.update { it.copy(lastDisplayInfo = info) }
                _graphicsStatus.value = container.displayController.getGraphicsStatus()
            }
            syncWatcherServiceInternal(root.isGranted)
        }
    }

    fun syncWatcherService() {
        viewModelScope.launch {
            syncWatcherServiceInternal(_rootStatus.value.isGranted)
        }
    }

    private suspend fun syncWatcherServiceInternal(isRootGranted: Boolean) {
        container.settingsRepository.awaitInitialLoad()
        container.profileRepository.awaitInitialLoad()
        if (settings.value.watcherEnabled && isRootGranted && !RuntimeStateHolder.state.value.watcherRunning) {
            val started = runCatching {
                DynamicResolutionService.start(getApplication())
            }
            started.onFailure { err ->
                _snackbarMessage.tryEmit(
                    "Gagal memulai Dynamic Watcher otomatis: ${err.message ?: err::class.java.simpleName}"
                )
            }
        }
    }

    fun refreshAccessibilityState() {
        _accessibilityEnabled.value = AppMonitorAccessibilityService.isEnabled(getApplication())
    }

    fun refreshGraphicsStatus() {
        if (!_rootStatus.value.isGranted) return
        viewModelScope.launch {
            _graphicsStatus.value = container.displayController.getGraphicsStatus()
        }
    }

    fun loadApps() {
        viewModelScope.launch {
            _isLoadingApps.value = true
            _installedApps.value = runCatching {
                container.appCatalogRepository.loadInstalledApps()
            }.getOrDefault(emptyList())
            _isLoadingApps.value = false
        }
    }

    fun loadAppIcon(packageName: String): Drawable? {
        return container.appCatalogRepository.loadAppIcon(packageName)
    }

    fun toggleWatcher(enabled: Boolean) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            if (enabled) {
                val rootGranted = if (_rootStatus.value.isGranted) {
                    true
                } else {
                    val refreshed = container.rootShell.checkRootStatus(forceRefresh = true)
                    _rootStatus.value = refreshed
                    refreshed.isGranted
                }
                if (!rootGranted) {
                    _snackbarMessage.tryEmit("Izinkan akses root terlebih dahulu")
                    return@launch
                }
                container.settingsRepository.update { it.copy(watcherEnabled = true) }
                val started = runCatching {
                    DynamicResolutionService.start(context)
                }
                started.onSuccess {
                    _snackbarMessage.tryEmit("Dynamic Watcher diaktifkan")
                }.onFailure { err ->
                    container.settingsRepository.update { it.copy(watcherEnabled = false) }
                    _snackbarMessage.tryEmit(
                        "Gagal memulai Dynamic Watcher: ${err.message ?: err::class.java.simpleName}"
                    )
                }
            } else {
                container.settingsRepository.update { it.copy(watcherEnabled = false) }
                DynamicResolutionService.stop(context)
                container.switcherCoordinator.forceResetNow()
                _displayInfo.value = container.displayController.getDisplayInfo()
                _snackbarMessage.tryEmit("Dynamic Watcher dihentikan & layar di-reset")
            }
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            val prev = settings.value
            container.settingsRepository.update(transform)
            val next = settings.value
            if (prev.detectionMethod != next.detectionMethod) {
                val methodName = if (next.detectionMethod == DetectionMethod.ACCESSIBILITY) {
                    "Accessibility Service"
                } else {
                    "Root Monitor"
                }
                _snackbarMessage.tryEmit("Metode deteksi diubah ke $methodName")
            }
        }
    }

    fun saveAndApplyProfile(profile: AppProfile, forceStop: Boolean) {
        viewModelScope.launch {
            val previous = profiles.value[profile.packageName]
            val angleChanged = profile.useAngle != (previous?.useAngle ?: false)
            if ((angleChanged || profile.useAngle) && _rootStatus.value.isGranted) {
                container.displayController.setAppAngle(profile.packageName, profile.useAngle)
                _graphicsStatus.value = container.displayController.getGraphicsStatus()
            }
            when (profile.mode) {
                ResolutionMode.DISABLED -> {
                    if (previous?.mode == ResolutionMode.NATIVE_DOWNSCALE) {
                        container.nativeDownscaleEngine.resetNativeDownscale(profile.packageName, forceStop)
                    }
                    if (container.switcherCoordinator.clearActiveProfileIfMatches(profile.packageName) != null) {
                        container.switcherCoordinator.forceResetNow()
                        _displayInfo.value = container.displayController.getDisplayInfo()
                    }
                    if (profile.useAngle) {
                        container.profileRepository.saveProfile(profile)
                        _snackbarMessage.tryEmit("ANGLE diaktifkan untuk aplikasi ini (resolusi nonaktif)")
                    } else {
                        container.profileRepository.removeProfile(profile.packageName)
                        _snackbarMessage.tryEmit("Profil dinonaktifkan & di-reset")
                    }
                }

                ResolutionMode.NATIVE_DOWNSCALE -> {
                    val modeLabel = if (profile.nativeUpscale) "Native Upscale" else "Native Downscale"
                    if (!_rootStatus.value.isGranted) {
                        _snackbarMessage.tryEmit("Akses root diperlukan untuk menerapkan $modeLabel")
                        return@launch
                    }
                    if (container.switcherCoordinator.clearActiveProfileIfMatches(profile.packageName) != null) {
                        container.switcherCoordinator.forceResetNow()
                    }
                    val sanitizedProfile = if (profile.nativeUpscale) {
                        profile.copy(applyGameOverlay = false)
                    } else {
                        profile
                    }
                    val res = container.nativeDownscaleEngine.applyNativeDownscale(
                        packageName = sanitizedProfile.packageName,
                        percent = sanitizedProfile.downscalePercent,
                        upscale = sanitizedProfile.nativeUpscale,
                        applyGameOverlay = sanitizedProfile.applyGameOverlay,
                        targetFps = sanitizedProfile.targetFps,
                        forceStop = forceStop
                    )
                    if (res.isSuccess) {
                        container.profileRepository.saveProfile(sanitizedProfile)
                        val effectivePct = ValidationAndMath.effectiveNativeScalePercent(
                            sanitizedProfile.downscalePercent,
                            sanitizedProfile.nativeUpscale
                        )
                        _snackbarMessage.tryEmit("$modeLabel $effectivePct% diterapkan")
                    } else {
                        _snackbarMessage.tryEmit("Gagal menerapkan $modeLabel: ${res.errText.ifBlank { "exit ${res.exitCode}" }}")
                    }
                }

                ResolutionMode.DYNAMIC_DISPLAY -> {
                    if (previous?.mode == ResolutionMode.NATIVE_DOWNSCALE) {
                        container.nativeDownscaleEngine.resetNativeDownscale(profile.packageName, false)
                    }
                    container.profileRepository.saveProfile(profile)
                    container.switcherCoordinator.invalidateCache()
                    if (settings.value.watcherEnabled &&
                        _rootStatus.value.isGranted &&
                        !RuntimeStateHolder.state.value.watcherRunning
                    ) {
                        runCatching { DynamicResolutionService.start(getApplication()) }
                    }
                    val tip = if (settings.value.watcherEnabled) {
                        "Profil Dynamic disimpan (${profile.customWidth}×${profile.customHeight})"
                    } else {
                        "Profil disimpan. Aktifkan Watcher di Beranda agar otomatis berjalan."
                    }
                    _snackbarMessage.tryEmit(tip)
                }
            }
        }
    }

    fun deleteProfile(packageName: String) {
        viewModelScope.launch {
            val existing = profiles.value[packageName]
            if (existing?.mode == ResolutionMode.NATIVE_DOWNSCALE && _rootStatus.value.isGranted) {
                container.nativeDownscaleEngine.resetNativeDownscale(packageName, forceStop = false)
            }
            if (existing?.useAngle == true && _rootStatus.value.isGranted) {
                container.displayController.setAppAngle(packageName, enableAngle = false)
                _graphicsStatus.value = container.displayController.getGraphicsStatus()
            }
            if (container.switcherCoordinator.clearActiveProfileIfMatches(packageName) != null) {
                container.switcherCoordinator.forceResetNow()
                _displayInfo.value = container.displayController.getDisplayInfo()
            }
            container.profileRepository.removeProfile(packageName)
            _snackbarMessage.tryEmit("Profil dihapus & di-reset")
        }
    }

    fun startSafeDisplayTest(width: Int, height: Int, dpi: Int?) {
        viewModelScope.launch {
            if (!_rootStatus.value.isGranted) {
                _snackbarMessage.tryEmit("Izinkan akses root di KernelSU terlebih dahulu")
                return@launch
            }
            countdownJob?.cancel()
            val phys = _displayInfo.value ?: container.displayController.getDisplayInfo()
            val (finalW, finalH) = if (phys != null) {
                ValidationAndMath.normalizeOrientationToPhysical(
                    phys.physicalWidth,
                    phys.physicalHeight,
                    width,
                    height
                )
            } else {
                ValidationAndMath.clampWidth(width) to ValidationAndMath.clampHeight(height)
            }
            val finalDpi = dpi?.let { ValidationAndMath.clampDpi(it) }

            val res = container.displayController.applyDisplayOverride(finalW, finalH, finalDpi)
            if (!res.isSuccess) {
                _snackbarMessage.tryEmit("Gagal menerapkan uji layar: ${res.errText}")
                return@launch
            }

            _displayInfo.value = container.displayController.getDisplayInfo()
            val summary = "${finalW}×${finalH}" + if (finalDpi != null) " @ $finalDpi DPI" else " (DPI asli)"
            countdownJob = viewModelScope.launch {
                for (sec in 10 downTo 1) {
                    _testCountdown.value = TestCountdownState(
                        remainingSeconds = sec,
                        totalSeconds = 10,
                        targetSummary = summary
                    )
                    delay(1000L)
                }
                _testCountdown.value = null
                container.switcherCoordinator.forceResetNow()
                _displayInfo.value = container.displayController.getDisplayInfo()
                _snackbarMessage.tryEmit("Uji selesai — layar otomatis dikembalikan ke asli")
            }
        }
    }

    fun confirmKeepTest() {
        countdownJob?.cancel()
        _testCountdown.value = null
        viewModelScope.launch {
            _displayInfo.value = container.displayController.getDisplayInfo()
            _snackbarMessage.tryEmit("Resolusi sementara dipertahankan. Tekan Reset kapan saja.")
        }
    }

    fun cancelTestAndReset() {
        countdownJob?.cancel()
        _testCountdown.value = null
        resetDisplayNow()
    }

    fun resetDisplayNow() {
        viewModelScope.launch {
            container.switcherCoordinator.forceResetNow()
            _displayInfo.value = container.displayController.getDisplayInfo()
            _snackbarMessage.tryEmit("Resolusi layar dikembalikan ke bawaan")
        }
    }

    fun resetAllProfiles() {
        viewModelScope.launch {
            val snapshot = profiles.value.values.toList()
            if (_rootStatus.value.isGranted) {
                snapshot.filter { it.mode == ResolutionMode.NATIVE_DOWNSCALE }.forEach { profile ->
                    container.nativeDownscaleEngine.resetNativeDownscale(profile.packageName, forceStop = false)
                }
                container.displayController.resetAllAngle()
                _graphicsStatus.value = container.displayController.getGraphicsStatus()
            }
            container.switcherCoordinator.forceResetNow()
            container.profileRepository.clearAll()
            _displayInfo.value = container.displayController.getDisplayInfo()
            _snackbarMessage.tryEmit("Semua profil dihapus & layar di-reset")
        }
    }

    fun applyGraphicsBackend(backend: GraphicsBackend) {
        viewModelScope.launch {
            if (!_rootStatus.value.isGranted) {
                _snackbarMessage.tryEmit("Akses root diperlukan untuk mengganti renderer sistem")
                return@launch
            }
            _snackbarMessage.tryEmit("Menerapkan ${backend.label} & melakukan soft reboot...")
            val res = container.displayController.applyGraphicsBackend(backend)
            if (!res.isSuccess) {
                _snackbarMessage.tryEmit("Gagal menerapkan ${backend.label}: ${res.errText.ifBlank { "exit ${res.exitCode}" }}")
            }
        }
    }

    fun setGlobalAngle(enabled: Boolean) {
        viewModelScope.launch {
            if (!_rootStatus.value.isGranted) {
                _snackbarMessage.tryEmit("Akses root diperlukan untuk mengubah ANGLE")
                return@launch
            }
            val res = container.displayController.setGlobalAngle(enabled)
            _graphicsStatus.value = container.displayController.getGraphicsStatus()
            if (res.isSuccess) {
                _snackbarMessage.tryEmit(
                    if (enabled) "ANGLE Global diaktifkan (buka ulang aplikasi)"
                    else "ANGLE Global dinonaktifkan"
                )
            } else {
                _snackbarMessage.tryEmit("Gagal mengubah ANGLE Global: ${res.errText}")
            }
        }
    }

    fun resetAllAngle() {
        viewModelScope.launch {
            if (!_rootStatus.value.isGranted) {
                _snackbarMessage.tryEmit("Akses root diperlukan untuk me-reset ANGLE")
                return@launch
            }
            val res = container.displayController.resetAllAngle()
            _graphicsStatus.value = container.displayController.getGraphicsStatus()
            if (res.isSuccess) {
                _snackbarMessage.tryEmit("Semua pengaturan ANGLE di-reset ke default")
            } else {
                _snackbarMessage.tryEmit("Gagal me-reset ANGLE: ${res.errText}")
            }
        }
    }

    fun enableAccessibilityViaRoot() {
        viewModelScope.launch {
            if (!_rootStatus.value.isGranted) {
                _snackbarMessage.tryEmit("Root belum aktif. Izinkan di KernelSU terlebih dahulu.")
                return@launch
            }
            val res = container.displayController.enableAccessibilityViaRoot(getApplication())
            delay(300L)
            refreshAccessibilityState()
            if (res.isSuccess && _accessibilityEnabled.value) {
                container.settingsRepository.update { it.copy(detectionMethod = DetectionMethod.ACCESSIBILITY) }
                _snackbarMessage.tryEmit("Accessibility Service berhasil diaktifkan via root")
            } else {
                _snackbarMessage.tryEmit("Selesai mencoba aktivasi. Periksa status Aksesibilitas.")
            }
        }
    }

    fun runDiagnostics() {
        viewModelScope.launch {
            _isRunningDiagnostics.value = true
            _diagnostics.value = container.nativeDownscaleEngine.runDiagnostics()
            _isRunningDiagnostics.value = false
            refreshAll(forceRootRefresh = false)
        }
    }

    fun clearLogs() {
        container.rootShell.clearLogs()
        _snackbarMessage.tryEmit("Log perintah dibersihkan")
    }

    fun exportBackupJson(): String {
        return container.profileRepository.exportJson(settings.value)
    }

    fun importBackupJson(raw: String) {
        viewModelScope.launch {
            val result = container.profileRepository.importJson(raw, container.settingsRepository)
            result.onSuccess { count ->
                _snackbarMessage.tryEmit("Berhasil mengimpor $count profil")
            }.onFailure { err ->
                _snackbarMessage.tryEmit("JSON tidak valid: ${err.message}")
            }
        }
    }
}
