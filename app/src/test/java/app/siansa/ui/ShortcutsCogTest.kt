package app.siansa.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.data.RecentPlay
import app.siansa.data.ShortcutFill
import app.siansa.data.movedPin
import app.siansa.mix.ArtistsFrom
import app.siansa.mix.CardRow
import app.siansa.mix.ListenRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Shortcuts' cog has what's pinned and what fills the rest, under This row; no other row's has. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h1600dp-xxhdpi", application = Application::class)
class ShortcutsCogTest {
    @get:Rule val compose = createComposeRule()

    @Test fun pinnedAndFillAreShortcutsAlone() {
        var pinned by mutableStateOf(listOf(RecentPlay("latest/beats-rediscover", "Rediscover"), RecentPlay("album/1", "An album")))
        var fill by mutableStateOf(ShortcutFill.RECENT)
        compose.setContent {
            SiansaTheme {
                val own = RowOwn(pinned, { r, by -> pinned = movedPin(pinned, r, by) }, { r -> pinned = pinned.filter { it.route != r } }, fill, { fill = it })
                RowSheet(RowOf(HomeSection.QUICK), CardRow(HomeLook.GRID), onRow = {}, onDismiss = {}, own = own.linesOf(HomeSection.QUICK), sheet = false, opened = setOf("pinned", "fill"))
            }
        }
        assertEquals(2, compose.onAllNodesWithTag("pinnedShortcut").fetchSemanticsNodes().size)
        compose.onNodeWithContentDescription("Move An album up").performScrollTo().performClick()
        assertEquals(listOf("album/1", "latest/beats-rediscover"), pinned.map { it.route })
        compose.onAllNodesWithTag("unpinShortcut").onFirst().performScrollTo().performClick()
        assertEquals(listOf("latest/beats-rediscover"), pinned.map { it.route })
        compose.onNodeWithTag("shortcutFill-none").performScrollTo().performClick()
        assertEquals(ShortcutFill.NONE, fill)
    }

    /** What a row has of its own, and the rows that have nothing. */
    @Test fun fourRowsHaveSomethingOfTheirOwn() {
        val own = RowOwn(artistsFrom = ArtistsFrom.BOTH)
        assertEquals(listOf(HomeSection.QUICK, HomeSection.TIME_MACHINE, HomeSection.ON_THIS_DAY, HomeSection.ARTIST_RADIOS), HomeSection.entries.filter { own.linesOf(it) != null })
        // Whose artists they are is a choice only while Siansa Beats makes Home's mixes.
        assertNull(RowOwn().linesOf(HomeSection.ARTIST_RADIOS))
        // On this day says what it needs while there's no history to look back on.
        assertEquals(listOf(HomeSection.ON_THIS_DAY), HomeSection.entries.filter { RowOwn(history = false).needsOf(it) != null })
        assertNull(own.needsOf(HomeSection.ON_THIS_DAY))
    }

    @Test fun onThisDaysCardsAreShownOrHiddenOneByOne() {
        var hidden by mutableStateOf(setOf("last_month"))
        compose.setContent {
            SiansaTheme {
                val own = RowOwn(hiddenMemories = hidden, onHiddenMemories = { hidden = it })
                RowSheet(RowOf(HomeSection.ON_THIS_DAY), CardRow(HomeLook.STORIES), onRow = {}, onDismiss = {}, own = own.linesOf(HomeSection.ON_THIS_DAY), sheet = false, opened = setOf("memories"))
            }
        }
        compose.onNodeWithTag("rowMemories").assertTextContains("3 of 4")
        compose.onNodeWithTag("memoryCard-last_month").performScrollTo().performClick()
        assertEquals(emptySet<String>(), hidden)
        compose.onNodeWithTag("rowMemories").assertTextContains("All 4")
        // The last one on stays: the row itself is hidden with On Home.
        for (kind in OnThisDay.KINDS) compose.onNodeWithTag("memoryCard-${kind.id}").performScrollTo().performClick()
        assertEquals(setOf("day", "year_ago", "last_month"), hidden)
    }

    @Test fun yourListeningsTimeAndWhoseArtists() {
        var range by mutableStateOf(ListenRange.default)
        var from by mutableStateOf(ArtistsFrom.BOTH)
        var section by mutableStateOf(HomeSection.TIME_MACHINE)
        compose.setContent {
            SiansaTheme {
                val own = RowOwn(range = range, onRange = { range = it }, artistsFrom = from, onArtistsFrom = { from = it })
                RowSheet(RowOf(section), cameAs(RowOf(section)), onRow = {}, onDismiss = {}, own = own.linesOf(section), sheet = false)
            }
        }
        compose.onNodeWithTag("rowRange").assertTextContains(ListenRange.default.label).performScrollTo().performClick()
        val other = ListenRange.entries.first { it != ListenRange.default }
        compose.onNodeWithTag("listenRange-${other.id}").performScrollTo().performClick()
        assertEquals(other, range)
        section = HomeSection.ARTIST_RADIOS
        compose.onNodeWithTag("rowArtistsFrom").performScrollTo().performClick()
        val whose = ArtistsFrom.entries.first { it != ArtistsFrom.BOTH }
        compose.onNodeWithTag("artistsFrom-${whose.id}").performScrollTo().performClick()
        assertEquals(whose, from)
    }
}
