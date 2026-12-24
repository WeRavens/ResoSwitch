package com.weravens.resoswitch.core

import com.weravens.resoswitch.data.model.ResolutionPreset
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class DownscaleChange(
    val name: String,
    val changeId: Long
)

object ValidationAndMath {
    private val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z0-9_]+(\\.[a-zA-Z0-9_]+)+$")

    const val MIN_WIDTH = 320
    const val MAX_WIDTH = 4320
    const val MIN_HEIGHT = 320
    const val MAX_HEIGHT = 7680
    const val MIN_DPI = 120
    const val MAX_DPI = 960
    const val MIN_DOWNSCALE_PERCENT = 30
    const val MAX_DOWNSCALE_PERCENT = 90
    const val DOWNSCALE_STEP = 5

    const val CHANGE_ID_DOWNSCALED = 168419799L
    const val CHANGE_ID_DOWNSCALED_INVERSE = 273564678L

    val DOWNSCALE_CHANGES: Map<Int, DownscaleChange> = linkedMapOf(
        90 to DownscaleChange("DOWNSCALE_90", 182811243L),
        85 to DownscaleChange("DOWNSCALE_85", 189969734L),
        80 to DownscaleChange("DOWNSCALE_80", 176926753L),
        75 to DownscaleChange("DOWNSCALE_75", 189969779L),
        70 to DownscaleChange("DOWNSCALE_70", 176926829L),
        65 to DownscaleChange("DOWNSCALE_65", 189969744L),
        60 to DownscaleChange("DOWNSCALE_60", 176926771L),
        55 to DownscaleChange("DOWNSCALE_55", 189970036L),
        50 to DownscaleChange("DOWNSCALE_50", 176926741L),
        45 to DownscaleChange("DOWNSCALE_45", 189969782L),
        40 to DownscaleChange("DOWNSCALE_40", 189970038L),
        35 to DownscaleChange("DOWNSCALE_35", 189969749L),
        30 to DownscaleChange("DOWNSCALE_30", 189970040L)
    )

    val NATIVE_UPSCALE_BASE_PERCENTS: List<Int> = listOf(90, 85, 80, 75, 70, 65, 60, 55, 50, 45, 40, 35, 30)

    val SUPPORTED_FPS_OPTIONS: List<Int> = listOf(0, 30, 45, 60, 90, 120)

    fun isValidPackageName(pkg: String): Boolean {
        val trimmed = pkg.trim()
        if (trimmed.isEmpty() || trimmed.length > 255) return false
        return PACKAGE_NAME_REGEX.matches(trimmed)
    }

    fun clampWidth(width: Int): Int = width.coerceIn(MIN_WIDTH, MAX_WIDTH)

    fun clampHeight(height: Int): Int = height.coerceIn(MIN_HEIGHT, MAX_HEIGHT)

    fun clampDpi(dpi: Int): Int = dpi.coerceIn(MIN_DPI, MAX_DPI)

    fun normalizeDownscalePercent(percent: Int): Int {
        val clamped = percent.coerceIn(MIN_DOWNSCALE_PERCENT, MAX_DOWNSCALE_PERCENT)
        val rounded = (clamped / DOWNSCALE_STEP.toFloat()).roundToInt() * DOWNSCALE_STEP
        return rounded.coerceIn(MIN_DOWNSCALE_PERCENT, MAX_DOWNSCALE_PERCENT)
    }

    fun downscaleChangeFor(percent: Int): DownscaleChange {
        val normalized = normalizeDownscalePercent(percent)
        return DOWNSCALE_CHANGES.getValue(normalized)
    }

    fun effectiveNativeScaleMultiplier(downscalePercent: Int, upscale: Boolean): Double {
        val normalized = normalizeDownscalePercent(downscalePercent)
        return if (upscale) 100.0 / normalized else normalized / 100.0
    }

    fun effectiveNativeScalePercent(downscalePercent: Int, upscale: Boolean): Int {
        return (effectiveNativeScaleMultiplier(downscalePercent, upscale) * 100.0).roundToInt()
    }

    fun isHighGpuLoadUpscale(downscalePercent: Int, upscale: Boolean): Boolean {
        return upscale && normalizeDownscalePercent(downscalePercent) <= 60
    }

    fun formatGameOverlayScale(percent: Int): String {
        val normalized = normalizeDownscalePercent(percent)
        val value = normalized / 100.0
        return String.format(java.util.Locale.US, "%.2f", value)
    }

    fun calculateAutoDpi(
        physicalWidth: Int,
        physicalHeight: Int,
        physicalDensity: Int,
        targetWidth: Int,
        targetHeight: Int
    ): Int {
        val physShort = min(physicalWidth, physicalHeight).coerceAtLeast(1)
        val targetShort = min(targetWidth, targetHeight).coerceAtLeast(1)
        val scaled = (physicalDensity.toDouble() * targetShort.toDouble() / physShort.toDouble()).roundToInt()
        return clampDpi(scaled)
    }

    fun calculateProportionalHeight(
        physicalWidth: Int,
        physicalHeight: Int,
        targetWidth: Int
    ): Int {
        val safePhysW = physicalWidth.coerceAtLeast(1)
        val safePhysH = physicalHeight.coerceAtLeast(1)
        val safeTargetW = clampWidth(targetWidth)
        val rawHeight = (safeTargetW.toDouble() * safePhysH.toDouble() / safePhysW.toDouble()).roundToInt()
        val evenHeight = if (rawHeight % 2 == 0) rawHeight else rawHeight + 1
        return clampHeight(evenHeight)
    }

    fun normalizeOrientationToPhysical(
        physicalWidth: Int,
        physicalHeight: Int,
        targetWidth: Int,
        targetHeight: Int
    ): Pair<Int, Int> {
        val physPortrait = physicalHeight >= physicalWidth
        val targetPortrait = targetHeight >= targetWidth
        val w = clampWidth(targetWidth)
        val h = clampHeight(targetHeight)
        return if (physPortrait == targetPortrait) {
            w to h
        } else {
            val swappedW = clampWidth(h)
            val swappedH = clampHeight(w)
            swappedW to swappedH
        }
    }

    private fun roundToEven(value: Double): Int {
        val rounded = value.roundToInt()
        return if (rounded % 2 == 0) rounded else rounded + 1
    }

    fun buildDynamicPresets(
        physicalWidth: Int,
        physicalHeight: Int,
        physicalDensity: Int
    ): List<ResolutionPreset> {
        val isPortrait = physicalHeight >= physicalWidth
        val shortEdge = min(physicalWidth, physicalHeight).coerceAtLeast(1)
        val longEdge = max(physicalWidth, physicalHeight).coerceAtLeast(1)
        val aspect = longEdge.toDouble() / shortEdge.toDouble()

        fun makePreset(label: String, subtitle: String, targetShort: Int): ResolutionPreset {
            val s = roundToEven(targetShort.toDouble())
            val l = roundToEven(s * aspect)
            val (w, h) = if (isPortrait) s to l else l to s
            val cw = clampWidth(w)
            val ch = clampHeight(h)
            val dpi = calculateAutoDpi(physicalWidth, physicalHeight, physicalDensity, cw, ch)
            return ResolutionPreset(label, subtitle, cw, ch, dpi)
        }

        val presets = mutableListOf<ResolutionPreset>()
        presets += makePreset("50%", "Performa Maksimal", (shortEdge * 0.50).roundToInt())
        presets += makePreset("60%", "Gaming Ringan", (shortEdge * 0.60).roundToInt())

        if (shortEdge != 720) {
            presets += makePreset("720p", "HD Hemat Daya", 720)
        }

        presets += makePreset("75%", "Seimbang", (shortEdge * 0.75).roundToInt())

        if (shortEdge > 960) {
            presets += makePreset("900p", "Tajam & Cepat", 900)
        }

        if (shortEdge != 1080) {
            presets += makePreset("1080p", "Full HD", 1080)
        }

        presets += makePreset("125%", "Supersample", (shortEdge * 1.25).roundToInt())

        return presets
            .distinctBy { "${it.width}x${it.height}" }
            .sortedBy { min(it.width, it.height) }
    }
}
