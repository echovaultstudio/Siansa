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
        val owner = mapOf("Bluey" to 2, "Northlane" to 0)
        val top = listOf("Bluey", "Northlane", "Heard Elsewhere")
        assertEquals(top, app.siansa.mix.SuggestionSeeds.kept(top, emptySet(), owner::get))
        // The Kids user off: their artist goes; one the library doesn't have is nobody's, and stays.
        assertEquals(listOf("Northlane", "Heard Elsewhere"), app.siansa.mix.SuggestionSeeds.kept(top, setOf(2), owner::get))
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

    @Test fun theAlbumsYouDontHaveOneOfEachAndNoSingles() {
        val theirs = listOf(
            album(1, "Alien", "2019-08-02"), album(2, "Alien (Deluxe Edition)", "2020-07-31"), album(3, "Obsidian", "2022-04-22"),
            album(4, "Clockwork", "2023-05-05", "single"), album(5, "Mesmer [2018 Remaster]", "2018-03-10"), album(6, "5G", "2021-03-12", "ep"),
        )
        val missing = app.siansa.mix.DiscoverAlbums.missing(theirs, mine = listOf("alien", "Mésmer"))
        assertEquals(4, missing.total)  // Alien once, Obsidian, Mesmer, 5G; the single isn't an album
        assertEquals(2, missing.have)
        assertEquals(listOf("Obsidian", "5G"), missing.albums.map { it.title })  // the newest first
        assertEquals("You have 2 of 4 albums", Discover.haveText(missing.have, missing.total))
        assertEquals("You have all 3 albums", Discover.haveText(3, 3))
        assertEquals("You have their 1 album", Discover.haveText(1, 1))
        assertEquals("No albums found", Discover.haveText(0, 0))
    }

    @Test fun anAlbumYouHaveUnderASlightlyDifferentNameIsntMissing() {
        // Issue #1605, the owner's own: Deezer names the artist in the album's name, and says "(Mixed)".
        val d = app.siansa.mix.DiscoverAlbums
        assertTrue(d.had("fabric presents Chase & Status RTRN II FABRIC (Mixed)", "Chase & Status", listOf("Fabric Presents RTRN II Fabric")))
        assertTrue(d.had("No More Idols (Deluxe Edition)", "Chase & Status", listOf("No More Idols")))
        assertTrue(d.had("Tribe: The Remastered Album", "Chase & Status", listOf("Tribe")))
        assertTrue(d.had("Brand New Machine - Deluxe Version", "Chase & Status", listOf("Brand New Machine")))
        assertTrue(d.had("Mésmer", "Northlane", listOf("mesmer")))
        // Other music under the same name stays missing: remixes, a concert.
        assertTrue(!d.had("Count On Me (Remixes)", "Chase & Status", listOf("Count On Me")))
        assertTrue(!d.had("Live At Brixton Academy", "Chase & Status", listOf("Brand New Machine")))
        assertTrue(!d.had("Alive", "Chase & Status", listOf("Alive 2007 Tour")))
        // A single or an EP of a song you have isn't missing (the owner: "some are singles it seems").
        assertTrue(d.had("LOTUS", "Sunborn", mine = listOf("LOVE IS GOD"), songs = listOf("BLISS", "KOI", "LOTUS")))
        assertTrue(!d.had("LOTUS (Live)", "Sunborn", mine = listOf("LOVE IS GOD"), songs = listOf("LOTUS")))
        val missing = d.missing(
            listOf(album(1, "LOVE IS GOD", "2025-05-01"), album(2, "LOTUS", "2025-03-01", "ep"), album(3, "Older One", "2023-01-01"), album(4, "Night EP", "2022-01-01", "ep")),
            mine = listOf("Love Is God", "Older One"), artist = "Sunborn", songs = listOf("LOTUS", "KOI"),
        )
        assertEquals(3, missing.total)  // the EP that's a song you have isn't counted at all
        assertEquals(2, missing.have)
        assertEquals(listOf("Night EP"), missing.albums.map { it.title })
    }

    @Test fun releasesCanBeNarrowedToAKind() {
        val d = app.siansa.mix.DiscoverAlbums
        assertEquals(listOf(app.siansa.mix.DiscoverAlbums.Kind.ALL, app.siansa.mix.DiscoverAlbums.Kind.ALBUMS, app.siansa.mix.DiscoverAlbums.Kind.SINGLES), d.filters(listOf("single", "album", "single")))
        assertTrue(d.filters(listOf("single", "single")).isEmpty())  // all one kind: nothing to narrow
        assertTrue(d.filters(emptyList()).isEmpty())
        assertTrue(d.shows(app.siansa.mix.DiscoverAlbums.Kind.ALL, "ep") && d.shows(app.siansa.mix.DiscoverAlbums.Kind.SINGLES, "single") && !d.shows(app.siansa.mix.DiscoverAlbums.Kind.ALBUMS, "single") && d.shows(app.siansa.mix.DiscoverAlbums.Kind.EPS, "ep"))
    }

    @Test fun newIsTheLastThreeMonthsAndNotInTheLibrary() {
        val today = java.time.LocalDate.of(2026, 12, 8)
        val theirs = listOf(
            album(1, "Glass Ceiling", "2026-12-01", "single"), album(2, "Old One", "2026-08-01"), album(3, "Had Already", "2026-11-20"),
            album(4, "Best Of", "2026-11-30", "compile"), album(5, "Night Bus", "2026-12-05"), album(6, "No Day", ""), album(7, "Not Out Yet", "2027-01-10"),
        )
        val fresh = app.siansa.mix.DiscoverAlbums.fresh(theirs, mine = listOf("Had Already (Bonus Tracks)"), today)
        assertEquals(listOf("Night Bus", "Glass Ceiling"), fresh.map { it.title })
        assertEquals("3 days ago", app.siansa.mix.DiscoverAlbums.ago("2026-12-05", today))
        assertEquals("today", app.siansa.mix.DiscoverAlbums.ago("2026-12-08", today))
        assertEquals("yesterday", app.siansa.mix.DiscoverAlbums.ago("2026-12-07", today))
        assertEquals("3 weeks ago", app.siansa.mix.DiscoverAlbums.ago("2026-11-16", today))
        assertEquals("2 months ago", app.siansa.mix.DiscoverAlbums.ago("2026-09-20", today))
        assertEquals("", app.siansa.mix.DiscoverAlbums.ago("", today))
        assertEquals(listOf("Album", "EP", "Single"), listOf("album", "ep", "single").map(app.siansa.mix.DiscoverAlbums::kindWord))
        assertEquals("2019", app.siansa.mix.DiscoverAlbums.year("2019-08-02"))
        assertEquals("", app.siansa.mix.DiscoverAlbums.year(""))
    }

    @Test fun deezersAlbumsAndPreviewsAreRead() {
        val albums = app.siansa.net.DeezerApi.parseAlbums(
            """{"data":[{"id":7,"title":"Alien","release_date":"2019-08-02","record_type":"album","cover_medium":"https://e-cdns-images.dzcdn.net/a/250.jpg","link":"https://www.deezer.com/album/7"},
               {"id":8,"title":"No Date","release_date":"0000-00-00","cover_medium":"http://plain.example/a.jpg"},{"id":9,"title":""},{"title":"No id"}]}""",
        )
        assertEquals(listOf("Alien", "No Date"), albums.map { it.title })
        assertEquals(listOf("2019-08-02", ""), albums.map { it.released })
        assertEquals(listOf("album", "album"), albums.map { it.kind })
        assertNull(albums[1].cover)  // not over https: left out
        val previews = app.siansa.net.DeezerApi.parsePreviews(
            """{"data":[{"title":"No sound","preview":""},{"title":"Plain","preview":"http://cdn.example/a.mp3"},{"title":"Bloodline","preview":"https://cdns-preview-1.dzcdn.net/a.mp3"}]}""",
        )
        assertEquals(listOf("Bloodline"), previews.map { it.title })  // only sound from an https address is played
        assertEquals(4050205L, app.siansa.net.DeezerApi.artistIdOf("https://www.deezer.com/artist/4050205"))
        assertNull(app.siansa.net.DeezerApi.artistIdOf("https://www.deezer.com/album/7"))
        assertNull(app.siansa.net.DeezerApi.artistIdOf(null))
        org.junit.Assert.assertThrows(app.siansa.net.ApiException::class.java) { app.siansa.net.DeezerApi.parseAlbums("""{"error":{"message":"Quota limit exceeded"}}""") }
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
