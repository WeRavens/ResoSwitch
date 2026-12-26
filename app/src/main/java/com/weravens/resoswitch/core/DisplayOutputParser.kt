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

    fun parseAnglePackages(rawPkgs: String, rawValues: String): List<String> {
        val pkgs = cleanSettingsCsv(rawPkgs)
        val vals = cleanSettingsCsv(rawValues)
        val result = mutableListOf<String>()
        for (i in pkgs.indices) {
            val pkg = pkgs[i]
            val value = vals.getOrNull(i) ?: continue
            if (value.equals("angle", ignoreCase = true) && ValidationAndMath.isValidPackageName(pkg)) {
                result += pkg
            }
        }
        return result
    }

    fun updateAngleSelection(
        rawPkgs: String,
        rawValues: String,
        targetPkg: String,
        enableAngle: Boolean
    ): Pair<String, String> {
        val existingPkgs = cleanSettingsCsv(rawPkgs)
        val existingVals = cleanSettingsCsv(rawValues)
        val entries = linkedMapOf<String, String>()
        for (i in existingPkgs.indices) {
            val pkg = existingPkgs[i]
            val value = existingVals.getOrNull(i) ?: continue
            if (ValidationAndMath.isValidPackageName(pkg) && value.isNotEmpty()) {
                entries[pkg] = value
            }
        }
        if (enableAngle && ValidationAndMath.isValidPackageName(targetPkg)) {
            entries[targetPkg] = "angle"
        } else {
            entries.remove(targetPkg)
        }
        return entries.keys.joinToString(",") to entries.values.joinToString(",")
    }

    private fun cleanSettingsCsv(raw: String): List<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true)) return emptyList()
        return trimmed.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun parseSurfaceFlingerBackend(rawLine: String): String {
        return rawLine.trim().trim('-').trim()
    }

    fun parseIntAfterEquals(rawLine: String): Int {
        val idx = rawLine.indexOf('=')
        if (idx < 0) return 0
        return rawLine.substring(idx + 1).trim().toIntOrNull() ?: 0
    }
}
