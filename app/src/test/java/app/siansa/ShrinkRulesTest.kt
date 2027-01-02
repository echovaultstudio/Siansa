package app.siansa

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The release build's R8 rules (issue #1750): Google Play wants library code renamed (obfuscated), and Siansa's
 * own names must stay so stack traces in the logs are readable, while its code is optimised like the rest.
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

    /** -keepnames would keep the names as well, but switches the optimising off for all of Siansa's code. */
    @Test
    fun siansaKeepsItsNamesAndIsOptimised() {
        assertTrue(
            "Siansa's classes and methods must keep their names for readable stack traces, and R8 may optimise them",
            has("-keep,allowshrinking,allowoptimization class app.siansa.** { *; }"),
        )
        assertFalse("-keepnames stops R8 from optimising Siansa's code", rules.any { it.startsWith("-keepnames class app.siansa.**") })
    }

    /** Folded into the callback's own class, whose name is short and new with each build, a crash would lose its place. */
    @Test
    fun callbacksStayInSiansasClasses() {
        assertTrue(
            "What a callback does must stay a method of Siansa's own class",
            has("-keepclassmembers,allowshrinking class app.siansa.** { *** *\$lambda\$*(...); }"),
        )
    }

    @Test
    fun stackTracesKeepLineNumbers() {
        val attributes = rules.filter { it.startsWith("-keepattributes") }.joinToString(",")
        assertTrue(attributes.contains("SourceFile"))
        assertTrue(attributes.contains("LineNumberTable"))
    }

    private fun has(rule: String) = rules.any { it.replace(Regex("\\s+"), " ") == rule }
}
