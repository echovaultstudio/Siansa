package app.siansa.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.siansa.mix.CardRow
import app.siansa.mix.PinnedCard
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A Home arranged when there were other card types comes back in the ones there are, each row as the nearest one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class HomeCardTest {
    @org.junit.Before fun before() = installedBefore()

    private fun now(look: HomeLook?, variant: LookVariant? = null, size: CrateSize = CrateSize.BIG, carousel: Boolean = false) = HomeCard.of(look, variant, size, carousel)

    @Test fun aTypeThereIsNoMoreIsTheOneThatDoesItsJob() {
        assertEquals(HomeCard(HomeLook.BANNER, null, CrateSize.BIG), now(HomeLook.BIG))
        assertEquals(HomeCard(HomeLook.LIST, null, CrateSize.BIG), now(HomeLook.COVER_ROWS))
        // A play button was one slim card with ▶: Shortcuts' wide card.
        assertEquals(HomeCard(HomeLook.GRID, LookVariant.WIDE, CrateSize.BIG), now(HomeLook.BUTTON))
        assertEquals(HomeCard(HomeLook.BANNER, LookVariant.HERO_THREE, CrateSize.BIG), now(HomeLook.BANNER, LookVariant.CARD))
        assertEquals(HomeCard(HomeLook.BANNER, LookVariant.HERO_THREE, CrateSize.BIG), now(HomeLook.BANNER, LookVariant.HERO_FOUR))
        for (tiles in listOf(LookVariant.THREE, LookVariant.BIG, LookVariant.CHIPS)) assertEquals(LookVariant.TWO, now(HomeLook.GRID, tiles).variant)
    }

    @Test fun theSmallerCarouselsAreTilesOfTheirSize() {
        assertEquals(HomeCard(HomeLook.TILES, null, CrateSize.BIG), now(HomeLook.CAROUSEL, size = CrateSize.COMPACT))
        assertEquals(HomeCard(HomeLook.TILES, null, CrateSize.SMALL), now(HomeLook.CAROUSEL, size = CrateSize.SMALL))
        assertEquals(HomeCard(HomeLook.CAROUSEL, null, CrateSize.BIG), now(HomeLook.CAROUSEL))
        // A row that came as a carousel, made smaller with nothing else chosen.
        assertEquals(HomeCard(HomeLook.TILES, null, CrateSize.SMALL), now(null, size = CrateSize.SMALL, carousel = true))
        // One that came as tiles stays as it came.
        assertEquals(HomeCard(null, null, CrateSize.SMALL), now(null, size = CrateSize.COMPACT))
    }

    /** Done to what's done already, it changes nothing: it's asked every time the settings are read. */
    @Test fun onceIsEnough() {
        for (look in HomeLook.entries + null) for (variant in LookVariant.entries + null) for (size in CrateSize.entries) for (carousel in listOf(true, false)) {
            val once = now(look, variant, size, carousel)
            assertEquals("$look $variant $size", once, now(once.look, once.variant, once.size, carousel))
        }
    }

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun anOlderHomeIsReadAndKeptAsItIsNow() {
        SettingsRepository(context).resetHomeLooks()
        val store = SettingsRepository(context)
        store.setHomeLook(HomeSection.RECENT, HomeLook.COVER_ROWS)
        store.setHomeLook(HomeSection.ADDED, HomeLook.BUTTON)
        store.setHomeLook(HomeSection.GENRES, HomeLook.LIST)
        store.setHomeVariant(HomeSection.QUICK, LookVariant.CHIPS)
        store.setHomePicture(HomeSection.ADDED, PictureStyle.COVER)
        // Read again, as after an update or an older backup.
        repeat(2) {
            val s = SettingsRepository(context).current
            assertEquals(mapOf(HomeSection.RECENT to HomeLook.LIST, HomeSection.ADDED to HomeLook.GRID, HomeSection.GENRES to HomeLook.LIST), s.homeLooks)
            assertEquals(mapOf(HomeSection.QUICK to LookVariant.TWO, HomeSection.ADDED to LookVariant.WIDE), s.homeVariants)
            // The rest of a row's choices are as they were.
            assertEquals(mapOf(HomeSection.ADDED to PictureStyle.COVER), s.homePictures)
        }
        SettingsRepository(context).resetHomeLooks()
    }

    @Test fun smallTilesMadeACarouselAreBigAgain() {
        fun settings() = SettingsRepository(context)
        settings().setHomeLook(HomeSection.RECENT, HomeLook.TILES)
        settings().setHomeCarouselSize(HomeSection.RECENT, CrateSize.SMALL)
        assertEquals(CrateSize.SMALL, settings().current.carouselSize(HomeSection.RECENT))
        settings().setHomeLook(HomeSection.RECENT, HomeLook.CAROUSEL)
        // Else it would be read as the small carousel of before, and turn back into tiles.
        assertEquals(HomeLook.CAROUSEL, settings().current.homeLooks[HomeSection.RECENT])
        assertEquals(CrateSize.BIG, settings().current.carouselSize(HomeSection.RECENT))
        settings().resetHomeLooks()
    }

    @Test fun yourCardsComeAlongToo() {
        fun card(row: String) = Json { ignoreUnknownKeys = true }.decodeFromString(PinnedCard.serializer(), """{"id":"c1","title":"Mine","row":$row}""")
        assertEquals(HomeLook.GRID to LookVariant.WIDE, card("""{"look":"BUTTON"}""").homeRow.let { it.look to it.variant })
        // With a choice there is no more (the pictures of a hero's cards), left out.
        assertEquals(HomeLook.BANNER to LookVariant.HERO_THREE, card("""{"look":"BANNER","variant":"HERO_FOUR","heroCardPicture":"COVER"}""").homeRow.let { it.look to it.variant })
        assertEquals(HomeLook.TILES to CrateSize.SMALL, card("""{"look":"CAROUSEL","size":"SMALL"}""").homeRow.let { it.look to it.size })
        // Made a carousel now, it stays one.
        val small = CardRow(HomeLook.TILES, size = CrateSize.SMALL)
        assertEquals(HomeLook.CAROUSEL, small.withLook(HomeLook.CAROUSEL).now.look)
        assertEquals(CrateSize.SMALL, small.withLook(HomeLook.LIST).size)
    }
}
