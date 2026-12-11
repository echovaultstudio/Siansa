package app.siansa.ui

import app.siansa.data.Service
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The phone's pages the TV leaves out (issue #1684): Discover and Settings › Discovery. */
class OnTvTest {
    @Test fun discoverAndDiscoveryDontOpenOnTheTv() {
        for (route in listOf("discover", "discover/artists", "settings/discovery")) {
            assertFalse(route, OnTv.opens(route, tv = true))
            assertTrue("$route still opens on the phone", OnTv.opens(route, tv = false))
        }
        assertTrue(OnTv.opens("settings/sound", tv = true))
    }

    @Test fun aServiceLinksOnlyToPagesTheTvHas() {
        for (service in Service.entries) {
            assertTrue(usedFor(service, tv = true).none { (_, _, route) -> route in OnTv.leftOutPages })
        }
        // On the phone, nothing changes.
        assertEquals("settings/discovery", usedFor(Service.AUDIOMUSE, tv = false).single().third)
        assertEquals(emptyList<Any>(), usedFor(Service.AUDIOMUSE, tv = true))
        assertTrue(usedFor(Service.BEATS, tv = false).any { it.third == "settings/discovery" })
    }

    @Test fun aServicePageWithNothingToLinkHasNoUsedForHeading() {
        val page = listOf(java.io.File("src/main/java/app/siansa/ui/ConnectionsHub.kt"), java.io.File("app/src/main/java/app/siansa/ui/ConnectionsHub.kt"))
            .first { it.isFile }.readText()
        val heading = page.indexOf("Heading(\"Used for\")")
        val guard = page.lastIndexOf("if (uses.isNotEmpty()) {", heading)
        // The heading is just inside the check for lines to show, after its divider.
        assertTrue(guard in 0 until heading)
        assertEquals(2, page.substring(guard, heading).count { it == '\n' })
    }
}
