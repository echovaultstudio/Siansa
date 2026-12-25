package app.siansa.ui

import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.mix.CardRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Material 3's own card types (Browse, Strip, Plain): offered for every row, swiped through, and with nothing of Siansa's cards to choose. */
class MaterialLooksTest {
    @Test fun theyAreOfferedAfterSiansasOwn() {
        assertEquals(listOf(HomeLook.BROWSE, HomeLook.STRIP, HomeLook.PLAIN), HomeLook.OFFERED.takeLast(3))
        assertEquals(setOf(HomeLook.BROWSE, HomeLook.STRIP, HomeLook.PLAIN), HomeLook.MATERIAL)
        // Three across in a cog: a whole line of their own.
        assertEquals(0, HomeLook.OFFERED.size % 3)
        for (look in HomeLook.MATERIAL) {
            assertTrue("$look", look.kept)
            assertEquals("$look", look, HomeLook.parse("recent:${look.id}")[HomeSection.RECENT])
            assertTrue("$look has plain words", look.label.isNotBlank() && look.hint.isNotBlank() && "Material" !in look.label + look.hint)
        }
    }

    @Test fun theyAreSwipedThroughAndOneThingAloneIsAHero() {
        for (look in HomeLook.MATERIAL) {
            assertTrue("$look", swiped(look))
            assertTrue("$look", standsAlone(look, 1))
            assertFalse("$look", standsAlone(look, 2))
        }
    }

    @Test fun theirCogSaysWhatIsntTheirsToChoose() {
        val row = RowOf(HomeSection.RECENT)
        val plain = rowLines(row, CardRow(HomeLook.PLAIN))
        assertEquals("Your theme's colours", plain.colour)
        assertEquals("Under the picture", plain.names)
        assertNull(plain.descriptions)
        // A row of mixes has no picture to choose in them: each mix has its covers.
        val mixes = RowOf(HomeSection.MADE_FOR_YOU)
        for (look in HomeLook.MATERIAL) {
            assertEquals("$look", emptyList<app.siansa.data.PictureStyle>(), pictureChoices(mixes, CardRow(look)))
            assertEquals("$look", "Its covers", rowLines(mixes, CardRow(look)).pictures)
        }
        for (look in listOf(HomeLook.BROWSE, HomeLook.STRIP)) {
            val lines = rowLines(row, CardRow(look))
            assertEquals("$look", "Pictures as they are", lines.colour)
            assertEquals("$look", "On the picture", lines.names)
            assertEquals("$look", "No room on these pictures", lines.descriptions)
        }
    }

    @Test fun onThisDayHasNoHowManyToSet() {
        for (look in HomeLook.MATERIAL) {
            assertEquals("$look", "All of them", rowLines(RowOf(HomeSection.ON_THIS_DAY), CardRow(look)).amount)
            assertNull("$look", rowLines(RowOf(HomeSection.RECENT), CardRow(look)).amount)
        }
    }

    /** What was chosen for another type (its pictures off, a colour of its own, names on the picture) doesn't reach a Material row, and stays saved. */
    @Test fun aMaterialRowIsDrawnWithNothingOfAnotherTypesChoices() {
        val chosen = CardRow(HomeLook.TILES, picture = app.siansa.data.PictureStyle.PLAIN, names = app.siansa.data.CardNames.ON).withColour(app.siansa.data.PictureColours.GLOW)
        assertEquals(chosen, chosen.drawn)
        for (look in HomeLook.MATERIAL) {
            val row = chosen.copy(look = look)
            assertEquals("$look", app.siansa.data.PictureStyle.AUTO, row.drawn.picture)
            assertEquals("$look", app.siansa.data.CardNames.AUTO, row.drawn.names)
            assertNull("$look", row.drawn.ownColour)
            // Still saved for when it's another type again.
            assertEquals("$look", app.siansa.data.PictureColours.GLOW, row.ownColour)
            assertEquals("$look", chosen, row.copy(look = HomeLook.TILES))
        }
    }

    /** With Play on tap, a tap plays and held it opens; an artist's radio held opens its artist: both reach these cards. */
    @Test fun aHoldIsKeptForTheseCardsToo() {
        var opened = 0; var played = 0
        val album = HomeItem("a", "A", open = { opened++ }, play = { played++ }).tapped(plays = true)
        album.open(); album.hold?.invoke()
        assertEquals(1 to 1, played to opened)
        val source = java.io.File(listOf("src/main/java/app/siansa/ui/MaterialLooks.kt", "app/src/main/java/app/siansa/ui/MaterialLooks.kt").first { java.io.File(it).exists() }).readText()
        assertEquals("every card here takes a tap and a hold", 2, Regex("""\.tapAndHold\(item\)""").findAll(source).count())
        assertFalse("no card takes a tap alone", "onClick = item.open, modifier" in source || ".clickable(" in source)
    }
}
