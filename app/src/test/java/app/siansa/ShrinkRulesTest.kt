package app.siansa

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The release build's R8 rules (issue #1750): Google Play wants library code renamed (obfuscated), and Siansa's
 * own names must stay so stack traces in the logs are readable.
 */
class ShrinkRulesTest {
    private val rules: List<String> by lazy {
        val file = listOf(File("proguard-rules.pro"), File("app/proguard-rules.pro")).firstOrNull { it.isFile }
            ?: error("proguard-rules.pro not found from ${File(".").absolutePath}")
        file.readLines().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }
    }

    @Test
    fun obfuscationIsOn() {
        assertFalse("-dontobfuscate puts Play's obfuscation score at 0%", rules.any { it.startsWith("-dontobfuscate") })
    }

    @Test
    fun siansaKeepsItsNames() {
        assertTrue(
            "Siansa's classes and methods must keep their names for readable stack traces",
            rules.any { it.replace(Regex("\\s+"), " ") == "-keepnames class app.siansa.** { *; }" },
        )
    }

    @Test
    fun stackTracesKeepLineNumbers() {
        val attributes = rules.filter { it.startsWith("-keepattributes") }.joinToString(",")
        assertTrue(attributes.contains("SourceFile"))
        assertTrue(attributes.contains("LineNumberTable"))
    }
}
