package app.siansa.ui

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import app.siansa.data.PictureColours
import app.siansa.data.RecentPlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A row's one Colour, and what each makes of a card. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RowColourTest {
    @get:Rule val compose = createComposeRule()

    private val own = Color(0xFF2E8B9A) to Color(0xFF143A52)

    /** The paint [of] a card in [colour] and [strength], as Home gives them. */
    private fun painted(colour: PictureColours, strength: CardStrength = CardStrength.FULL, of: @androidx.compose.runtime.Composable () -> CardPaint): CardPaint {
        var paint: CardPaint? = null
        compose.setContent { CompositionLocalProvider(LocalPictureColours provides colour, LocalCardStrength provides strength) { paint = of() } }
        compose.waitForIdle()
        return paint!!
    }

    @Test fun asHomeAndThreeOfItsOwn() {
        assertEquals(listOf("As Home", "From the cover", "Glow", "Mood"), RowColour.entries.map { it.label })
        for (c in RowColour.entries) assertEquals(c, RowColour.of(c.own))
    }

    @Test fun aCardTakesTheColourOfThePictureOnIt() {
        CoverToneStore.put("red-cover", CoverTones(Color(0xFFC02020), Color(0xFFC02020)))
        val paint = painted(PictureColours.COVERS) { cardPaint(own, "red-cover") }
        assertEquals(CoverPaint.card(Color(0xFFC02020)).first, paint.base)
        assertTrue(paint.lights.isEmpty())
    }

    @Test fun aGlowIsTheSameCardWithLights() {
        CoverToneStore.put("two-colours", CoverTones(Color(0xFFC02020), Color(0xFFC02020), listOf(Color(0xFF2040C0))))
        val paint = painted(PictureColours.GLOW) { cardPaint(own, "two-colours") }
        assertEquals(3, paint.lights.size)
        for (light in paint.lights) assertEquals(CardStrength.FULL.top, CoverPaint.toneOf(light), 1.0)
        assertEquals(CardStrength.FULL.foot, CoverPaint.toneOf(paint.base), 1.0)
    }

    @Test fun moodIsTheSongsOrForACardWithNoneTheNearestToItsOwnColour() {
        // A radio: no songs, no cover. Teal is Relaxed's.
        val radio = painted(PictureColours.MOOD) { cardPaint(own) }
        assertEquals("Relaxed", moodName(nearestMoodPaint(own)))
        assertEquals(coverCardPaint(nearestMoodPaint(own).first, nearestMoodPaint(own).second).base, radio.base)
    }

    @Test fun moodNotKnownKeepsTheCoversColour() {
        CoverToneStore.put("an-album", CoverTones(Color(0xFFC02020), Color(0xFFC02020)))
        val album = painted(PictureColours.MOOD) { cardPaint(own, "an-album") }
        assertEquals(CoverPaint.card(Color(0xFFC02020)).first, album.base)
    }

    @Test fun homesIntensityIsOnEveryKindOfCard() {
        val half = CardStrength.of(50)
        val card = painted(PictureColours.COVERS, half) { cardPaint(own) }
        assertEquals(half.top, CoverPaint.toneOf(card.base), 1.0)
    }

    /** White words on a glow, wherever they are on it: WCAG's 4.5 to 1, for a yellow or white cover as for a black one. */
    @Test fun whiteWordsReadOnAGlow() {
        val covers = listOf(Color.Yellow, Color.White, Color.Black, Color.Red, Color.Green, Color.Blue, Color(0xFFE8D44D), Color(0xFF808080))
        for (intensity in listOf(0, 50, 100)) for (c in covers) {
            val strength = CardStrength.of(intensity)
            val lights = cardLights(c, emptyList(), strength)
            for (light in lights + cardGround(lights, strength)) assertTrue("$c at $intensity: ${whiteContrast(light)}", whiteContrast(light) >= 4.5f)
        }
    }

    @Test fun aGreyCoversGlowIsGreyInThreeShades() {
        val lights = cardLights(Color(0xFF808080), emptyList(), CardStrength.FULL)
        assertTrue(lights.all { CoverPaint.isGrey(it) })
        assertEquals(3, lights.distinct().size)
    }

    @Test fun theColourIsTriedOnWhatYouPlayedLast() {
        val recent = listOf(RecentPlay("album/1", "One", "a"), RecentPlay("liked", "Liked songs"), RecentPlay("mix/1", "Two", "a"), RecentPlay("album/2", "Three", "b"),
            RecentPlay("album/3", "Four", "c"), RecentPlay("album/4", "Five", "d"))
        assertEquals(listOf("One", "Three", "Four"), colourSamples(recent).map { it.title })
        assertEquals(emptyList<ColourSample>(), colourSamples(emptyList()))
    }
}
