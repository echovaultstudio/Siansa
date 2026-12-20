package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which of now playing's two pages a drag on the name ends on (docs/glass/rules.md › Now playing). */
class PageAfterDragTest {
    @Test fun letGoSlowlyItSettlesOnTheNearerPage() {
        assertEquals(0, pageAfterDrag(position = 0.2f, velocity = 0f))
        assertEquals(1, pageAfterDrag(position = 0.6f, velocity = 0f))
        assertEquals(1, pageAfterDrag(position = 0.5f, velocity = -100f))
    }

    @Test fun aFlickGoesItsWayFromAnywhere() {
        assertEquals(1, pageAfterDrag(position = 0.05f, velocity = -900f))
        assertEquals(0, pageAfterDrag(position = 0.95f, velocity = 900f))
    }
}
