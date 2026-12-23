package app.siansa.data

import android.app.Application
import android.content.Context
import app.siansa.net.Played
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** Every play on the phone: kept one by one, counted by song, and read in from the file they used to be in. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PlayHistoryTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val start = 1_700_000_000_000L
    private val minute = 60_000L
    private var now = start
    private val history = PlayHistory(context, 0) { now }

    @After fun close() = history.close()

    private fun play(id: String, at: Long, heardMs: Long? = 200_000, skipped: Boolean = false, title: String = "Song $id", artist: String = "Someone") =
        PlayEvent(id, title, artist, "Jazz", at, heardMs, skipped)

    private fun ids() = runBlocking { history.lately().map { it.id } }

    @Test fun aPlayIsKeptAsItGoes() = runBlocking {
        history.add(PlayEvent("a", "Song a", "Someone", "Jazz", start), 200)
        history.finish("a", start + 900, 180_000, 200)
        history.add(PlayEvent("b", "Song b", "Someone", null, start + 4 * minute), 200)
        history.finish("b", start + 4 * minute, 12_000, 200)
        assertEquals(
            listOf(PlayEvent("b", "Song b", "Someone", null, start + 4 * minute, 12_000, skipped = true), PlayEvent("a", "Song a", "Someone", "Jazz", start, 180_000)),
            history.lately(),
        )
        assertEquals(mapOf("a" to SongPlayed(1, 0, start, start), "b" to SongPlayed(0, 1, 0, start + 4 * minute)), history.bySong())
        assertEquals(SongPlayed(0, 1, 0, start + 4 * minute), history.of("b"))
        assertEquals("Never heard", SongPlayed(), history.of("c"))
        // One that ended long after another play of it isn't that play.
        history.finish("a", start + 60 * minute, 5, 200)
        assertEquals(180_000L, history.lately().last().listenedMs)
    }

    @Test fun aSongComeBackToIsOnePlayAndOneOnRepeatIsSeveral() = runBlocking {
        history.add(play("a", start, null), 200)
        history.add(play("a", start + minute, null), 200)
        assertEquals("The app started again in the middle of it", listOf(start + minute), history.lately().map { it.at })
        history.finish("a", start + minute, 40_000, 200)
        history.add(play("a", start + 5 * minute, null), 200)
        assertEquals("Stopped before half of it, and carried on later", listOf(start + 5 * minute), history.lately().map { it.at })
        history.finish("a", start + 5 * minute, 199_000, 200)
        history.add(play("a", start + 9 * minute, null), 200)
        assertEquals("On repeat", 2, history.of("a").plays)
    }

    @Test fun mixesGoByTheNewestAndCountsByAllOfThem() = runBlocking {
        val many = (0 until 4_200).map { play("s${it % 700}", start + it * 5 * minute, skipped = it % 6 == 0) }
        history.addAll(many.shuffled())
        assertEquals(3_000, history.lately().size)
        assertEquals(many.last().id, history.lately().first().id)
        assertEquals("The same ones when asked again", history.lately(), history.lately())
        assertEquals(20, history.recent(20).size)
        assertEquals(3_500, history.recent(3_500).size)
        assertEquals(4_200, history.count())
        val counted = many.groupBy { it.id }.mapValues { (_, l) -> l.count { !it.skipped } }
        assertEquals(counted, history.bySong().mapValues { it.value.plays })
        assertEquals(700, history.playedSince().size)
        assertEquals(many.takeLast(10).map { it.id }.toSet(), history.playedSince(many[4_190].at))
        assertEquals(many.subList(100, 110).reversed(), history.between(many[100].at, many[110].at))
    }

    /** The play before the last one counts too, and can be older than a pick-up may be. */
    @Test fun anAlbumStoppedAlmostAWeekAgoIsStillPickedUp() = runBlocking {
        val album = (1..4).map { Song("m$it", "Track $it", durationSec = 300, track = it) }
        now = start + PickUps.KEEP_MS
        history.addAll(listOf(play("m1", start - 4 * minute, 300_000), play("m2", start + minute, 300_000)))
        assertEquals(PickUp(1, start + minute, 2), PickUps.find(album, history.between(now - PickUps.LOOK_BACK_MS), now))
    }

    @Test fun whatWasHeardMostGoesByName() = runBlocking {
        history.addAll(
            listOf(
                play("a", start, title = "One"), play("copy", start + 10 * minute, title = "One"), play("b", start + 20 * minute, title = "Two"),
                play("b", start + 30 * minute, title = "Two", skipped = true), play("c", start + 90 * minute, title = "Later"),
            ),
        )
        assertEquals("Two copies of a song are one", listOf(Played("Someone", "One", 2), Played("Someone", "Two", 1)), history.mostHeard(start, start + 60 * minute, 5))
        assertEquals(1, history.mostHeard(start, start + 60 * minute, 1).size)
    }

    @Test fun theFileItWasInIsReadInOnce() = runBlocking {
        val file = File(context.filesDir, "history.json")
        file.writeText("""[{"id":"b","title":"B","artist":"X","at":${start + minute}},{"id":"a","title":"A","artist":"X","genre":"Soul","at":$start,"listenedMs":9000,"skipped":true}]""")
        assertEquals(listOf(PlayEvent("b", "B", "X", null, start + minute), PlayEvent("a", "A", "X", "Soul", start, 9_000, skipped = true)), history.lately())
        assertFalse("The database has it now", file.exists())
        // A backup's brought back later: what's in both stays once.
        history.add(play("c", start + 9 * minute, null), 200)
        file.writeText("""[{"id":"a","title":"A","artist":"X","at":$start},{"id":"z","title":"Z","artist":"X","at":${start - 9 * minute}}]""")
        val again = PlayHistory(context, 0)
        assertEquals(listOf("c", "b", "a", "z"), again.lately().map { it.id })
        assertTrue("As the phone had it", again.lately()[2].skipped)
        again.close()
    }

    @Test fun aFileThatCannotBeReadIsPutAside() = runBlocking {
        val file = File(context.filesDir, "history.json").apply { writeText("not json") }
        assertEquals(emptyList<PlayEvent>(), history.lately())
        assertFalse(file.exists())
        assertEquals("not json", File(context.filesDir, "history.json.unread").readText())
    }

    @Test fun eachLoginHasItsOwn() = runBlocking {
        File(context.filesDir, "history__u2.json").writeText("""[{"id":"hers","title":"H","artist":"X","at":$start}]""")
        history.add(play("mine", start), 200)
        val hers = PlayHistory(context, 2)
        assertEquals(listOf("hers"), hers.lately().map { it.id })
        assertEquals(listOf("mine"), ids())
        assertTrue(PlayHistory.exists(context, 2))
        assertFalse(PlayHistory.exists(context, 3))
        PlayHistory.empty(context, 2)
        assertEquals(0, hers.count())
        assertEquals(1, history.count())
        hers.close()
    }

    @Test fun clearedItStaysEmptyOfWhatWasBefore() = runBlocking {
        val place = BeatsPlace("beats|max", 5, 0)
        history.add(play("a", start), 200)
        history.addFromBeats(listOf(play("tv", start - 90 * minute)), place, afresh = true)
        now = start + 10 * minute
        history.clear()
        assertEquals(0, history.count())
        assertNull(history.export())
        assertEquals("Read on from where it was", place, history.beatsPlace())
        history.addFromBeats(listOf(play("old", start - 90 * minute), play("new", start + 20 * minute)), place, afresh = true)
        assertEquals(listOf("new"), ids())
    }
}
