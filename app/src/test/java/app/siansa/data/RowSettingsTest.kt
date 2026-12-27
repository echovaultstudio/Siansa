package app.siansa.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.siansa.mix.ArtistsFrom
import app.siansa.mix.CardRow
import app.siansa.mix.ListenRange
import app.siansa.ui.OnThisDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a row's cog sets, the same for every row of Home: read from the settings, saved there, and put back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class RowSettingsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun settings() = SettingsRepository(context)
    private val prefs get() = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val rows = HomeSection.entries.filter { it.lookable }

    /** The rows as they come by the app's own defaults; what a new install starts with is [StartSettingsTest]'s. */
    @org.junit.Before fun before() = installedBefore()

    /** Every choice other than how any row comes. */
    private val set = CardRow(HomeLook.WIDE, LookVariant.NO_PLAY, title = false, lines = false, gridSize = 4, columns = 2, rows = 5,
        picture = PictureStyle.COVER, names = CardNames.ON, size = CrateSize.SMALL, most = 30, blackWhite = true).withColour(PictureColours.NONE)

    @Test fun everyRowKeepsEverythingItsCogSetsAndGoesBack() {
        for (section in rows) {
            // Its card type first, then the rest, as in the sheet: Shortcuts comes with a title as any other type than its own.
            settings().setHomeRow(section, settings().current.homeRow(section).withLook(set.look))
            settings().setHomeRow(section, set)
            assertEquals("$section", set, settings().current.homeRow(section))
            // No other row changed with it.
            for (other in rows - section) assertEquals("$section changed $other", AppSettings().homeRow(other), settings().current.homeRow(other))
            settings().resetHomeRow(section)
            assertEquals("$section", AppSettings().homeRow(section), settings().current.homeRow(section))
        }
    }

    /** Every row comes with a number its cog can pick, and only such numbers are read back. */
    @Test fun howManyIsOneOfItsStops() {
        for (section in rows) assertTrue("$section", AppSettings().homeRow(section).most in HomeLook.MOST_STOPS)
        assertEquals(mapOf(HomeSection.RECENT to 30), HomeLook.parseMost("recent:30,genres:12,nope:20,added:x,books:500"))
        assertEquals(emptyMap<HomeSection, Int>(), HomeLook.parseMost(null))
    }

    /** A choice never made isn't saved: the row goes on as it comes, with Siansa Beats' mixes or without. */
    @Test fun onlyWhatWasChangedIsSaved() {
        val made = HomeSection.MADE_FOR_YOU
        settings().setHomeRow(made, settings().current.homeRow(made, beats = true).copy(title = false), beats = true)
        val s = settings().current
        assertEquals(setOf(made), s.homeUntitled)
        assertTrue(s.homeLooks.isEmpty() && s.homeVariants.isEmpty() && s.homePictures.isEmpty() && s.homeGridSizes.isEmpty() && s.homeMost.isEmpty() && s.homeCoverGrids.isEmpty() && s.homeBlackWhite.isEmpty() && s.homeRowColours == ROWS_AS_THEY_COME)
        assertEquals(HomeLook.CAROUSEL, s.homeRow(made, beats = true).look)
        assertEquals(HomeLook.TILES, s.homeRow(made).look)
    }

    /** Shortcuts as its own tiles comes without its title; as any other type with it, as every row. */
    @Test fun shortcutsTitleIsHiddenOnlyAsItsOwnTiles() {
        val quick = HomeSection.QUICK
        assertFalse(settings().current.homeRow(quick).title)
        settings().setHomeRow(quick, settings().current.homeRow(quick).withLook(HomeLook.TILES))
        assertTrue(settings().current.homeRow(quick).title)
        settings().setHomeRow(quick, settings().current.homeRow(quick).withLook(HomeLook.GRID))
        settings().setHomeRow(quick, settings().current.homeRow(quick).copy(title = true, gridSize = 6))
        val now = settings().current
        assertEquals(true to 6, now.homeRow(quick).let { it.title to it.gridSize })
        assertEquals("counted where Shortcuts' tiles always were", 6, now.homeShortcuts)
        settings().resetHomeRow(quick)
        assertEquals(false to HomeLook.GRID_MOST, settings().current.homeRow(quick).let { it.title to it.gridSize })
    }

    /** What only one row has under its cog goes back with it, and stays when another is reset. */
    @Test fun resetPutsBackWhatOnlyThatRowHas() {
        fun own() = settings().current.let { listOf(it.onThisDayHidden, it.listenRange, it.artistRadiosFrom, it.shortcutsFill) }
        val came = own()
        val other = ListenRange.entries.first { it != ListenRange.default }
        val whose = ArtistsFrom.entries.first { it != ArtistsFrom.BOTH }
        val fill = ShortcutFill.entries.first { it != ShortcutFill.RECENT }
        settings().setHiddenMemories(setOf("last_year", "day", "nonsense"))
        settings().setListenRange(other.id)
        settings().setArtistRadiosFrom(whose)
        settings().setShortcutsFill(fill)
        assertEquals(listOf("day,last_year", other.id, whose.id, fill.id), own())
        assertEquals(setOf("day", "last_year"), OnThisDay.hidden(settings().current.onThisDayHidden))
        settings().resetHomeRow(HomeSection.RECENT)
        assertEquals(listOf("day,last_year", other.id, whose.id, fill.id), own())
        for (section in listOf(HomeSection.ON_THIS_DAY, HomeSection.TIME_MACHINE, HomeSection.ARTIST_RADIOS, HomeSection.QUICK)) settings().resetHomeRow(section)
        assertEquals(came.map { it.orEmpty() }, own().map { it.orEmpty() })
    }

    /** On this day's look from when its cog was its own: read once as what every row's cog has, and let go. */
    @Test fun onThisDaysLookFromBeforeIsReadOnce() {
        settings()
        fun read(style: String?, of: String?, play: Boolean = true, artists: Boolean = false): Triple<HomeLook, PictureStyle, LookVariant?> {
            prefs.edit().putBoolean("on_this_day_play", play).apply { if (style != null) putString("on_this_day_style", style); if (of != null) putString("on_this_day_of", of) }
                .putBoolean("on_this_day_artists", artists).commit()
            val row = settings().current.homeRow(HomeSection.ON_THIS_DAY)
            for (old in listOf("on_this_day_style", "on_this_day_of", "on_this_day_artists", "on_this_day_play")) assertFalse(old, prefs.contains(old))
            // Read again, it's the same.
            assertEquals(row, settings().current.homeRow(HomeSection.ON_THIS_DAY))
            settings().resetHomeRow(HomeSection.ON_THIS_DAY)
            return Triple(row.look, row.picture, row.variant)
        }
        assertEquals(Triple(HomeLook.STORIES, PictureStyle.AUTO, null), read("stories", "albums"))
        assertEquals(Triple(HomeLook.STORIES, PictureStyle.AUTO, null), read(null, null))
        assertEquals(Triple(HomeLook.SPOTLIGHT, PictureStyle.ARTISTS, null), read("spotlight", "artists"))
        assertEquals(Triple(HomeLook.WIDE, PictureStyle.PLAIN, LookVariant.NO_PLAY), read("wide", "colour", play = false))
        // Prints was Spotlight's name before, and both the artists.
        assertEquals(Triple(HomeLook.SPOTLIGHT, PictureStyle.ARTISTS, null), read("prints", "both"))
        assertEquals(Triple(HomeLook.STORIES, PictureStyle.ARTISTS, null), read(null, null, artists = true))
    }
}
