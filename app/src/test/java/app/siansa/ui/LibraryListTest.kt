package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.siansa.data.ShownPages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Your Library's list: what a chip, a sort and a search leave of it, in which order, and what the page has in its first frame. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LibraryListTest {
    @get:Rule val compose = createComposeRule()

    private fun entry(key: String, kind: LibraryKind?, title: String = key, by: String = "", recent: Long = 0, added: Long = 0, plays: Long = 0, tags: Set<String> = emptySet(), top: Boolean = false, heart: Boolean = false, favourite: Boolean = false) =
        LibraryEntry(key, kind, title, "By $by", "route/$key", creator = by, recentAt = recent, addedAt = added, plays = plays, tags = tags, alwaysPinned = top, heart = heart, favourite = favourite)

    private fun song(id: String, title: String = id, by: String = "", recent: Long = 0, plays: Long = 0) =
        entry("song-$id", LibraryKind.SONG, title, by, recent, plays = plays).copy(song = id, coverArt = "mf-$id")

    private val entries = listOf(
        entry("liked", LibraryKind.PLAYLIST, "Liked songs", top = true, heart = true, favourite = true),
        entry("mine", LibraryKind.PLAYLIST, "Evening", "me", recent = 5, tags = setOf("By you")),
        entry("theirs", LibraryKind.PLAYLIST, "Ångström", "you", recent = 9, tags = setOf("By others")),
        entry("album", LibraryKind.ALBUM, "Blue", "Zed", recent = 7, added = 1, tags = setOf("EPs")),
        entry("artist", LibraryKind.ARTIST, "Carla", "Carla", recent = 8),
        entry("favourites", null, "Favourite albums", favourite = true),
    )
    private val songs = listOf(song("s1", "Zebra", "Ann", recent = 6), song("s2", "apple", "Bob", plays = 3), song("s3", "Moon", "Ann"))

    private fun list(ask: LibraryAsk, songs: List<LibraryEntry> = this.songs) = libraryList(ask, entries, songs)
    private fun keys(ask: LibraryAsk) = list(ask).shown.map { it.key }

    @Test fun aChipLeavesItsOwn() {
        assertEquals("Everything but the songs", entries.map { it.key }.toSet(), keys(LibraryAsk()).toSet())
        assertEquals(listOf("liked", "theirs", "mine"), keys(LibraryAsk(LibraryKind.PLAYLIST)))
        assertEquals(listOf("mine"), keys(LibraryAsk(LibraryKind.PLAYLIST, sub = "By you")))
        assertEquals(setOf("liked", "favourites"), keys(LibraryAsk(LibraryKind.FAVOURITES)).toSet())
        assertEquals("Albums, artists and songs under one", listOf("artist", "album", "song-s1", "song-s2", "song-s3"), keys(LibraryAsk(LibraryKind.MUSIC)))
        assertEquals(listOf("album"), keys(LibraryAsk(LibraryKind.MUSIC, "Albums", tag = "EPs")))
        assertEquals(listOf("song-s1", "song-s2", "song-s3"), keys(LibraryAsk(LibraryKind.MUSIC, "Songs")))
    }

    @Test fun itComesInTheOrderPicked() {
        val all = LibraryAsk(LibraryKind.MUSIC, "Songs")
        assertEquals(listOf("song-s2", "song-s3", "song-s1"), keys(all.copy(sort = LibrarySort.ALPHABETICAL)))
        assertEquals(listOf("song-s3", "song-s1", "song-s2"), keys(all.copy(sort = LibrarySort.CREATOR)))
        assertEquals(listOf("song-s2", "song-s1", "song-s3"), keys(all.copy(sort = LibrarySort.PLAYS)))
        assertEquals("album", keys(LibraryAsk(LibraryKind.MUSIC, sort = LibrarySort.ADDED)).first())
        assertEquals("Pinned ones first", listOf("song-s3", "song-s2", "song-s1"), keys(all.copy(sort = LibrarySort.ALPHABETICAL, pinned = setOf("song-s3"))))
        assertEquals("Å with the A's", listOf("liked", "theirs", "mine"), keys(LibraryAsk(LibraryKind.PLAYLIST, sort = LibrarySort.ALPHABETICAL)))
    }

    @Test fun aPlaylistPinnedByAnOlderVersionIsBackInItsPlace() {
        val pins = setOf("mine", "album")
        assertEquals(listOf("liked", "theirs", "mine"), keys(LibraryAsk(LibraryKind.PLAYLIST, pinned = pins)))
        assertEquals("An album's pin stays", listOf("liked", "album", "theirs"), keys(LibraryAsk(pinned = pins)).take(3))
    }

    @Test fun aHoldBringsUpThePinButNotOnAPlaylist() {
        val holds = mutableListOf<String>()
        val shown = listOf("album", "mine", "liked").map { k -> entries.first { it.key == k }.copy(gradient = tileColors(k)) }
        var grid by mutableStateOf(false)
        compose.setContent {
            Column {
                shown.forEach { e ->
                    if (grid) Box(Modifier.size(120.dp)) { GridEntry(e, pinned = false, held = false, onClick = {}, onHold = { holds += e.key }, onTogglePin = {}) }
                    else RowEntry(e, pinned = false, held = false, onClick = {}, onHold = { holds += e.key }, onTogglePin = {})
                }
            }
        }
        fun holdAll() = shown.forEach { compose.onNodeWithText(it.title).performTouchInput { longClick(durationMillis = 1500) } }
        holdAll()
        assertEquals("As rows", listOf("album"), holds)
        grid = true
        compose.waitForIdle()
        holdAll()
        assertEquals("As tiles", listOf("album", "album"), holds)
    }

    @Test fun aSearchLooksAtBothLines() {
        assertEquals(listOf("song-s1"), keys(LibraryAsk(LibraryKind.MUSIC, "Songs", query = "zeb")))
        assertEquals(listOf("song-s1", "song-s3"), keys(LibraryAsk(LibraryKind.MUSIC, "Songs", query = "by ann")))
    }

    @Test fun aLongListByNameHasItsLettersAndAnyOtherItsHandle() {
        val many = ('a'..'z').flatMap { c -> (1..3).map { song("$c$it", "$c $it", "Artist $c") } }
        val byName = list(LibraryAsk(LibraryKind.MUSIC, "Songs", sort = LibrarySort.ALPHABETICAL, pinned = setOf("song-z1")), many)
        assertEquals("After the pinned one", 1, byName.letterStarts?.get('A'))
        assertEquals(4, byName.letterStarts?.get('B'))
        assertEquals(1 to 'A', byName.letterAt?.first())
        assertNull(byName.scrollLabel)
        val byDate = list(LibraryAsk(LibraryKind.MUSIC, "Songs"), many)
        assertNull(byDate.letterStarts)
        assertEquals("Not played", byDate.scrollLabel?.invoke(byDate.shown.first()))
        assertTrue(byName.sideBar && byDate.sideBar)
        assertEquals("A short one has neither", false, list(LibraryAsk(LibraryKind.MUSIC, "Songs", sort = LibrarySort.ALPHABETICAL)).sideBar)
        assertEquals("song-a1", byDate.shown.first { it.title == "a 1" }.key)
        assertEquals(byDate.shown.map { it.coverArt }, byDate.covers)
    }

    @Test fun aSongPlaysWithTheSongsAfterIt() {
        val music = list(LibraryAsk(LibraryKind.MUSIC))
        assertEquals("Not the albums between them", listOf("s2", "s3"), music.songsFrom(music.shown.first { it.key == "song-s2" }))
        val many = list(LibraryAsk(LibraryKind.MUSIC, "Songs"), (1..500).map { song("n$it") })
        assertEquals(SONG_QUEUE, many.songsFrom(many.shown[10]).size)
        assertEquals("n11", many.songsFrom(many.shown[10]).first())
    }

    @Test fun aPageComeBackToHasItsListInTheFirstFrame() {
        val pages = ShownPages()
        val data = LibraryData(entries, emptyMap())
        val playlists = LibraryAsk(LibraryKind.PLAYLIST)
        var ask by mutableStateOf(playlists)
        var there by mutableStateOf(true)
        val seen = mutableListOf<LibraryList?>()
        compose.setContent {
            if (there) {
                val list by rememberLibraryList(pages, ask, data, songs)
                if (seen.isEmpty() || seen.last() !== list) seen += list
            }
        }
        fun settled(wanted: LibraryAsk) = compose.waitUntil(5_000) { compose.waitForIdle(); seen.lastOrNull()?.ask == wanted }
        settled(playlists)
        assertNull("Nothing the first time", seen.first())
        ask = LibraryAsk(LibraryKind.MUSIC)
        settled(ask)
        assertEquals("The one before until it's there", playlists, seen[seen.size - 2]?.ask)
        assertTrue("But not in place of the songs", seen[seen.size - 2].waitsFor(ask))
        assertEquals(false, seen.last().waitsFor(playlists))
        there = false
        compose.waitForIdle()
        seen.clear()
        there = true
        compose.waitForIdle()
        assertNotNull("There at once", seen.first())
        assertEquals(ask, seen.first()?.ask)
    }
}
