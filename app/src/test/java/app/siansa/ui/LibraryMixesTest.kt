package app.siansa.ui

import app.siansa.data.Mix
import app.siansa.data.Song
import app.siansa.net.BeatsMixes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Your Library's mixes are Home's (the owner, 1 Dec: "I have my settings set to show siansa beats mixes. But when I go to
 * my library mixes it shows the vibes mixes and doesn't show the more of you mixes"; "Hide phone mixes when siansa
 * beats is on").
 */
class LibraryMixesTest {
    private val today = "2026-12-01"
    private fun kept(id: String, selector: String, date: String = today, at: Long = 10, title: String = id) =
        Mix(id, selector, date, title, "", "", listOf(Song("s-$id", "Song", coverArt = "c-$id")), at, aiNamed = false)
    private fun beats(id: String, name: String, songs: Int = 3, people: List<BeatsMixes.Person> = emptyList()) =
        BeatsMixes.BeatsMix(id, name, "", false, emptyList(), emptyList(), null, (1..songs).map { "$id-$it" }, 0, people = people)
    private val phone = listOf(
        kept("morning-today", "morning", title = "Morning mix"),
        kept("cooking-old", "cooking", "2026-11-25", title = "Cooking"),
        kept("sound", "you-sound", title = "Your sound"),
        kept("repeat", "you-repeat", title = "On repeat"),
        kept("beats-deep-1", "beats-deep", "2026-11-30", title = "Deep cuts"),
    )
    private val answer = BeatsMixes.Shelves(part = "evening", said = "evening", based = "", basis = "slot", daylight = null, askedAt = 1000L, shelves = listOf(
        BeatsMixes.Shelf("now", "Your evening", "", listOf(beats("now-1", "Static hum"))),
        BeatsMixes.Shelf("daily", "Made for you", "", listOf(beats("daily-1", "Loud ones", songs = 40))),
        BeatsMixes.Shelf("more", "More of you", "", listOf(beats("repeat", "On repeat"), beats("rediscover", "Rediscover"), beats("sound", "Your sound"),
            beats("forgotten", "Forgotten artists", people = listOf(BeatsMixes.Person("A", 9, 1, "s1"))))),
    ))

    @Test fun withSiansaBeatsItsMixesAsItHasThemAndTodaysMix() {
        val got = libraryMixes(phone, answer, beatsOn = true, today = today, covers = mapOf("now-1" to "cover-now"))
        // Today's mix is still the phone's; the phone's own others and its earlier vibes aren't listed.
        assertEquals(listOf("Morning mix", "Static hum", "Loud ones", "On repeat", "Rediscover", "Your sound"), got.map { it.title })
        // Each under its row on Home, and said so; not "Vibe".
        assertEquals(listOf("Today", "For now", "Made for you", "More of you", "More of you", "More of you"), got.map { it.tag })
        assertEquals("Mix · Made for you · 40 songs", got[2].subtitle)
        // Opened or not: by its kind, which opens the newest one. One kept here already isn't there twice.
        assertEquals("latest/beats-rediscover", got[4].route)
        assertEquals(1, got.count { it.title == "On repeat" })
        assertEquals("cover-now", got[1].cover)
        // Under Recents, in Siansa Beats' order.
        assertEquals(got.drop(1), got.drop(1).sortedByDescending { it.at })
        assertTrue(got.all { it.today })
    }

    @Test fun whileSiansaBeatsCantBeReachedItsMixesKeptHere() {
        val got = libraryMixes(phone, null, beatsOn = true, today = today)
        assertEquals(listOf("Morning mix" to "Today", "Deep cuts" to "More of you"), got.map { it.title to it.tag })
        assertEquals("mix/beats-deep-1", got[1].route)
    }

    @Test fun withThePhoneMakingThemItsOwnAndNoneOfSiansaBeats() {
        val got = libraryMixes(phone, answer, beatsOn = false, today = today)
        assertEquals(listOf("Morning mix" to "Vibes", "Cooking" to "Vibes", "Your sound" to "Made for you", "On repeat" to "Made for you"), got.map { it.title to it.tag })
        assertEquals(listOf(true, false, true, true), got.map { it.today })
        assertEquals("c-sound", got[2].cover)
    }

    /** The owner, 1 Dec: "Not all mixes show a cover". */
    @Test fun aMixsCoverIsTheFirstOfItsSongsThatHasOne() {
        assertEquals("c3", firstCover(listOf(null, "", "c3", "c4")))
        assertEquals(null, firstCover(listOf(null, null)))
        val mix = Mix("m", "morning", today, "Morning mix", "", "", listOf(Song("a", "A"), Song("b", "B", coverArt = "cb")), 10, aiNamed = false)
        assertEquals("cb", libraryMixes(listOf(mix), null, beatsOn = false, today = today).single().cover)
    }

    /** None of a mix's songs in the phone's copy: its first song's cover from the server, asked once, not offline. */
    @Test fun aCoverTheLibraryHasntGotIsAskedOfTheServerOnce() = kotlinx.coroutines.runBlocking {
        var asked = 0
        assertEquals(null, serverCover("s-off", offline = true) { asked++; "c" })
        assertEquals("al-1", serverCover("s-1", offline = false) { asked++; "al-1" })
        assertEquals("al-1", serverCover("s-1", offline = false) { asked++; "other" })
        assertEquals(null, serverCover("s-none", offline = false) { asked++; throw IllegalStateException("gone") })
        assertEquals(2, asked)
    }

    @Test fun aKeptMixSaysItsRow() {
        assertEquals(listOf("For now", "Made for you", "More of you", "More of you"), listOf("now-2", "daily-1", "repeat", "sound").map(::beatsRow))
        assertTrue(LIBRARY_MIX_TAGS.containsAll(listOf("Today", "For now", "Made for you", "More of you", "Vibes", "Earlier")))
    }
}
