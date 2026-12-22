package app.siansa.ui

import app.siansa.data.HomeSection
import app.siansa.net.BeatsMixes
import app.siansa.net.BeatsPortal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        // Every row of Home that is a part of the Portal has its mixes; no other row has any.
        assertTrue(HomeSection.PORTAL.filter { !it.card }.all { portalPart(portal, it).isNotEmpty() })
        assertEquals(emptyList<String>(), portalPart(portal, HomeSection.MADE_FOR_YOU).map { it.first.id })
    }

    @Test fun aPinShowsTheRowOfWhoseItIs() {
        assertEquals(HomeSection.PORTAL_SIDES, pinRow(HomeSection.PORTAL_SIDES, own = true))
        assertEquals(HomeSection.MADE_FOR_YOU, pinRow(HomeSection.MADE_FOR_YOU, own = true))
        // A shown user's have rows of their own on Home: their daily mixes, and every part of their Your Sound.
        assertEquals(HomeSection.SHOWN_MADE, pinRow(HomeSection.MADE_FOR_YOU, own = false))
        assertEquals(HomeSection.SHOWN_SIDES, pinRow(HomeSection.PORTAL_SIDES, own = false))
        HomeSection.PORTAL.forEach { part ->
            val row = pinRow(part, own = false)
            assertTrue("$part", row.shown && row.portal && row.part == part && row.card == part.card)
        }
    }

    @Test fun headingAndMapAreCardsWithNothingToSet() {
        assertEquals(setOf(HomeSection.PORTAL_HEADING, HomeSection.PORTAL_MAP, HomeSection.SHOWN_HEADING, HomeSection.SHOWN_MAP), HomeSection.entries.filter { it.card }.toSet())
        assertTrue(HomeSection.entries.filter { it.card }.none { it.lookable })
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
        // Without Siansa Beats' mixes Made for you stays: it has this phone's own mixes and cards.
        val plain = HomeSection.withPortalRows(before, beatsMixes = false)
        assertEquals(before + HomeSection.PORTAL + HomeSection.SHOWN_PORTAL.values, plain)
        assertFalse(HomeSection.MADE_FOR_YOU in plain)
        // With them the daily mixes' rows go too: the Portal shows them, and its pin brings them back.
        val beats = HomeSection.withPortalRows(before, beatsMixes = true)
        assertEquals(before + HomeSection.PORTAL + HomeSection.SHOWN_PORTAL.values + setOf(HomeSection.MADE_FOR_YOU, HomeSection.SHOWN_MADE), beats)
        assertTrue(HomeSection.PORTAL.all { it.portal } && !HomeSection.MADE_FOR_YOU.portal)
        // They come right after the mixes' rows in a new Home's order, and in a saved order that hasn't got them yet.
        val saved = HomeSection.parse("quick,made,more_of_you,radios")
        assertEquals(HomeSection.PORTAL.toList() + HomeSection.SHOWN_PORTAL.values, saved.filter { it.portal })
        assertTrue(saved.indexOf(HomeSection.PORTAL_SIDES) > saved.indexOf(HomeSection.MORE_OF_YOU) && saved.indexOf(HomeSection.PORTAL_CHARTS) < saved.indexOf(HomeSection.RADIOS))
    }

    @Test fun whatYourSoundSaysWithNothingToShow() {
        assertTrue(yourSoundNote(beatsOn = false, asked = true, listens = 0).startsWith("These mixes are made on this phone."))
        assertEquals("Reading your listening…", yourSoundNote(beatsOn = true, asked = false, listens = 0))
        assertTrue(yourSoundNote(beatsOn = true, asked = true, listens = 0).startsWith("Nothing here yet."))
        assertEquals("Not enough was played in this stretch yet. Try a longer one.", yourSoundNote(beatsOn = true, asked = true, listens = 12))
    }
}
