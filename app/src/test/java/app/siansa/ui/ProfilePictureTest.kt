package app.siansa.ui

import androidx.compose.ui.graphics.Color
import app.siansa.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfilePictureTest {
    @Test fun lettersAreTheSavedOnesElseTheNamesFirstLetter() {
        assertEquals("MX", PictureLook.letters("mx", "max"))
        assertEquals("M", PictureLook.letters("", "max"))
        assertEquals("K", PictureLook.letters("  ", "kids"))
        assertEquals("7", PictureLook.letters("", "7th-floor"))
        assertEquals("before a name is set, the M it always showed", "M", PictureLook.letters("", ""))
        assertEquals("a name starting with a symbol uses its first letter", "A", PictureLook.letters("", "_anna"))
        assertEquals("Settings' name for a login without a user name", "A", PictureLook.letters("", "API key"))
    }

    @Test fun onlyTwoLettersOrDigitsAreKept() {
        assertEquals("AB", PictureLook.cleanLetters("abc"))
        assertEquals("A1", PictureLook.cleanLetters("a-1!x"))
        assertEquals("", PictureLook.cleanLetters(" .!"))
        assertEquals("a letter that grows in capitals still keeps two", "SS", PictureLook.cleanLetters("ßß"))
    }

    @Test fun anUnknownColourFallsBackToTheGradient() {
        assertNull(PictureLook.colour(""))
        assertNull(PictureLook.colour("NO_LONGER_OFFERED"))
        assertEquals(Color(0xFF6A4FD8), PictureLook.colour("VIOLET"))
    }

    @Test fun everyColourIsItsOwnAndWhiteLettersReadOnIt() {
        val colours = PictureLook.colours
        assertEquals(colours.size, colours.map { it.first }.toSet().size)
        assertEquals(colours.size, colours.map { it.second }.toSet().size)
        // Big bold letters: at least 3 to 1 against white (WCAG AA for large text).
        for ((name, colour) in colours) assertTrue("$name: ${contrastOf(Color.White, colour)}", contrastOf(Color.White, colour) >= 3f)
    }

    @Test fun aPhotoKeepsItsMiddleSquare() {
        assertEquals(Triple(420, 0, 1080), PictureLook.centreSquare(1920, 1080))
        assertEquals(Triple(0, 420, 1080), PictureLook.centreSquare(1080, 1920))
        assertEquals(Triple(0, 0, 500), PictureLook.centreSquare(500, 500))
    }

    @Test fun aBigPhotoIsReadSmallerButNeverBelowTheKeptSize() {
        assertEquals(1, PictureLook.sampleSize(300, 300))
        assertEquals(1, PictureLook.sampleSize(383, 1000))
        assertEquals(2, PictureLook.sampleSize(384, 1000))
        val sample = PictureLook.sampleSize(4000, 3000)
        assertTrue(3000 / sample >= PictureLook.PHOTO_SIDE)
        assertTrue(3000 / (sample * 2) < PictureLook.PHOTO_SIDE)
    }

    @Test fun theDraftStartsFromThisLoginsSettings() {
        val draft = PictureDraft.of(AppSettings(pictureColour = "TEAL", pictureLetters = "kx!", picturePhoto = ""))
        assertEquals(PictureDraft("TEAL", "KX", ""), draft)
        assertFalse(draft.usesPhoto)
        assertTrue(draft.copy(photo = "abc").usesPhoto)
    }

    @Test fun doneSavesThePickedTab() {
        val withPhoto = PictureDraft("TEAL", "KX", "abc")
        assertEquals(withPhoto, withPhoto.toSave(photoPicked = true))
        assertEquals("Letters and colour picked: the photo goes, the letters and colour stay", PictureDraft("TEAL", "KX", ""), withPhoto.toSave(photoPicked = false))
    }

    @Test fun aPhotoStandsUprightAsItsCameraNoted() {
        assertEquals(0 to false, PictureLook.uprightFix(1))
        assertEquals(0 to false, PictureLook.uprightFix(0))
        assertEquals("saved sideways, the usual phone photo", 90 to false, PictureLook.uprightFix(6))
        assertEquals(180 to false, PictureLook.uprightFix(3))
        assertEquals(270 to false, PictureLook.uprightFix(8))
        // The mirrored forms are mirrored back as well as turned.
        assertEquals(0 to true, PictureLook.uprightFix(2))
        assertEquals("flipped top to bottom: mirrored and half a turn", 180 to true, PictureLook.uprightFix(4))
        assertEquals(90 to true, PictureLook.uprightFix(5))
        assertEquals(270 to true, PictureLook.uprightFix(7))
    }

    @Test fun rotateGoesRoundInQuarterTurns() {
        assertEquals(listOf(1, 2, 3, 0), generateSequence(0) { PictureLook.oneMoreTurn(it) }.drop(1).take(4).toList())
    }

    @Test fun doneTurnsThePhotoOnceAndOnlyWhenTurned() {
        var calls = 0
        val turn = { photo: String, turns: Int -> calls++; "$photo+$turns" }
        assertEquals(PictureDraft("", "", "p+3"), PictureDraft("", "", "p", turns = 3).toSave(photoPicked = true, turn = turn))
        assertEquals(1, calls)
        assertEquals("no turns: nothing saved again", PictureDraft("", "", "p"), PictureDraft("", "", "p", turns = 0).toSave(true, turn))
        assertEquals("letters picked: no photo, no turning", PictureDraft("", "", ""), PictureDraft("", "", "p", turns = 2).toSave(false, turn))
        assertEquals(1, calls)
        assertEquals("a photo that can't be turned stays as it was", PictureDraft("", "", "p"), PictureDraft("", "", "p", turns = 1).toSave(true) { _, _ -> null })
    }
}
