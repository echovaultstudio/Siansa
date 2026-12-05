package app.siansa.playback

import app.siansa.log.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import java.util.concurrent.ConcurrentHashMap

/**
 * The AI's pick for close DJ blends (issue #1522): when Smart finds two or more ways to blend one song into the next
 * that fit about as well, the AI set up on Siansa Beats is asked which sounds most natural. It's asked well ahead (a
 * dry run of the plan, [AHEAD_MS] before the blend is planned for real), and its answer, once in, is kept for that
 * pair; the real plan takes it if it's one of the ways that fit then. Without an answer in time, or with the setting
 * off, the app's own first choice plays, as always.
 *
 * Only numbers about where the two songs meet go to the AI ([TechniquePicker.facts]), with each way's name, bars and
 * why: never a song, artist or listener.
 */
class BlendAdvice(
    private val scope: CoroutineScope,
    /** Whether to ask at all: the setting on and Siansa Beats' AI there. */
    private val on: () -> Boolean,
    /** Asks Siansa Beats ([app.siansa.net.BeatsApi.blendPick]): the id picked among the options, or null. */
    private val ask: suspend (JsonArray, JsonObject) -> Int?,
) {
    private val answers = ConcurrentHashMap<String, Technique>()
    private val asked: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val looked: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /**
     * For the dry run ahead of the blend from [from] into [to]: its advisor the first time the pair is looked at, null
     * after (or while it's off), so the dry run is done once.
     */
    fun ahead(from: String, to: String): Advisor? {
        if (!on()) return null
        if (looked.size > MOST_KEPT) looked.clear()
        return if (looked.add(key(from, to))) advisor(from, to) else null
    }

    /** What a plan of the blend from [from] into [to] asks with: null while it's off. */
    fun advisor(from: String, to: String): Advisor? = if (!on()) null else Advisor { choices, facts ->
        val key = key(from, to)
        answers[key] ?: run {
            if (asked.add(key)) request(key, choices, facts)
            null
        }
    }

    private fun request(key: String, choices: List<TechniqueChoice>, facts: Map<String, Double?>) {
        if (asked.size > MOST_KEPT) { asked.clear(); answers.clear(); asked.add(key) }
        val options = buildJsonArray {
            choices.forEachIndexed { i, c ->
                add(buildJsonObject {
                    put("id", JsonPrimitive(i)); put("technique", JsonPrimitive(c.technique.label))
                    put("bars", JsonPrimitive(c.bars)); put("why", JsonPrimitive(c.why))
                })
            }
        }
        val known = buildJsonObject { facts.forEach { (k, v) -> if (v != null && v.isFinite()) put(k, JsonPrimitive(Math.round(v * 1000) / 1000.0)) } }
        scope.launch {
            try {
                val picked = withTimeoutOrNull(WAIT_MS) { ask(options, known) }
                val technique = picked?.let { choices.getOrNull(it)?.technique }
                if (technique != null) {
                    answers[key] = technique
                    AppLog.i("Crossfade", "AI picked a ${technique.label} of ${choices.size} ways that fit (${choices.joinToString { it.technique.label }})")
                } else {
                    AppLog.d("Crossfade", "AI gave no pick of ${choices.size} ways that fit: the first plays")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("Crossfade", "AI couldn't pick a blend: ${e.message}")
            }
        }
    }

    private fun key(from: String, to: String) = "$from>$to"

    /** Asked with the ways that fit and the facts; answers with the AI's pick once it's in, null until then. */
    fun interface Advisor {
        fun advise(choices: List<TechniqueChoice>, facts: Map<String, Double?>): Technique?
    }

    companion object {
        /** How long before a blend is planned the AI is asked: time enough for a slow service. */
        const val AHEAD_MS = 45_000L
        /** The longest an answer is waited for. */
        const val WAIT_MS = 30_000L
        /** Pairs remembered at most (a long session): beyond, all are forgotten and asked again as they come. */
        const val MOST_KEPT = 500
    }
}
