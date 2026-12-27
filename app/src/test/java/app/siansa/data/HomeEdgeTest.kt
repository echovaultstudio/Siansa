package app.siansa.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.siansa.mix.CardRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Where Home's swiped rows start and end: one edge for all of Home, and the rows with one of their own. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class HomeEdgeTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun settings() = SettingsRepository(context)

    /** Where [section]'s row starts: its own choice, or Home's. */
    private fun AppSettings.edgeOf(section: HomeSection) = homeRow(section).edge ?: homeEdge

    @Test fun homeStartsInLineAndNoRowHasItsOwn() {
        val s = settings().current
        assertEquals(HomeEdge.IN_LINE, s.homeEdge)
        assertEquals(emptyMap<HomeSection, HomeEdge>(), s.homeRowEdges)
        for (section in HomeSection.entries) assertNull(s.homeRow(section).edge)
        assertEquals(listOf("In line", "Edge to edge"), HomeEdge.entries.map { it.label })
    }

    @Test fun homesEdgeIsKept() {
        settings().setHomeEdge(HomeEdge.EDGE)
        // Read again from what was saved, as the app does when it starts.
        assertEquals(HomeEdge.EDGE, settings().current.homeEdge)
        settings().setHomeEdge(HomeEdge.IN_LINE)
        assertEquals(HomeEdge.IN_LINE, settings().current.homeEdge)
    }

    @Test fun aRowFollowsHomeUntilItHasItsOwn() {
        settings().setHomeEdge(HomeEdge.EDGE)
        settings().setHomeRowEdge(HomeSection.RADIOS, HomeEdge.IN_LINE)
        val s = settings().current
        assertEquals(HomeEdge.EDGE, s.edgeOf(HomeSection.RECENT))
        // In line is a choice of its own too: it stays when Home's is the other.
        assertEquals(HomeEdge.IN_LINE, s.edgeOf(HomeSection.RADIOS))
        settings().setHomeEdge(HomeEdge.IN_LINE)
        settings().setHomeRowEdge(HomeSection.RECENT, HomeEdge.EDGE)
        assertEquals(HomeEdge.EDGE, settings().current.edgeOf(HomeSection.RECENT))
        assertEquals(HomeEdge.IN_LINE, settings().current.edgeOf(HomeSection.RADIOS))
        settings().setHomeRowEdge(HomeSection.RECENT, null)
        assertEquals(HomeEdge.IN_LINE, settings().current.edgeOf(HomeSection.RECENT))
        assertEquals(mapOf(HomeSection.RADIOS to HomeEdge.IN_LINE), settings().current.homeRowEdges)
    }

    @Test fun aRowsCogSavesItsEdgeAndLeavesTheRestAsItWas() {
        val was = settings().current.homeRow(HomeSection.RECENT)
        settings().setHomeRow(HomeSection.RECENT, was.copy(edge = HomeEdge.EDGE))
        assertEquals(was.copy(edge = HomeEdge.EDGE), settings().current.homeRow(HomeSection.RECENT))
        settings().setHomeRow(HomeSection.RECENT, was)
        assertEquals(was, settings().current.homeRow(HomeSection.RECENT))
    }

    @Test fun resetThisRowGivesItHomesEdgeAgain() {
        settings().setHomeRowEdge(HomeSection.RECENT, HomeEdge.EDGE)
        settings().setHomeRowEdge(HomeSection.RADIOS, HomeEdge.EDGE)
        settings().resetHomeRow(HomeSection.RECENT)
        assertEquals(mapOf(HomeSection.RADIOS to HomeEdge.EDGE), settings().current.homeRowEdges)
    }

    @Test fun arrangeHomesResetPutsEveryRowBackInLine() {
        settings().setHomeEdge(HomeEdge.EDGE)
        settings().setHomeRowEdge(HomeSection.RADIOS, HomeEdge.IN_LINE)
        settings().resetHomeLooks()
        val s = settings().current
        assertEquals(HomeEdge.IN_LINE, s.homeEdge)
        assertEquals(emptyMap<HomeSection, HomeEdge>(), s.homeRowEdges)
    }

    @Test fun whatIsSavedIsReadBackAndAnUnknownWordIsLeftOut() {
        val chosen = mapOf(HomeSection.RECENT to HomeEdge.EDGE, HomeSection.RADIOS to HomeEdge.IN_LINE)
        assertEquals(chosen, HomeEdge.parse(HomeEdge.format(chosen)))
        assertEquals(emptyMap<HomeSection, HomeEdge>(), HomeEdge.parse(null))
        assertEquals(mapOf(HomeSection.RECENT to HomeEdge.EDGE), HomeEdge.parse("${HomeSection.RECENT.id}:edge,nowhere:edge,${HomeSection.RADIOS.id}:wide,broken"))
        assertEquals(HomeEdge.IN_LINE, HomeEdge.of(null))
        assertEquals(HomeEdge.IN_LINE, HomeEdge.of("wide"))
        for (edge in HomeEdge.entries) assertEquals(edge, HomeEdge.of(edge.id))
    }

    /** One of your cards keeps its row with the card: an edge saved before this choice came is none, Home's. */
    @Test fun aCardOfYoursKeptBeforeHasNoEdgeOfItsOwn() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        assertNull(json.decodeFromString(CardRow.serializer(), """{"look":"TILES"}""").edge)
        val kept = json.encodeToString(CardRow.serializer(), CardRow(edge = HomeEdge.EDGE))
        assertEquals(HomeEdge.EDGE, json.decodeFromString(CardRow.serializer(), kept).edge)
    }
}
