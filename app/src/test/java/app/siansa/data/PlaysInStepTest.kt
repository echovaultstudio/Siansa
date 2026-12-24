package app.siansa.data

import android.app.Application
import android.content.Context
import app.siansa.net.BeatsHistory
import app.siansa.net.BeatsListens
import app.siansa.net.BeatsSound
import app.siansa.net.beatsPlays
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The phone's play history and Siansa Beats': what was played elsewhere comes from there, and each play is there once. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PlaysInStepTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val history = PlayHistory(context, 0)
    private var settings = AppSettings(navidromeUser = "max", beatsUrl = "http://beats.local:8090/", scrobbleBeats = true)
    private val start = 1_700_000_000L
    private val before = BeatsSound.answers

    /** What Siansa Beats has of the listener: number → second, the server's id for the song, title. */
    private val listens = sortedMapOf<Int, Triple<Long, String?, String>>()
    private var takenAway = 0
    private var pageSize = 2
    private val asked = mutableListOf<String>()

    private fun answer(path: String): JsonElement {
        asked += path
        val after = Regex("after=(\\d+)").find(path)!!.groupValues[1].toInt()
        val left = listens.filterKeys { it > after }.entries.toList()
        val page = left.take(pageSize)
        return AppJson.parseToJsonElement(
            """{"listens":[${page.joinToString(",") { (n, l) -> """{"n":$n,"at":${l.first},"artist":"Someone","title":"${l.third}","album":null,"duration":200,"id":${l.second?.let { "\"$it\"" }}}""" }}],
                "next":${page.lastOrNull()?.key ?: after},"more":${left.size > page.size},"taken_away":$takenAway}""",
        )
    }

    private val step = PlaysInStep(BeatsHistory({ answer(it) }, { settings }), history) { ids -> ids.associateWith { "Soul" } }

    @Before fun itTellsOfListens() = BeatsSound.heard(setOf(BeatsListens.PATH, BeatsListens.SINCE))
    @After fun close() {
        BeatsSound.heard(before)
        history.close()
    }

    private fun titles() = runBlocking { history.lately().map { it.title } }

    @Test fun whatWasPlayedElsewhereComesOnce() = runBlocking {
        history.add(PlayEvent("a", "Here", "Someone", "Jazz", start * 1000 + 400), 200)
        history.finish("a", start * 1000 + 400, 150_000, 200)
        listens[3] = Triple(start - 5_000, "tv", "On the TV")
        listens[4] = Triple(start, "a", "Here")
        listens[7] = Triple(start + 900, null, "Not on the server")
        assertEquals(3, step.sync())
        assertEquals(listOf("Not on the server", "Here", "On the TV"), titles())
        val (none, here, tv) = history.lately()
        assertEquals("As the phone heard it", 150_000L, here.listenedMs)
        assertEquals("With the library's genre, heard for its length", PlayEvent("tv", "On the TV", "Someone", "Soul", (start - 5_000) * 1000, 200_000), tv)
        assertEquals("", none.id)
        assertEquals(setOf("a", "tv"), history.bySong().keys)
        assertTrue(history.hasBeats())
        assertEquals(BeatsPlace("http://beats.local:8090|max", 7, 0), history.beatsPlace())
        // Later only what came since, and an old listen brought in there is new here.
        asked.clear()
        assertEquals(0, step.sync())
        assertEquals(1, asked.size)
        assertTrue(asked.single(), "user=max&after=7" in asked.single())
        listens[8] = Triple(start - 900_000, "old", "From a file")
        assertEquals(1, step.sync())
        assertEquals("From a file", titles().last())
        // The app closed and opened again carries on.
        val again = PlayHistory(context, 0)
        assertEquals(0, PlaysInStep(BeatsHistory({ answer(it) }, { settings }), again) { emptyMap() }.sync())
        assertEquals(4, again.count())
        again.close()
    }

    @Test fun onRepeatEachPlayFindsItsOwn() = runBlocking {
        for (i in 0..2) {
            history.add(PlayEvent("a", "Short", "Someone", null, (start + i * 50) * 1000), 50)
            history.finish("a", (start + i * 50) * 1000, 50_000, 50)
            listens[i + 1] = Triple(start + i * 50, "a", "Short")
        }
        step.sync()
        assertEquals(3, history.of("a").plays)
    }

    @Test fun listensTakenAwayThereLeaveThePhoneToo() = runBlocking {
        history.add(PlayEvent("mine", "Here", "Someone", null, start * 1000), 200)
        (1..5).forEach { listens[it] = Triple(start - it * 1_000, "s$it", "Song $it") }
        step.sync()
        assertEquals(6, history.count())
        listens.keys.removeAll(setOf(2, 3))
        takenAway = 1
        assertEquals("Read again from the first", 3, step.sync())
        assertEquals(listOf("Here", "Song 1", "Song 4", "Song 5"), titles())
        assertEquals(0, step.sync())
    }

    @Test fun anotherListenersDontStay() = runBlocking {
        listens[1] = Triple(start, "s", "Theirs")
        step.sync()
        settings = settings.copy(navidromeUser = "eva")
        listens.clear()
        listens[2] = Triple(start + 1_000, "e", "Hers")
        step.sync()
        assertEquals(listOf("Hers"), titles())
    }

    @Test fun withoutSiansaBeatsThePhonesWorksAlone() = runBlocking {
        listens[1] = Triple(start, "s", "There")
        for (off in listOf(settings.copy(scrobbleBeats = false), settings.copy(beatsUrl = ""))) {
            settings = off
            assertEquals(0, step.sync())
        }
        settings = settings.copy(scrobbleBeats = true, beatsUrl = "http://beats.local:8090")
        BeatsSound.heard(setOf(BeatsListens.PATH))
        assertEquals("One from before 1.4.6", 0, step.sync())
        assertEquals(emptyList<String>(), asked)
        assertEquals("That's nothing of how songs sound", false, BeatsSound.available)
    }

    @Test fun aRestoredPlayTakesThePlaceOfItsCopy() = runBlocking {
        listens[1] = Triple(start, "a", "Here")
        step.sync()
        history.addAll(listOf(PlayEvent("a", "Here", "Someone", "Jazz", start * 1000 + 700, 90_000)))
        assertEquals(listOf(90_000L), history.lately().map { it.listenedMs })
        assertEquals(false, history.hasBeats())
    }

    @Test fun anAnswerThatIsNoneIsSaidSo() {
        assertNull(beatsPlays(null))
        assertNull(beatsPlays(AppJson.parseToJsonElement("""{"error":"no"}""") as JsonObject))
        val odd = beatsPlays(AppJson.parseToJsonElement("""{"listens":[{"n":1,"at":5,"artist":"A"},{"n":2,"artist":"A","title":"T"},{"n":3,"at":5,"artist":"A","title":"T"}],"next":3}""") as JsonObject)!!
        assertEquals(listOf(PlayEvent("", "T", "A", null, 5_000)), odd.plays)
        assertEquals(false, odd.more)
    }
}
