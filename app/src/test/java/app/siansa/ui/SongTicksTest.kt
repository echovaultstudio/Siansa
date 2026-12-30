package app.siansa.ui

import app.siansa.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Ticking several songs (issue #2083): which songs are ticked as rows are tapped and as the lists under them change. */
class SongTicksTest {
    private fun songs(vararg ids: String) = ids.map { Song(it, "Song $it") }
    private fun list(name: String, vararg ids: String, all: Boolean = true) = TickList(name, songs(*ids), all)
    private fun SongTicks.ids() = songs().map { it.id }

    @Test fun theyComeInTheListsOrderNotTheOrderTapped() {
        val ticks = SongTicks()
        val list = list("songs", "a", "b", "c", "d")
        ticks.show(list)
        assertFalse(ticks.on)
        ticks.toggle(TickSpot(list, 3))
        ticks.toggle(TickSpot(list, 0))
        assertTrue(ticks.on)
        assertEquals(listOf("a", "d"), ticks.ids())
        assertEquals(listOf(0, 3), ticks.places(list))
    }

    @Test fun untickingTheLastOneEndsIt() {
        val ticks = SongTicks()
        val list = list("songs", "a", "b")
        ticks.toggle(TickSpot(list, 1))
        ticks.toggle(TickSpot(list, 1))
        assertFalse(ticks.on)
        assertEquals(0, ticks.count)
    }

    @Test fun twoCopiesOfASongAreTickedApart() {
        val ticks = SongTicks()
        val list = list("songs", "a", "b", "a")
        ticks.toggle(TickSpot(list, 2))
        assertFalse(ticks.has(TickSpot(list, 0)))
        assertTrue(ticks.has(TickSpot(list, 2)))
        assertEquals(listOf(2), ticks.places(list))
        ticks.tickAll()
        assertEquals("Both copies, as counted", 3, ticks.songs().size)
    }

    @Test fun aTickStaysOnItsSongAsTheListChanges() {
        val ticks = SongTicks()
        val before = list("queue", "a", "b", "c")
        ticks.show(before)
        ticks.toggle(TickSpot(before, 1))
        ticks.toggle(TickSpot(before, 2))
        // a was taken out, c is gone too, and d came.
        val after = list("queue", "b", "d")
        ticks.show(after)
        assertEquals(listOf("b"), ticks.ids())
        assertEquals(listOf(0), ticks.places(after))
        ticks.show(list("queue", "d"))
        assertFalse("Nothing ticked is left", ticks.on)
    }

    @Test fun aSongInTwoListsOfThePageComesOnce() {
        val ticks = SongTicks()
        val named = list("named", "a", "b")
        val sound = list("sound", "b", "c")
        ticks.show(named)
        ticks.show(sound)
        ticks.tickAll()
        assertEquals(listOf("a", "b", "c"), ticks.ids())
        assertFalse("All are ticked", ticks.moreToTick)
        assertEquals("Counted once too", 3, ticks.count)
    }

    @Test fun aListTooLongToTakeWholeHasNoSelectAll() {
        val ticks = SongTicks()
        val genre = list("songs", "a", "b", all = false)
        ticks.toggle(TickSpot(genre, 0))
        assertFalse(ticks.moreToTick)
    }

    @Test fun aListScrolledAwayKeepsItsTicksAndGoesWithThem() {
        val ticks = SongTicks()
        val list = list("top", "a", "b")
        ticks.show(list)
        ticks.toggle(TickSpot(list, 0))
        ticks.leave(list, scrolled = true)
        assertEquals(listOf("a"), ticks.ids())
        ticks.clear()
        // Another page's list: Select all doesn't take the old page's songs.
        ticks.show(list("songs", "x"))
        ticks.tickAll()
        assertEquals(listOf("x"), ticks.ids())
    }

    @Test fun aListThatIsGoneTakesItsTicksWithIt() {
        val ticks = SongTicks()
        val list = list("songs", "a", "b")
        ticks.toggle(TickSpot(list, 0))
        ticks.leave(list)
        assertFalse(ticks.on)
        ticks.show(list("top", "x"))
        ticks.tickAll()
        assertEquals(listOf("x"), ticks.ids())
    }

    @Test fun aSongWithCopiesIsToldFromOneWithout() {
        val songs = list("songs", "a", "b", "a", "c").songs
        assertTrue(anyHasCopies(songs, listOf(0)))
        assertTrue(anyHasCopies(songs, listOf(1, 2)))
        assertFalse(anyHasCopies(songs, listOf(1, 3)))
        assertFalse("not in the list any more", anyHasCopies(songs, listOf(9)))
    }

    @Test fun whatIsTickedWhileSongsAreRemovedStays() {
        val ticks = SongTicks()
        val list = list("songs", "a", "b", "c")
        ticks.toggle(TickSpot(list, 0))
        val gone = listOf(list.ticks[0])
        ticks.toggle(TickSpot(list, 2))
        ticks.untick(gone)
        assertEquals(listOf("c"), ticks.ids())
        ticks.untick(listOf(list.ticks[2]))
        assertFalse(ticks.on)
    }

    @Test fun theOldPagesListGoingLeavesTheNewPagesOfTheSameName() {
        val ticks = SongTicks()
        val old = list("songs", "a")
        val new = list("songs", "b")
        ticks.show(old)
        ticks.show(new)
        ticks.leave(old)
        ticks.tickAll()
        assertEquals(listOf("b"), ticks.ids())
    }

    @Test fun onlyAListThatCanLoseSongsOffersIt() {
        val ticks = SongTicks()
        val album = list("songs", "a")
        ticks.toggle(TickSpot(album, 0))
        assertNull(ticks.removable)
        album.remove = { _, _ -> }
        assertEquals(album, ticks.removable)
    }

    @Test fun whatIsSaid() {
        assertEquals("1 song liked", likedWords(1, true))
        assertEquals("4 songs removed from liked songs", likedWords(4, false))
        assertEquals("Couldn't like 2 songs", likeFailedWords(2, true))
        assertEquals("1 song plays next", playNextWords(1))
        assertEquals("4 songs play next", playNextWords(4))
        assertEquals("4 songs play next", movedNextWords(4))
        assertEquals("This song is playing already", movedNextWords(0))
        assertEquals("Nothing to play next: none of these songs are downloaded", playNextWords(0))
    }

    /** Holding a song does the same in every list: each says where its rows are, or holding one would do nothing. */
    @Test fun everySongRowCanBeTicked() {
        val ui = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).first { it.isDirectory }
        val row = Regex("""(?<![A-Za-z])SongRow\(""")
        var found = 0
        val without = ui.walkTopDown().filter { it.extension == "kt" }.flatMap { f ->
            val code = f.readText()
            row.findAll(code).filterNot { code.substring(0, it.range.first).endsWith("fun ") }.map {
                found++
                f.name to code.substring(it.range.first, minOf(code.length, it.range.first + 160))
            }
        }.filterNot { (_, call) -> "tick = " in call }.map { it.first }.toList()
        assertEquals("SongRow with no tick (rememberTickList, TickSpot)", emptyList<String>(), without)
        assertTrue("The song lists were found: $found", found >= 9)
    }
}
