package app.siansa.net

import app.siansa.data.AppJson
import app.siansa.data.AppSettings
import app.siansa.data.BeatsUse
import app.siansa.data.Service
import app.siansa.servers.EveryServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.ZoneId

/**
 * Today's mix's songs picked by Siansa Beats (1.8, issue #2025): what it's asked with, what's read from its answer,
 * and when it's asked at all.
 */
class BeatsPickTest {
    private val asked = mutableListOf<Pair<String, JsonObject>>()
    private var answer = """{"schema_version":1,"query":"warm evening soul","user":"max","at":1,"size":3,"seed":7,"own":1,
        "why":"The nearest to the words, 1 of 3 that you know, leaning calmer for a dark room.",
        "songs":[{"id":"s1","title":"One","artist":"A","album":"First","own":true},
                 {"id":"s2","title":"Two","artist":"B","album":"","own":false},
                 {"title":"No id"},
                 {"id":"s3","title":"Three","artist":"C","own":false}]}"""
    private var settings = AppSettings(beatsUrl = "http://beats.local:8090", navidromeUser = "max")
    private var weather: String? = null
    private var moment: List<Pair<String, String>> = emptyList()
    private val pick = BeatsPick(
        { path, body -> asked += path to AppJson.parseToJsonElement(body).jsonObject; AppJson.parseToJsonElement(answer) },
        { settings }, { ZoneId.of("Europe/Helsinki") }, { weather }, { moment },
    )

    private fun JsonObject.said(name: String) = (this[name] as? JsonPrimitive)?.content

    @After fun forget() = BeatsSound.heard(emptySet())

    @Test fun itsAskedWithTheWordsTheSizeAndWhoListens() = runBlocking {
        val got = pick.pick("warm evening soul", emptyList(), size = 3, exclude = emptyList(), seed = 7)
        val (path, body) = asked.single()
        assertEquals("/api/v1/mixes/pick", path)
        assertEquals(setOf("user", "tz", "query", "size", "seed"), body.keys)
        assertEquals(listOf("max", "Europe/Helsinki", "warm evening soul", "3", "7"), listOf("user", "tz", "query", "size", "seed").map { body.said(it) })
        // The songs in Siansa Beats' order, one without an id passed over; how many are known, and its line.
        assertEquals(listOf("s1", "s2", "s3"), got.songs.map { it.id })
        assertEquals(ClapHit("s1", "One", "A", "First", 0.0), got.songs.first())
        assertNull(got.songs.last().album)
        assertEquals(1, got.known)
        assertEquals("The nearest to the words, 1 of 3 that you know, leaning calmer for a dark room.", got.why)
    }

    @Test fun theMomentGoesWithItOnlyAsFarAsItsSwitchesAllow() = runBlocking {
        weather = "rain"
        moment = listOf("movement" to "running", "room" to "dark")
        pick.pick("rain on the window", listOf(Steer("piano"), Steer("vocals", more = false, weight = 2)), 30, emptyList(), 1)
        val body = asked.single().second
        assertEquals(listOf("rain", "running", "dark"), listOf("weather", "movement", "room").map { body.said(it) })
        val steering = (body["steering"] as JsonArray).map { it.jsonObject }
        assertEquals(listOf("piano" to "more", "vocals" to "less"), steering.map { it.said("term") to it.said("direction") })
        assertEquals(listOf(null, "2"), steering.map { it.said("weight") })
        // Their switches off: nothing of the moment is said.
        weather = null
        moment = emptyList()
        pick.pick("rain on the window", emptyList(), 30, emptyList(), 1)
        assertFalse(asked.last().second.keys.any { it in setOf("weather", "movement", "room", "steering", "exclude") })
    }

    /** Songs to leave out go as the ids of the server the app plays from, whichever kind it is (issue #903). */
    @Test fun songsToLeaveOutGoByEveryServersOwnIds() = runBlocking {
        for (server in EveryServer.all) {
            asked.clear()
            answer = """{"own":0,"why":"","songs":[{"id":"${server.songId}","title":"T","artist":"A","album":"","own":false}]}"""
            val got = pick.pick("a sound", emptyList(), 10, exclude = listOf(server.songId, "other-${server.songId}"), seed = 3)
            assertEquals(server.name, listOf(server.songId, "other-${server.songId}"), (asked.single().second["exclude"] as JsonArray).map { (it as JsonPrimitive).content })
            assertEquals(server.name, listOf(server.songId), got.songs.map { it.id })
        }
    }

    /** The moment not being readable doesn't stop the ask; a cancel while it's read does. */
    @Test fun anUnreadableMomentIsLeftOutAndACancelStaysACancel() {
        val broken = BeatsPick(
            { path, body -> asked += path to AppJson.parseToJsonElement(body).jsonObject; AppJson.parseToJsonElement(answer) },
            { settings }, { ZoneId.of("Europe/Helsinki") }, { throw java.io.IOException("no weather") }, { throw IllegalStateException("no sensor") },
        )
        runBlocking { broken.pick("a sound", emptyList(), 10, emptyList(), 1) }
        assertFalse(asked.single().second.keys.any { it in setOf("weather", "movement", "room") })
        asked.clear()
        for (cancelled in listOf(
            BeatsPick({ _, _ -> fail("asked after a cancel"); AppJson.parseToJsonElement("{}") }, { settings }, weather = { throw kotlinx.coroutines.CancellationException("left") }),
            BeatsPick({ _, _ -> fail("asked after a cancel"); AppJson.parseToJsonElement("{}") }, { settings }, moment = { throw kotlinx.coroutines.CancellationException("left") }),
        )) {
            try {
                runBlocking { cancelled.pick("a sound", emptyList(), 10, emptyList(), 1) }
                fail("the cancel was swallowed")
            } catch (e: kotlinx.coroutines.CancellationException) {
                assertTrue(asked.isEmpty())
            }
        }
    }

    @Test fun anAnswerWithNoSongsIsAnEmptyPickAndAWrongOneIsSaid() = runBlocking {
        answer = """{"own":0,"why":"No song near these words is here yet.","songs":[]}"""
        val none = pick.pick("a sound", emptyList(), 10, emptyList(), 1)
        assertEquals(emptyList<ClapHit>() to "No song near these words is here yet.", none.songs to none.why)
        answer = "[]"
        try {
            pick.pick("a sound", emptyList(), 10, emptyList(), 1)
            fail("it read a list as a pick")
        } catch (e: ApiException) {
            assertEquals("Siansa Beats sent an unexpected answer", e.message)
        }
    }

    @Test fun itsAskedOnlyOfASiansaBeatsThatPicksAndIsInUseForSound() {
        assertFalse("nothing heard of it yet", pick.ready)
        // Its capabilities say it picks (1.8): kept with what it answers.
        fun caps(mixes: String) = BeatsApi.Capabilities.parse(
            AppJson.parseToJsonElement("""{"version":"1.8.0","api":1,"features":{"sound":{"available":true,"answers":["/api/clap/search"]},"mixes":{$mixes}}}""").jsonObject,
        )
        assertTrue(BeatsSound.PICK in caps(""""available":true,"pick":true""").sound)
        assertFalse(BeatsSound.PICK in caps(""""available":true,"pick":false""").sound)
        assertFalse("a Siansa Beats from before 1.8", BeatsSound.PICK in caps(""""available":true""").sound)
        BeatsSound.heard(caps(""""available":true,"pick":true""").sound)
        assertTrue(pick.ready)
        assertTrue(BeatsPick.ready(settings))
        // Not when Siansa Beats is switched off, its sound isn't in use, or it isn't set up.
        settings = settings.copy(servicesOff = setOf(Service.BEATS.id))
        assertFalse(pick.ready)
        settings = settings.copy(servicesOff = emptySet(), beatsOff = setOf(BeatsUse.SOUND))
        assertFalse(pick.ready)
        settings = AppSettings()
        assertFalse(pick.ready)
        // Picking alone isn't having the songs' sound.
        BeatsSound.heard(setOf(BeatsSound.PICK))
        assertFalse(BeatsSound.available)
    }
}
