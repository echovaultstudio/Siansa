package app.siansa.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Whether a newer Siansa is out, from the F-Droid repo's list (the owner, 14 Nov). */
class UpdateCheckTest {
    private val index = """
        {"repo": {"name": "Siansa"}, "apps": [],
         "packages": {
           "app.siansa": [
             {"versionName": "1.4.2", "versionCode": 140200},
             {"versionName": "1.5.0", "versionCode": 150000},
             {"versionName": "1.5.0", "versionCode": 150001}
           ],
           "app.screenkeeper": [{"versionName": "9.0.0", "versionCode": 1}]
         }}
    """.trimIndent()

    @Test fun theHighestVersionOfThisAppIsFound() {
        assertEquals("1.5.0", UpdateCheck.latestIn(index, "app.siansa"))
        assertNull(UpdateCheck.latestIn(index, "app.other"))
        assertNull(UpdateCheck.latestIn("not json", "app.siansa"))
    }

    @Test fun onlyAHigherVersionIsAnUpdate() {
        assertTrue(UpdateCheck.isNewer("1.5.0", "1.4.2"))
        assertTrue(UpdateCheck.isNewer("1.10.0", "1.9.9"))
        assertFalse(UpdateCheck.isNewer("1.5.0", "1.5.0"))
        assertFalse(UpdateCheck.isNewer("1.4.2", "1.5.0"))
        assertFalse(UpdateCheck.isNewer("1.5.0", "1.5.0-dev"))
        assertFalse(UpdateCheck.isNewer("garbage", "1.5.0"))
    }

    /** Issue #1811: the TV build's version name ends in "-tv"; only the numbers count. */
    @Test fun theTvBuildsEndingIsLeftAside() {
        assertFalse(UpdateCheck.isNewer("1.11.0", "1.11.0-tv"))
        assertFalse(UpdateCheck.isNewer("1.11.0", "1.11.0-tv-dev"))
        assertTrue(UpdateCheck.isNewer("1.12.0", "1.11.0-tv"))
    }

    /** Issue #1811: What's new marks the installed version by its numbers, on the TV and Dev builds too. */
    @Test fun theInstalledVersionIsFoundByItsNumbers() {
        assertTrue(UpdateCheck.isSame("1.11.0", "1.11.0"))
        assertTrue(UpdateCheck.isSame("1.11.0", "1.11.0-tv"))
        assertTrue(UpdateCheck.isSame("1.11.0", "1.11.0-tv-dev"))
        assertTrue(UpdateCheck.isSame("1.11.0", "1.11.0-dev"))
        assertFalse(UpdateCheck.isSame("1.11.0", "1.11.1-tv"))
        assertFalse(UpdateCheck.isSame("1.1.0", "1.11.0"))
        assertFalse(UpdateCheck.isSame("Unreleased", "1.11.0"))
    }
}
