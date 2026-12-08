package app.siansa.ui

import app.siansa.mix.SuggestedArtist
import app.siansa.movedPreamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** Discover: the map of one of your artists at a time, the server chips and the reasons on each card. */
class ArtistDiscoveryTest {
    private fun s(name: String, vararg because: String, fans: Int = 0, albums: Int = 0) =
        SuggestedArtist(name, "photo", albums = albums, fans = fans, because = because.toList())

    private val suggestions = listOf(s("Sub Focus", "Chase & Status", "Wilkinson"), s("Dimension", "Chase & Status"), s("Hybrid Minds", "Wilkinson"))
    private val plays = mapOf("Chase & Status" to 120, "Wilkinson" to 30)

    // ---- Discover's page: one of your artists at a time (issue #1600) ----

    @Test fun yourArtistsThatLeadSomewhereTheMostPlayedFirst() {
        val seeds = Discover.seeds(suggestions, plays)
        assertEquals(listOf("Chase & Status", "Wilkinson"), seeds.map { it.name })
        assertEquals(listOf(120, 30), seeds.map { it.plays })
        assertEquals(listOf(2, 2), seeds.map { it.leadsTo })
        // Without a play of either, the one that leads to more comes first.
        val more = suggestions + s("Culture Shock", "Wilkinson")
        assertEquals("Wilkinson", Discover.seeds(more, emptyMap()).first().name)
        assertTrue(Discover.seeds(emptyList(), plays).isEmpty())
    }

    @Test fun theOnePickedIsInTheMiddleWhileItsStillThere() {
        val seeds = Discover.seeds(suggestions, plays)
        assertEquals("Chase & Status", Discover.focus(seeds, null)!!.name)
        assertEquals("Wilkinson", Discover.focus(seeds, "wilkinson")!!.name)
        assertEquals("Chase & Status", Discover.focus(seeds, "Someone gone")!!.name)
        assertNull(Discover.focus(emptyList(), "Wilkinson"))
    }

    @Test fun aroundOneOfYourArtistsOnlyTheArtistsLikeIt() {
        assertEquals(listOf("Sub Focus", "Dimension"), Discover.around(suggestions, "Chase & Status").map { it.name })
        assertEquals(listOf("Sub Focus", "Hybrid Minds"), Discover.around(suggestions, "WILKINSON").map { it.name })
        assertTrue(Discover.around(suggestions, "Nobody").isEmpty())
    }

    @Test fun theArtistsSitEvenlyAroundTheMiddleTheFirstAtTheTop() {
        for (count in 1..Discover.MAP_MOST) {
            val ring = Discover.ring(count)
            assertEquals(count, ring.size)
            ring.forEach { (x, y) -> assertEquals(Discover.RING, hypot(x - 0.5f, y - 0.5f), 0.001f) }
            assertEquals(0.5f, ring[0].first, 0.001f)
            assertEquals(0.5f - Discover.RING, ring[0].second, 0.001f)
        }
        // Six artists never touch: side by side, neighbours are further apart than a box is wide (0.28 of the map),
        // and none reaches the map's edge.
        val six = Discover.ring(6)
        assertTrue(kotlin.math.abs(six[0].first - six[1].first) > 0.28f)
        six.forEach { (x, _) -> assertTrue(x - 0.14f > 0f && x + 0.14f < 1f) }
        Discover.ring(4).forEach { (x, _) -> assertTrue(x - 0.14f > 0f && x + 0.14f < 1f) }
        assertTrue(Discover.ring(0).isEmpty())
    }

    @Test fun aLineIsStrongerTheMoreOfYourArtistsItsLike() {
        assertTrue(Discover.strength(suggestions[0]) > Discover.strength(suggestions[1]))
        assertEquals(1f, Discover.strength(s("X", "A", "B", "C", "D")), 0f)
        assertTrue(Discover.strength(s("X")) > 0f)
    }

    @Test fun serverChipsOnlyWhenMoreThanOneUsersMusicShows() {
        val main = app.siansa.data.UserEntry(0, "max", connected = true, user = "max")
        val kids = app.siansa.data.UserEntry(2, "kids", connected = true, user = "kids", serverName = "Kids")
        val hiddenOne = app.siansa.data.UserEntry(3, "old", connected = true, user = "old")
        assertTrue(Discover.servers(listOf(main, kids), shown = setOf(0), active = 0, off = emptySet()).isEmpty())
        val chips = Discover.servers(listOf(kids, hiddenOne, main), shown = setOf(0, 2), active = 0, off = setOf(2))
        assertEquals(listOf(0, 2), chips.map { it.id })  // the user in use first; one whose music isn't shown has no chip
        assertEquals(listOf("max", "Kids"), chips.map { it.name })
        assertEquals(listOf(true, false), chips.map { it.on })
    }

    @Test fun aServerTurnedOffLeavesItsArtistsOutOfWhatSuggestionsAreMadeFrom() {
        // The Kids user off: their server, as Siansa Beats names it, is left out, unless a user who's on is on it too.
        val server = mapOf(0 to "main", 2 to "kids", 3 to "main")
        assertEquals(setOf("kids"), app.siansa.mix.SuggestionSeeds.beatsServersOff(setOf(2), listOf(0, 2, 3), server::get))
        assertEquals(emptySet<String>(), app.siansa.mix.SuggestionSeeds.beatsServersOff(setOf(3), listOf(0, 2, 3), server::get))
        assertEquals(emptySet<String>(), app.siansa.mix.SuggestionSeeds.beatsServersOff(emptySet(), listOf(0, 2), server::get))
        assertEquals(setOf(2, 3), app.siansa.mix.SuggestionSeeds.parse("3, 2,x"))
        assertEquals("2,3", app.siansa.mix.SuggestionSeeds.format(setOf(3, 2)))
        assertEquals(setOf(2), app.siansa.mix.SuggestionSeeds.toggled(emptySet(), 2, listOf(0, 2)))
        assertEquals(emptySet<Int>(), app.siansa.mix.SuggestionSeeds.toggled(setOf(2), 2, listOf(0, 2)))
        // Never every one off: nothing would be left to go on.
        assertEquals(setOf(2), app.siansa.mix.SuggestionSeeds.toggled(setOf(2), 0, listOf(0, 2)))
        // A user no longer shown is forgotten.
        assertEquals(setOf(2), app.siansa.mix.SuggestionSeeds.toggled(setOf(9), 2, listOf(0, 2, 5)))
    }

    @Test fun reasonsInPlainWords() {
        val r = Discover.reasons(s("Sub Focus", "Chase & Status", "Wilkinson", fans = 350_000, albums = 6))
        assertEquals(listOf("Similar to Chase & Status and Wilkinson", "350K people listen to them on Deezer", "6 albums to discover"), r)
        assertEquals("played once lately", Discover.playsText(1))
        assertEquals("played 12 times lately", Discover.playsText(12))
        assertNull(Discover.playsText(0))
    }

    // ---- Discover's albums and previews (issue #1603) ----

    private fun album(id: Long, title: String, released: String, kind: String = "album") = app.siansa.net.DeezerAlbum(id, title, released, kind, null, null)

    @Test fun releasesCanBeNarrowedToAKind() {
        val d = app.siansa.mix.DiscoverAlbums
        assertEquals(listOf(app.siansa.mix.DiscoverAlbums.Kind.ALL, app.siansa.mix.DiscoverAlbums.Kind.ALBUMS, app.siansa.mix.DiscoverAlbums.Kind.SINGLES), d.filters(listOf("single", "album", "single")))
        assertTrue(d.filters(listOf("single", "single")).isEmpty())  // all one kind: nothing to narrow
        assertTrue(d.filters(emptyList()).isEmpty())
        assertTrue(d.shows(app.siansa.mix.DiscoverAlbums.Kind.ALL, "ep") && d.shows(app.siansa.mix.DiscoverAlbums.Kind.SINGLES, "single") && !d.shows(app.siansa.mix.DiscoverAlbums.Kind.ALBUMS, "single") && d.shows(app.siansa.mix.DiscoverAlbums.Kind.EPS, "ep"))
    }

    @Test fun eachPartIsATabWhileItsOn() {
        assertEquals(listOf(Discover.Tab.ARTISTS, Discover.Tab.RELEASES, Discover.Tab.MISSING), Discover.tabs(on = true, artists = true, releases = true, missing = true))
        assertEquals(listOf(Discover.Tab.MISSING), Discover.tabs(on = true, artists = false, releases = false, missing = true))
        assertTrue(Discover.tabs(on = false, artists = true, releases = true, missing = true).isEmpty())
        // Concerts (issue #1607) is off until switched on, and the last tab when it is.
        assertEquals(Discover.Tab.CONCERTS, Discover.tabs(on = true, artists = true, releases = true, missing = true, concerts = true).last())
        assertTrue(Discover.tabs(on = false, artists = true, releases = true, missing = true, concerts = true).isEmpty())
        val two = Discover.tabs(on = true, artists = true, releases = false, missing = true)
        assertEquals(Discover.Tab.ARTISTS, Discover.tab(two, null))
        assertEquals(Discover.Tab.MISSING, Discover.tab(two, "MISSING"))
        assertEquals(Discover.Tab.ARTISTS, Discover.tab(two, "RELEASES"))  // turned off meanwhile: the first
        assertNull(Discover.tab(emptyList(), "ARTISTS"))
    }

    @Test fun oldReplayGainPreampMovesToTheEqualiserOnce() {
        assertEquals(3f, movedPreamp(3f, 0f)!!, 0f)
        assertNull(movedPreamp(0f, 0f))
        assertNull(movedPreamp(3f, 2f))
        assertEquals(12f, movedPreamp(20f, 0f)!!, 0f)
    }
}
