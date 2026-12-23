package app.siansa.net

import app.siansa.data.AppJson
import app.siansa.data.AppSettings
import app.siansa.data.Artist
import app.siansa.data.Song
import app.siansa.mix.CardArtist
import app.siansa.mix.PlayedSong
import app.siansa.mix.TimeListKind
import app.siansa.mix.beatsCardLists
import app.siansa.mix.buildTimeCard
import app.siansa.mix.cardHistory
import app.siansa.mix.timeCardPlans
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** On this day's lists from Siansa Beats (1.5): its answer read, asked for only where it makes them, and kept on Your listening's card in the app's own words. */
class BeatsOnThisDayTest {
    private val today = LocalDate.of(2026, 12, 23)
    private val plans = timeCardPlans(today, Locale.ENGLISH)

    private fun list(id: String, songs: Int, people: String = "[]", more: String = "") =
        """{"id":"$id","name":"A year ago today","about":"23 December 2025","why":"","from":1,"to":2,"year":2025,"month":12,"listens":40,
            "songs":[${(1..songs).joinToString { """{"id":"s$it","title":"Song $it","artist":"A","album":"","own":true,"plays":${20 - it}}""" }}],
            "people":$people,"key":"2026-12-23-memory-$id","cover":"api/mixes/cover/2026-12-23-memory-$id?user=max&v=ab12cd34ef","cover_named":true$more}"""

    private fun answer(vararg lists: String) = """{"schema_version":1,"user":"max","tz":"Europe/Helsinki","day":"2026-12-23","lists":[${lists.joinToString(",")}]}"""

    private val people = """[{"name":"Moderat","plays":31,"last":5,"song":"s2"},{"name":"No Page","plays":9,"last":5,"song":"s3"},{"name":"Gone","plays":2,"last":5,"song":"zz"},{"plays":1,"song":"s1"}]"""

    private fun parsed(text: String) = BeatsOnThisDay.parse(AppJson.parseToJsonElement(text).jsonObject)

    @After fun off() {
        BeatsSound.onOnThisDay = null
        BeatsSound.restoreOnThisDay(false)
        BeatsSound.restore(emptySet())
    }

    @Test fun readsSiansaBeatsAnswer() {
        val day = parsed(answer(list("day", 3, people))).single()
        assertEquals("day", day.kind)
        assertEquals(listOf("s1" to 19, "s2" to 18, "s3" to 17), day.songs)
        assertEquals(listOf("Moderat" to 31, "No Page" to 9, "Gone" to 2), day.people.map { it.name to it.plays })
        // Its cover is asked for as its pictures alone, as every mix's is, and the app may write the name on it.
        assertEquals("beats-cover:api/mixes/cover/2026-12-23-memory-day?user=max&v=ab12cd34ef&colour=none#named", day.cover)
        assertTrue(BeatsCovers.canName(day.cover))
        assertEquals(emptyList<BeatsOnThisDay.DayList>(), parsed("""{"lists":[{"name":"no id"},7]}"""))
        assertNull(parsed("""{"lists":[{"id":"day","cover":"https://elsewhere.example/a.jpg"}]}""").single().cover)
    }

    @Test fun askedForTheListenersOwnDay() = runBlocking {
        val asked = mutableListOf<String>()
        val beats = BeatsOnThisDay({ asked += it; AppJson.parseToJsonElement(answer()) }, { AppSettings(navidromeUser = "max & co") }, { ZoneId.of("Europe/Helsinki") })
        assertEquals(emptyList<BeatsOnThisDay.DayList>(), beats.of(today))
        assertEquals(listOf("/api/v1/on-this-day?user=max+%26+co&tz=Europe%2FHelsinki&day=2026-12-23"), asked)
        val odd = BeatsOnThisDay({ AppJson.parseToJsonElement("[]") }, { AppSettings() })
        assertThrows(ApiException::class.java) { runBlocking { odd.of(today) } }
        Unit
    }

    /** Only from a Siansa Beats that makes them, and only while your listens go there: it has nothing to count otherwise. */
    @Test fun onlyWhereSiansaBeatsMakesThem() {
        BeatsSound.restore(setOf(BeatsListens.PATH))
        val there = AppSettings(beatsUrl = "http://beats.local:8090", scrobbleBeats = true)
        assertTrue(BeatsOnThisDay.byBeats(there, makes = true))
        assertFalse(BeatsOnThisDay.byBeats(there, makes = false))
        assertFalse(BeatsOnThisDay.byBeats(there.copy(scrobbleBeats = false), makes = true))
        val beats = BeatsOnThisDay({ AppJson.parseToJsonElement(answer()) }, { there })
        assertFalse(beats.on)
        var told: Boolean? = null
        BeatsSound.onOnThisDay = { told = it }
        BeatsSound.onThisDay(true)
        assertTrue(beats.on)
        assertEquals(true, told)  // kept for the next start
        val caps = { features: String -> BeatsApi.Capabilities.parse(AppJson.parseToJsonElement("""{"version":"1.5.0","api":1,"features":{$features}}""").jsonObject) }
        assertTrue(caps(""""on_this_day":{"available":true,"covers":true}""").onThisDay)
        assertFalse(caps(""""portal":{"available":true}""").onThisDay)
        // The card is made again once it makes them, and again should it stop.
        assertNotEquals(cardHistory(beats = true, koito = false, lists = true), cardHistory(beats = true, koito = false))
        assertEquals("koito", cardHistory(beats = false, koito = true, lists = true))
    }

    private val library = (1..60).associate { "s$it" to Song(id = "s$it", title = "Song $it", artist = "Artist", artistId = if (it == 3) null else "ar$it", coverArt = "c${it % 3}") }
    private fun kept(vararg lists: String, here: Map<String, Song> = library) = runBlocking {
        beatsCardLists(parsed(answer(*lists)), plans, { ids -> ids.mapNotNull(here::get) }, { id -> Artist(id, "x", coverArt = "cover-$id").takeIf { id == "ar2" } })
    }

    /** What the card holds: the plan's own words, the songs on this phone with their plays, who's in it, and the cover. */
    @Test fun keptInTheAppsOwnWords() {
        val day = kept(list("day", 12, people)).getValue(TimeListKind.DAY)
        assertEquals(listOf("day", "This day last year", "23 DEC", "23 December 2025"), listOf(day.kind, day.title, day.tag, day.line))
        assertEquals(12, day.songIds.size)
        assertEquals(listOf(19, 18, 17), day.plays.take(3))
        assertEquals(listOf("c1", "c2", "c0"), day.covers)
        // An artist with a page and a photo; one whose song names none; one whose song isn't on this phone.
        assertEquals(listOf(CardArtist("Moderat", 31, "ar2", "cover-ar2"), CardArtist("No Page", 9), CardArtist("Gone", 2)), day.artists)
        assertTrue(day.cover!!.startsWith("beats-cover:api/mixes/cover/2026-12-23-memory-day"))
    }

    @Test fun songsNotOnThisPhoneAreLeftOutAndAListWithTooFewToo() {
        val some = kept(list("day", 12), list("last_month", 12), here = library.filterKeys { it in setOf("s2", "s5", "s9") })
        assertEquals(setOf(TimeListKind.DAY), some.keys)  // three are enough for a day, not for a month
        assertEquals(listOf("s2", "s5", "s9") to listOf(18, 15, 11), some.getValue(TimeListKind.DAY).let { it.songIds to it.plays })
        // A list this app doesn't know, from a newer Siansa Beats, is left out.
        assertEquals(emptyMap<TimeListKind, Any>(), kept(list("ten_years", 12)))
    }

    /** The card has Siansa Beats' lists as they are, and asks the history only for what it doesn't make: the older ones, where there's room. */
    @Test fun theCardAsksOnlyForWhatSiansaBeatsDoesntMake() = runBlocking {
        val asked = mutableListOf<TimeListKind>()
        val songs = library.values.take(10).map { PlayedSong(it, 1) }
        val all = kept(list("day", 12), list("year_ago", 12), list("last_month", 12), list("last_year", 12))
        val whole = buildTimeCard(today, plans, made = all) { asked += it.kind; songs }!!
        assertEquals(listOf("year_ago", "day", "last_month", "last_year"), whole.lists.map { it.kind })
        assertEquals(emptyList<TimeListKind>(), asked)
        val short = buildTimeCard(today, plans, made = all - TimeListKind.DAY) { asked += it.kind; songs }!!
        assertEquals(listOf("year_ago", "last_month", "last_year", "two_years"), short.lists.map { it.kind })
        assertEquals(listOf(TimeListKind.TWO_YEARS), asked)
        assertEquals(listOf(true, true, true, false), short.lists.map { it.cover != null })
    }
}
