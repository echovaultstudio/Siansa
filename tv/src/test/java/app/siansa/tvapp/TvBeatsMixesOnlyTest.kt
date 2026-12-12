package app.siansa.tvapp

import app.siansa.data.HomeSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The TV's mixes are Siansa Beats' only (issue #1670; the owner, 10 Dec: "We only leave the mixes made by beats. No
 * custom mixes daily mixes on tv or flow").
 */
class TvBeatsMixesOnlyTest {
    private fun source(name: String) =
        listOf(File("src/main/java/app/siansa/tvapp/$name"), File("tv/src/main/java/app/siansa/tvapp/$name")).first { it.isFile }.readText()

    @Test fun noFlowAndNoVibesPages() {
        assertTrue(TvRoutes.leftOut.containsAll(listOf("dscvr", "vibes", "vibe/{id}")))
        assertTrue("The phone's routes on the TV leave them out", "except = TvRoutes.own + TvRoutes.leftOut" in source("TvRoot.kt"))
    }

    @Test fun flowIsNotATab() {
        val tabs = source("TvRoot.kt").substringAfter("private val TABS = listOf(").substringBefore("\n)")
        assertFalse(tabs, "DSCVR" in tabs || "Flow" in tabs)
        assertEquals(4, Regex(" to \"").findAll(tabs).count())
    }

    @Test fun noTodaysMixOnHome() {
        assertFalse(HomeSection.TODAY in TV_SECTIONS)
    }

    @Test fun withoutSiansaBeatsTheMixRowsAreNotThere() {
        listOf(HomeSection.CAROUSEL, HomeSection.MADE_FOR_YOU, HomeSection.MORE_OF_YOU, HomeSection.SHOWN_MADE).forEach {
            assertEquals(it.name, RowSource.NONE, rowSource(beats = false, it))
        }
        listOf(HomeSection.CAROUSEL, HomeSection.MADE_FOR_YOU, HomeSection.MORE_OF_YOU).forEach {
            assertEquals(it.name, RowSource.BEATS, rowSource(beats = true, it))
        }
    }

    @Test fun settingsHasNoTodaysMixAndVibes() {
        val settings = source("TvSettings.kt")
        assertFalse("\"vibes\"" in settings)
        assertFalse("Today's mix and vibes\"" in settings)
    }

    @Test fun siansaBeatsSwitchForMixesTurnsThemOffOnTheTvToo() {
        // Gitar's review of #1671: the TV follows the same switch as the phone (kept as set: the TV has no Mixes page
        // since issue #1686).
        val ready = app.siansa.data.AppSettings(beatsUrl = "http://beats")
        assertTrue(app.siansa.ui.beatsMakesHomeMixes(ready, beatsMakes = true))
        assertFalse(app.siansa.ui.beatsMakesHomeMixes(ready.copy(beatsOff = setOf(app.siansa.data.BeatsUse.MIXES)), beatsMakes = true))
        assertFalse(app.siansa.ui.beatsMakesHomeMixes(ready, beatsMakes = false))
        assertTrue("Home asks the same question", "app.siansa.ui.beatsMakesHomeMixes(s, app.siansa.net.BeatsSound.mixes.value)" in source("TvHome.kt"))
    }
}
