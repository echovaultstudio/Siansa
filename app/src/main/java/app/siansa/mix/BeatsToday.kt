package app.siansa.mix

import app.siansa.data.AppSettings
import app.siansa.data.BeatsUse
import app.siansa.data.Mix
import app.siansa.data.Song
import app.siansa.log.AppLog
import app.siansa.net.ApiException
import app.siansa.net.BeatsListens
import app.siansa.net.BeatsMixes
import app.siansa.net.BeatsSound
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Today's mix made by Siansa Beats (1.8, issue #2025), while it makes Home's mixes: it chooses the sound itself, from
 * what you play at this time of day, its Mix settings and the moment, so none of this phone's vibes is needed. One for
 * each part of the day, kept as the phone's own mixes are. While Siansa Beats can't be reached the last one stays.
 */
class BeatsToday(
    private val post: suspend (path: String, body: String) -> JsonElement,
    private val settings: () -> AppSettings,
    private val kept: suspend () -> List<Mix>,
    private val save: suspend (Mix) -> Unit,
    /** The songs of these ids, from the phone's library or the server. */
    private val songsOf: suspend (List<String>) -> List<Song>,
    /** The moment as far as its switches allow, by the names Siansa Beats takes: "weather" to "rain", "movement" to "running". */
    private val moment: suspend () -> List<Pair<String, String>> = { emptyList() },
    private val scope: () -> String = { "" },
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    private val now: () -> Long = System::currentTimeMillis,
) {
    // One ask at a time: Home and the work in the background both want the day's mix.
    private val asking = Mutex()

    /** Whether Siansa Beats makes Today's mix: it makes Home's mixes, and is new enough. */
    val on: Boolean get() = makes(settings(), BeatsSound.mixes.value, BeatsSound.today.value)

    /**
     * This part of the day's mix, asked for when it isn't made yet. With Auto update off the last one stays, and null
     * says there's none yet. [force] (↻) asks for another pick, without the songs of the one it replaces; it fails with the
     * reason rather than give the same one back.
     */
    suspend fun mix(force: Boolean = false): Mix? = asking.withLock {
        val mine = kept().filter { it.selectorId == KIND }
        val last = mine.maxByOrNull { it.createdAt }
        val at = Instant.ofEpochMilli(now()).atZone(zone()).toLocalDateTime()
        val id = idAt(at)
        if (!force) {
            if (!settings().dailyMix.autoUpdate) return@withLock last
            mine.firstOrNull { it.id == id }?.let { return@withLock it }
        }
        try {
            ask(id, at, force, last?.songs.orEmpty().map { it.id }).also { save(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Mix", "Siansa Beats didn't make Today's mix: ${e.message}" + if (last != null && !force) "; the last one stays" else "")
            if (force || last == null) throw e
            last
        }
    }

    private suspend fun ask(id: String, at: LocalDateTime, another: Boolean, before: List<String>): Mix {
        val told = try { moment() } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
        fun body(without: List<String>) = buildJsonObject {
            put("user", BeatsListens.listener(settings()))
            put("tz", zone().id)
            told.forEach { (name, word) -> put(name, word) }
            // Without one it's the day's own pick: another number, another pick.
            if (another) put("seed", now() / 1000)
            if (without.isNotEmpty()) put("exclude", JsonArray(without.map(::JsonPrimitive)))
        }
        suspend fun picked(without: List<String>) = post(PATH, body(without).toString()) as? JsonObject ?: throw ApiException("Siansa Beats sent an unexpected answer")
        val left = if (another) before else emptyList()
        // Too little music to do without them: they may come back, rather than a short mix or none.
        val fresh = if (left.isEmpty()) null else try {
            picked(left).takeIf { songIds(it).size >= minOf(left.size, (it["size"] as? JsonPrimitive)?.intOrNull ?: left.size) }
        } catch (e: ApiException) {
            if (e.code != 503) throw e
            null.also { AppLog.i("Mix", "No Today's mix without the last one's songs: ${e.message}") }
        }
        val answer = fresh ?: picked(emptyList())
        val ids = songIds(answer)
        val songs = songsOf(ids)
        if (songs.isEmpty()) throw MixException("None of the songs Siansa Beats picked are in the music shown")
        val title = answer.text("title")?.takeIf { it.isNotBlank() } ?: "Today's mix"
        val again = if (another) "${ids.count { it in before }} from the last one, " else ""
        AppLog.i("Mix", "Today's mix from Siansa Beats: \"$title\", ${songs.size} of ${ids.size} songs, ${again}told ${told.joinToString { "${it.first} ${it.second}" }.ifEmpty { "no moment" }}")
        val why = answer.text("why").orEmpty()
        val description = listOf(answer.text("about").orEmpty().trimEnd('.'), why).filter { it.isNotBlank() }.joinToString(". ")
        return Mix(id, KIND, at.toLocalDate().toString(), title, description.ifBlank { "Made by Siansa Beats from your listening" }, "", songs, now(), aiNamed = false, scope = scope())
    }

    private fun songIds(answer: JsonObject) = (answer["songs"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.text("id") }

    private fun JsonObject.text(name: String) = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

    companion object {
        /** The kind it's kept by, as Siansa Beats' other mixes are ("beats-…"): a shortcut pinned to it opens the newest. */
        const val KIND = "beats-today"
        const val PATH = "/api/v1/mixes/pick"

        /** Whether Siansa Beats makes Today's mix with [s]: it [makesMixes] on Home, they're switched on, and it [makesToday]. */
        fun makes(s: AppSettings, makesMixes: Boolean, makesToday: Boolean): Boolean = makesMixes && makesToday && s.beatsFor(BeatsUse.MIXES)

        /** One for each part of the day; after midnight it's still the night of the day before. */
        internal fun idAt(at: LocalDateTime): String {
            val part = BeatsMixes.partOf(at.hour)
            val day = if (part == "night" && at.hour < 12) at.toLocalDate().minusDays(1) else at.toLocalDate()
            return "$KIND-$day-$part"
        }
    }
}
