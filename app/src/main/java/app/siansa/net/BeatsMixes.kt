package app.siansa.net

import app.siansa.data.AppSettings
import app.siansa.data.BeatsUse
import app.siansa.log.AppLog
import app.siansa.data.AppJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import java.net.URLEncoder
import java.time.ZoneId

/**
 * Home's mixes made by Siansa Beats from your own listening (Siansa Beats 0.53): by the part of the week you listen in, the kinds of music you play
 * then, and whether it's dark outside. Three shelves, as Siansa Beats' page has them: **For now**, **Made for you**
 * and **More of you**. Siansa Beats makes the next part of the day's ahead (0.54), so asking is quick; they're asked
 * again when the part of the day changes, and every [EVERY_MS] while Home shows them.
 */
class BeatsMixes(
    private val get: suspend (pathAndQuery: String) -> JsonElement,
    private val settings: () -> AppSettings,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    private val now: () -> Long = System::currentTimeMillis,
    // The last answer kept on the phone: read once at the start, written when a new answer differs.
    private val loadKept: () -> String? = { null },
    private val saveKept: (String) -> Unit = {},
    // What it's like outside ("rain", "snow"…), for the names of the mixes of now (Beats 0.61); null when not known or
    // the weather is off.
    private val weather: suspend () -> String? = { null },
    // What the listener is doing and the light they're in ("movement" to "running", "room" to "dark"), for which of the
    // mixes of now come first (Beats 1.7, issue #1982); empty when their switches are off. An older Beats ignores them.
    private val moment: suspend () -> List<Pair<String, String>> = { emptyList() },
    // Whether they're asked for: a shown user's (issue #1624) follow the user in use's switch, not their own settings.
    private val isOn: (() -> Boolean)? = null,
) {
    private val shown = MutableStateFlow(kept())
    private val asking_ = MutableStateFlow(false)

    /** Siansa Beats is being asked for new mixes while the last ones show: Home shows they're being made again. */
    val refreshing: StateFlow<Boolean> = asking_.asStateFlow()

    /** The kept answer, as it was when it was asked (so it's asked again at once if it's old or another part of the day). */
    private fun kept(): Shelves? = runCatching {
        val text = loadKept() ?: return null
        val o = AppJson.parseToJsonElement(text) as? JsonObject ?: return null
        val at = (o["kept_at"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L
        parse(o, at).takeIf { it.shelves.isNotEmpty() }
    }.onFailure { AppLog.d("Beats", "The kept mixes couldn't be read: ${it.message}") }.getOrNull()
    // One ask at a time: two rows of Home show the mixes, and each asks.
    private val asking = Mutex()

    /** The last shelves Siansa Beats gave; null before any. */
    val state: StateFlow<Shelves?> = shown.asStateFlow()

    /** Whether Home shows Siansa Beats' mixes: it makes them, and they're switched on under its card. */
    val on: Boolean get() = isOn?.invoke() ?: (settings().beatsFor(BeatsUse.MIXES) && BeatsSound.mixes.value)

    /** Asks for the shelves when there are none, they're from another part of the day, or [force]. */
    suspend fun refresh(force: Boolean = false): Shelves? = asking.withLock { ask(force) }

    private suspend fun ask(force: Boolean): Shelves? {
        if (!on) return null
        val had = shown.value
        val part = partOf(java.time.Instant.ofEpochMilli(now()).atZone(zone()).hour)
        if (!force && had != null && had.part == part && now() - had.askedAt < EVERY_MS) return had
        val s = settings()
        val path = "/api/v1/mixes?user=" + URLEncoder.encode(BeatsListens.listener(s), "UTF-8") +
            "&tz=" + URLEncoder.encode(zone().id, "UTF-8") + "&size=$SIZE" +
            (runCatching { weather() }.getOrNull()?.let { "&weather=" + URLEncoder.encode(it, "UTF-8") } ?: "") +
            runCatching { moment() }.getOrDefault(emptyList()).joinToString("") { (name, word) -> "&$name=" + URLEncoder.encode(word, "UTF-8") }
        asking_.value = had != null
        return runCatching {
            val o = get(path) as? JsonObject ?: throw ApiException("Siansa Beats sent an unexpected answer")
            parse(o, now()).also { fresh ->
                // Kept for the next start; written only when the mixes changed (not every quarter of an hour).
                if (fresh.shelves != had?.shelves) {
                    runCatching { saveKept(JsonObject(o + ("kept_at" to JsonPrimitive(fresh.askedAt))).toString()) }
                        .onFailure { e -> AppLog.w("Beats", "The mixes couldn't be kept on the phone: ${e.message}") }
                }
            }
        }
            .onSuccess {
                if (had == null || had.part != it.part) {
                    AppLog.i("Beats", "Mixes for the ${it.said}: ${it.shelves.sumOf { s -> s.mixes.size }} from ${it.basis}" +
                        (it.daylight?.let { d -> " · ${d.light}" } ?: ""))
                }
                shown.value = it
            }
            .onFailure {
                // Home left while it asked: not a failure (it said "weren't read" each time, a log from use).
                if (it is CancellationException) { asking_.value = false; throw it }
                AppLog.w("Beats", "Siansa Beats' mixes weren't read: ${it.message}")
            }
            .getOrNull().also { asking_.value = false } ?: had
    }

    /** One mix: [songIds] are the music server's own. */
    data class BeatsMix(
        val id: String,
        val name: String,
        val why: String,
        val aiNamed: Boolean,
        val genres: List<String>,
        val tags: List<String>,
        val energy: Double?,
        val songIds: List<String>,
        val own: Int,
        /** A short line on what's in it (Siansa Beats 0.55): from its AI with the name, else from its sound. */
        val about: String = "",
        /** What Siansa Beats keeps it by, which no other mix has (0.55); "" from an older Siansa Beats. */
        val key: String = "",
        /** Forgotten artists' artists (Siansa Beats 0.66), the most played first: Home shows them in place of the mix. */
        val people: List<Person> = emptyList(),
        /** Its own cover's id here ([BeatsCovers]), drawn by Siansa Beats (0.85); null from an older one. */
        val cover: String? = null,
    ) {
        /** What Home shows under it: what's in it, never the artists (they're on its own page). */
        val caption: String get() = about.ifBlank { genres.take(2).joinToString(", ").ifBlank { why } }
    }

    /** An artist of a mix: [name], your [plays] of them, when you last played them ([last], seconds), a [song] of theirs in it. */
    data class Person(val name: String, val plays: Int, val last: Long, val song: String)

    data class Shelf(val key: String, val title: String, val note: String, val mixes: List<BeatsMix>)

    data class Daylight(val light: String, val said: String)

    data class Shelves(
        val part: String,
        val said: String,
        val based: String,
        val basis: String,
        val daylight: Daylight?,
        val shelves: List<Shelf>,
        val askedAt: Long,
        /** How many days Siansa Beats keeps a mix it gave (0.55, set on its page); 0 from an older one. */
        val keepDays: Int = 0,
    )

    companion object {
        const val SIZE = 40
        const val EVERY_MS = 15 * 60_000L

        /**
         * The line under a forgotten artist: how long since you played them, from [last] (seconds)
         * to [nowMs]; empty when it isn't known.
         */
        fun forgottenLine(last: Long, nowMs: Long): String {
            if (last <= 0) return ""
            val days = ((nowMs / 1000 - last) / 86_400).coerceAtLeast(0)
            val months = days / 30
            return when {
                days < 60 -> "Not played for $days days"
                months < 12 -> "Not played for $months months"
                months < 24 -> "Not played for a year"
                else -> "Not played for ${months / 12} years"
            }
        }

        /** The shelves' titles as Home shows them: Siansa Beats' page says "For now" for the part of the day's. */
        fun title(shelf: Shelf): String = if (shelf.key == "now") "For now" else shelf.title

        /** A shown user's name as their rows say it (issue #1624): their login, its first letter a capital ("Kids"). */
        fun whoseName(login: String): String = login.trim().replaceFirstChar { it.titlecase() }.ifBlank { "Them" }

        /**
         * A shelf's [title] for [name]'s mixes (issue #1624, the mockup): "Made for you" is "Made for
         * Kids", "More of you" "More of Kids"; any other ("For now") is "Kids · For now".
         */
        fun titleFor(title: String, name: String): String =
            if (title.endsWith(" you")) title.dropLast(3) + name else "$name · $title"

        /** The kind a mix is kept by: "beats-<id>", with whose it is for a shown user's ("~for:Kids", issue #1624). */
        fun kindFor(mixId: String, whose: String?): String = "beats-$mixId" + (whose?.let { "$FOR$it" } ?: "")

        /**
         * What a shown user's kept mix id ends in (issue #1624, Gitar's finding): their name, letters and digits only, so
         * their mix never shares an id with the user in use's ("now-1" is every listener's). Nothing for one's own.
         */
        fun idFor(whose: String?): String = whose?.filter { it.isLetterOrDigit() }?.lowercase()?.ifEmpty { "shown" }?.let { "~$it" } ?: ""

        /** Whose a kept mix of [kind] is ([kindFor]); null for the user in use's own. */
        fun madeFor(kind: String): String? = kind.substringAfter(FOR, "").ifBlank { null }

        private const val FOR = "~for:"

        /** The part of the day [hour] is in, as Siansa Beats cuts it. */
        fun partOf(hour: Int): String = when (hour) {
            in 5..8 -> "early"
            in 9..11 -> "morning"
            in 12..16 -> "afternoon"
            in 17..21 -> "evening"
            else -> "night"
        }

        private fun JsonObject.text(name: String) = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content
        private fun JsonObject.texts(name: String) = (this[name] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }

        /** One mix as Siansa Beats writes it (its mixes' and its Portal's alike); null without an id or any song. */
        internal fun mixOf(m: JsonObject): BeatsMix? {
            val songs = (m["songs"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.text("id") }
            if (songs.isEmpty()) return null
            return BeatsMix(
                id = m.text("id") ?: return null,
                name = m.text("name").orEmpty(),
                why = m.text("why").orEmpty(),
                aiNamed = m.text("named") == "ai",
                genres = m.texts("genres"),
                tags = m.texts("tags"),
                energy = (m["energy"] as? JsonPrimitive)?.doubleOrNull,
                songIds = songs,
                own = (m["own"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0,
                about = m.text("about").orEmpty(),
                key = m.text("key").orEmpty(),
                cover = BeatsCovers.idOf(m.text("cover"), named = (m["cover_named"] as? JsonPrimitive)?.booleanOrNull),
                people = (m["people"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { p ->
                    Person(
                        name = p.text("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null,
                        plays = (p["plays"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0,
                        last = (p["last"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L,
                        song = p.text("song") ?: return@mapNotNull null,
                    )
                },
            )
        }

        internal fun parse(o: JsonObject, at: Long): Shelves {
            val daylight = o["daylight"] as? JsonObject
            return Shelves(
                part = o.text("part").orEmpty(),
                said = o.text("said").orEmpty(),
                based = o.text("based").orEmpty(),
                basis = o.text("basis").orEmpty(),
                daylight = daylight?.let { Daylight(it.text("light").orEmpty(), it.text("said").orEmpty()) },
                shelves = (o["shelves"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.map { shelf ->
                    Shelf(
                        key = shelf.text("key").orEmpty(),
                        title = shelf.text("title").orEmpty(),
                        note = shelf.text("note").orEmpty(),
                        mixes = (shelf["mixes"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull(::mixOf),
                    )
                }.filter { it.mixes.isNotEmpty() },
                askedAt = at,
                keepDays = (o["keep_days"] as? JsonPrimitive)?.content?.toIntOrNull()?.coerceIn(0, 90) ?: 0,
            )
        }
    }
}
