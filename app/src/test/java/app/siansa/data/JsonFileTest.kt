package app.siansa.data

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/** What a small kept list does when the phone can't write it. */
class JsonFileTest {
    @get:Rule val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "list.json") }
    private fun open() = JsonFile(file, ListSerializer(String.serializer())) { emptyList() }

    /** Nothing can be written while a folder is where the new copy goes. */
    private fun whileFull(block: suspend () -> Unit) {
        val inTheWay = File(file.path + ".tmp")
        assertTrue(inTheWay.mkdir())
        runBlocking { block() }
        assertTrue(inTheWay.delete())
    }

    @Test fun aHeldChangeIsInTheNextOneThatIsSaved() {
        val json = open()
        var failed = 0
        runBlocking { json.update { it + "a" } }
        whileFull { assertEquals(listOf("a", "b"), json.hold({ failed++ }) { it + "b" }) }
        assertEquals(1, failed)
        runBlocking {
            assertEquals(listOf("a"), open().read())
            json.update { it + "c" }
            assertEquals(listOf("a", "b", "c"), open().read())
        }
    }

    @Test fun anUpdateThatCantBeSavedChangesNothing() {
        val json = open()
        whileFull { assertThrows(IOException::class.java) { runBlocking { json.update { it + "a" } } } }
        assertEquals(emptyList<String>(), runBlocking { json.read() })
    }
}
