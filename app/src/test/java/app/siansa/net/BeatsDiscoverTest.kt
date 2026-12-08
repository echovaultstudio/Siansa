package app.siansa.net

import app.siansa.data.AppJson
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** Discover from Siansa Beats (issue #1610): its answer read, servers left out, and when it's asked again. */
class BeatsDiscoverTest {
    private val answer = """
        {"schema_version": 1, "user": "max", "made": 1765170000.5, "working": false,
         "seeds": [{"name": "Hozier", "weight": 1.2, "month": 40, "all": 300, "servers": ["main"]},
                   {"name": "Pinkfong", "weight": 0.4, "month": 9, "all": 9, "servers": ["kids"]},
                   {"name": "Heard Elsewhere", "weight": 0.1, "month": 1, "all": 5, "servers": []}],
         "artists": [{"id": 11, "name": "Dermot Kennedy", "photo": "https://cdn/11.jpg", "albums": 3, "fans": 1000,
                      "link": "https://www.deezer.com/artist/11", "because": ["Hozier"], "servers": ["main"], "score": 1.0},
                     {"id": 13, "name": "Cocomelon", "photo": "https://cdn/13.jpg", "because": ["Pinkfong"], "servers": ["kids"]},
                     {"id": 14, "name": "Both", "photo": "https://cdn/14.jpg", "because": ["Hozier", "Pinkfong"], "servers": ["kids", "main"]},
                     {"id": 15, "name": "No Photo", "photo": null, "because": ["Hozier"]}],
         "releases": [{"id": 3, "title": "Unreal Unearth: Unending", "released": "2026-12-01", "kind": "EP", "cover": "http://plain/3.jpg",
                       "link": "https://www.deezer.com/album/3", "artist": "Hozier", "servers": ["main"]}],
         "missing": [{"artist": "Hozier", "deezer": 10, "have": 1, "total": 3, "servers": ["main"],
                      "albums": [{"id": 2, "title": "Wasteland, Baby!", "released": "2019-03-01", "kind": "album"}, {"title": "no id"}]},
                     {"artist": "Pinkfong", "have": 0, "total": 2, "servers": ["kids"], "albums": []}]}
    """.trimIndent()

    private fun parsed() = BeatsDiscovery.parse(AppJson.parseToJsonElement(answer) as JsonObject)

    @Test fun readsWhatSiansaBeatsWorkedOut() {
        val d = parsed()
        assertEquals(1765170000L, d.made)
        assertFalse(d.working)
        assertEquals(mapOf("Hozier" to 40, "Pinkfong" to 9, "Heard Elsewhere" to 1), d.plays)
        // An artist without a photo isn't one to show.
        assertEquals(listOf("Dermot Kennedy", "Cocomelon", "Both"), d.artists.map { it.name })
        assertEquals(11L, d.artists.first().deezerId)
        assertEquals(listOf("Hozier"), d.artists.first().because)
        val r = d.releases.single()
        assertEquals(listOf("ep", "Hozier", null), listOf(r.kind, r.artist, r.cover))  // only an https cover is shown
        assertEquals(listOf(2L), d.missing.first().albums.map { it.id })
        assertEquals(1 to 3, d.missing.first().have to d.missing.first().total)
    }

    @Test fun aServerLeftOutTakesWhatCameOnlyFromIt() {
        val d = parsed().without(setOf("kids"))
        assertEquals(listOf("Hozier", "Heard Elsewhere"), d.seeds.map { it.name })  // heard elsewhere: no server to leave out
        assertEquals(listOf("Dermot Kennedy", "Both"), d.artists.map { it.name })  // Both is like one on main too
        assertEquals(listOf("Hozier"), d.missing.map { it.artist })
        assertEquals(parsed(), parsed().without(emptySet()))
    }

    @Test fun anEmptyOrBrokenAnswerIsEmpty() {
        val d = BeatsDiscovery.parse(AppJson.parseToJsonElement("""{"made": null, "working": true}""") as JsonObject)
        assertNull(d.made)
        assertTrue(d.working && d.artists.isEmpty() && d.releases.isEmpty() && d.missing.isEmpty())
        assertNull(BeatsDiscovery.parsePreview(AppJson.parseToJsonElement("""{"title": "x", "url": "http://not-safe"}""") as JsonObject))
        assertEquals(DeezerPreview("Eple", "https://cdn/p.mp3"), BeatsDiscovery.parsePreview(AppJson.parseToJsonElement("""{"title": "Eple", "url": "https://cdn/p.mp3"}""") as JsonObject))
    }

    @Test fun askedOnceAnHourAndEveryFewSecondsWhileItsWorkedOut() = runBlocking {
        var now = 1_000_000L
        val asked = ArrayList<String>()
        var reply = """{"made": null, "working": true}"""
        var kept: String? = null
        val discover = BeatsDiscover(
            get = { path -> asked += path; AppJson.parseToJsonElement(reply) },
            post = { _, _ -> JsonObject(emptyMap()) as JsonElement },
            listener = { "max" }, zone = { ZoneId.of("Europe/Helsinki") }, now = { now },
            saveKept = { kept = it }, io = kotlinx.coroutines.Dispatchers.Unconfined,
        )
        discover.refresh()
        assertEquals(listOf("/api/v1/discover?user=max&tz=Europe%2FHelsinki"), asked)
        assertNull(kept)  // nothing worth keeping yet
        discover.refresh()
        assertEquals(1, asked.size)  // too soon
        now += BeatsDiscover.WORKING_MS
        reply = answer
        discover.refresh()
        assertEquals(2, asked.size)
        assertEquals(3, discover.state.value?.artists?.size)
        assertTrue(kept != null)
        now += BeatsDiscover.WORKING_MS
        discover.refresh()
        assertEquals(2, asked.size)  // done: an hour
        now += BeatsDiscover.EVERY_MS
        discover.refresh()
        assertEquals(3, asked.size)
        // Kept for the next start.
        var read = 0
        val again = BeatsDiscover({ AppJson.parseToJsonElement(reply) }, { _, _ -> JsonObject(emptyMap()) }, { "max" }, loadKept = { read++; kept })
        assertEquals(0, read)  // not while the app starts
        assertNull(again.state.value)
        assertEquals(3, again.load()?.artists?.size)
        again.load()
        assertEquals(1, read)  // once
        // Not for me: gone once Siansa Beats took it.
        discover.hide("dermot kennedy")
        assertEquals(listOf("Cocomelon", "Both"), discover.state.value?.artists?.map { it.name })
    }

    @Test fun homeNeverWaitsOnARequestToSiansaBeats() = runBlocking {
        val answering = kotlinx.coroutines.CompletableDeferred<JsonElement>()
        val discover = BeatsDiscover(
            { answering.await() }, { _, _ -> JsonObject(emptyMap()) }, { "max" },
            loadKept = { answer }, io = kotlinx.coroutines.Dispatchers.Unconfined,
        )
        val asking = launch(kotlinx.coroutines.Dispatchers.Unconfined) { discover.refresh() }
        // A refresh is waiting on Siansa Beats: the kept copy still comes at once.
        val kept = kotlinx.coroutines.withTimeout(1_000) { discover.load() }
        assertEquals(3, kept?.artists?.size)
        assertEquals(3, kotlinx.coroutines.withTimeout(1_000) { discover.load() }?.artists?.size)
        answering.complete(AppJson.parseToJsonElement(answer))
        asking.join()
    }

    @Test fun notForMeStaysWhenSiansaBeatsDidntTakeIt() = runBlocking {
        val discover = BeatsDiscover(
            { AppJson.parseToJsonElement(answer) }, { _, _ -> throw ApiException("Siansa Beats is offline") }, { "max" },
            io = kotlinx.coroutines.Dispatchers.Unconfined,
        )
        discover.refresh()
        val failed = runCatching { discover.hide("Dermot Kennedy") }
        assertTrue(failed.isFailure)
        assertEquals(3, discover.state.value?.artists?.size)
    }
}
