package app.siansa.net

import app.siansa.data.AppSettings
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URLEncoder
import java.time.LocalDate
import java.time.ZoneId

/**
 * On this day as Siansa Beats makes it (1.5): what you played a year ago today, this month last year, last month and last
 * year, counted from your listens there, each with who you played most in it and a cover of its own. The same lists are on
 * Siansa Beats' page. They're kept with the card they go on ([app.siansa.mix.TimeCards]), so here they're only asked for.
 *
 * [get] asks Siansa Beats; [settings] say whether your listens go there and who the listener is.
 */
class BeatsOnThisDay(
    private val get: suspend (pathAndQuery: String) -> JsonElement,
    private val settings: () -> AppSettings,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {
    /** Whether Siansa Beats makes the lists: your listens go there, and it's 1.5 or newer. */
    val on: Boolean get() = byBeats(settings(), BeatsSound.onThisDay.value)

    /** An artist of a list: how often you played them then ([plays]), and a [song] of theirs in it. */
    data class Person(val name: String, val plays: Int, val song: String)

    /** One list: which of them ([kind]: "day", "year_ago"…), its songs' ids with their plays then, the most played first, its artists, and its cover's id here ([BeatsCovers]). */
    data class DayList(val kind: String, val songs: List<Pair<String, Int>>, val people: List<Person>, val cover: String?)

    /** The lists on [day], as many as have songs enough. */
    suspend fun of(day: LocalDate): List<DayList> {
        val path = "$PATH?user=" + URLEncoder.encode(BeatsListens.listener(settings()), "UTF-8") + "&tz=" + URLEncoder.encode(zone().id, "UTF-8") + "&day=$day"
        return parse(get(path) as? JsonObject ?: throw ApiException("Siansa Beats sent an unexpected answer"))
    }

    companion object {
        const val PATH = "/api/v1/on-this-day"

        /** Whether On this day is Siansa Beats' own with [s]: it [makes] the lists, and your listens go there. */
        fun byBeats(s: AppSettings, makes: Boolean): Boolean = makes && s.beatsScrobbleReady

        private fun JsonObject.text(name: String) = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
        private fun JsonObject.count(name: String) = (this[name] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0
        private fun JsonObject.each(name: String) = (this[name] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

        internal fun parse(answer: JsonObject): List<DayList> = answer.each("lists").mapNotNull { o ->
            DayList(
                kind = o.text("id") ?: return@mapNotNull null,
                songs = o.each("songs").mapNotNull { s -> s.text("id")?.let { it to s.count("plays") } },
                people = o.each("people").mapNotNull { p -> Person(p.text("name") ?: return@mapNotNull null, p.count("plays"), p.text("song") ?: return@mapNotNull null) },
                cover = BeatsCovers.idOf(o.text("cover"), named = o["cover_named"]?.toString() == "true"),
            )
        }
    }
}
