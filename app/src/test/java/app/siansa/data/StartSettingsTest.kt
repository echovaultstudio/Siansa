package app.siansa.data

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.siansa.mix.NoticeKind
import app.siansa.playback.CrossfadeMode
import app.siansa.playback.LoudnessSource
import app.siansa.situation.SituationOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a new phone install starts with, that a phone with Siansa on it is left alone, and that a Reset goes back to each one's own start. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class StartSettingsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun settings() = SettingsRepository(context)
    private val store get() = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val parts = HomeSection.PORTAL + HomeSection.SHOWN_PORTAL.values

    @Before fun nothingInstalled() { store.edit().clear().commit() }

    @Test fun aNewInstallsHome() {
        val s = settings().current
        assertEquals(
            listOf("notices", "on_this_day", "quick", "today", "carousel", "cards", "time_machine", "made", "more_of_you", "radios", "books", "podcasts",
                "rediscover", "playlists", "recent", "artist_radios", "added", "genres", "random"),
            s.homeOrder.filter { !it.shown && !it.portal }.map { it.id },
        )
        assertEquals(setOf("books", "radios", "playlists", "added", "genres", "random"), (s.homeHidden - parts).map { it.id }.toSet())
        val now = s.homeRow(HomeSection.CAROUSEL, beats = true)
        assertEquals(HomeLook.WIDE, now.look)
        assertEquals(PictureStyle.BEATS, now.picture)
        assertEquals(CardNames.UNDER, now.names)
        assertEquals(PictureColours.COVERS, now.ownColour)
        assertFalse(now.lines)
        val shortcuts = s.homeRow(HomeSection.QUICK)
        assertEquals(6, shortcuts.gridSize)
        assertEquals(PictureStyle.COVER, shortcuts.picture)
        assertEquals(PictureColours.NONE, shortcuts.ownColour)
        assertEquals(
            listOf(HomeLook.PLAIN, HomeLook.CAROUSEL, HomeLook.TILES, HomeLook.STRIP, HomeLook.LIST, HomeLook.STRIP),
            listOf(HomeSection.ON_THIS_DAY, HomeSection.TODAY, HomeSection.MADE_FOR_YOU, HomeSection.MORE_OF_YOU, HomeSection.PODCASTS, HomeSection.REDISCOVER)
                .map { s.homeRow(it, beats = true).look },
        )
        assertEquals("week", s.listenRange)
        assertEquals(listOf(NoticeKind.byId("new_albums"), NoticeKind.byId("liked")), s.notices.pinned)
        assertEquals("dice,arrange,play_on,sources", HomeMenuItem.format(s.homeMenu))
    }

    @Test fun aNewInstallsLookAndSound() {
        val s = settings().current
        assertEquals("DARK", s.themeMode)
        assertEquals("the colour scheme and accent are the app's own", AppSettings().themeColours to AppSettings().themeSelection, s.themeColours to s.themeSelection)
        assertEquals(GlassLook.parse("30,100,80,15,25,1,4,1,2,1,2,75"), s.glassLook)
        assertEquals(80 to 15, s.glassLook.corner to s.glassLook.edge)
        assertTrue(s.stars.on)
        assertEquals(NavBarStyle.FLOATING, s.navBarStyle)
        assertEquals(TabNameColour.PLAIN, s.floatingTabName)
        assertFalse("Crossfade Smart is heard", s.untouchedPlayback)
        assertEquals(LoudnessSource.PLUGIN to -14, s.loudnessSource to s.loudnessTarget)
        assertEquals(150 to 175, s.fadeInMs to s.fadeOutMs)
        assertEquals(CrossfadeMode.SMART, s.crossfade)
        assertEquals(19 to 16, s.crossfadeSeconds to s.blendBars)
        assertTrue(s.dailyMix.autoUpdate)
        assertEquals(0 to 1024, s.songCacheMb to s.imageCacheMb)
        assertEquals(40, s.scrobblePercent)
        assertTrue(s.scrobbleBeats && s.logging)
    }

    /** What leaves the phone for the Siansa team, or needs Android's permission, waits for a yes in the setup. */
    @Test fun nothingThatNeedsAYesStartsOn() {
        val s = settings().current
        assertFalse(s.sendCrashes)
        assertEquals(SituationOptions(weather = false, movement = false, light = true, charging = true, device = true), s.situation)
    }

    @Test fun aPhoneThatHasSiansaKeepsEverything() {
        for (start in listOf(null, StartColours.BLACK)) {
            store.edit().clear().putString("nd_url", "http://server:4533").also { e -> start?.let { e.putString("start_colours", it.name) } }.commit()
            val s = settings().current
            val expected = AppSettings(startColours = start ?: StartColours.GREY).copy(
                navidromeUrl = s.navidromeUrl, homeHidden = parts, badBlendButton = s.badBlendButton,
            )
            assertEquals("$start", expected, s)
        }
    }

    /** Set up, saved and opened again: the same settings, whatever was written meanwhile. */
    @Test fun savingTheServerKeepsTheStart() {
        val before = settings().current
        settings().save(before.copy(navidromeUrl = "http://server:4533"))
        assertEquals(before.copy(navidromeUrl = "http://server:4533"), settings().current)
    }

    @Test fun madeForYouStaysOnHomeWithThePortal() {
        settings().dailyMixesToPortal()
        assertFalse(HomeSection.MADE_FOR_YOU in settings().current.homeHidden)
        // A phone from before moves it to the Portal once, as it did.
        store.edit().clear().putString("start_colours", StartColours.BLACK.name).commit()
        settings().dailyMixesToPortal()
        assertTrue(HomeSection.MADE_FOR_YOU in settings().current.homeHidden)
    }

    /** A row taken off Home is hidden and no longer listed, until it shows again; one only hidden stays listed. */
    @Test fun aRowTakenOffHomeStaysOffUntilItsPinnedAgain() {
        val s = settings()
        s.setHomeHidden(setOf(HomeSection.RADIOS))
        s.takeOffHome(HomeSection.PORTAL_TIMES)
        assertEquals(setOf(HomeSection.RADIOS, HomeSection.PORTAL_TIMES), settings().current.homeHidden)
        assertEquals(setOf(HomeSection.PORTAL_TIMES), settings().current.homeTakenOff)
        s.setHomeHidden(s.current.homeHidden + HomeSection.GENRES)
        assertEquals(setOf(HomeSection.PORTAL_TIMES), s.current.homeTakenOff)
        s.setHomeHidden(s.current.homeHidden - HomeSection.PORTAL_TIMES)
        assertEquals(emptySet<HomeSection>(), settings().current.homeTakenOff)
        // Hidden with its eye afterwards, it's listed under Hidden.
        s.setHomeHidden(s.current.homeHidden + HomeSection.PORTAL_TIMES)
        assertEquals(emptySet<HomeSection>(), s.current.homeTakenOff)
    }

    @Test fun aRowResetIsAsItCame() {
        val came = settings().current
        for (section in HomeSection.entries.filter { it.lookable }) {
            val repo = settings()
            repo.setHomeRow(section, repo.current.homeRow(section).withLook(HomeLook.COVER_GRID).copy(picture = PictureStyle.MOSAIC, names = CardNames.AUTO, lines = true, blackWhite = true).withColour(PictureColours.GLOW))
            repo.resetHomeRow(section)
            assertEquals("$section", came.homeRow(section), settings().current.homeRow(section))
        }
        settings().setHomeLook(HomeSection.TODAY, HomeLook.LIST)
        settings().resetHomeLooks()
        assertEquals(came, settings().current)
    }

    /** Siansa's look from before, picked on a new install, is kept as a choice, not taken for its start. */
    @Test fun theLookFromBeforeCanBePicked() {
        settings().setGlassLook(GlassLook.Default)
        assertEquals(GlassLook.Default, settings().current.glassLook)
        settings().setGlassLook(settings().current.came.glassLook)
        assertFalse(store.contains("glass_look"))
        assertEquals(80, settings().current.glassLook.corner)
    }

    @Test fun whatItCameWithIsWhatItStartsWith() {
        val s = settings().current
        assertEquals(s.copy(badBlendButton = s.came.badBlendButton), s.came)
    }
}
