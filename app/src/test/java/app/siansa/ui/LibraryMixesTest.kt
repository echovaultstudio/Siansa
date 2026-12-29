package app.siansa.ui

import app.siansa.data.CardNames
import app.siansa.data.HomeSection
import app.siansa.data.Mix
import app.siansa.data.PictureStyle
import app.siansa.data.Song
import app.siansa.mix.CardRow
import app.siansa.net.BeatsCovers
import app.siansa.net.BeatsMixes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Your Library's mixes are Home's ("Hide phone mixes when siansa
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
        val got = libraryMixes(phone, answer, beatsOn = true, today = today, faces = mapOf("now-1" to MixFace("beats-now-1", listOf("cover-now"))))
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

    /** Siansa Beats' own Today's mix (issue #2025) is today's, in place of the one a vibe made earlier that day. */
    @Test fun siansaBeatsTodaysMixIsUnderToday() {
        val kept = phone + kept("beats-today-1", "beats-today", at = 5, title = "Rainy Tuesday evening") + kept("beats-today-0", "beats-today", "2026-11-30", at = 1, title = "Monday evening")
        for (shelves in listOf(answer, null)) {
            val got = libraryMixes(kept, shelves, beatsOn = true, today = today)
            assertEquals(listOf("Rainy Tuesday evening"), got.filter { it.tag == "Today" }.map { it.title })
            assertEquals(0, got.count { it.title == "Monday evening" })
        }
        assertEquals(0, libraryMixes(kept, answer, beatsOn = false, today = today).count { it.title == "Rainy Tuesday evening" })
    }

    /** With Auto update off, or Siansa Beats away, Home still shows the last one: so does Your Library, under Earlier too. */
    @Test fun siansaBeatsLastTodaysMixStaysWhileNoneIsMadeToday() {
        val kept = listOf(kept("beats-today-0", "beats-today", "2026-11-30", title = "Monday evening"), kept("cooking-old", "cooking", "2026-11-25", title = "Cooking"))
        for (shelves in listOf(answer, null)) {
            val got = libraryMixes(kept, shelves, beatsOn = true, today = today)
            assertEquals(listOf("Monday evening" to false), got.filter { it.tag == "Today" }.map { it.title to it.today })
        }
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

    @Test fun aMixsCoverIsTheFirstOfItsSongsThatHasOne() {
        val mix = Mix("m", "morning", today, "Morning mix", "", "", listOf(Song("a", "A"), Song("b", "B", coverArt = "cb")), 10, aiNamed = false)
        assertEquals("cb", libraryMixes(listOf(mix), null, beatsOn = false, today = today).single().cover)
    }

    private val drawn = BeatsCovers.idOf("api/mixes/cover/rediscover?user=max&v=1", named = true)!!

    /** Rediscover showed its first album here, and three artists on its page. */
    @Test fun aSiansaBeatsMixHasTheCoverSiansaBeatsDrew() {
        val shown = shownOnHome(CardRow(), drawn)
        assertEquals(MixPictures.Shown(PictureStyle.BEATS, drawn, named = true), shown)
        assertEquals(drawn, mixPageCover(MixFace("face-1", listOf("c1"), shown).shown))
        // An older Siansa Beats draws none.
        assertEquals(PictureStyle.AUTO, shownOnHome(CardRow(), null).style)
    }

    @Test fun aPictureChosenForItsRowOnHomeIsTheOneHereToo() {
        assertEquals(PictureStyle.MOSAIC, shownOnHome(CardRow(picture = PictureStyle.MOSAIC), drawn).style)
        assertEquals(false, shownOnHome(CardRow(names = CardNames.UNDER), drawn).named)
    }

    @Test fun eachShelfIsItsRowOnHome() {
        for (shelf in listOf("now", "daily", "more")) assertEquals(shelf, HomeSection.shelfOf(rowOfShelf(shelf)))
    }

    /** Opened from here, a mix never opened from Home had four covers on its page. */
    @Test fun itsPageOpensWithThePictureItHasHere() {
        val face = MixFace("face-2", listOf("c1"), shownOnHome(CardRow(), drawn))
        assertEquals(null, MixPictures.of("face-2"))
        face.noteForPage()
        assertEquals(face.shown, MixPictures.of("face-2"))
    }

    @Test fun aMixOfThePhonesIsAsItsPageWasLastOpened() {
        val face = MixFace("face-3", listOf("c1"))
        assertEquals(null, face.shown)
        MixPictures.note("face-3", PictureStyle.COVER, null, named = false)
        assertEquals(PictureStyle.COVER, face.shown?.style)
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
