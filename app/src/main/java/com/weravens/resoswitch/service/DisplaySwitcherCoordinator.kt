package com.weravens.resoswitch.service

import android.content.Context
import android.view.inputmethod.InputMethodManager
import com.weravens.resoswitch.core.ValidationAndMath
import com.weravens.resoswitch.data.model.AppProfile
import com.weravens.resoswitch.data.model.ResolutionMode
import com.weravens.resoswitch.data.repository.ProfileRepository
import com.weravens.resoswitch.data.repository.RuntimeStateHolder
import com.weravens.resoswitch.data.repository.SettingsRepository
import com.weravens.resoswitch.root.DisplayController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DisplaySwitcherCoordinator(
    private val context: Context,
    private val displayController: DisplayController,
    private val profileRepository: ProfileRepository,
    private val settingsRepository: SettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var debounceJob: Job? = null
    private var onStateChangedCallback: (() -> Unit)? = null

    private val baseIgnoredPackages = setOf(
        "com.android.systemui",
        "android",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller"
    )

    private data class AppliedOverride(
        val packageName: String,
        val width: Int,
        val height: Int,
        val density: Int?
    )

    @Volatile
    private var lastObservedPackage: String? = null

    @Volatile
    private var appliedOverride: AppliedOverride? = null

    fun setStateChangedListener(listener: (() -> Unit)?) {
        onStateChangedCallback = listener
    }

    fun invalidateCache() {
        lastObservedPackage = null
    }

    fun onForegroundPackageChanged(rawPackage: String) {
        val pkg = rawPackage.trim()
        if (!ValidationAndMath.isValidPackageName(pkg)) return

        val settings = settingsRepository.settings.value
        if (!settings.watcherEnabled) return

        val activeDynamic = RuntimeStateHolder.state.value.activeDynamicProfile
        if (activeDynamic != null && isTransientOverlayPackage(pkg)) {
            return
        }

        val sameAsLast = pkg == lastObservedPackage
        lastObservedPackage = pkg

        if (sameAsLast) {
            val pending = debounceJob?.isActive == true
            val alreadyApplied = appliedOverride?.packageName == pkg
            val profile = profileRepository.profiles.value[pkg]
            val noOverrideNeeded = (profile == null || profile.mode != ResolutionMode.DYNAMIC_DISPLAY) &&
                activeDynamic == null
            if (pending || alreadyApplied || noOverrideNeeded) {
                return
            }
        }

        RuntimeStateHolder.update { it.copy(currentForegroundPackage = pkg) }

        debounceJob?.cancel()
        val debounceMs = settings.switchDebounceMs.coerceIn(100L, 1500L)
        debounceJob = scope.launch {
            delay(debounceMs)
            applyForPackage(pkg)
        }
    }

    private suspend fun applyForPackage(pkg: String) {
        mutex.withLock {
            val settings = settingsRepository.settings.value
            if (!settings.watcherEnabled) return

            val profile = profileRepository.profiles.value[pkg]
            val currentActive = RuntimeStateHolder.state.value.activeDynamicProfile

            if (profile != null && profile.mode == ResolutionMode.DYNAMIC_DISPLAY) {
                val displayInfo = RuntimeStateHolder.state.value.lastDisplayInfo
                    ?: displayController.getDisplayInfo()

                val (targetW, targetH) = if (displayInfo != null) {
                    ValidationAndMath.normalizeOrientationToPhysical(
                        physicalWidth = displayInfo.physicalWidth,
                        physicalHeight = displayInfo.physicalHeight,
                        targetWidth = profile.customWidth,
                        targetHeight = profile.customHeight
                    )
                } else {
                    ValidationAndMath.clampWidth(profile.customWidth) to
                        ValidationAndMath.clampHeight(profile.customHeight)
                }

                val targetDpi = if (profile.autoDpi && displayInfo != null) {
                    ValidationAndMath.calculateAutoDpi(
                        physicalWidth = displayInfo.physicalWidth,
                        physicalHeight = displayInfo.physicalHeight,
                        physicalDensity = displayInfo.physicalDensity,
                        targetWidth = targetW,
                        targetHeight = targetH
                    )
                } else if (profile.autoDpi) {
                    null
                } else {
                    ValidationAndMath.clampDpi(profile.customDpi)
                }

                val desired = AppliedOverride(
                    packageName = pkg,
                    width = targetW,
                    height = targetH,
                    density = targetDpi
                )
                if (appliedOverride == desired) {
                    return
                }

                val res = displayController.applyDisplayOverride(targetW, targetH, targetDpi)
                if (res.isSuccess) {
                    appliedOverride = desired
                    val refreshed = displayController.getDisplayInfo()
                    RuntimeStateHolder.update {
                        it.copy(
                            activeDynamicProfile = profile.copy(
                                customWidth = targetW,
                                customHeight = targetH
                            ),
                            lastDisplayInfo = refreshed ?: it.lastDisplayInfo
                        )
                    }
                    onStateChangedCallback?.invoke()
                }
            } else if (currentActive != null || appliedOverride != null) {
                displayController.resetDisplay()
                appliedOverride = null
                val refreshed = displayController.getDisplayInfo()
                RuntimeStateHolder.update {
                    it.copy(
                        activeDynamicProfile = null,
                        lastDisplayInfo = refreshed ?: it.lastDisplayInfo
                    )
                }
                onStateChangedCallback?.invoke()
            }
        }
    }

    suspend fun onScreenOff() {
        debounceJob?.cancel()
        val settings = settingsRepository.settings.value
        if (!settings.resetOnScreenOff) return
        if (RuntimeStateHolder.state.value.activeDynamicProfile == null && appliedOverride == null) return
        forceResetNow()
    }

    suspend fun forceResetNow() {
        debounceJob?.cancel()
        lastObservedPackage = null
        appliedOverride = null
        mutex.withLock {
            displayController.resetDisplay()
            val refreshed = displayController.getDisplayInfo()
            RuntimeStateHolder.update {
                it.copy(
                    activeDynamicProfile = null,
                    lastDisplayInfo = refreshed ?: it.lastDisplayInfo
                )
            }
            onStateChangedCallback?.invoke()
        }
    }

    private fun isTransientOverlayPackage(pkg: String): Boolean {
        if (pkg in baseIgnoredPackages) return true
        val imm = runCatching {
            context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        }.getOrNull() ?: return false
        return runCatching {
            imm.enabledInputMethodList.any { it.packageName == pkg }
        }.getOrDefault(false)
    }

    fun clearActiveProfileIfMatches(packageName: String): AppProfile? {
        val current = RuntimeStateHolder.state.value.activeDynamicProfile
        return if (current?.packageName == packageName) current else null
    }
}
