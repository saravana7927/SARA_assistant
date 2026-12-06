package com.saravana.assistant.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.pow

class ThemeEnforcementTest {

    @Test
    fun `no hardcoded Color hex or named Color constants outside Color kt`() {
        val sourceRoot = locateSourceRoot()
        val forbiddenRegex = Regex(
            """Color\s*\(\s*0x|Color\.(Red|Blue|White|Black|Green|Yellow|Cyan|Magenta|Gray|LightGray|DarkGray|Transparent)\b""",
            RegexOption.IGNORE_CASE
        )

        val violations = mutableListOf<String>()
        sourceRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filterNot { it.invariantSeparatorsPath.endsWith("ui/theme/Color.kt") }
            .forEach { file ->
                file.readLines().forEachIndexed { index, line ->
                    val match = forbiddenRegex.find(line)
                    if (match != null) {
                        violations.add("${file.name}:${index + 1}: ${match.value} in `${line.trim()}`")
                    }
                }
            }

        assertTrue(
            "Hard-coded colors found outside Color.kt:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    @Test
    fun `text on background pairs in light and dark themes meet 4_5_to_1 contrast`() {
        val pairs = listOf(
            "Light onBackground on background" to (LightColorScheme.onBackground to LightColorScheme.background),
            "Light onSurface on surface" to (LightColorScheme.onSurface to LightColorScheme.surface),
            "Light onSurfaceVariant on surface" to (LightColorScheme.onSurfaceVariant to LightColorScheme.surface),
            "Light onSurfaceVariant on background" to (LightColorScheme.onSurfaceVariant to LightColorScheme.background),
            "Light onSurfaceVariant on surfaceVariant" to (LightColorScheme.onSurfaceVariant to LightColorScheme.surfaceVariant),
            "Light onPrimary on primary" to (LightColorScheme.onPrimary to LightColorScheme.primary),
            "Light onSecondary on secondary" to (LightColorScheme.onSecondary to LightColorScheme.secondary),
            "Light onError on error" to (LightColorScheme.onError to LightColorScheme.error),
            "Dark onBackground on background" to (DarkColorScheme.onBackground to DarkColorScheme.background),
            "Dark onSurface on surface" to (DarkColorScheme.onSurface to DarkColorScheme.surface),
            "Dark onSurfaceVariant on surface" to (DarkColorScheme.onSurfaceVariant to DarkColorScheme.surface),
            "Dark onSurfaceVariant on background" to (DarkColorScheme.onSurfaceVariant to DarkColorScheme.background),
            "Dark onSurfaceVariant on surfaceVariant" to (DarkColorScheme.onSurfaceVariant to DarkColorScheme.surfaceVariant),
            "Dark onPrimary on primary" to (DarkColorScheme.onPrimary to DarkColorScheme.primary),
            "Dark onSecondary on secondary" to (DarkColorScheme.onSecondary to DarkColorScheme.secondary),
            "Dark onError on error" to (DarkColorScheme.onError to DarkColorScheme.error)
        )

        val failures = mutableListOf<String>()
        for ((label, colors) in pairs) {
            val (fg, bg) = colors
            val ratio = contrastRatio(fg, bg)
            if (ratio < MIN_CONTRAST_AA) {
                failures.add("$label = ${"%.2f".format(ratio)}:1 (needs >= 4.50:1)")
            }
        }

        assertTrue(
            "Contrast check failed for:\n${failures.joinToString("\n")}",
            failures.isEmpty()
        )
    }

    private fun locateSourceRoot(): File {
        val candidates = listOf(
            File("src/main/java/com/saravana/assistant"),
            File("app/src/main/java/com/saravana/assistant")
        )
        return candidates.firstOrNull { it.exists() && it.isDirectory }
            ?: error("Could not locate source root from ${File(".").absolutePath}")
    }

    private fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        fun linearize(channel: Float): Double {
            val c = channel.toDouble()
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        val r = linearize(color.red)
        val g = linearize(color.green)
        val b = linearize(color.blue)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    companion object {
        private const val MIN_CONTRAST_AA = 4.5
    }
}
