package app.siansa.tvapp

import app.siansa.data.AppSettings
import app.siansa.data.HomeSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

/** Home's column never has two items with one key (issue #1664: Shortcuts and the pill bar were both "quick"). */
class TvHomeKeysTest {
    /** The keys of the column's own items, as TvHome.kt writes them (item("…") at the column's level). */
    private val columnItems = listOf("quick", "sync", "empty")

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

    @Test fun theColumnsOwnItemsAreTheOnesThisTestKnows() {
        // A new item("…") on Home's column is added to columnItems above, so the check covers it.
        val source = listOf(File("src/main/java/app/siansa/tvapp/TvHome.kt"), File("tv/src/main/java/app/siansa/tvapp/TvHome.kt")).first { it.isFile }.readText()
        val column = source.substringAfter("LazyColumn(").substringBefore("items(loaded")
        val written = Regex("""^ {8}(?: {4})?item\("([^"]+)"\)""", RegexOption.MULTILINE).findAll(column).map { it.groupValues[1] }.toSet()
        assertEquals(columnItems.toSet(), written)
    }
}
