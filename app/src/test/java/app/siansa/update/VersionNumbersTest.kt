package app.siansa.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Siansa's version numbers compared, for What's new. */
class VersionNumbersTest {
    @Test fun onlyAHigherVersionIsNewer() {
        assertTrue(VersionNumbers.isNewer("1.5.0", "1.4.2"))
        assertTrue(VersionNumbers.isNewer("1.10.0", "1.9.9"))
        assertFalse(VersionNumbers.isNewer("1.5.0", "1.5.0"))
        assertFalse(VersionNumbers.isNewer("1.4.2", "1.5.0"))
        assertFalse(VersionNumbers.isNewer("1.5.0", "1.5.0-dev"))
        assertFalse(VersionNumbers.isNewer("garbage", "1.5.0"))
    }

    /** Issue #1811: the TV build's version name ends in "-tv"; only the numbers count. */
    @Test fun theTvBuildsEndingIsLeftAside() {
        assertFalse(VersionNumbers.isNewer("1.11.0", "1.11.0-tv"))
        assertFalse(VersionNumbers.isNewer("1.11.0", "1.11.0-tv-dev"))
        assertTrue(VersionNumbers.isNewer("1.12.0", "1.11.0-tv"))
    }

    /** A beta has what its release will have, and the release after it is newer. */
    @Test fun aBetaCountsAsItsRelease() {
        assertFalse(VersionNumbers.isNewer("2.2.0", "2.2.0-beta1"))
        assertTrue(VersionNumbers.isNewer("2.2.0-beta1", "2.1.0"))
        assertTrue(VersionNumbers.isSame("2.2.0-beta2", "2.2.0-beta2-tv"))
    }

    /** Issue #1811: What's new marks the installed version by its numbers, on the TV and Dev builds too. */
    @Test fun theInstalledVersionIsFoundByItsNumbers() {
        assertTrue(VersionNumbers.isSame("1.11.0", "1.11.0"))
        assertTrue(VersionNumbers.isSame("1.11.0", "1.11.0-tv"))
        assertTrue(VersionNumbers.isSame("1.11.0", "1.11.0-tv-dev"))
        assertTrue(VersionNumbers.isSame("1.11.0", "1.11.0-dev"))
        assertFalse(VersionNumbers.isSame("1.11.0", "1.11.1-tv"))
        assertFalse(VersionNumbers.isSame("1.1.0", "1.11.0"))
        assertFalse(VersionNumbers.isSame("Unreleased", "1.11.0"))
    }
}
