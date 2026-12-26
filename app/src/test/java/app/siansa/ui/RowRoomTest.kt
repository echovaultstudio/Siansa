package app.siansa.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What a tapped settings row is cut to ([RowCut]): its shape with room at each side between its corners, so a line's
 * first letter, which begins right at the row's edge, is no longer cut there; the corners stay round.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class RowRoomTest {
    private val density = Density(2f)
    private val size = Size(400f, 120f)
    private val corner = 8.dp

    private fun inside(x: Float, y: Float): Boolean {
        val path = (RowCut(RoundedCornerShape(corner)).createOutline(size, LayoutDirection.Ltr, density) as Outline.Generic).path
        // A small square round the point: inside when the path covers it.
        val spot = androidx.compose.ui.graphics.Path().apply { addRect(androidx.compose.ui.geometry.Rect(x - 0.25f, y - 0.25f, x + 0.25f, y + 0.25f)) }
        val both = androidx.compose.ui.graphics.Path.combine(androidx.compose.ui.graphics.PathOperation.Intersect, path, spot)
        return !both.isEmpty && both.getBounds().width > 0.4f
    }

    @Test fun thereIsRoomPastEachSideBetweenTheCorners() {
        val room = with(density) { ROW_CUT_ROOM.toPx() }
        assertTrue("just left of the row, at its middle", inside(-room / 2, size.height / 2))
        assertTrue("just right of the row, at its middle", inside(size.width + room / 2, size.height / 2))
        assertTrue("no further than the room", !inside(-room - 2f, size.height / 2))
        assertTrue("no further than the room", !inside(size.width + room + 2f, size.height / 2))
    }

    @Test fun theCornersStayRoundAndTheRowIsWhole() {
        // Its very corners are cut away, as the shape's are, and there's no room beside them.
        assertTrue(!inside(1f, 1f))
        assertTrue(!inside(size.width - 1f, size.height - 1f))
        assertTrue(!inside(-2f, 2f))
        // The row itself is all there.
        assertTrue(inside(size.width / 2, 1f))
        assertTrue(inside(size.width / 2, size.height / 2))
        assertTrue(inside(1f, size.height / 2))
    }

    @Test fun oneCutForOneShape() {
        assertEquals(RowCut(RoundedCornerShape(corner)), RowCut(RoundedCornerShape(corner)))
    }
}
