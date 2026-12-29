package app.siansa.mix

import app.siansa.data.AppJson
import app.siansa.data.AppSettings
import app.siansa.data.BeatsUse
import app.siansa.data.DailyMix
import app.siansa.data.Mix
import app.siansa.data.Song
import app.siansa.net.ApiException
import app.siansa.net.BeatsApi
import app.siansa.net.BeatsSound
import app.siansa.servers.EveryServer
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Today's mix made by Siansa Beats (issue #2025): asked for once for each part of the day, with no vibe, and kept while it can't be reached. */
class BeatsTodayTest {
    private val helsinki = ZoneId.of("Europe/Helsinki")
    private var clock = ZonedDateTime.of(2026, 12, 27, 18, 0, 0, 0, helsinki)
    private var settings = AppSettings(beatsUrl = "http://beats.local:8090", navidromeUser = "max")
    private val kept = mutableListOf<Mix>()
    private val asked = mutableListOf<Pair<String, String>>()
    private var known: (String) -> Boolean = { true }
    private var answer: () -> JsonElement = { answerOf(listOf("s1", "s2")) }
    private val today = BeatsToday(
        { path, body -> asked += path to body; answer() }, { settings }, { kept }, { mix -> kept.removeAll { it.id == mix.id }; kept += mix },
        { ids -> ids.filter(known).map { Song(it, "Song $it") } }, moment = { listOf("weather" to "rain", "movement" to "walking") },
        zone = { helsinki }, now = { clock.toInstant().toEpochMilli() },
    )

    private fun answerOf(ids: List<String>) = AppJson.parseToJsonElement(
        """{"schema_version":1,"user":"max","part":"evening","title":"Rainy Sunday evening walk","about":"Calm folk and jazz","why":"From what you play in the evening.","own":1,
            "songs":[${ids.joinToString { """{"id":"$it","title":"T","artist":"A","album":"","own":true}""" }}]}""",
    )

    private fun sent(n: Int = asked.lastIndex) = AppJson.parseToJsonElement(asked[n].second).jsonObject

    @After fun forget() {
        BeatsSound.restoreMixes(false)
        BeatsSound.restoreToday(false)
    }

    @Test fun itsAskedForWithTheMomentAndNoVibe() = runBlocking {
        val mix = today.mix()!!
        assertEquals("/api/v1/mixes/pick", asked.single().first)
        assertEquals(setOf("user", "tz", "weather", "movement"), sent().keys)
        assertEquals(listOf("max", "Europe/Helsinki", "rain", "walking"), sent().values.map { it.jsonPrimitive.content })
        assertEquals("Rainy Sunday evening walk", mix.title)
        assertEquals("Calm folk and jazz. From what you play in the evening.", mix.description)
        assertEquals(listOf("s1", "s2"), mix.songs.map { it.id })
        assertEquals(BeatsToday.KIND to "2026-12-27", mix.selectorId to mix.date)
        assertEquals(listOf(mix), kept)
    }

    @Test fun oneForEachPartOfTheDay() = runBlocking {
        val evening = today.mix()!!
        clock = clock.plusHours(2)
        assertEquals(evening, today.mix())
        assertEquals(1, asked.size)
        clock = clock.plusHours(3)  // 23:00
        val night = today.mix()!!
        assertEquals(2, asked.size)
        clock = clock.plusHours(3)  // 02:00, still that night
        assertEquals(night, today.mix())
        assertEquals("beats-today-2026-12-27-night", BeatsToday.idAt(LocalDateTime.of(2026, 12, 28, 2, 0)))
        clock = clock.plusHours(5)
        assertEquals("2026-12-28", today.mix()!!.date)
        assertEquals(3, asked.size)
    }

    @Test fun refreshAsksForAnotherPick() = runBlocking {
        today.mix()
        assertNull(sent()["seed"])
        clock = clock.plusMinutes(1)
        answer = { answerOf(listOf("s3")) }
        assertEquals(listOf("s3"), today.mix(force = true)!!.songs.map { it.id })
        assertEquals(clock.toEpochSecond().toString(), sent()["seed"]!!.jsonPrimitive.content)
        // In place of the first: one mix for the evening.
        assertEquals(1, kept.size)
    }

    private fun left(n: Int = asked.lastIndex) = sent(n)["exclude"]?.jsonArray?.map { it.jsonPrimitive.content }

    @Test fun refreshLeavesOutTheSongsOfTheMixItReplaces() = runBlocking {
        today.mix()
        assertNull("the first has none before it", left())
        clock = clock.plusMinutes(1)
        answer = { answerOf(listOf("s3", "s4")) }
        assertEquals(listOf("s3", "s4"), today.mix(force = true)!!.songs.map { it.id })
        assertEquals(listOf("s1", "s2"), left())
        assertEquals(2, asked.size)
        // The next part of the day's isn't a refresh: Siansa Beats picks it freely.
        clock = clock.plusHours(6)
        today.mix()
        assertNull(left())
        assertNull(sent()["seed"])
    }

    @Test fun withTooLittleMusicARefreshMayBringSongsBack() = runBlocking {
        today.mix()
        // Fewer without them than the mix had, or none at all: asked again with nothing left out.
        for (short in listOf<() -> JsonElement>({ answerOf(listOf("s3")) }, { throw ApiException("Too few songs' sound is known", 503) })) {
            asked.clear()
            answer = { if (left() != null) short() else answerOf(listOf("s2", "s3")) }
            assertEquals(listOf("s2", "s3"), today.mix(force = true)!!.songs.map { it.id })
            assertEquals(2, asked.size)
        }
        // A login it doesn't take is said at once, not asked twice.
        asked.clear()
        answer = { throw ApiException("The key is wrong", 401) }
        try { today.mix(force = true); fail("a failed ↻ says so") } catch (e: ApiException) { assertEquals(401, e.code) }
        assertEquals(1, asked.size)
    }

    @Test fun aSmallerMixSettingIsNoShortMix() = runBlocking {
        answer = { answerOf(listOf("s1", "s2", "s3")) }
        today.mix()
        answer = { JsonObject(answerOf(listOf("s4", "s5")).jsonObject + ("size" to JsonPrimitive(2))) }
        assertEquals(listOf("s4", "s5"), today.mix(force = true)!!.songs.map { it.id })
        assertEquals(2, asked.size)
    }

    @Test fun withAutoUpdateOffTheLastOneStaysUntilAsked() = runBlocking {
        settings = settings.copy(dailyMix = DailyMix(autoUpdate = false))
        assertNull(today.mix())
        assertEquals(0, asked.size)
        val made = today.mix(force = true)
        clock = clock.plusDays(2)
        assertEquals(made, today.mix())
        assertEquals(1, asked.size)
    }

    @Test fun whileItCantBeReachedTheLastOneStays() = runBlocking {
        val last = today.mix()
        clock = clock.plusDays(1)
        answer = { throw java.io.IOException("No route to host") }
        assertEquals(last, today.mix())
        // Asked for by hand, or with none before it: it says why.
        try { today.mix(force = true); fail("a failed ↻ says so") } catch (e: java.io.IOException) { assertEquals("No route to host", e.message) }
        kept.clear()
        try { today.mix(); fail("no mix at all says so") } catch (e: java.io.IOException) { assertEquals("No route to host", e.message) }
    }

    @Test fun aPickWithNoneOfTheMusicShownIsNoMix() = runBlocking {
        known = { it == "s2" }
        assertEquals(listOf("s2"), today.mix()!!.songs.map { it.id })
        kept.clear()
        known = { false }
        try { today.mix(); fail("no songs, no mix") } catch (e: MixException) { assertTrue(e.message!!.startsWith("None of the songs")) }
        assertTrue(kept.isEmpty())
    }

    @Test fun itsSongsAreFoundByEveryServersIds() = runBlocking {
        for (server in EveryServer.all) {
            kept.clear()
            settings = server.settings.copy(beatsUrl = "http://beats.local:8090")
            answer = { answerOf(listOf(server.songId)) }
            assertEquals(server.name, listOf(server.songId), today.mix()!!.songs.map { it.id })
        }
    }

    @Test fun siansaBeatsMakesItOnlyWhileItMakesHomesMixesAndCan() {
        assertTrue(BeatsToday.makes(settings, makesMixes = true, makesToday = true))
        assertFalse("before 1.8", BeatsToday.makes(settings, makesMixes = true, makesToday = false))
        assertFalse(BeatsToday.makes(settings, makesMixes = false, makesToday = true))
        assertFalse("Made by: This phone", BeatsToday.makes(settings.copy(beatsOff = setOf(BeatsUse.MIXES)), makesMixes = true, makesToday = true))
        assertFalse("none set up", BeatsToday.makes(AppSettings(), makesMixes = true, makesToday = true))
        assertFalse(today.on)
        BeatsSound.mixes(true)
        BeatsSound.today(true)
        assertTrue(today.on)
    }

    @Test fun itsCapabilitiesSayWhetherItCan() {
        fun read(mixes: String) = BeatsApi.Capabilities.parse(AppJson.parseToJsonElement("""{"version":"1.8.0","api":1,"features":{"mixes":$mixes}}""").jsonObject)
        assertTrue(read("""{"available":true,"today":true}""").today)
        assertFalse(read("""{"available":true,"pick":false}""").today)
    }
}
