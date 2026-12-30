package app.siansa.ui

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import app.siansa.data.PictureColours
import app.siansa.data.RecentPlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun asHomeAndFourOfItsOwn() {
        assertEquals(listOf("As Home", "None", "From the cover", "Glow", "Aura"), RowColour.entries.map { it.label })
        for (c in RowColour.entries) assertEquals(c, RowColour.of(c.own))
    }

    @Test fun aCardTakesTheColourOfThePictureOnIt() {
        CoverToneStore.put("red-cover", CoverTones(Color(0xFFC02020), Color(0xFFC02020)))
        val paint = painted(PictureColours.COVERS) { cardPaint(own, "red-cover") }
        assertEquals(CoverPaint.card(Color(0xFFC02020)).first, paint.base)
        assertTrue(paint.lights.isEmpty())
    }

    /** A list's pane is grey only when every cover in the list is: a black and white one gives way to the next with a colour. */
    @Test fun aListsPaneIsInItsFirstCoverWithAColour() {
        val grey = Color(0xFF333333)
        CoverToneStore.put("grey-1", CoverTones(grey, grey))
        CoverToneStore.put("grey-2", CoverTones(grey, grey))
        CoverToneStore.put("red-cover", CoverTones(Color(0xFFC02020), Color(0xFFC02020)))
        CoverToneStore.put("teal-cover", CoverTones(Color(0xFF108090), Color(0xFF108090)))
        fun line(cover: String) = CoverRowAction(app.siansa.mix.CoverRow(cover, app.siansa.mix.CoverRow.Kind.EPISODE, cover, "", cover, ""), false, {}, null, emptyList())
        val (one, two, broken) = listOf("grey-1", "grey-2", "unreadable").map(::line)
        val (red, teal, unread) = listOf("red-cover", "teal-cover", "not-read-yet").map(::line)
        val leads = mutableMapOf<String, CoverRowAction>()
        // One can't be read, the other is still being read.
        val reader: suspend (String) -> CoverTones? = { if (it == "not-read-yet") kotlinx.coroutines.awaitCancellation() else null }
        compose.setContent { CompositionLocalProvider(LocalCoverReader provides reader) {
            leads["the pane's own"] = paneLead(listOf(one, broken, red, teal), listOf(one, broken, red, teal))
            leads["another pane's"] = paneLead(listOf(one, two), listOf(teal, red, one, two))
            leads["none"] = paneLead(listOf(two, one), listOf(two, one))
            leads["waiting"] = paneLead(listOf(one, unread, red), listOf(one, unread, red))
        } }
        compose.waitForIdle()
        assertEquals(red, leads["the pane's own"])
        assertEquals(teal, leads["another pane's"])
        assertEquals(two, leads["none"])
        assertEquals("a cover before it isn't read yet", one, leads["waiting"])
    }

    @Test fun aGlowIsTheSameCardWithLights() {
        CoverToneStore.put("two-colours", CoverTones(Color(0xFFC02020), Color(0xFFC02020), listOf(Color(0xFF2040C0))))
        val paint = painted(PictureColours.GLOW) { cardPaint(own, "two-colours") }
        assertEquals(3, paint.lights.size)
        for (light in paint.lights) assertEquals(CardStrength.FULL.top, CoverPaint.toneOf(light), 1.0)
        assertEquals(CardStrength.FULL.foot, CoverPaint.toneOf(paint.base), 1.0)
    }

    @Test fun auraIsACardWithItsOwnLights() {
        CoverToneStore.put("two-colours", CoverTones(Color(0xFFC02020), Color(0xFFC02020), listOf(Color(0xFF2040C0))))
        val paint = painted(PictureColours.AURA) { cardPaint(own, "two-colours") }
        assertTrue(paint.aura)
        assertEquals(CoverPaint.cardAura(Color(0xFFC02020), listOf(Color(0xFF2040C0)), CardStrength.FULL), paint.lights)
    }

    @Test fun noneIsABoxOfThePagesOrNoBoxAtAll() {
        CoverToneStore.put("an-album", CoverTones(Color(0xFFC02020), Color(0xFFC02020)))
        val paints = mutableMapOf<String, CardPaint>()
        val boxes = mutableMapOf<String, Color>()
        var ink = Color.Unspecified
        compose.setContent { SiansaTheme {
            ink = androidx.compose.material3.MaterialTheme.colorScheme.onBackground
            // As the Design lab's Surfaces has every box: glass, then solid.
            for (surfaces in app.siansa.data.PillStyle.entries) CompositionLocalProvider(LocalGlassLook provides app.siansa.data.GlassLook(pills = surfaces)) {
                boxes[surfaces.name] = glassBoxFill
                CompositionLocalProvider(LocalPictureColours provides PictureColours.NONE) { paints["none beside ${surfaces.name}"] = cardPaint(own, "an-album") }
            }
            for (colour in PictureColours.OFFERED) CompositionLocalProvider(LocalPictureColours provides colour, LocalCardStrength provides CardStrength.FULL) {
                paints["${colour.id} beside"] = cardPaint(own, "an-album")
                paints["${colour.id} on its fade"] = cardPaint(own, "an-album", melts = true)
                paints["${colour.id} radio"] = cardPaint(own, melts = true)
                paints["${colour.id} white words"] = cardPaint(own, "an-album", plainable = false)
            }
        } }
        compose.waitForIdle()
        // Words beside or under the picture: a box as the page's other boxes are, nothing of the cover's in it.
        for (surfaces in app.siansa.data.PillStyle.entries) {
            val beside = paints.getValue("none beside ${surfaces.name}")
            assertEquals(surfaces.name, boxes.getValue(surfaces.name), beside.base)
            assertTrue(surfaces.name, beside.plain && !beside.open && beside.wash == null && beside.lights.isEmpty())
        }
        // Glass is see-through, so a page's top colour shows in it; solid isn't.
        assertTrue(boxes.getValue("GLASS").alpha < 0.2f)
        assertEquals(1f, boxes.getValue("SOLID").alpha, 0f)
        // Words on the picture's fade: no box and nothing filled, in the page's ink.
        val melted = paints.getValue("none on its fade")
        assertTrue(melted.plain && melted.open)
        assertEquals(Color.Transparent, melted.base)
        assertEquals(ink, melted.text)
        // Without a picture there's nothing to go out into the page: it keeps its box.
        assertTrue(paints.getValue("none radio").let { it.plain && !it.open && it.base == boxes.getValue("GLASS") })
        // A card drawn for white words keeps its cover's colour.
        assertEquals(paints.getValue("covers white words").base, paints.getValue("none white words").base)
        assertFalse(paints.getValue("none white words").plain)
        // The others are as they were, whatever stands where.
        for (colour in listOf("covers", "glow")) {
            assertFalse(colour, paints.getValue("$colour beside").plain)
            assertEquals(colour, paints.getValue("$colour beside").base, paints.getValue("$colour on its fade").base)
        }
    }

    /** Where you're heading goes by its row's Colour: white words on its cover's colour, the theme's ink on a box with None. */
    @Test fun whereYoureHeadingFollowsNone() {
        val mix = app.siansa.net.BeatsMixes.BeatsMix("next", "Next steps", "", false, emptyList(), emptyList(), null, listOf("s1"), 1)
        val heading = app.siansa.net.BeatsPortal.Heading("Faster", 118.0 to 128.0, 0.4 to 0.6, 0.6 to 0.4, mix)
        val inks = mutableMapOf<PictureColours, Color>()
        var ink = Color.Unspecified
        compose.setContent { SiansaTheme(ThemeChoice(mode = ThemeMode.LIGHT)) {
            ink = androidx.compose.material3.MaterialTheme.colorScheme.onSurface
            androidx.compose.foundation.layout.Column {
                for (colour in PictureColours.OFFERED) CompositionLocalProvider(
                    LocalPictureColours provides colour,
                    // What the card's words are drawn in, asked where its picture is.
                    LocalCoverDraw provides { _, _, _, _, _ -> inks[colour] = androidx.compose.material3.LocalContentColor.current },
                ) { HeadingCard("Where you're heading", heading, CrateRecord("next", "Next steps", "", listOf("a-cover"), emptyList(), onOpen = {}), pin = null) }
            }
        } }
        compose.waitForIdle()
        assertEquals(mapOf(PictureColours.NONE to ink, PictureColours.COVERS to Color.White, PictureColours.GLOW to Color.White, PictureColours.AURA to Color.White), inks)
    }

    @Test fun fadeFromBeforeIsReadAsTheCoversColour() {
        assertEquals(PictureColours.COVERS, PictureColours.FADE.now)
        assertFalse(PictureColours.FADE in PictureColours.OFFERED)
        assertEquals(PictureColours.COVERS, PictureColours.of("fade"))
        // A row saved with it follows Home.
        assertTrue(PictureColours.parse("quick:fade").isEmpty())
        assertEquals(RowColour.COVER, RowColour.of(PictureColours.FADE))
    }

    @Test fun moodFromBeforeIsReadAsTheCoversColour() {
        // Mood is gone: what was saved with it follows the cover, and no row keeps it as its own.
        assertEquals(PictureColours.COVERS, PictureColours.MOOD.now)
        assertEquals(PictureColours.COVERS, PictureColours.of("mood"))
        assertFalse(PictureColours.MOOD in PictureColours.OFFERED)
        assertEquals(listOf(PictureColours.NONE, PictureColours.COVERS, PictureColours.GLOW, PictureColours.AURA), PictureColours.OFFERED)
        assertEquals(listOf(null, PictureColours.NONE, PictureColours.COVERS, PictureColours.GLOW, PictureColours.AURA), RowColour.entries.map { it.own })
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
            val aura = CoverPaint.cardAura(c, emptyList(), strength)
            for (light in lights + cardGround(lights, strength) + aura + auraGround(aura)) assertTrue("$c at $intensity: ${whiteContrast(light)}", whiteContrast(light) >= 4.5f)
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
        assertEquals("Each cover once, and nothing without one", listOf("One", "Three", "Four"), colourSamples(recent).map { it.title })
        assertEquals(emptyList<ColourSample>(), colourSamples(emptyList()))
    }
}
