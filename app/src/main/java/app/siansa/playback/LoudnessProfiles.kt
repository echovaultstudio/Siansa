package app.siansa.playback

import app.siansa.data.AppJson
import app.siansa.data.AppSettings
import app.siansa.net.arr
import app.siansa.net.dbl
import app.siansa.net.int
import app.siansa.net.str
import kotlinx.serialization.json.JsonObject
import java.net.URLEncoder
import java.util.Base64

/**
 * Where song loudness and fade-in/fade-out shapes come from (issue #60): song tags, or the Siansa plugin on the
 * AudioMuse server (`audiomuse-plugin/` in this repository, issue #188).
 */
enum class LoudnessSource(val label: String, val detail: String) {
    TAGS("Song tags", "ReplayGain tags in the files; plain crossfades"),
    PLUGIN("Siansa plugin", "Measured by the Siansa plugin on your AudioMuse-AI server");

    companion object {
        /** The stored choice. */
        fun parse(value: String?): LoudnessSource = entries.firstOrNull { it.name == value } ?: TAGS
    }
}

/** Who measures the songs: "Siansa Beats" when it's set up (Siansa Dev), "the Siansa plugin" otherwise. */
val AppSettings.measurer: String get() = if (beatsReady) "Siansa Beats" else "the Siansa plugin"

/** [measurer]'s, said right: "Siansa Beats'" or "the Siansa plugin's". */
val AppSettings.measurers: String get() = if (beatsReady) "Siansa Beats'" else "the Siansa plugin's"

/** One level on a ramp: the song is at [db] relative to its own loudness at [ms] (see [TrackProfile]). */
data class RampPoint(val db: Int, val ms: Long)

/**
 * The beat grid at one end of a song, measured by the Siansa plugin from its first or last half minute (issue
 * #646): [bpm] to a fraction, [beatMs] a beat near that end and [barMs] a downbeat (both in ms from the start of
 * the song; the downbeat only when the bars are clear), [rhythm] how beat-driven the end is (0 to 1: a drum
 * outro near 1, a pad or a spoken intro near 0) and [steady] how well the beats keep to one tempo (0 to 1).
 * Plugin 0.4.0 adds the phrase (issue #757): [phraseMs] where a phrase starts near that end (an intro's first, an
 * outro's last) and [phraseBars] how many bars a phrase is (4 or 8), only when the phrases are clear.
 */
data class BeatEnd(
    val bpm: Double,
    val beatMs: Double,
    val barMs: Double?,
    val rhythm: Float,
    val steady: Float,
    val phraseMs: Double? = null,
    val phraseBars: Int? = null,
    /** The bars or phrases weren't measured but assumed from the song's grid (issue #820, [BeatMatch.assumedGrid]). */
    val assumed: Boolean = false,
    /**
     * Taken as a track made on a grid ([BeatMatch.gridded]): its tempo, read within a little of a whole number, is
     * that number, and its beat counts as steady though the plugin's reading of it wandered a little.
     */
    val grid: Boolean = false,
    /**
     * Siansa Beats (Siansa Dev): where the beat locks onto the song's grid, the first and last 4 bars it all sits
     * on it. An intro's is where its first locked bar starts, an outro's where its last locked bar starts (the lock
     * ends a bar later). A track cut from a mixed CD carries the DJ's own transitions outside it, so a blend stays
     * inside. Null from the Siansa plugin, which doesn't measure it.
     */
    val lockMs: Double? = null,
    /** Siansa Beats: how many bars from the lock the bass stays out (an intro of drums alone) or is already gone. */
    val bassBars: Int? = null,
    /** Siansa Beats: how loud this end is next to the song's loud part, in dB (0 as loud, −6 quieter). */
    val energyDb: Double? = null,
) {
    val beatLengthMs: Double get() = 60_000.0 / bpm

    /** Where the locked stretch ends, at an outro: a bar after its last locked bar starts. */
    val lockEndMs: Double? get() = lockMs?.let { it + BeatMatch.BEATS_PER_BAR * beatLengthMs }

    /**
     * How beat-driven an end has to be to blend beat on beat: with Siansa Beats' lock ([lockMs]) the rhythm is
     * measured inside it, and a stricter bar holds (a mix-CD track at 56 % trainwrecked).
     */
    val minRhythm: Float get() = if (lockMs != null) BeatMatch.MIN_LOCKED_RHYTHM else BeatMatch.MIN_RHYTHM

    /** A phrase's length in ms, when the phrases are clear. */
    val phraseLengthMs: Double? get() = phraseBars?.let { it * BeatMatch.BEATS_PER_BAR * beatLengthMs }

    /** A beat-driven, steady end: one a blend can be laid on, beat for beat. */
    val matchable: Boolean get() = bpm > 0 && rhythm >= minRhythm &&
        (if (lockMs != null) steady >= BeatMatch.MIN_LOCKED_STEADY else steady >= BeatMatch.MIN_STEADY || grid)

    /**
     * As the start of the next song (issue #759): a quiet build-up that keeps a steady beat with clear bars can be
     * laid on the old song's beats too, so when its drums come in they're in step; it needn't be beat-driven yet.
     */
    val matchableAsIntro: Boolean get() = matchable || (lockMs == null && bpm > 0 && (steady >= BeatMatch.MIN_STEADY || grid) && barMs != null)

    /**
     * The same grid counted the way a DJ counts (issue #807): a tempo the plugin read at half time (drum and bass at
     * 87, house at 63) is doubled, as often as it takes to reach [BeatMatch.DJ_RANGE_LOW]. The beat and bar marks
     * stay (every beat is on the doubled grid, and the bar is the start of one of its bars); a phrase has twice the
     * bars. Without this, "16 bars" of a track read at 87 BPM was a 44 s blend.
     */
    fun inDjRange(): BeatEnd {
        var end = this
        while (end.bpm > 0 && end.bpm < BeatMatch.DJ_RANGE_LOW && end.bpm * 2 <= BeatMatch.DJ_RANGE_HIGH) {
            end = end.copy(bpm = end.bpm * 2, phraseBars = end.phraseBars?.let { it * 2 })
        }
        return end
    }

    /** For the log (issue #744): "128.0 BPM, beat 0.82, steady 0.91, bars found". */
    fun describe(): String = "%.1f BPM%s, beat %.2f, steady %.2f, %s%s".format(
        java.util.Locale.ROOT, bpm, if (grid) " (taken as a grid's)" else "", rhythm, steady,
        lockMs?.let { "locked from %.1f s, ".format(java.util.Locale.ROOT, it / 1000.0) }.orEmpty(),
        when {
            assumed && phraseBars != null -> "bars and $phraseBars-bar phrases assumed from the first beat"
            assumed -> "bars assumed from the first beat"
            phraseBars != null -> "$phraseBars-bar phrases found"
            barMs != null -> "bars found, no phrases"
            else -> "no bars found"
        },
    )
}

/**
 * A song's measured loudness and how it starts and ends (the MixRamp idea, from the MPD player):
 * - [refLufs]: overall loudness in LUFS, measured from the audio, so it works without ReplayGain tags;
 * - [startRamp]: for each level (dB relative to [refLufs], −90 up to +6), how long after the start the song
 *   first reaches it. A hard hit reaches loud levels at once; a slow intro takes seconds;
 * - [endRamp]: for each level, how long before the end the song is last at it. A long fade-out is quiet for
 *   seconds before the end.
 */
data class TrackProfile(
    val trackId: String,
    val refLufs: Double?,
    val startRamp: List<RampPoint>,
    val endRamp: List<RampPoint>,
    val durationMs: Long = 0,
    /** The beat grid at the start, once the plugin has measured it (issue #646); null without a beat. */
    val intro: BeatEnd? = null,
    /** The beat grid at the end. */
    val outro: BeatEnd? = null,
    /**
     * Where the beat stops, well before the end (ms from the start: the last beat), when the song ends in a beatless
     * outro (plugin 0.5.0); null when it beats to the end, has no beat, or wasn't measured for it.
     */
    val beatsUntilMs: Long? = null,
    /** Siansa Beats: a track cut from a mixed CD (full volume at both ends: the DJ's transitions are in it). */
    val mixTrack: Boolean = false,
    /** Siansa Beats: where the bass comes back after being out (ms from the start), and where it drops out. */
    val dropsMs: List<Long> = emptyList(),
    val breakdownsMs: List<Long> = emptyList(),
    /** AudioMuse-AI's key and scale (Siansa Beats (dev) plugin 0.3.0), for blends in key. */
    val key: String? = null,
    val scale: String? = null,
    /**
     * Siansa Beats: the key and scale of the song's first and last 30 seconds, where it blends; null when not
     * measured or not clear. A song that changes key near its end blends by these, not by [key].
     */
    val introKey: String? = null,
    val introScale: String? = null,
    val outroKey: String? = null,
    val outroScale: String? = null,
    /**
     * Siansa Beats: how each end sounds, its spectral shape (levels of a few bands about their mean); null when not
     * measured. The end of one song and the start of another sound alike where the two point the same way.
     */
    val introSound: List<Double>? = null,
    val outroSound: List<Double>? = null,
    /** Siansa Beats 0.60: where the vocals are at the ends (separated), or that it has none; null while not known. */
    val vocals: SongVocals? = null,
) {
    /** Siansa Beats has its grid for this song (a lock at either end), not only the plugin's own reading. */
    val fromBeats: Boolean get() = intro?.lockMs != null || outro?.lockMs != null

    /** How long after the start the song first gets up to [db] (relative), or null if it never does. */
    fun reachesAfterMs(db: Int): Long? = startRamp.firstOrNull { it.db >= db }?.ms

    /** How long before the end the song is last at [db] (relative) or louder, or null if it never is. */
    fun quietForLastMs(db: Int): Long? = endRamp.firstOrNull { it.db >= db }?.ms

    /**
     * How long before the end the song is last at exactly the measured level [db], or null when the ramp doesn't
     * have that level: unlike [quietForLastMs], never a louder level standing in, which would make a quiet tail look
     * like silence (issue #628).
     */
    fun lastAtExactlyMs(db: Int): Long? = endRamp.firstOrNull { it.db == db }?.ms
}

/** The Siansa plugin's ramp blobs: up to 15 entries of (int8 dB, little-endian uint16 index of 100 ms chunks). */
object RampCodec {
    const val CHUNK_MS = 100L

    fun decode(base64: String?): List<RampPoint> {
        if (base64.isNullOrBlank()) return emptyList()
        val bytes = runCatching { Base64.getDecoder().decode(base64.trim()) }.getOrNull() ?: return emptyList()
        if (bytes.size % 3 != 0) return emptyList()
        return (bytes.indices step 3).map { i ->
            val db = bytes[i].toInt() // signed int8
            val chunk = (bytes[i + 1].toInt() and 0xFF) or ((bytes[i + 2].toInt() and 0xFF) shl 8)
            RampPoint(db, chunk * CHUNK_MS)
        }.sortedBy { it.db }
    }
}

/** Reading the Siansa plugin's `GET /plugins/siansa_analysis/api/profiles?ids=…` answers. */
object PluginProfiles {
    // Siansa Dev's experiment (experiment/siansa-beats): Siansa Beats (dev), the plugin that hands on the Siansa
    // plugin's loudness and fades with Siansa Beats' beat grids. The Siansa app asks the Siansa plugin itself.
    const val PATH = "/plugins/siansa_beats/api/profiles"

    /** The AudioMuse host rejects request lines over ~4 KB, and the plugin reads at most 500 ids. */
    const val URL_BUDGET_BYTES = 3_500
    const val MAX_IDS = 500

    /** Splits [ids] into batches whose query (after [base]) stays within the byte budget and id limit. */
    fun batches(ids: List<String>, base: String, budget: Int = URL_BUDGET_BYTES, maxIds: Int = MAX_IDS): List<List<String>> {
        val out = ArrayList<List<String>>()
        var current = ArrayList<String>()
        val start = base.length + "?ids=".length
        var length = start
        for (id in ids.distinct()) {
            val encoded = URLEncoder.encode(id, "UTF-8").length
            var add = encoded + if (current.isEmpty()) 0 else 1 // the comma between ids
            if (current.isNotEmpty() && (length + add > budget || current.size >= maxIds)) {
                out += current
                current = ArrayList()
                length = start
                add = encoded
            }
            current += id
            length += add
        }
        if (current.isNotEmpty()) out += current
        return out
    }

    /** The query for one batch. */
    fun query(ids: List<String>): String = "?ids=" + ids.joinToString(",") { URLEncoder.encode(it, "UTF-8") }

    /** The answer's layout this reads; a newer one is skipped (falling back to tags) rather than misread. */
    const val SCHEMA_VERSION = 1

    /** The profiles in one answer; songs still being analysed or that failed are left out. */
    fun parse(body: JsonObject): List<TrackProfile> {
        val schema = body.int("schema_version")
        if (schema != null && schema != SCHEMA_VERSION) return emptyList()
        return body.arr("profiles").mapNotNull { p -> profile(p) }
    }

    /** Each song of an answer as it was answered, by its id: how a downloaded song's is kept. */
    fun byId(body: JsonObject): Map<String, JsonObject> = body.arr("profiles").mapNotNull { p -> p.str("track_id")?.let { it to p } }.toMap()

    /** One song's profile, from the answer about it. */
    fun profile(p: JsonObject): TrackProfile? {
        val id = p.str("track_id") ?: return null
        return TrackProfile(
            trackId = id,
            refLufs = p.dbl("ref_lufs")?.takeIf { it.isFinite() },
            startRamp = RampCodec.decode(p.str("start_ramp")),
            endRamp = RampCodec.decode(p.str("end_ramp")),
            durationMs = p.int("duration_ms")?.toLong() ?: 0,
            intro = beatEnd(p, "intro"),
            outro = beatEnd(p, "outro"),
            beatsUntilMs = p.dbl("beats_until_ms")?.takeIf { it.isFinite() && it > 0 }?.toLong(),
            mixTrack = (p["mix_track"] as? kotlinx.serialization.json.JsonPrimitive)?.content == "true",
            dropsMs = times(p, "drops_ms"),
            breakdownsMs = times(p, "breakdowns_ms"),
            key = p.str("key")?.takeIf { it.isNotBlank() },
            scale = p.str("scale")?.takeIf { it.isNotBlank() },
            vocals = vocals(p),
            introKey = p.str("intro_key")?.takeIf { it.isNotBlank() },
            introScale = p.str("intro_scale")?.takeIf { it.isNotBlank() },
            outroKey = p.str("outro_key")?.takeIf { it.isNotBlank() },
            outroScale = p.str("outro_scale")?.takeIf { it.isNotBlank() },
            introSound = numbers(p, "intro_sound"),
            outroSound = numbers(p, "outro_sound"),
        )
    }

    /** Siansa Beats' vocals (0.60): `vocals` "none", or "separated" with its sections and what was heard. */
    private fun vocals(p: JsonObject): SongVocals? = when (p.str("vocals")) {
        "none" -> SongVocals(none = true)
        "separated" -> SongVocals(
            none = false,
            sections = spans(p, "vocal_sections_ms"),
            heard = spans(p, "vocal_heard_ms"),
            introFreeBars = p.dbl("intro_vocal_free_bars")?.takeIf { it.isFinite() && it >= 0 }?.toInt(),
            outroFreeBars = p.dbl("outro_vocal_free_bars")?.takeIf { it.isFinite() && it >= 0 }?.toInt(),
        )
        else -> null
    }

    /** `[[from, to], …]` in ms as ranges; pairs that aren't two numbers, or run backwards, are left out. */
    private fun spans(p: JsonObject, key: String): List<LongRange> =
        ((p[key] as? kotlinx.serialization.json.JsonArray) ?: return emptyList()).mapNotNull { pair ->
            val two = (pair as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull() }
            if (two == null || two.size != 2 || !two[0].isFinite() || !two[1].isFinite() || two[1] < two[0]) null else two[0].toLong()..two[1].toLong()
        }

    /** The `<prefix>_bpm`, `_beat_ms`, `_bar_ms`, `_rhythm` and `_steady` fields of one end, or null without them. */
    private fun beatEnd(p: JsonObject, prefix: String): BeatEnd? {
        val bpm = p.dbl("${prefix}_bpm")?.takeIf { it.isFinite() && it > 0 } ?: return null
        val beat = p.dbl("${prefix}_beat_ms")?.takeIf { it.isFinite() } ?: return null
        return BeatEnd(
            bpm = bpm,
            beatMs = beat,
            barMs = p.dbl("${prefix}_bar_ms")?.takeIf { it.isFinite() },
            rhythm = (p.dbl("${prefix}_rhythm") ?: 0.0).toFloat().coerceIn(0f, 1f),
            steady = (p.dbl("${prefix}_steady") ?: 0.0).toFloat().coerceIn(0f, 1f),
            phraseMs = p.dbl("${prefix}_phrase_ms")?.takeIf { it.isFinite() },
            phraseBars = p.dbl("${prefix}_phrase_bars")?.takeIf { it.isFinite() && it >= 1 }?.toInt(),
            lockMs = p.dbl("${prefix}_lock_ms")?.takeIf { it.isFinite() && it >= 0 },
            bassBars = p.dbl("${prefix}_bass_bars")?.takeIf { it.isFinite() && it >= 0 }?.toInt(),
            energyDb = p.dbl("${prefix}_energy")?.takeIf { it.isFinite() },
        ).inDjRange()
    }

    /** A list of numbers, or null when it isn't one or any of it isn't a number. */
    private fun numbers(p: JsonObject, key: String): List<Double>? {
        val list = (p[key] as? kotlinx.serialization.json.JsonArray)?.takeIf { it.isNotEmpty() } ?: return null
        return list.map { (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.takeIf(Double::isFinite) ?: return null }
    }

    /** A list of ms (Siansa Beats' drops and breakdowns), empty when it isn't one. */
    private fun times(p: JsonObject, key: String): List<Long> =
        ((p[key] as? kotlinx.serialization.json.JsonArray) ?: return emptyList())
            .mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.takeIf(Double::isFinite)?.toLong() }

    fun parse(text: String): List<TrackProfile> =
        (runCatching { AppJson.parseToJsonElement(text) }.getOrNull() as? JsonObject)?.let(::parse) ?: emptyList()
}
