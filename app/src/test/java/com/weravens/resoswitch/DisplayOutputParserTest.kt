package com.weravens.resoswitch

import com.weravens.resoswitch.core.DisplayOutputParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DisplayOutputParserTest {

    @Test
    fun parsesPhysicalOnlyWmOutput() {
        val info = DisplayOutputParser.parseWmOutput(
            sizeOutput = "Physical size: 1080x2400\n",
            densityOutput = "Physical density: 440\n"
        )
        assertNotNull(info)
        assertEquals(1080, info!!.physicalWidth)
        assertEquals(2400, info.physicalHeight)
        assertNull(info.overrideWidth)
        assertNull(info.overrideHeight)
        assertEquals(440, info.physicalDensity)
        assertNull(info.overrideDensity)
        assertEquals(false, info.hasOverride)
    }

    @Test
    fun parsesOverrideWmOutputAndHandlesMalformedInput() {
        val info = DisplayOutputParser.parseWmOutput(
            sizeOutput = "Physical size: 1440x3120\nOverride size: 1080x2340\n",
            densityOutput = "Physical density: 560\nOverride density: 420\n"
        )
        assertNotNull(info)
        assertEquals(1080, info!!.activeWidth)
        assertEquals(2340, info.activeHeight)
        assertEquals(420, info.activeDensity)
        assertEquals(true, info.hasOverride)

        assertNull(DisplayOutputParser.parseWmOutput("unknown output", "Physical density: 440"))
        assertNull(DisplayOutputParser.parseWmOutput("Physical size: 1080x2400", "no density"))
    }

    @Test
    fun parsesForegroundPackageAcrossAndroidVersions() {
        val focusedAppSample = """
            mCurrentFocus=Window{a1b2c3d u0 NotificationShade}
            mFocusedApp=ActivityRecord{9f8e7d6 u0 com.miHoYo.GenshinImpact/com.miHoYo.GetMobileInfo.MainActivity t42}
        """.trimIndent()
        assertEquals("com.miHoYo.GenshinImpact", DisplayOutputParser.parseForegroundPackage(focusedAppSample))

        val topResumedSample = """
            topResumedActivity=ActivityRecord{12345 u0 com.tencent.ig/com.epicgames.ue4.GameActivity t99}
        """.trimIndent()
        assertEquals("com.tencent.ig", DisplayOutputParser.parseForegroundPackage(topResumedSample))

        val mResumedSample = """
            mResumedActivity: ActivityRecord{abc123 u0 org.ppsspp.ppsspp/.PpssppActivity t12}
        """.trimIndent()
        assertEquals("org.ppsspp.ppsspp", DisplayOutputParser.parseForegroundPackage(mResumedSample))

        val resumedSample = """
            ResumedActivity: ActivityRecord{def456 u0 com.android.chrome/com.google.android.apps.chrome.Main t7}
        """.trimIndent()
        assertEquals("com.android.chrome", DisplayOutputParser.parseForegroundPackage(resumedSample))

        val currentFocusSample = """
            mCurrentFocus=Window{556677 u0 com.spotify.music/com.spotify.music.MainActivity}
        """.trimIndent()
        assertEquals("com.spotify.music", DisplayOutputParser.parseForegroundPackage(currentFocusSample))

        val ignoredSample = """
            mCurrentFocus=null
            mCurrentFocus=Window{112233 u0 StatusBar}
            mCurrentFocus=Window{445566 u0 NotificationShade}
        """.trimIndent()
        assertNull(DisplayOutputParser.parseForegroundPackage(ignoredSample))
    }
}
