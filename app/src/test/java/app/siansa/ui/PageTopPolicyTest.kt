package app.siansa.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The pages with no picture of their own have the wash at their top that the Design lab's Page tops sets: Home, Your
 * Library, the Portal's Your Sound, and every page in [Screen]. Nothing on them is laid over it.
 */
class PageTopPolicyTest {
    private val ui = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).first { it.isDirectory }

    /** The code of [function] in [file], to its closing brace. */
    private fun code(file: String, function: String): String {
        val text = File(ui, file).readText()
        assertTrue("$function is in $file", "fun $function(" in text)
        return text.substringAfter("fun $function(").substringBefore("\n}\n")
    }

    @Test fun thePagesWithoutAPictureHaveTheWash() {
        listOf("Common.kt" to "Screen", "HomeScreen.kt" to "HomeScreen", "YourLibrary.kt" to "YourLibraryScreen", "PortalScreen.kt" to "YourSoundPanel").forEach { (file, page) ->
            assertTrue("$page draws PageTopWash", "PageTopWash()" in code(file, page))
        }
    }

    @Test fun discoverLeavesSearchsWashInSight() {
        assertTrue("DiscoverBody fills no background over Search's wash", ".background(" !in code("ArtistDiscovery.kt", "DiscoverBody"))
    }
}
