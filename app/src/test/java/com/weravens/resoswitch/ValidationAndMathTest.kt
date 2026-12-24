package com.weravens.resoswitch

import com.weravens.resoswitch.core.ValidationAndMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidationAndMathTest {

    @Test
    fun packageNameValidationAcceptsValidAndRejectsInjection() {
        assertTrue(ValidationAndMath.isValidPackageName("com.weravens.resoswitch"))
        assertTrue(ValidationAndMath.isValidPackageName("com.miHoYo.GenshinImpact"))
        assertTrue(ValidationAndMath.isValidPackageName("org.telegram.messenger_beta"))

        assertFalse(ValidationAndMath.isValidPackageName(""))
        assertFalse(ValidationAndMath.isValidPackageName("com"))
        assertFalse(ValidationAndMath.isValidPackageName("com.foo; rm -rf /"))
        assertFalse(ValidationAndMath.isValidPackageName("com.foo && id"))
        assertFalse(ValidationAndMath.isValidPackageName("com.foo`id`"))
        assertFalse(ValidationAndMath.isValidPackageName("com.foo$(id)"))
        assertFalse(ValidationAndMath.isValidPackageName("com.foo bar"))
        assertFalse(ValidationAndMath.isValidPackageName("com..foo"))
    }

    @Test
    fun downscaleNormalizationAndChangeIdsAreComplete() {
        assertEquals(30, ValidationAndMath.normalizeDownscalePercent(10))
        assertEquals(90, ValidationAndMath.normalizeDownscalePercent(99))
        assertEquals(75, ValidationAndMath.normalizeDownscalePercent(73))
        assertEquals(75, ValidationAndMath.normalizeDownscalePercent(77))
        assertEquals(50, ValidationAndMath.normalizeDownscalePercent(50))

        assertEquals(13, ValidationAndMath.DOWNSCALE_CHANGES.size)
        for (pct in 30..90 step 5) {
            val change = ValidationAndMath.downscaleChangeFor(pct)
            assertEquals("DOWNSCALE_$pct", change.name)
            assertTrue(change.changeId > 0L)
        }
        assertEquals(273564678L, ValidationAndMath.CHANGE_ID_DOWNSCALED_INVERSE)
        assertEquals(189969779L, ValidationAndMath.downscaleChangeFor(75).changeId)
        assertEquals(176926771L, ValidationAndMath.downscaleChangeFor(60).changeId)
        assertEquals(176926741L, ValidationAndMath.downscaleChangeFor(50).changeId)
        assertEquals(189969782L, ValidationAndMath.downscaleChangeFor(45).changeId)
        assertEquals(189970038L, ValidationAndMath.downscaleChangeFor(40).changeId)
        assertEquals(189969749L, ValidationAndMath.downscaleChangeFor(35).changeId)
        assertEquals("0.75", ValidationAndMath.formatGameOverlayScale(75))
        assertEquals("0.50", ValidationAndMath.formatGameOverlayScale(50))

        assertEquals(75, ValidationAndMath.effectiveNativeScalePercent(75, false))
        assertEquals(111, ValidationAndMath.effectiveNativeScalePercent(90, true))
        assertEquals(125, ValidationAndMath.effectiveNativeScalePercent(80, true))
        assertEquals(133, ValidationAndMath.effectiveNativeScalePercent(75, true))
        assertEquals(200, ValidationAndMath.effectiveNativeScalePercent(50, true))
        assertEquals(333, ValidationAndMath.effectiveNativeScalePercent(30, true))

        assertFalse(ValidationAndMath.isHighGpuLoadUpscale(65, true))
        assertTrue(ValidationAndMath.isHighGpuLoadUpscale(60, true))
        assertFalse(ValidationAndMath.isHighGpuLoadUpscale(50, false))
    }

    @Test
    fun autoDpiAndProportionalHeightWorkForCommonPhones() {
        val dpi720 = ValidationAndMath.calculateAutoDpi(1080, 2400, 440, 720, 1600)
        assertEquals(293, dpi720)

        val dpiClampedLow = ValidationAndMath.calculateAutoDpi(1440, 3120, 560, 100, 200)
        assertEquals(ValidationAndMath.MIN_DPI, dpiClampedLow)

        val dpiClampedHigh = ValidationAndMath.calculateAutoDpi(1080, 2400, 440, 3240, 7200)
        assertEquals(ValidationAndMath.MAX_DPI, dpiClampedHigh)

        val h1080 = ValidationAndMath.calculateProportionalHeight(1080, 2400, 720)
        assertEquals(1600, h1080)
        assertEquals(0, h1080 % 2)

        val h1440 = ValidationAndMath.calculateProportionalHeight(1440, 3120, 1080)
        assertEquals(2340, h1440)
        assertEquals(0, h1440 % 2)
    }

    @Test
    fun orientationNormalizationMatchesPhysicalNaturalOrientation() {
        assertEquals(720 to 1600, ValidationAndMath.normalizeOrientationToPhysical(1080, 2400, 720, 1600))
        assertEquals(720 to 1600, ValidationAndMath.normalizeOrientationToPhysical(1080, 2400, 1600, 720))
        assertEquals(1600 to 720, ValidationAndMath.normalizeOrientationToPhysical(2400, 1080, 720, 1600))
    }

    @Test
    fun dynamicPresetsCover1080pAnd1440pDisplays() {
        val fhdPresets = ValidationAndMath.buildDynamicPresets(1080, 2400, 440)
        assertTrue(fhdPresets.any { it.label == "50%" && it.width == 540 && it.height == 1200 })
        assertTrue(fhdPresets.any { it.label == "720p" && it.width == 720 && it.height == 1600 })
        assertTrue(fhdPresets.any { it.label == "125%" && it.width == 1350 && it.height == 3000 })
        assertTrue(fhdPresets.none { it.label == "1080p" })

        val qhdPresets = ValidationAndMath.buildDynamicPresets(1440, 3120, 560)
        assertTrue(qhdPresets.any { it.width == 720 && it.height == 1560 })
        assertTrue(qhdPresets.any { it.width == 1080 && it.height == 2340 })
        assertTrue(qhdPresets.all { it.dpi in ValidationAndMath.MIN_DPI..ValidationAndMath.MAX_DPI })
    }
}
