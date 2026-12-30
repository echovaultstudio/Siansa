package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** About says which test build is installed, by the number its download has. */
class AboutTestBuildTest {
    @Test fun aBuildFromDevShowsItsNumber() {
        assertEquals(listOf("Build" to "987"), testBuildRows(987, "dev"))
    }

    @Test fun anExperimentIsNamed() {
        assertEquals(listOf("Build" to "985", "Experiment" to "covers-and-player"), testBuildRows(985, "experiment/covers-and-player"))
        assertEquals(listOf("Build" to "985", "Experiment" to "claude/try-out"), testBuildRows(985, "claude/try-out"))
    }

    @Test fun aReleaseOrABuildMadeByHandShowsNothing() {
        assertEquals(emptyList<Pair<String, String>>(), testBuildRows(1, ""))
    }
}
