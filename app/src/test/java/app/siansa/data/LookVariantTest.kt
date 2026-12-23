package app.siansa.data

import androidx.test.core.app.ApplicationProvider
import app.siansa.ui.shortcutKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A look's own layout per row: shortcut tiles, a cover grid with one featured, a hero banner. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class LookVariantTest {
    @Test fun eachLookHasItsOwn() {
        assertEquals(listOf("Two a row", "Wide, with Play"), LookVariant.of(HomeLook.GRID).map { it.label })
        assertEquals(listOf(LookVariant.EVEN, LookVariant.FEATURED), LookVariant.of(HomeLook.COVER_GRID))
        assertEquals(listOf(LookVariant.HERO, LookVariant.HERO_THREE), LookVariant.of(HomeLook.BANNER))
        assertEquals(emptyList<LookVariant>(), LookVariant.of(HomeLook.LIST))
        // What each comes in, and what's saved for another look is left out.
        assertEquals(listOf(LookVariant.TWO, LookVariant.EVEN, LookVariant.HERO_THREE, null), listOf(HomeLook.GRID, HomeLook.COVER_GRID, HomeLook.BANNER, HomeLook.LIST).map { LookVariant.default(it) })
        assertEquals(LookVariant.HERO, LookVariant.shown(HomeLook.BANNER, LookVariant.HERO))
        assertEquals(LookVariant.EVEN, LookVariant.shown(HomeLook.COVER_GRID, LookVariant.HERO))
        assertEquals(LookVariant.TWO, LookVariant.shown(HomeLook.GRID, LookVariant.CHIPS))
    }

    @Test fun keptAndReadBack() {
        val saved = mapOf(HomeSection.QUICK to LookVariant.CHIPS, HomeSection.MADE_FOR_YOU to LookVariant.FEATURED)
        assertEquals(saved, LookVariant.parse(LookVariant.format(saved)))
        assertEquals(mapOf(HomeSection.QUICK to LookVariant.THREE), LookVariant.parse("quick:three,nothing:hero,made_for_you:sideways"))
        assertEquals(emptyMap<HomeSection, LookVariant>(), LookVariant.parse(null))
    }

    @Test fun keptPerRowAndClearedByReset() {
        fun settings() = SettingsRepository(ApplicationProvider.getApplicationContext())
        settings().setHomeVariant(HomeSection.QUICK, LookVariant.WIDE)
        settings().setHomeVariant(HomeSection.MADE_FOR_YOU, LookVariant.HERO)
        assertEquals(mapOf(HomeSection.QUICK to LookVariant.WIDE, HomeSection.MADE_FOR_YOU to LookVariant.HERO), settings().state.value.homeVariants)
        settings().resetHomeLooks()
        assertEquals(emptyMap<HomeSection, LookVariant>(), settings().state.value.homeVariants)
    }

    @Test fun aWideShortcutSaysWhatItIs() {
        assertEquals("Your hearts", shortcutKind("liked"))
        assertEquals("Mix", shortcutKind("mix/abc"))
        assertEquals("Album", shortcutKind("album/1"))
        assertEquals("Radio", shortcutKind("radio/mood/chill"))
        assertEquals("", shortcutKind("somewhere"))
    }

    @Test fun aHeroIsOnItsOwnOrHasTheNextThree() {
        assertEquals(listOf(0, 3), LookVariant.of(HomeLook.BANNER).map { it.rowsUnder })
        assertEquals(mapOf(HomeSection.MADE_FOR_YOU to LookVariant.HERO_FOUR), LookVariant.parse("made:hero4,quick:hero9"))
        assertEquals(LookVariant.HERO_THREE, LookVariant.HERO_FOUR.now)
    }

    @Test fun aRowsCardsCanHideTheirLines() {
        fun settings() = SettingsRepository(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        assertEquals(emptySet<HomeSection>(), settings().state.value.homeNoLines)
        settings().setHomeLinesShown(HomeSection.MADE_FOR_YOU, false)
        assertEquals(setOf(HomeSection.MADE_FOR_YOU), settings().state.value.homeNoLines)
        settings().setHomeLinesShown(HomeSection.MADE_FOR_YOU, true)
        assertEquals(emptySet<HomeSection>(), settings().state.value.homeNoLines)
        settings().setHomeLinesShown(HomeSection.QUICK, false)
        settings().resetHomeLooks()
        assertEquals(emptySet<HomeSection>(), settings().state.value.homeNoLines)
    }

    @Test fun aRowsSettingsSayWhatItIsAndGoBackToHowItCame() {
        // A tidier cog, each choice a line with what's chosen, and "Reset this row".
        assertEquals("Hero · Siansa Beats", app.siansa.ui.rowSummary(HomeLook.BANNER, PictureStyle.BEATS))
        assertEquals("Carousel", app.siansa.ui.rowSummary(HomeLook.CAROUSEL, PictureStyle.AUTO))
        fun settings() = SettingsRepository(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        for (section in listOf(HomeSection.MADE_FOR_YOU, HomeSection.QUICK)) {
            settings().setHomeLook(section, HomeLook.BANNER)
            settings().setHomeVariant(section, LookVariant.HERO)
            settings().setHomePicture(section, PictureStyle.FROST)
            settings().setHomeRowColour(section, PictureColours.GLOW)
            settings().setHomeNames(section, CardNames.ON)
            settings().setHomeLinesShown(section, false)
            settings().setHomeTitleShown(section, false)
        }
        settings().resetHomeRow(HomeSection.MADE_FOR_YOU)
        val s = settings().state.value
        // That row is as it came; the other keeps everything.
        assertEquals(setOf(HomeSection.QUICK), s.homeLooks.keys)
        assertEquals(mapOf(HomeSection.QUICK to LookVariant.HERO), s.homeVariants)
        assertEquals(mapOf(HomeSection.QUICK to PictureStyle.FROST), s.homePictures)
        assertEquals(mapOf(HomeSection.QUICK to PictureColours.GLOW), s.homeRowColours)
        assertEquals(mapOf(HomeSection.QUICK to CardNames.ON), s.homeNames)
        assertEquals(setOf(HomeSection.QUICK), s.homeNoLines)
        assertEquals(setOf(HomeSection.QUICK), s.homeUntitled)
        settings().resetHomeLooks()
    }
}
