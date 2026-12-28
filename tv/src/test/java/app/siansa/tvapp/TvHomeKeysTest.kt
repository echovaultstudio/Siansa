package app.siansa.tvapp

import app.siansa.data.AppSettings
import app.siansa.data.Artist
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

/** Home never has two items with one key, in its column (issue #1664: Shortcuts and the pill bar were both "quick") or in a row. */
class TvHomeKeysTest {
    /** The keys of the column's own items, as TvHome.kt writes them (item("…") at the column's level). */
    private val columnItems = listOf("quick", "sync", "empty")
    private val source = listOf(File("src/main/java/app/siansa/tvapp/TvHome.kt"), File("tv/src/main/java/app/siansa/tvapp/TvHome.kt")).first { it.isFile }.readText()

    @Test fun shortcutsIsNotThePillBar() {
        val shortcuts = arranged(TvRow("Shortcuts", emptyList()), HomeSection.QUICK, AppSettings())
        assertEquals("quick", shortcuts.key)
        assertFalse(homeRowKey(shortcuts) in columnItems)
    }

    @Test fun noRowOfAnySectionHasAColumnItemsKey() {
        val rows = TV_SECTIONS.map { homeRowKey(arranged(TvRow(it.label, emptyList()), it, AppSettings())) }
        assertEquals(rows.size, rows.toSet().size)
        rows.forEach { assertFalse("$it is one of the column's own items", it in columnItems) }
    }

    /** Two spellings of one artist in the history are the same artist of the library. */
    @Test fun aRowShowsTheSameThingOnce() {
        val row = TvRow("Your listening", listOf("a", "b", "a").map { TvItem.OfArtist(Artist(it, "Artist $it")) })
        assertEquals(listOf("ar:a", "ar:b"), row.cards.map { it.key })
        assertEquals("Another look keeps it so", 2, row.copy(look = HomeLook.LIST).cards.size)
    }

    /** What a row draws is its cards, not everything it was handed. */
    @Test fun aRowIsDrawnFromItsCards() {
        val drawn = source.substringAfter("fun TvItemRow(").substringBefore("private fun CoversRow(")
        assertFalse("row.items" in drawn)
    }

    @Test fun theColumnsOwnItemsAreTheOnesThisTestKnows() {
        // A new item("…") on Home's column is added to columnItems above, so the check covers it.
        val column = source.substringAfter("LazyColumn(").substringBefore("items(loaded")
        val written = Regex("""^ {8}(?: {4})?item\("([^"]+)"\)""", RegexOption.MULTILINE).findAll(column).map { it.groupValues[1] }.toSet()
        assertEquals(columnItems.toSet(), written)
    }
}
