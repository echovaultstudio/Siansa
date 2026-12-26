package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.siansa.data.GlassLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * One slider for every corner (Settings › Design lab › Shapes and surfaces › Corners): the design set's Piece and Card
 * are the look's, so a card, a cover, a tile, a badge, a small button and a box to type in all follow it, and so does
 * what Material draws by itself. Pills, the search bars and sheets keep their shape.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CornersTest {
    @get:Rule val compose = createComposeRule()

    private class Seen(
        val piece: Dp, val card: Dp, val material: Shapes, val block: Shape, val cardShape: Shape, val pieceShape: Shape,
        val shortcut: Dp, val mini: Dp, val sheet: Dp, val round: Shape,
    )

    /** Every corner as it's read where this is called. */
    @Composable
    private fun see() = Seen(
        Corner.Piece, Corner.Card, MaterialTheme.shapes, FieldShape.Block, glassCardShape, glassPieceShape,
        QUICK_TILE_CORNER, MINI_COVER_CORNER, Corner.Sheet, Corner.Round,
    )

    /** What's drawn with each of [looks], inside the app's theme as MainActivity sets it up: the look first, the theme in it. */
    private fun seen(vararg looks: GlassLook): List<Seen> {
        val out = arrayOfNulls<Seen>(looks.size)
        compose.setContent {
            looks.forEachIndexed { i, look ->
                CompositionLocalProvider(LocalGlassLook provides look) {
                    SiansaTheme { out[i] = see() }
                }
            }
        }
        compose.waitForIdle()
        return out.map { it!! }
    }

    @Test fun asTheLookComesTheyAreTheSetsOwnAndMaterialsOwn() {
        val (now) = seen(GlassLook.Default)
        assertEquals(8.dp, now.piece)
        assertEquals(16.dp, now.card)
        // Material's own steps, so nothing it draws moved when its shapes came from the look.
        val own = Shapes()
        assertEquals(own.extraSmall, now.material.extraSmall)
        assertEquals(own.small, now.material.small)
        assertEquals(own.medium, now.material.medium)
        assertEquals(own.large, now.material.large)
        assertEquals(own.extraLarge, now.material.extraLarge)
    }

    @Test fun theSliderMovesEveryCornerTogether() {
        val square = GlassLook(corner = 0)
        val round = GlassLook(corner = 100)
        for ((look, at) in listOf(square, round).zip(seen(square, round))) {
            val card = look.cardCornerDp.dp
            val piece = card / 2
            assertEquals(card, at.card)
            assertEquals(piece, at.piece)
            // Siansa's own shapes and named corners.
            assertEquals(RoundedCornerShape(card), at.cardShape)
            assertEquals(RoundedCornerShape(piece), at.pieceShape)
            assertEquals(RoundedCornerShape(card), at.block)
            assertEquals(piece, at.shortcut)
            assertEquals(piece, at.mini)
            // What Material draws by itself: a piece's corner, a card's, and the steps under and between them.
            assertEquals(RoundedCornerShape(piece / 2), at.material.extraSmall)
            assertEquals(RoundedCornerShape(piece), at.material.small)
            assertEquals(RoundedCornerShape((piece + card) / 2), at.material.medium)
            assertEquals(RoundedCornerShape(card), at.material.large)
            // Sheets, dialogs and pills keep their shape.
            assertEquals(Shapes().extraLarge, at.material.extraLarge)
            assertEquals(24.dp, at.sheet)
            assertEquals(RoundedCornerShape(percent = 50), at.round)
        }
        assertEquals(GlassLook.CORNER_LEAST, square.cardCornerDp)
        assertEquals(GlassLook.CORNER_MOST, round.cardCornerDp)
    }

    /** The slider moved while a page is up: what's on it takes the new corners, Material's shapes too, with nothing kept from before. */
    @Test fun movingTheSliderMovesWhatIsAlreadyDrawn() {
        var look by mutableStateOf(GlassLook(corner = 0))
        var at: Seen? = null
        var drawn = 0
        compose.setContent {
            CompositionLocalProvider(LocalGlassLook provides look) {
                SiansaTheme {
                    drawn++
                    at = see()
                }
            }
        }
        compose.waitForIdle()
        assertEquals(GlassLook.CORNER_LEAST.dp, at!!.card)
        assertEquals(RoundedCornerShape(GlassLook.CORNER_LEAST.dp), at!!.material.large)
        val before = drawn
        look = GlassLook(corner = 100)
        compose.waitForIdle()
        assertTrue("drawn again", drawn > before)
        val now = at!!
        val card = GlassLook.CORNER_MOST.dp
        assertEquals(card, now.card)
        assertEquals(card / 2, now.piece)
        assertEquals(RoundedCornerShape(card), now.cardShape)
        assertEquals(RoundedCornerShape(card / 2), now.pieceShape)
        assertEquals(RoundedCornerShape(card), now.block)
        assertEquals(card / 2, now.shortcut)
        assertEquals(card / 2, now.mini)
        assertEquals(RoundedCornerShape(card / 4), now.material.extraSmall)
        assertEquals(RoundedCornerShape(card / 2), now.material.small)
        assertEquals(RoundedCornerShape(card * 3 / 4), now.material.medium)
        assertEquals(RoundedCornerShape(card), now.material.large)
    }

    /**
     * Material's largest shape is the one that doesn't follow the slider: it's for what Material itself puts up (a sheet,
     * a dialog), never asked for by a page, whose cards and pictures have a card's or a piece's corner.
     */
    @Test fun noPageAsksForTheShapeThatStaysPut() {
        val root = listOf(File("src/main/java/app/siansa"), File("app/src/main/java/app/siansa")).first { it.isDirectory }
        val files = root.walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("found the app's files", files.size > 100)
        val found = files.flatMap { f -> f.readLines().mapIndexedNotNull { i, line -> if (Regex("""shapes\.extraLarge|CardDefaults\.(shape|elevatedShape|outlinedShape)""").containsMatchIn(line)) "${f.name}:${i + 1}" else null } }
        assertTrue("Use glassCardShape or glassPieceShape (the look's corners), not a shape of Material's that stays as it is, at: $found", found.isEmpty())
    }
}
