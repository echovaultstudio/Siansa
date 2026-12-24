package app.siansa.net

import app.siansa.data.AppSettings
import app.siansa.data.HomeSection
import app.siansa.data.HomeLook
import app.siansa.scrobble.Scrobbler
import app.siansa.ui.keepUnlisted
import app.siansa.ui.beatsRows
import app.siansa.ui.rowOwners
import app.siansa.ui.shownNames
import app.siansa.ui.shownRows
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** A shown user's Siansa Beats mixes on Home, beside the user in use's (issue #1624; Kids beside Max). */
class ShownUsersMixesTest {
    @Test fun theirRowsAndMixesSayWhoseTheyAre() {
        assertEquals("Kids", BeatsMixes.whoseName("kids"))
        assertEquals("Made for Kids", BeatsMixes.titleFor("Made for you", "Kids"))
        assertEquals("More of Kids", BeatsMixes.titleFor("More of you", "Kids"))
        assertEquals("Kids · For now", BeatsMixes.titleFor("For now", "Kids"))
        assertEquals("Kids · On repeat", BeatsMixes.titleFor("On repeat", "Kids"))
    }

    @Test fun aKeptMixKnowsWhoseItIs() {
        assertEquals("beats-now-1", BeatsMixes.kindFor("now-1", null))
        assertNull(BeatsMixes.madeFor("beats-now-1"))
        assertEquals("Kids", BeatsMixes.madeFor(BeatsMixes.kindFor("now-1", "Kids")))
        // Its id is its own too (Gitar's finding): Kids' "now-1" never replaces Max's, with or without Siansa Beats' key.
        val mix = BeatsMixes.BeatsMix(id = "now-1", name = "Sunny", why = "", aiNamed = false, genres = emptyList(), tags = emptyList(), energy = null, songIds = emptyList(), own = 0)
        val mine = app.siansa.ui.beatsMixId(mix, "2026-12-09")
        val theirs = app.siansa.ui.beatsMixId(mix, "2026-12-09", "Kids")
        assertEquals("beats-2026-12-09-now-1", mine)
        assertEquals("beats-2026-12-09-now-1~kids", theirs)
        assertEquals("beats-k~shown", app.siansa.ui.beatsMixId(mix.copy(key = "k"), "2026-12-09", "!!"))
    }

    @Test fun aShownUsersSongIsTheirListen() {
        val max = AppSettings(navidromeUser = "max")
        val kids = AppSettings(navidromeUser = "Kids")
        assertEquals("max", Scrobbler.beatsListenerFor(1, 1, max) { kids })
        assertEquals("Kids", Scrobbler.beatsListenerFor(2, 1, max) { kids })
    }

    @Test fun theirRowsComeAfterMoreOfYouInSavedOrders() {
        val order = HomeSection.parse("today,carousel,made,more_of_you,radios")
        val at = order.indexOf(HomeSection.MORE_OF_YOU)
        assertEquals(listOf(HomeSection.SHOWN_NOW, HomeSection.SHOWN_MADE, HomeSection.SHOWN_MORE), order.subList(at + 1, at + 4))
        assertEquals("now", HomeSection.shelfOf(HomeSection.SHOWN_NOW))
        assertEquals("daily", HomeSection.shelfOf(HomeSection.SHOWN_MADE))
        assertEquals("more", HomeSection.shelfOf(HomeSection.SHOWN_MORE))
        // Siansa Beats' carousel, as Max's rows have.
        assertEquals(HomeLook.CAROUSEL, HomeLook.default(HomeSection.SHOWN_MADE, beats = true))
    }

    @Test fun arrangeHomeNamesAndTagsThem() {
        assertEquals(emptyMap<HomeSection, String>(), shownRows(false))
        assertEquals(HomeSection.SHOWN + HomeSection.SHOWN_PORTAL.values, shownRows(true).keys)
        assertEquals("Made for Kids", shownNames(listOf("Kids"))[HomeSection.SHOWN_MADE])
        assertEquals("More of Kids and Anna", shownNames(listOf("Kids", "Anna"))[HomeSection.SHOWN_MORE])
        // Two-tone tags while several are shown: Max's own rows and Kids'.
        val rows = beatsRows(true).keys + shownRows(true).keys
        val whose = rowOwners(rows, "Max", listOf("Kids"))
        assertEquals(rows, whose.keys)
        assertEquals("Max", whose[HomeSection.MADE_FOR_YOU])
        assertEquals("Kids", whose[HomeSection.SHOWN_NOW])
        assertEquals("Kids", whose[HomeSection.SHOWN_PORTAL.values.first()])
        assertTrue(rowOwners(rows, "Max", emptyList()).isEmpty())
        // On this day wherever Siansa Beats makes it, with its mixes on Home or without; made by the phone it has no tag.
        assertEquals(mapOf(HomeSection.ON_THIS_DAY to "Max"), rowOwners(beatsRows(false, memories = true).keys, "Max", listOf("Kids")))
        assertEquals("Max", rowOwners(beatsRows(true, memories = true).keys, "Max", listOf("Kids"))[HomeSection.ON_THIS_DAY])
        assertEquals(null, whose[HomeSection.ON_THIS_DAY])
    }

    @Test fun rowsNotListedKeepTheirPlace() {
        assertEquals(listOf("a", "c", "b", "d"), keepUnlisted(listOf("a", "c", "d"), listOf("a", "c", "b", "d")))
        assertEquals(listOf("c", "a", "x", "d"), keepUnlisted(listOf("c", "a", "d"), listOf("a", "x", "c", "d")))
    }

    @Test fun theirMixesAreAskedUnderTheirOwnName() = runBlocking {
        val asked = mutableListOf<String>()
        val kids = AppSettings(beatsUrl = "http://beats.local:8090", navidromeUser = "Kids")
        val mixes = BeatsMixes({ path -> asked += path; app.siansa.data.AppJson.parseToJsonElement("""{"shelves":[]}""") },
            { kids }, { ZoneId.of("UTC") }, isOn = { true })
        mixes.refresh(force = true)
        assertTrue(asked.single(), asked.single().startsWith("/api/v1/mixes?user=Kids&"))
    }
}
