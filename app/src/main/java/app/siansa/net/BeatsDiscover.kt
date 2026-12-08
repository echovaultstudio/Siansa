package app.siansa.net

import app.siansa.data.AppJson
import app.siansa.data.normalizeKey
import app.siansa.log.AppLog
import app.siansa.mix.NewRelease
import app.siansa.mix.SuggestedArtist
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.URLEncoder
import java.time.ZoneId

/** An album, EP or single as Deezer lists it, from Siansa Beats' Discover (issue #1603). */
data class DeezerAlbum(
    val id: Long,
    val title: String,
    /** The day it came out, "2026-11-28", or "" when Deezer doesn't say. */
    val released: String,
    /** "album", "ep", "single" or "compile", as Deezer tells them apart. */
    val kind: String,
    val cover: String?,
    /** Its page on deezer.com. */
    val link: String?,
)

/** Thirty seconds of a song, to hear before having it (issue #1603): where the sound is, and what it is. */
data class DeezerPreview(val title: String, val url: String)

/** One of your artists Discover goes on: how much it weighs, its plays in the last 30 days, the servers it's on. */
data class DiscoverSeed(val name: String, val weight: Double, val month: Int, val servers: List<String>)

/** An artist of yours, how many of their albums the library has, and the ones it lacks. */
data class DiscoverMissing(val artist: String, val have: Int, val total: Int, val servers: List<String>, val albums: List<DeezerAlbum>)

/**
 * Discover as Siansa Beats worked it out last night (Siansa Beats 0.91; the owner, 8 Dec: "with the goal of keeping
 * Siansa lightweight, the compute for discovery should happen on Beats"). [made]: when, in seconds; null before the
 * first time. [working]: it's being worked out now.
 */
data class BeatsDiscovery(
    val made: Long?,
    val working: Boolean,
    val seeds: List<DiscoverSeed>,
    val artists: List<SuggestedArtist>,
    val releases: List<NewRelease>,
    val missing: List<DiscoverMissing>,
) {
    /**
     * Without the music of the servers left out ([off], Siansa Beats' ids): what came only from their artists goes.
     * What isn't on any server (heard elsewhere) stays, as no server is theirs to leave out.
     */
    fun without(off: Set<String>): BeatsDiscovery {
        if (off.isEmpty()) return this
        fun kept(servers: List<String>) = servers.isEmpty() || servers.any { it !in off }
        return copy(
            seeds = seeds.filter { kept(it.servers) },
            artists = artists.filter { kept(it.servers) },
            releases = releases.filter { kept(it.servers) },
            missing = missing.filter { kept(it.servers) },
        )
    }

    /** How many plays this month each artist it goes on had. */
    val plays: Map<String, Int> get() = seeds.associate { it.name to it.month }

    companion object {
        /** Siansa Beats' answer read; anything missing is empty. */
        fun parse(o: JsonObject): BeatsDiscovery {
            fun JsonObject.strings(key: String) = (this[key] as? kotlinx.serialization.json.JsonArray).orEmpty()
                .mapNotNull { (it as? JsonPrimitive)?.content?.takeIf(String::isNotBlank) }
            fun https(s: String?) = s?.takeIf { it.startsWith("https://") }
            fun album(a: JsonObject): DeezerAlbum? {
                val id = a.long("id") ?: return null
                val title = a.str("title")?.takeIf { it.isNotBlank() } ?: return null
                return DeezerAlbum(id, title, a.str("released").orEmpty(), a.str("kind")?.lowercase().orEmpty().ifBlank { "album" }, https(a.str("cover")), https(a.str("link")))
            }
            return BeatsDiscovery(
                made = o.dbl("made")?.toLong(),
                working = (o["working"] as? JsonPrimitive)?.content == "true",
                seeds = o.arr("seeds").mapNotNull { s ->
                    DiscoverSeed(s.str("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null, s.dbl("weight") ?: 0.0, s.long("month")?.toInt() ?: 0, s.strings("servers"))
                },
                artists = o.arr("artists").mapNotNull { a ->
                    val name = a.str("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    SuggestedArtist(
                        name, https(a.str("photo")) ?: return@mapNotNull null, a.long("albums")?.toInt() ?: 0, a.long("fans")?.toInt() ?: 0,
                        https(a.str("link")), a.strings("because"), a.strings("servers"), a.long("id"),
                    )
                },
                releases = o.arr("releases").mapNotNull { r ->
                    val a = album(r) ?: return@mapNotNull null
                    NewRelease(r.str("artist").orEmpty(), a.id, a.title, a.released, a.kind, a.cover, a.link, r.strings("servers"))
                },
                missing = o.arr("missing").mapNotNull { m ->
                    DiscoverMissing(
                        m.str("artist")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null,
                        m.long("have")?.toInt() ?: 0, m.long("total")?.toInt() ?: 0, m.strings("servers"), m.arr("albums").mapNotNull(::album),
                    )
                },
            )
        }

        /** A preview's answer: only sound from an https address is played. */
        fun parsePreview(o: JsonObject): DeezerPreview? =
            o.str("url")?.takeIf { it.startsWith("https://") }?.let { DeezerPreview(o.str("title").orEmpty(), it) }
    }
}

/**
 * Discover from Siansa Beats: asked when Discover opens, again while it's being worked out ([WORKING_MS]) and at most
 * every [EVERY_MS] otherwise, and kept on the phone so it shows at once. Nothing is asked of Deezer from the phone but
 * a preview's sound.
 */
class BeatsDiscover(
    private val get: suspend (pathAndQuery: String) -> JsonElement,
    private val post: suspend (path: String, body: String) -> JsonElement,
    private val listener: () -> String,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    private val now: () -> Long = System::currentTimeMillis,
    private val loadKept: () -> String? = { null },
    private val saveKept: (String) -> Unit = {},
    // The kept file is read and written here, never on the main thread (Gitar, #1611).
    private val io: kotlinx.coroutines.CoroutineDispatcher = kotlinx.coroutines.Dispatchers.IO,
) {
    private val shown = MutableStateFlow<BeatsDiscovery?>(null)
    @Volatile private var loaded = false
    // The kept copy's first read has a lock of its own, so Home never waits on a request to Siansa Beats (Gitar, #1615).
    private val reading = Mutex()
    private var askedAt = 0L
    private val asking = Mutex()

    /** The last Discover Siansa Beats gave; null before any. */
    val state: StateFlow<BeatsDiscovery?> = shown.asStateFlow()

    private suspend fun kept(): BeatsDiscovery? = kotlinx.coroutines.withContext(io) {
        runCatching { loadKept()?.let { BeatsDiscovery.parse(AppJson.parseToJsonElement(it) as JsonObject) } }
            .onFailure { AppLog.d("Discover", "The kept Discover couldn't be read: ${it.message}") }.getOrNull()
    }

    /** The kept copy, read once, the first time Discover is wanted (not while the app starts). */
    suspend fun load(): BeatsDiscovery? = if (loaded) shown.value else loadOnce()

    private suspend fun loadOnce(): BeatsDiscovery? = reading.withLock {
        if (!loaded) {
            // Marked read only once it was (Gitar, #1614): a read cut short is tried again by the next caller.
            val read = kept()
            if (shown.value == null) shown.value = read
            loaded = true
        }
        shown.value
    }

    private suspend fun save(text: String) = kotlinx.coroutines.withContext(io) {
        runCatching { saveKept(text) }.onFailure { AppLog.w("Discover", "Discover couldn't be kept on the phone: ${it.message}") }
    }

    /** Asks Siansa Beats when nothing was asked yet, it's still working, it's been a while, or [force]. */
    suspend fun refresh(force: Boolean = false): BeatsDiscovery? = asking.withLock {
        val had = loadOnce()
        val wait = if (had == null || had.working) WORKING_MS else EVERY_MS
        if (!force && askedAt > 0 && now() - askedAt < wait) return had
        val path = "/api/v1/discover?user=" + URLEncoder.encode(listener(), "UTF-8") + "&tz=" + URLEncoder.encode(zone().id, "UTF-8")
        try {
            val o = get(path) as? JsonObject ?: throw ApiException("Siansa Beats sent an unexpected answer")
            val fresh = BeatsDiscovery.parse(o)
            askedAt = now()
            if (fresh != had) {
                shown.value = fresh
                if (!fresh.working || fresh.made != null) save(o.toString())
                AppLog.i("Discover", "From Siansa Beats: ${fresh.artists.size} artists, ${fresh.releases.size} new releases, " +
                    "${fresh.missing.size} artists' missing albums" + if (fresh.working) " (working it out now)" else "")
            }
            fresh
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Discover", "Siansa Beats couldn't be asked for Discover: ${e.message}")
            askedAt = now()
            if (had == null) throw e
            had
        }
    }

    /** Thirty seconds of the Deezer artist [artist] or album [album], found by Siansa Beats when played. */
    suspend fun preview(artist: Long? = null, album: Long? = null): DeezerPreview? {
        val q = if (artist != null) "artist=$artist" else "album=${album ?: return null}"
        return BeatsDiscovery.parsePreview(get("/api/v1/discover/preview?$q") as? JsonObject ?: return null)
    }

    /** [name] isn't for the listener: never suggested again, and gone from what shows now. */
    /**
     * [name] isn't for the listener: never suggested again. Gone from what shows only once Siansa Beats took it (Gitar,
     * #1611); throws when it didn't, so the page can say so.
     */
    suspend fun hide(name: String) {
        post("/api/v1/discover/hide", buildJsonObject { put("user", listener()); put("name", name) }.toString())
        asking.withLock { shown.value = shown.value?.let { d -> d.copy(artists = d.artists.filter { normalizeKey(it.name) != normalizeKey(name) }) } }
    }

    companion object {
        /** How often it's asked while Discover shows: it changes once a night. */
        const val EVERY_MS = 60 * 60_000L
        /** While Siansa Beats works it out: a minute or two. */
        const val WORKING_MS = 15_000L
    }
}
