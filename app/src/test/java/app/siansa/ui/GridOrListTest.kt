package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Grids of albums and the like are three across; the list is one per row (issue #289). */
class GridOrListTest {
    @Test fun aPhoneIsThreeAcross() {
        assertEquals(3, GRID_COLUMNS)
        assertEquals(3, columnsFor(411))
    }

    /** On the TV's wide screen, six across, as its own Library (issue #980). */
    @Test fun theTvIsSixAcross() {
        assertEquals(6, gridColumns(960, tv = true))
        assertEquals(3, gridColumns(411, tv = false))
    }
}
