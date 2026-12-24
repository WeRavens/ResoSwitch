package com.weravens.resoswitch.core

import com.weravens.resoswitch.data.model.DisplayInfo

object DisplayOutputParser {
    private val PHYSICAL_SIZE_REGEX = Regex("""Physical size:\s*(\d+)x(\d+)""", RegexOption.IGNORE_CASE)
    private val OVERRIDE_SIZE_REGEX = Regex("""Override size:\s*(\d+)x(\d+)""", RegexOption.IGNORE_CASE)
    private val PHYSICAL_DENSITY_REGEX = Regex("""Physical density:\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val OVERRIDE_DENSITY_REGEX = Regex("""Override density:\s*(\d+)""", RegexOption.IGNORE_CASE)

    private val FOCUSED_APP_REGEX = Regex("""mFocusedApp=ActivityRecord\{[^}]*?\s+([a-zA-Z0-9._]+)/""")
    private val TOP_RESUMED_REGEX = Regex("""topResumedActivity=ActivityRecord\{[^}]*?\s+([a-zA-Z0-9._]+)/""")
    private val M_RESUMED_REGEX = Regex("""mResumedActivity:\s*ActivityRecord\{[^}]*?\s+([a-zA-Z0-9._]+)/""")
    private val RESUMED_REGEX = Regex("""\bResumedActivity:\s*ActivityRecord\{[^}]*?\s+([a-zA-Z0-9._]+)/""")
    private val CURRENT_FOCUS_REGEX = Regex("""mCurrentFocus=Window\{[^}]*?\s+([a-zA-Z0-9._]+)/""")

    private val IGNORED_FOCUS_TOKENS = setOf(
        "null",
        "StatusBar",
        "NotificationShade",
        "PopupWindow",
        "AssistPreviewPanel",
        "NavigationBar",
        "EdgeBackGestureHandler"
    )

    fun parseWmOutput(sizeOutput: String, densityOutput: String): DisplayInfo? {
        val physSizeMatch = PHYSICAL_SIZE_REGEX.find(sizeOutput) ?: return null
        val physW = physSizeMatch.groupValues[1].toIntOrNull() ?: return null
        val physH = physSizeMatch.groupValues[2].toIntOrNull() ?: return null

        val overrideSizeMatch = OVERRIDE_SIZE_REGEX.find(sizeOutput)
        val overrideW = overrideSizeMatch?.groupValues?.get(1)?.toIntOrNull()
        val overrideH = overrideSizeMatch?.groupValues?.get(2)?.toIntOrNull()

        val physDensityMatch = PHYSICAL_DENSITY_REGEX.find(densityOutput) ?: return null
        val physDpi = physDensityMatch.groupValues[1].toIntOrNull() ?: return null

        val overrideDensityMatch = OVERRIDE_DENSITY_REGEX.find(densityOutput)
        val overrideDpi = overrideDensityMatch?.groupValues?.get(1)?.toIntOrNull()

        return DisplayInfo(
            physicalWidth = physW,
            physicalHeight = physH,
            overrideWidth = overrideW,
            overrideHeight = overrideH,
            physicalDensity = physDpi,
            overrideDensity = overrideDpi
        )
    }

    fun parseForegroundPackage(dumpsysOutput: String): String? {
        val regexes = listOf(
            FOCUSED_APP_REGEX,
            TOP_RESUMED_REGEX,
            M_RESUMED_REGEX,
            RESUMED_REGEX,
            CURRENT_FOCUS_REGEX
        )

        for (regex in regexes) {
            for (match in regex.findAll(dumpsysOutput)) {
                val candidate = match.groupValues[1].trim()
                if (candidate in IGNORED_FOCUS_TOKENS) continue
                // Skip pure window names inside mCurrentFocus like "Window{... u0 StatusBar}"
                if (ValidationAndMath.isValidPackageName(candidate)) {
                    return candidate
                }
            }
        }
        return null
    }
}
