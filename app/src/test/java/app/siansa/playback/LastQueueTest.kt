package app.siansa.playback

import app.siansa.data.AppJson
import app.siansa.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What's saved of a queue for "play" from headphones or a car after Android closed Siansa (issue #1752). */
class LastQueueTest {
    private fun songs(n: Int) = (1..n).map { Song(id = "s$it", title = "Song $it") }

    @Test fun aShortQueueIsSavedWhole() {
        val saved = savedQueueOf(songs(5), index = 2, positionMs = 61_000)!!
        assertEquals(5, saved.songs.size)
        assertEquals(2, saved.index)
        assertEquals("s3", saved.songs[saved.index].id)
        assertEquals(61_000, saved.positionMs)
    }

    @Test fun aHugeQueueKeepsTheSongsAroundTheOnePlaying() {
        val saved = savedQueueOf(songs(2_000), index = 1_000, positionMs = 0, max = 100)!!
        assertEquals(100, saved.songs.size)
        assertEquals("s1001", saved.songs[saved.index].id)
        assertEquals("s951", saved.songs.first().id)
    }

    @Test fun nearTheStartOrEndTheWindowStaysFull() {
        val first = savedQueueOf(songs(300), index = 3, positionMs = 0, max = 100)!!
        assertEquals(100, first.songs.size)
        assertEquals("s4", first.songs[first.index].id)
        val last = savedQueueOf(songs(300), index = 298, positionMs = 0, max = 100)!!
        assertEquals(100, last.songs.size)
        assertEquals("s299", last.songs[last.index].id)
        assertEquals("s300", last.songs.last().id)
    }

    @Test fun stationsAndEpisodesAreLeftOut() {
        val queue = listOf(Song("live:http://radio/x", "Radio"), Song("s1", "One"), Song("ep:http://pod/1.mp3", "Episode"), Song("s2", "Two"))
        val saved = savedQueueOf(queue, index = 3, positionMs = 5_000)!!
        assertEquals(listOf("s1", "s2"), saved.songs.map { it.id })
        assertEquals("s2", saved.songs[saved.index].id)
    }

    @Test fun aStationPlayingIsNotSaved() {
        val queue = listOf(Song("s1", "One"), Song("live:http://radio/x", "Radio"))
        assertNull(savedQueueOf(queue, index = 1, positionMs = 0))
    }

    @Test fun theSameSongTwiceResumesAtTheRightPlace() {
        val queue = listOf(Song("a", "A"), Song("b", "B"), Song("a", "A"))
        assertEquals(2, savedQueueOf(queue, index = 2, positionMs = 0)!!.index)
    }

    @Test fun nothingPlayingIsNotSaved() {
        assertNull(savedQueueOf(emptyList(), index = 0, positionMs = 0))
        assertNull(savedQueueOf(songs(3), index = -1, positionMs = 0))
    }

    @Test fun aSavedQueueReadsBackTheSame() {
        val saved = SavedQueue(songs(3).map { it.copy(album = "Album", durationSec = 200) }, 1, 12_345)
        val text = AppJson.encodeToString(SavedQueue.serializer(), saved)
        assertEquals(saved, AppJson.decodeFromString(SavedQueue.serializer(), text))
    }
}
