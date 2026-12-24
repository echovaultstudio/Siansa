package app.siansa.ui

import app.siansa.data.HomeSection
import app.siansa.net.BeatsMixes
import app.siansa.net.BeatsPortal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Portal's parts as rows of Home: what each holds (the same on the Portal and on Home), which row a pin shows,
 * and how the rows leave Home once, until they're pinned.
 */
class PortalPartsTest {
    private fun mix(id: String, genre: String = "Deep House") = BeatsMixes.BeatsMix(id, id, "", false, listOf(genre), emptyList(), 0.5, listOf("s1"), 1)

    private val portal = BeatsPortal.Portal(
        BeatsPortal.Stretch.DAYS_90, 100,
        sides = listOf(BeatsPortal.Side(mix("side-1"), 0.62, 121.6, "Weekday nights", 0f, 0f), BeatsPortal.Side(mix("side-2"), 0.38, null, "", 0f, 0f)),
        heading = null,
        thenNow = listOf(BeatsPortal.Month("December 2025", 116.0, mix("then", "House")), BeatsPortal.Month("December 2026", null, mix("now", "Techno"))),
        forgotten = mix("forgotten"),
        times = listOf(BeatsPortal.Time("Weekday nights", "22:00–05:00", 0.41, mix("time-night-weekdays"))),
        charts = listOf(BeatsPortal.Chart("Deep House", 0.31, mix("chart-deep-house"))),
        dots = emptyList(), all = null, lately = null, askedAt = 0L,
    )

    @Test fun eachPartHoldsItsMixesWithTheirLines() {
        assertEquals(listOf("side-1" to "62% of your plays · 122 BPM · Weekday nights", "side-2" to "38% of your plays"),
            portalPart(portal, HomeSection.PORTAL_SIDES).map { it.first.id to it.second })
        assertEquals(listOf("then" to "116 BPM · House", "now" to "Techno"), portalPart(portal, HomeSection.PORTAL_THEN).map { it.first.id to it.second })
        assertEquals(listOf("forgotten" to "Played a lot, then left alone", "time-night-weekdays" to "22:00–05:00 · 41% of your plays"),
            portalPart(portal, HomeSection.PORTAL_TIMES).map { it.first.id to it.second })
        assertEquals(listOf("chart-deep-house" to "31% of your plays"), portalPart(portal, HomeSection.PORTAL_CHARTS).map { it.first.id to it.second })
        // As any other type than its own card, the sound map is its sides, and where you're heading the mix one step further.
        assertEquals(portalPart(portal, HomeSection.PORTAL_SIDES), portalPart(portal, HomeSection.PORTAL_MAP))
        assertEquals(emptyList<String>(), portalPart(portal, HomeSection.PORTAL_HEADING).map { it.first.id })
        val moved = BeatsPortal.Heading("Faster, darker", 118.0 to 128.0, null to null, null to null, mix("heading"))
        assertEquals(listOf("heading" to "Lately you've moved: faster, darker."), portalPart(portal.copy(heading = moved), HomeSection.PORTAL_HEADING).map { it.first.id to it.second })
        // Every row of Home that is a part of the Portal has its mixes; no other row has any.
        assertTrue(HomeSection.PORTAL.all { portalPart(portal.copy(heading = moved), it).isNotEmpty() })
        assertEquals(emptyList<String>(), portalPart(portal, HomeSection.MADE_FOR_YOU).map { it.first.id })
    }

    @Test fun aSidesSongsAreItsMostPlayedOnesOnThisPhone() = kotlinx.coroutines.runBlocking {
        val played = portal.copy(dots = (0 until 40).map { BeatsPortal.Dot(0f, 0f, it % 2, "s$it") } + BeatsPortal.Dot(0f, 0f, -1, "none"))
        // Every third song isn't on the phone: the next ones take their places, and each side has at most three.
        val songs = sideSongs(played) { ids -> ids.filter { it.drop(1).toInt() % 3 != 0 }.map { app.siansa.data.Song(id = it, title = it, artist = "") } }
        assertEquals(listOf(listOf("s2", "s4", "s8"), listOf("s1", "s5", "s7")), songs.map { side -> side.map { it.id } })
        assertEquals(listOf(emptyList<String>(), emptyList()), sideSongs(portal) { ids -> ids.map { app.siansa.data.Song(id = it, title = it, artist = "") } })
        // A map needs sides, and songs enough to make them from.
        assertTrue(played.mapped && !portal.mapped && !played.copy(sides = emptyList()).mapped)
    }

    @Test fun aSongFromTheMapGoesOnWithItsSidesMix() {
        fun songs(vararg ids: String) = ids.map { app.siansa.data.Song(id = it, title = it, artist = "") }
        assertEquals(listOf("b", "a", "c"), songThenMix(songs("b").first(), songs("a", "b", "c")).map { it.id })
        assertEquals(listOf("z", "a"), songThenMix(songs("z").first(), songs("a")).map { it.id })
    }

    @Test fun aPinShowsTheRowOfWhoseItIs() {
        assertEquals(HomeSection.PORTAL_SIDES, pinRow(HomeSection.PORTAL_SIDES, own = true))
        assertEquals(HomeSection.MADE_FOR_YOU, pinRow(HomeSection.MADE_FOR_YOU, own = true))
        // A shown user's have rows of their own on Home: their daily mixes, and every part of their Your Sound.
        assertEquals(HomeSection.SHOWN_MADE, pinRow(HomeSection.MADE_FOR_YOU, own = false))
        assertEquals(HomeSection.SHOWN_SIDES, pinRow(HomeSection.PORTAL_SIDES, own = false))
        HomeSection.PORTAL.forEach { part ->
            val row = pinRow(part, own = false)
            assertTrue("$part", row.shown && row.portal && row.part == part && row.ownCard == part.ownCard)
        }
    }

    /** Where you're heading and the sound map come as the cards the Portal has; every part can be any card type. */
    @Test fun headingAndMapComeAsTheirOwnCards() {
        assertEquals(setOf(HomeSection.PORTAL_HEADING, HomeSection.PORTAL_MAP, HomeSection.SHOWN_HEADING, HomeSection.SHOWN_MAP), HomeSection.entries.filter { it.portal && it.ownCard }.toSet())
        assertTrue(HomeSection.entries.filter { it.portal }.all { it.lookable })
    }

    @Test fun eachPartIsNamedByWhoseItIs() {
        assertEquals("Your sides", portalTitle(HomeSection.PORTAL_SIDES, null))
        assertEquals("Kids' sides", portalTitle(HomeSection.PORTAL_SIDES, "Kids"))
        assertEquals("Anna's sound map", portalTitle(HomeSection.PORTAL_MAP, "Anna"))
        assertEquals("Where Anna is heading", portalTitle(HomeSection.PORTAL_HEADING, "Anna"))
        val names = shownNames(listOf("Kids", "Anna"))
        assertEquals("Where Kids and Anna are heading", names[HomeSection.SHOWN_HEADING])
        assertEquals("From Kids and Anna's charts", names[HomeSection.SHOWN_CHARTS])
    }

    @Test fun thePortalsRowsLeaveHomeUntilPinned() {
        val before = setOf(HomeSection.RADIOS)
        val hidden = HomeSection.withPortalRows(before)
        assertEquals(before + HomeSection.PORTAL + HomeSection.SHOWN_PORTAL.values, hidden)
        // Made for you stays until Siansa Beats makes the Portal (SettingsRepository.dailyMixesToPortal).
        assertTrue(HomeSection.DAILY.none { it in hidden || it.portal })
        // They come right after the mixes' rows in a new Home's order, and in a saved order that hasn't got them yet.
        val saved = HomeSection.parse("quick,made,more_of_you,radios")
        assertEquals(HomeSection.PORTAL.toList() + HomeSection.SHOWN_PORTAL.values, saved.filter { it.portal })
        assertTrue(saved.indexOf(HomeSection.PORTAL_SIDES) > saved.indexOf(HomeSection.MORE_OF_YOU) && saved.indexOf(HomeSection.PORTAL_CHARTS) < saved.indexOf(HomeSection.RADIOS))
    }

    @Test fun whatYourSoundSaysWithNothingToShow() {
        val some = portal.copy(sides = emptyList())
        assertEquals(PortalLack.NO_BEATS, portalLack(on = false, mixes = false, asked = true, portal = null))
        assertEquals(PortalLack.OLD_BEATS, portalLack(on = false, mixes = true, asked = true, portal = null))
        assertEquals(PortalLack.ASKING, portalLack(on = true, mixes = true, asked = false, portal = null))
        // Out of reach isn't the same as nothing played.
        assertEquals(PortalLack.UNREACHED, portalLack(on = true, mixes = true, asked = true, portal = null))
        assertEquals(PortalLack.NOTHING_HEARD, portalLack(on = true, mixes = true, asked = true, portal = some.copy(listens = 0)))
        assertEquals(PortalLack.TOO_FEW, portalLack(on = true, mixes = true, asked = true, portal = some))
        assertEquals(PortalLack.entries.size, PortalLack.entries.map(::yourSoundNote).toSet().size)
    }
}
