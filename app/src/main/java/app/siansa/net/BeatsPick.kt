package app.siansa.net

import app.siansa.data.AppSettings
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * A mix picked by Siansa Beats for a sound in words and the moment (Siansa Beats 1.8, `POST /api/v1/mixes/pick`,
 * issue #2025). The phone gives the words (a vibe's, or the AI's for it) and the moment its switches allow; Siansa
 * Beats takes the songs nearest the words and picks among them as it does for its own mixes, by the listener's Mix
 * settings and their plays and skips from every device. The songs come in the ids of the server this app plays from.
 */
class BeatsPick(
    private val post: suspend (path: String, body: String) -> JsonElement,
    private val settings: () -> AppSettings,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    // What it's like outside ("rain", "clear"…); null when not known or the weather is off.
    private val weather: suspend () -> String? = { null },
    // What the listener is doing and the light they're in ("movement" to "running", "room" to "dark"); empty when
    // their switches are off.
    private val moment: suspend () -> List<Pair<String, String>> = { emptyList() },
) {
    /** The pick: its [songs] in Siansa Beats' order, how many of them the listener [known], and [why] in a line. */
    data class Picked(val songs: List<ClapHit>, val known: Int, val why: String)

    /** Whether Siansa Beats is asked to pick: it's on, its sound is in use, and it said it can ([BeatsSound.PICK]). */
    val ready: Boolean get() = ready(settings())

    /**
     * Asks for [size] songs for [query], steered by [steering], without the songs in [exclude]. Another [seed] gives
     * another pick. Throws when Siansa Beats can't answer; an answer with no songs is an empty pick.
     */
    suspend fun pick(query: String, steering: List<Steer>, size: Int, exclude: Collection<String>, seed: Long): Picked {
        val s = settings()
        // The moment not being readable is no reason not to ask; a cancelled ask stays cancelled.
        val said = try { weather() } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
        val now = try { moment() } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
        val body = buildJsonObject {
            put("user", BeatsListens.listener(s))
            put("tz", zone().id)
            put("query", query)
            put("size", size)
            put("seed", seed)
            if (steering.isNotEmpty()) {
                put("steering", buildJsonArray {
                    steering.take(10).forEach { steer ->
                        add(buildJsonObject {
                            put("term", steer.term)
                            put("direction", if (steer.more) "more" else "less")
                            steer.weight?.let { put("weight", it) }
                        })
                    }
                })
            }
            said?.let { put("weather", it) }
            now.forEach { (name, word) -> put(name, word) }
            if (exclude.isNotEmpty()) put("exclude", buildJsonArray { exclude.forEach { add(it) } })
        }
        val answer = post(PATH, body.toString()) as? JsonObject ?: throw ApiException("Siansa Beats sent an unexpected answer")
        val songs = (answer["songs"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { o ->
            ClapHit(
                id = o.text("id") ?: return@mapNotNull null,
                title = o.text("title").orEmpty(),
                artist = o.text("artist").orEmpty(),
                album = o.text("album"),
                similarity = 0.0,
            )
        }
        return Picked(songs, (answer["own"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0, answer.text("why").orEmpty())
    }

    private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

    companion object {
        const val PATH = BeatsSound.PICK

        /** Whether [s]'s Siansa Beats is asked to pick. */
        fun ready(s: AppSettings): Boolean = s.beatsSoundReady && BeatsSound.answers(BeatsSound.PICK)
    }
}
