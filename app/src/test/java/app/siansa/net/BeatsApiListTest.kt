package app.siansa.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * `docs/api.md` lists every call the app makes to Siansa Beats: a call in the code that isn't in its Siansa Beats section
 * fails here, and so does one listed there that the code no longer makes.
 */
class BeatsApiListTest {
    private fun root(): File = listOf(File("."), File("..")).firstOrNull { File(it, "docs/api.md").isFile }
        ?: throw AssertionError("docs/api.md not found from ${File(".").absolutePath}")

    /** The phone's and the TV's code, without its comments. */
    private fun code(): String {
        val files = listOf("app/src/main/java", "tv/src/main/java").map { File(root(), it) }
            .flatMap { it.walkTopDown().filter { f -> f.extension == "kt" } }
        assertTrue("found the app's code", files.size > 200)
        return files.joinToString("\n") { withoutComments(it.readText()) }
    }

    /** Only whole lines and `/* */` blocks that start a line: a `//` further on may be an address in a string. */
    private fun withoutComments(text: String): String {
        var inBlock = false
        return text.lines().filter { line ->
            val start = line.trimStart()
            val comment = inBlock || start.startsWith("//") || start.startsWith("/*")
            if (start.startsWith("/*")) inBlock = true
            if (inBlock && line.contains("*/")) inBlock = false
            !comment
        }.joinToString("\n")
    }

    /** Siansa Beats' paths in [code]: its own, and the plugin's ("PLUGIN_PREFIX + "api/genre""), asked as its own ([BeatsApi.fromPlugin]). */
    private fun asked(code: String): Set<String> {
        val own = Regex(""""/(api/(?:v1|tv)/[a-z0-9/-]*[a-z0-9])(?=["?$ ])""").findAll(code).map { "/" + it.groupValues[1] }
        val plugins = Regex("""(?:PLUGIN_PREFIX \+ "|"/plugins/(?:siansa_beats|\$\{ProfileStore\.PLUGIN_NAME\})/)api/([a-z0-9/-]+)"""").findAll(code)
            .map { it.groupValues[1] }.filter { it != "health" }.map { "/api/v1/$it" }
        val covers = Regex(""""(api/mixes/cover/)"""").findAll(code).map { "/" + it.groupValues[1] + "{key}" }
        return (own + plugins + covers).toSet() - BeatsSound.PREFIX
    }

    /** AudioMuse-AI's paths the app asks, which Siansa Beats answers under its own names ([BeatsSound.where]). */
    private val sounds = mapOf(
        "/api/similar_tracks" to "/api/v1/sound/similar",
        "/api/find_path" to "/api/v1/sound/path",
        "/api/alchemy" to "/api/v1/sound/blend",
        "/api/mood_centroids" to "/api/v1/sound/moods",
        "/api/sonic_fingerprint/generate" to "/api/v1/sound/yours",
        "/api/sync" to "/api/v1/sound/songs",
        "/api/clap/search" to "/api/v1/sound/search",
        "/api/clap/concepts" to "/api/v1/sound/concepts",
    )

    private fun section(title: String): String =
        File(root(), "docs/api.md").readText().substringAfter("\n## $title\n", "").substringBefore("\n## ")

    private fun listed(section: String): Set<String> =
        Regex("""`(?:GET|POST|DELETE) (/api/[^`? ]+)""").findAll(section.lines().filter { it.startsWith("|") }.joinToString("\n"))
            .map { it.groupValues[1] }.toSet()

    @Test fun everyCallIsListedAndEveryListedCallIsMade() {
        val made = asked(code()) + sounds.values
        val listed = listed(section("Siansa Beats"))
        assertTrue("found the calls: $made", made.size > 35)
        assertEquals("Calls to Siansa Beats missing from docs/api.md, Siansa Beats", emptySet<String>(), made - listed)
        assertEquals("Listed in docs/api.md, Siansa Beats, but no longer made", emptySet<String>(), listed - made)
    }

    @Test fun everySoundCallIsKnownHere() {
        val api = Regex(""""(/api/[a-z_/]+)"""").findAll(File(root(), "app/src/main/java/app/siansa/net/AudioMuseApi.kt").readText())
            .map { it.groupValues[1] }.toSet()
        assertEquals("AudioMuse-AI's calls: say in this test which of Siansa Beats' answers each one is", sounds.keys, api)
        assertEquals("AudioMuse-AI's calls in docs/api.md", sounds.keys, listed(section("AudioMuse-AI")))
    }

    @Test fun aCallIsFoundHoweverItsWritten() {
        val code = withoutComments(
            """
            /** Not a call: "/api/v1/old". */
            // "/api/v1/older"
            get("/api/v1/mixes?user=" + user); get("/api/v1/listens"); get("/api/v1/${'$'}kind")
            const val PATH = PLUGIN_PREFIX + "api/genre"
            const val BAD = "/plugins/${'$'}{ProfileStore.PLUGIN_NAME}/api/bad-blends"
            private const val COVER = "api/mixes/cover/"
            """.trimIndent(),
        )
        assertEquals(
            setOf("/api/v1/mixes", "/api/v1/listens", "/api/v1/genre", "/api/v1/bad-blends", "/api/mixes/cover/{key}"),
            asked(code),
        )
    }
}
