package app.siansa.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The colour of Home's cards: one for all of Home with how strong it is, and the rows with one of their own. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class HomeColourTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun settings() = SettingsRepository(context)
    private val prefs get() = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** What [section]'s cards are coloured by: its own choice, or Home's. */
    private fun AppSettings.colourOf(section: HomeSection) = homeRow(section).ownColour ?: homeColour

    @Test fun homeStartsInTheCoversColourAtItsStrongest() {
        val s = settings().current
        assertEquals(PictureColours.COVERS, s.homeColour)
        assertEquals(AppSettings.HOME_INTENSITY_MAX, s.homeIntensity)
        assertEquals(emptyMap<HomeSection, PictureColours>(), s.homeRowColours)
        assertEquals(listOf("From the cover", "Glow", "Mood"), PictureColours.OFFERED.map { it.label })
    }

    @Test fun aRowFollowsHomeUntilItHasItsOwn() {
        settings().setHomeColour(PictureColours.GLOW)
        settings().setHomeRowColour(HomeSection.RADIOS, PictureColours.COVERS)
        settings().setHomeRowColour(HomeSection.TIME_MACHINE, PictureColours.MOOD)
        val s = settings().current
        assertEquals(PictureColours.GLOW, s.colourOf(HomeSection.RECENT))
        // From the cover is a choice of its own too: it stays when Home's is another.
        assertEquals(PictureColours.COVERS, s.colourOf(HomeSection.RADIOS))
        assertEquals(PictureColours.MOOD, s.colourOf(HomeSection.TIME_MACHINE))
        settings().setHomeRowColour(HomeSection.RADIOS, null)
        assertEquals(PictureColours.GLOW, settings().current.colourOf(HomeSection.RADIOS))
        settings().clearHomeRowColours()
        assertEquals(PictureColours.GLOW, settings().current.colourOf(HomeSection.TIME_MACHINE))
        assertEquals(PictureColours.GLOW, settings().current.homeColour)
    }

    @Test fun theIntensityIsKeptWithinItsRange() {
        settings().setHomeIntensity(35)
        assertEquals(35, settings().current.homeIntensity)
        settings().setHomeIntensity(400)
        assertEquals(AppSettings.HOME_INTENSITY_MAX, settings().current.homeIntensity)
        settings().setHomeIntensity(-4)
        assertEquals(0, settings().current.homeIntensity)
    }

    @Test fun resetPutsItAllBack() {
        settings().setHomeColour(PictureColours.MOOD)
        settings().setHomeIntensity(10)
        settings().setHomeRowColour(HomeSection.QUICK, PictureColours.GLOW)
        settings().resetHomeRow(HomeSection.QUICK)
        assertNull(settings().current.homeRowColours[HomeSection.QUICK])
        settings().setHomeRowColour(HomeSection.QUICK, PictureColours.GLOW)
        settings().resetHomeLooks()
        val s = settings().current
        assertEquals(Triple(PictureColours.COVERS, AppSettings.HOME_INTENSITY_MAX, 0), Triple(s.homeColour, s.homeIntensity, s.homeRowColours.size))
    }

    /** What a phone, or a backup, has from when there were several colour settings. */
    @Test fun theColoursFromBeforeAreReadOnce() {
        settings()
        prefs.edit().putString("home_picture_colours", "${HomeSection.MADE_FOR_YOU.id}:glow,recent:mood,quick:mono,radios:mood")
            .putString("home_card_looks", "today:plum,radios:cover").putString("home_card_look", "ember").putString("listen_colour", "plum")
            .putBoolean("on_this_day_mood", true).putString("on_this_day_picture", "collage").commit()
        val rows = settings().current.homeRowColours
        // Glow and Mood stay the row's own; a fixed colour, and one that a card colour won over, follow Home.
        assertEquals(mapOf(HomeSection.MADE_FOR_YOU to PictureColours.GLOW, HomeSection.RECENT to PictureColours.MOOD, HomeSection.ON_THIS_DAY to PictureColours.MOOD), rows)
        for (old in listOf("home_card_looks", "home_card_look", "listen_colour", "on_this_day_mood", "on_this_day_picture")) assertFalse(old, prefs.contains(old))
        // Put back to Home's, it stays there.
        settings().setHomeRowColour(HomeSection.ON_THIS_DAY, null)
        assertNull(settings().current.homeRowColours[HomeSection.ON_THIS_DAY])
    }

    @Test fun rowsColoursAreReadBackAndWhatIsntKnownIsDropped() {
        val rows = mapOf(HomeSection.QUICK to PictureColours.COVERS, HomeSection.MADE_FOR_YOU to PictureColours.GLOW)
        assertEquals(rows, PictureColours.parse(PictureColours.format(rows)))
        assertEquals(mapOf(HomeSection.QUICK to PictureColours.MOOD), PictureColours.parse("quick:mood,nothing:glow,${HomeSection.MADE_FOR_YOU.id}:siansa,recent:neon,broken"))
        assertEquals(emptyMap<HomeSection, PictureColours>(), PictureColours.parse(null))
        assertEquals(PictureColours.COVERS, PictureColours.of("mono"))
    }

    @Test fun retiredPicturesAndColourSetsAreReadAsTheFirstKept() {
        assertEquals(listOf(PictureStyle.AUTO, PictureStyle.MOSAIC, PictureStyle.COVER, PictureStyle.BEATS, PictureStyle.ARTISTS, PictureStyle.PLAIN), PictureStyle.entries.filter { it.kept })
        for (style in PictureStyle.entries) assertEquals("$style", if (style.kept) style else PictureStyle.AUTO, style.now)
        for (set in PictureColours.entries) assertEquals("$set", if (set.kept) set else PictureColours.COVERS, set.now)
    }

    /** One of your cards keeps its colour with the card. */
    @Test fun aCardOfYoursFollowsHomeTooUntilItHasItsOwn() {
        val row = app.siansa.mix.CardRow()
        assertNull(row.ownColour)
        for (own in PictureColours.OFFERED) assertEquals(own, row.withColour(own).ownColour)
        assertNull(row.withColour(PictureColours.GLOW).withColour(null).ownColour)
        // Kept before: a fixed card colour and a retired set follow Home, Mood stays.
        assertNull(row.copy(colour = "EMBER").ownColour)
        assertNull(row.copy(pictureColours = PictureColours.SIANSA).ownColour)
        assertEquals(PictureColours.MOOD, row.copy(pictureColours = PictureColours.MOOD).ownColour)
    }
}
