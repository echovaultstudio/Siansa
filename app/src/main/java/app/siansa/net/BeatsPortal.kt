package app.siansa.net

import app.siansa.data.AppJson
import app.siansa.data.AppSettings
import app.siansa.data.BeatsUse
import app.siansa.log.AppLog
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
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import java.net.URLEncoder
import java.time.ZoneId

/**
 * Portal › Your Sound, as Siansa Beats makes it from a stretch of your listening (Siansa Beats 1.3): your sides (the
 * kinds of music you play most), where your listening is heading, then and now, forgotten favourites, the times of the
 * week you listen in, your charts, and a map of your most played songs. One answer for each stretch ([Stretch]), the
 * same all day at Siansa Beats: asked again after [EVERY_MS], and kept on the phone so the page opens with it.
 */
class BeatsPortal(
    private val get: suspend (pathAndQuery: String) -> JsonElement,
    private val settings: () -> AppSettings,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    private val now: () -> Long = System::currentTimeMillis,
    // The last answer of each stretch kept on the phone: read when first shown, written when a new answer comes.
    private val loadKept: (Stretch) -> String? = { null },
    private val saveKept: (Stretch, String) -> Unit = { _, _ -> },
    // The stretch last picked on the Portal, kept on the phone: Home's pinned rows are made from the same one.
    private val loadPicked: () -> String? = { null },
    private val savePicked: (String) -> Unit = {},
    // Whose it is, when not the user in use's: a shown user's name ("Kids"), on their mixes as they're kept here.
    private val whoseIs: () -> String? = { null },
    private val isOn: (() -> Boolean)? = null,
) {
    /** The stretch of listening a Portal is made of, as Siansa Beats names it ([key]). */
    enum class Stretch(val key: String, val label: String) {
        DAYS_90("90", "90 days"),
        YEAR("year", "Year"),
        ALL("all", "All time"),
    }

    /** A side: its [mix], its [share] of the plays, its middle [tempo] and [energy] (0 to 1, both), [whenSaid] it's mostly played, and where it sits on the map. */
    data class Side(val mix: BeatsMixes.BeatsMix, val share: Double, val tempo: Double?, val whenSaid: String, val x: Float, val y: Float, val energy: Double? = null)

    /** Where the listening is heading: the move in words ([said]), each as before and after, and the mix one step on. */
    data class Heading(val said: String, val tempo: Pair<Double?, Double?>, val energy: Pair<Double?, Double?>, val mood: Pair<Double?, Double?>, val mix: BeatsMixes.BeatsMix)

    data class Month(val label: String, val tempo: Double?, val mix: BeatsMixes.BeatsMix)

    data class Time(val said: String, val hours: String, val share: Double, val mix: BeatsMixes.BeatsMix)

    data class Chart(val genre: String, val share: Double, val mix: BeatsMixes.BeatsMix)

    /** A song on the map: where it is (0 to 1 each way), which of the sides it's in (-1 for none) and its [id]. */
    data class Dot(val x: Float, val y: Float, val side: Int, val id: String = "")

    data class Portal(
        val stretch: Stretch,
        val listens: Int,
        val sides: List<Side>,
        val heading: Heading?,
        val thenNow: List<Month>,
        val forgotten: BeatsMixes.BeatsMix?,
        val times: List<Time>,
        val charts: List<Chart>,
        val dots: List<Dot>,
        /** Where all the stretch's listening sits on the map, and where the last 30 days' do. */
        val all: Pair<Float, Float>?,
        val lately: Pair<Float, Float>?,
        val askedAt: Long,
    ) {
        /** Every mix in it, wherever it is. */
        val mixes: List<BeatsMixes.BeatsMix>
            get() = sides.map { it.mix } + listOfNotNull(heading?.mix) + thenNow.map { it.mix } + listOfNotNull(forgotten) +
                times.map { it.mix } + charts.map { it.mix }

        val empty: Boolean get() = mixes.isEmpty()

        /** The ids of the songs played most in [side], the most played first, as the map has them. */
        fun songsOf(side: Int): List<String> = dots.filter { it.side == side && it.id.isNotEmpty() }.map { it.id }
    }

    /** The shown user's name whose it is, as their login is now; null for the user in use's. */
    val whose: String? get() = whoseIs()

    /** Whose answers those had are: the login and its server. Another's are never shown, wherever they were kept. */
    private fun owner(): String = settings().let { "${BeatsListens.listener(it)}@${it.navidromeUrl}" }
    @Volatile private var ownerShown = owner()

    private val shown = MutableStateFlow<Map<Stretch, Portal>>(emptyMap())
    private val asking = Mutex()

    /** The last Portal of each stretch Siansa Beats gave (or the phone kept). */
    val state: StateFlow<Map<Stretch, Portal>> = shown.asStateFlow()

    /** Whether there is one to ask for: Siansa Beats makes it (1.3), and its mixes are switched on under its card. */
    val on: Boolean get() = isOn?.invoke() ?: (settings().beatsFor(BeatsUse.MIXES) && BeatsSound.mixes.value && BeatsSound.portal.value)

    private val stretch = MutableStateFlow(Stretch.entries.firstOrNull { it.key == runCatching(loadPicked).getOrNull() } ?: Stretch.DAYS_90)

    /** The stretch Your Sound shows, and Home's pinned rows with it: the one last picked. */
    val picked: StateFlow<Stretch> = stretch.asStateFlow()

    fun pick(to: Stretch) {
        if (stretch.value == to) return
        stretch.value = to
        runCatching { savePicked(to.key) }.onFailure { AppLog.w("Beats", "The Portal's stretch couldn't be kept: ${it.message}") }
    }

    /** The Portal of [stretch] kept on the phone, shown until Siansa Beats answers. */
    fun kept(stretch: Stretch): Portal? = had()[stretch] ?: runCatching {
        val o = AppJson.parseToJsonElement(loadKept(stretch) ?: return null) as? JsonObject ?: return null
        if (o.text("kept_for") != owner()) return null
        parse(o, stretch, (o["kept_at"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L)
    }.onFailure { AppLog.d("Beats", "The kept Portal couldn't be read: ${it.message}") }.getOrNull()
        ?.also { read -> shown.value = shown.value + (stretch to read) }

    /** What's shown now, dropped first when the login changed since. */
    private fun had(): Map<Stretch, Portal> {
        val now = owner()
        if (now != ownerShown) {
            ownerShown = now
            shown.value = emptyMap()
        }
        return shown.value
    }

    /**
     * The Portal of [stretch]: the one had while it's newer than [EVERY_MS] (unless [force]), else asked for. Null when
     * Siansa Beats makes none (switched off, or one from before 1.3) or can't be reached and none was kept.
     */
    suspend fun refresh(stretch: Stretch, force: Boolean = false): Portal? = asking.withLock {
        if (!on) return null
        val had = kept(stretch)
        if (!force && had != null && now() - had.askedAt < EVERY_MS) return had
        // Whose it was asked for: an answer that comes after the login changed is another's, so it's neither kept nor shown.
        val asker = owner()
        val path = "/api/v1/portal?user=" + URLEncoder.encode(BeatsListens.listener(settings()), "UTF-8") +
            "&tz=" + URLEncoder.encode(zone().id, "UTF-8") + "&range=${stretch.key}&size=${BeatsMixes.SIZE}"
        runCatching {
            val o = get(path) as? JsonObject ?: throw ApiException("Siansa Beats sent an unexpected answer")
            if (owner() != asker) throw ApiException("the login changed while it was asked for")
            parse(o, stretch, now()).also { fresh ->
                runCatching { saveKept(stretch, JsonObject(o + ("kept_at" to JsonPrimitive(fresh.askedAt)) + ("kept_for" to JsonPrimitive(asker))).toString()) }
                    .onFailure { e -> AppLog.w("Beats", "The Portal couldn't be kept on the phone: ${e.message}") }
            }
        }.onSuccess {
            if (had == null) AppLog.i("Beats", "Portal of ${stretch.key}: ${it.sides.size} sides, ${it.mixes.size} mixes")
            shown.value = shown.value + (stretch to it)
        }.onFailure {
            if (it is CancellationException) throw it
            AppLog.w("Beats", "Siansa Beats' Portal wasn't read: ${it.message}")
        }.getOrNull() ?: had?.takeIf { owner() == asker }
    }

    /** The mix of [kind] ("side-1", "next", "forgotten"…): the picked stretch's, else any other's had or kept on the phone, the newest first. */
    fun mix(kind: String): BeatsMixes.BeatsMix? {
        val all = Stretch.entries.mapNotNull(::kept)
        return all.sortedWith(compareByDescending<Portal> { it.stretch == picked.value }.thenByDescending { it.askedAt })
            .firstNotNullOfOrNull { p -> p.mixes.firstOrNull { it.id == kind } }
    }

    companion object {
        const val EVERY_MS = 60 * 60_000L

        /** A share (0 to 1) as people read it: "38%". */
        fun percent(share: Double): String = "${Math.round(share * 100)}%"

        /** A share of the plays by whose they are ([own]: yours). */
        fun ofPlays(share: Double, own: Boolean): String = percent(share) + if (own) " of your plays" else " of their plays"

        /** A side's line: its share of the plays, its tempo and when it's mostly played, what's known of them. */
        fun sideLine(side: Side, own: Boolean = true): String =
            listOfNotNull(ofPlays(side.share, own), side.tempo?.let { "${Math.round(it)} BPM" }, side.whenSaid.ifBlank { null }).joinToString(" · ")

        /** What's known of a side beside its share, each as what it is and what that's called: "173", "BPM". */
        fun sideFacts(side: Side): List<Pair<String, String>> = listOfNotNull(
            side.tempo?.let { "${Math.round(it)}" to "BPM" },
            side.energy?.let { percent(it) to "Energy" },
            side.whenSaid.ifBlank { null }?.let { it to "Mostly played" },
        )

        /** What the heading says in a sentence: "Lately you've moved: faster, darker." */
        fun headingLine(said: String, own: Boolean = true): String =
            if (said.isBlank() || said == "Steady") { if (own) "Lately you've stayed where you are." else "Lately they've stayed where they are." }
            else "Lately ${if (own) "you" else "they"}'ve moved: ${said.replaceFirstChar { it.lowercase() }}."

        /** One of the heading's moves as it's shown ("118 → 128 BPM", "40% → 62%"); null when either end isn't known. */
        fun moveLine(pair: Pair<Double?, Double?>, bpm: Boolean): String? {
            val (before, after) = pair
            if (before == null || after == null) return null
            return if (bpm) "${Math.round(before)} → ${Math.round(after)} BPM" else "${percent(before)} → ${percent(after)}"
        }

        private fun JsonObject.text(name: String) = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content
        private fun JsonObject.number(name: String) = (this[name] as? JsonPrimitive)?.doubleOrNull
        private fun JsonObject.objects(name: String) = (this[name] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        private fun JsonObject.pair(name: String): Pair<Double?, Double?> =
            (this[name] as? JsonArray).orEmpty().map { (it as? JsonPrimitive)?.doubleOrNull }.let { it.getOrNull(0) to it.getOrNull(1) }
        private fun JsonObject.spot(name: String): Pair<Float, Float>? =
            (this[name] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.doubleOrNull?.toFloat() }?.takeIf { it.size == 2 }?.let { it[0] to it[1] }

        internal fun parse(o: JsonObject, stretch: Stretch, at: Long): Portal {
            val mixIn = { holder: JsonObject -> (holder["mix"] as? JsonObject)?.let(BeatsMixes::mixOf) }
            val map = o["map"] as? JsonObject
            // A side Siansa Beats gave is kept in its place even when none of its songs are on the phone's server: the
            // map's dots name their side by its place in the list.
            val sides = o.objects("sides").map { s ->
                BeatsMixes.mixOf(s)?.let { mix ->
                    Side(mix, s.number("share") ?: 0.0, s.number("tempo"), (s["when"] as? JsonObject)?.text("said").orEmpty(),
                        (s.number("x") ?: 0.0).toFloat(), (s.number("y") ?: 0.0).toFloat(), s.number("energy"))
                }
            }
            val place = sides.indices.filter { sides[it] != null }.withIndex().associate { (now, was) -> was to now }
            return Portal(
                stretch = stretch,
                listens = (o["listens"] as? JsonPrimitive)?.intOrNull ?: 0,
                sides = sides.filterNotNull(),
                heading = (o["heading"] as? JsonObject)?.let { h ->
                    mixIn(h)?.let { Heading(h.text("said").orEmpty(), h.pair("tempo"), h.pair("energy"), h.pair("mood"), it) }
                },
                thenNow = o.objects("then_now").mapNotNull { m -> mixIn(m)?.let { Month(m.text("label").orEmpty(), m.number("tempo"), it) } }.takeIf { it.size == 2 }.orEmpty(),
                forgotten = (o["forgotten"] as? JsonObject)?.let(BeatsMixes::mixOf),
                times = o.objects("times").mapNotNull { t -> mixIn(t)?.let { Time(t.text("said").orEmpty(), t.text("hours").orEmpty(), t.number("share") ?: 0.0, it) } },
                charts = o.objects("charts").mapNotNull { c -> mixIn(c)?.let { Chart(c.text("genre").orEmpty(), c.number("share") ?: 0.0, it) } },
                dots = map?.objects("points").orEmpty().map { p ->
                    Dot((p.number("x") ?: 0.0).toFloat(), (p.number("y") ?: 0.0).toFloat(), place[(p["side"] as? JsonPrimitive)?.intOrNull ?: -1] ?: -1, p.text("id").orEmpty())
                },
                all = map?.spot("all"),
                lately = map?.spot("now"),
                askedAt = at,
            )
        }
    }
}
