package app.siansa.playback

import app.siansa.data.AppJson
import app.siansa.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What's saved of a queue for "play" from headphones or a car after Android closed Siansa (issue #1752). */
class LastQueueTest {
    private fun songs(n: Int) = (1..n).map { Song(id = "s$it", title = "Song $it") }

    /** What the player saves of [queue]: the places kept, then those songs. */
    private fun savedQueueOf(queue: List<Song>, index: Int, positionMs: Long, max: Int = SAVED_QUEUE_MAX): SavedQueue? =
        savedPlacesOf(queue.size, index, max) { queue[it].id }?.let { kept -> SavedQueue(kept.places.map { queue[it] }, kept.index, positionMs) }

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

    /** Every size, place and mix of songs and stations keeps the same songs as filtering the whole queue would. */
    @Test fun theSongsKeptAreTheOnesAroundTheOnePlaying() {
        for (size in 1..14) for (step in 2..5) for (max in 1..8) {
            val queue = (0 until size).map { if (it % step == 1) Song("live:$it", "Radio") else Song("s$it", "Song $it") }
            for (index in queue.indices.filterNot { it % step == 1 }) {
                val own = queue.filterNot { it.id.startsWith("live:") }
                val at = own.indexOf(queue[index])
                val from = (at - max / 2).coerceIn(0, (own.size - max).coerceAtLeast(0))
                val saved = savedQueueOf(queue, index, 0, max)!!
                assertEquals("$size songs, $index playing, $max kept", own.drop(from).take(max), saved.songs)
                assertEquals(queue[index], saved.songs[saved.index])
            }
        }
    }

    /** A huge queue isn't gone through whole: no more of it is looked at than is kept. */
    @Test fun aHugeQueueIsNotReadWhole() {
        var looked = 0
        savedPlacesOf(count = 50_000, index = 25_000) { looked++; "s$it" }
        assertEquals(true, looked <= 2 * SAVED_QUEUE_MAX)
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
