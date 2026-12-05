package app.siansa.mix

import app.siansa.playback.TrackProfile
import kotlin.math.abs

/**
 * How a song starts and ends, where a DJ mix blends it (issue #1520): a song's intro and outro can differ from its
 * middle (a slow intro, a calm outro, a key change near the end), so a mix matches the end of one song with the start
 * of the next rather than the two whole songs. All from Siansa Beats' measures of each end (its first and last
 * 30 seconds); a value it hasn't measured stays null and the whole song's stands in for it.
 *
 * [introTempo] and [outroTempo] are counted in the same octave as the song's own tempo ([of]), so half and double
 * time read differently at an end and in the middle don't look like a jump.
 */
data class DjEnds(
    val introTempo: Double? = null,
    val outroTempo: Double? = null,
    /** How loud each end is next to the song's loud part, in dB (0 as loud, −6 quieter). */
    val introEnergyDb: Double? = null,
    val outroEnergyDb: Double? = null,
    val introKey: Camelot? = null,
    val outroKey: Camelot? = null,
    /** How each end sounds: its spectral shape ([TrackProfile.introSound]); null when not measured. */
    val introSound: List<Double>? = null,
    val outroSound: List<Double>? = null,
    /**
     * How this song's end meets each other song's start by their neural fingerprints (issue #1527): by song id, 0..1
     * against the others it was asked with ([meets]); null when not asked or Siansa Beats has none.
     */
    val meets: Map<String, Double>? = null,
) {
    companion object {
        /** [ends] with [meets] (issue #1527); a song without measured ends gets ends of just that. */
        fun joined(ends: DjEnds?, meets: Map<String, Double>?): DjEnds? =
            if (meets.isNullOrEmpty()) ends else (ends ?: DjEnds()).copy(meets = meets)

        /**
         * What the sound of where [from] meets [to] adds to a join: by the fingerprints ([MEET_WEIGHT]) when Siansa
         * Beats has them for the pair, else by the ends' spectral shapes ([SOUND_WEIGHT]); 0 when neither is known.
         */
        fun sound(from: DjTrack, to: DjTrack): Double =
            (if (from.ends?.meets?.containsKey(to.id) == true) MEET_WEIGHT else SOUND_WEIGHT) * (flow(from, to) - 0.5)

        /** How much the fingerprints of where the songs meet count, next to likeness (0.45), tempo (0.35), key (0.2). */
        const val MEET_WEIGHT = 0.35

        /**
         * Siansa Beats' [app.siansa.net.BeatsApi.Meet]s as each song's end against the others' starts, each spread
         * over 0..1 among the starts it was asked with: the fingerprints of two different songs are never alike in
         * themselves, so what counts is which start this end meets best. A song with one start asked gets 0.5.
         */
        fun meets(found: List<app.siansa.net.BeatsApi.Meet>): Map<String, Map<String, Double>> =
            found.groupBy { it.from }.mapValues { (_, list) ->
                val low = list.minOf { it.score }
                val high = list.maxOf { it.score }
                list.associate { it.to to if (high - low < 1e-9) 0.5 else (it.score - low) / (high - low) }
            }

        /** How much the sound of the two ends counts in a join, next to likeness (0.45), tempo (0.35) and key (0.2). */
        const val SOUND_WEIGHT = 0.25

        /**
         * How alike the end of [from] and the start of [to] sound, 0..1 (the cosine of their shapes, below 0 as 0);
         * 0.5 when either isn't measured, so a song without it is neither favoured nor held back.
         */
        fun flow(from: DjTrack, to: DjTrack): Double {
            from.ends?.meets?.get(to.id)?.let { return it } // the fingerprints, when Siansa Beats has them (issue #1527)
            val a = from.ends?.outroSound ?: return 0.5
            val b = to.ends?.introSound ?: return 0.5
            if (a.size != b.size) return 0.5
            var dot = 0.0; var na = 0.0; var nb = 0.0
            for (i in a.indices) { dot += a[i] * b[i]; na += a[i] * a[i]; nb += b[i] * b[i] }
            if (na <= 0 || nb <= 0) return 0.5
            return (dot / kotlin.math.sqrt(na * nb)).coerceIn(0.0, 1.0)
        }

        /** An ending this close to its song's loud part (dB) is still going at full level. */
        const val FULL_DB = -1.5
        /** A start this far under its own song's loud part (dB) or more comes in low. */
        const val LOW_DB = -2.0
        /** How much a fall from a full ending into a low start costs at most, against a whole join's score (~1). */
        const val DROP_WEIGHT = 0.12
        /** The fall (dB past [LOW_DB]) at which it costs all of [DROP_WEIGHT]. */
        const val DROP_SPAN_DB = 6.0

        /**
         * What the join from [from] into [to] loses for the music falling away: an ending still at full level into a
         * start well under its own song's level is heard as the mix dropping, the change listeners rate worst. A
         * fading ending, or a start at full level, costs nothing; 0 when either isn't measured.
         */
        fun drop(from: DjTrack, to: DjTrack): Double {
            val out = from.ends?.outroEnergyDb ?: return 0.0
            val into = to.ends?.introEnergyDb ?: return 0.0
            if (out < FULL_DB || into > LOW_DB) return 0.0
            return DROP_WEIGHT * ((LOW_DB - into) / DROP_SPAN_DB).coerceIn(0.0, 1.0)
        }

        /**
         * A song's ends from its [profile]; null without one. [songTempo] is the tempo the song counts as in a mix
         * ([mixTempo]): each end's tempo is put in its octave.
         */
        fun of(profile: TrackProfile?, songTempo: Double?): DjEnds? {
            if (profile == null) return null
            val ends = DjEnds(
                introTempo = sameOctave(profile.intro?.bpm, songTempo),
                outroTempo = sameOctave(profile.outro?.bpm, songTempo),
                introEnergyDb = profile.intro?.energyDb,
                outroEnergyDb = profile.outro?.energyDb,
                introKey = camelot(profile.introKey, profile.introScale),
                outroKey = camelot(profile.outroKey, profile.outroScale),
                introSound = profile.introSound,
                outroSound = profile.outroSound,
            )
            return ends.takeIf { it != DjEnds() }
        }

        /** [tempo] halved or doubled to lie nearest [like]; as it is when either isn't known. */
        fun sameOctave(tempo: Double?, like: Double?): Double? {
            if (tempo == null || tempo <= 0) return null
            if (like == null || like <= 0) return tempo
            return listOf(tempo / 2, tempo, tempo * 2).minBy { abs(it / like - 1) }
        }
    }
}

/** The tempo at the end of the song, where it blends into the next; the whole song's when not measured. */
val DjTrack.outTempo: Double? get() = ends?.outroTempo ?: tempo
/** The tempo at the start of the song, where it blends in. */
val DjTrack.inTempo: Double? get() = ends?.introTempo ?: tempo
/** The key at the end of the song; the whole song's when not measured. */
val DjTrack.outKey: Camelot? get() = ends?.outroKey ?: camelot(key, scale)
/** The key at the start of the song. */
val DjTrack.inKey: Camelot? get() = ends?.introKey ?: camelot(key, scale)

/**
 * A DJ order made better where it is weakest (issue #1520). Picking each next song as the best change from the one
 * before leaves the poorest changes for the end, when few songs are left to choose from. So runs of 1 to [MOST_MOVED]
 * songs are moved to another place in the order while a move makes the whole better. [first] stays first and the song
 * after it stays next: it was picked as the best change from [first], and it's the change heard soonest.
 *
 * The whole is the sum of [join] over the changes, a change weaker than the order's middle one counting twice for the
 * part it falls short: a mix is remembered by its worst changes. [join] must not depend on where in the order a
 * change is. At most [MAX_PASSES] passes over the order, so a long one stays quick on a phone.
 */
fun <T> polishOrder(first: T, rest: List<T>, join: (T, T) -> Double): List<T> {
    if (rest.size < 4) return rest
    val path = ArrayList<T>(rest.size + 1).apply { add(first); addAll(rest) }
    val memo = HashMap<Pair<T, T>, Double>()
    fun score(a: T, b: T) = memo.getOrPut(a to b) { join(a, b) }
    val middle = path.zipWithNext { a, b -> score(a, b) }.sorted().let { it[it.size / 2] }
    // Falling short of the middle counts twice.
    fun weighed(a: T, b: T): Double = score(a, b).let { if (it < middle) 2 * it - middle else it }
    fun at(i: Int, j: Int) = weighed(path[i], path[j])
    var budget = path.size * MAX_PASSES
    repeat(MAX_PASSES) {
        var moved = false
        for (length in 1..MOST_MOVED) {
            var i = 2 // path[0] and path[1] stay
            while (i + length - 1 < path.size) {
                val j = i + length - 1 // the run is path[i..j]
                val next = j + 1
                val before = at(i - 1, i) + (if (next < path.size) at(j, next) else 0.0)
                val closed = if (next < path.size) at(i - 1, next) else 0.0
                var bestGain = 1e-9
                var bestK = -1
                // Put the run after path[k], k outside it and not where it already is.
                for (k in 1 until path.size) {
                    if (k in (i - 1)..j) continue
                    val after = if (k + 1 < path.size) k + 1 else -1
                    val opened = if (after >= 0) at(k, after) else 0.0
                    val joined = weighed(path[k], path[i]) + (if (after >= 0) weighed(path[j], path[after]) else 0.0)
                    val gain = (closed + joined) - (before + opened)
                    if (gain > bestGain) { bestGain = gain; bestK = k }
                }
                if (bestK >= 0 && budget-- > 0) {
                    val run = ArrayList(path.subList(i, j + 1))
                    path.subList(i, j + 1).clear()
                    val k = if (bestK > j) bestK - length else bestK
                    path.addAll(k + 1, run)
                    moved = true
                } else {
                    i++
                }
            }
        }
        if (!moved) return path.drop(1)
    }
    return path.drop(1)
}

/** The longest run of songs [polishOrder] moves at once. */
const val MOST_MOVED = 3
/** The most passes [polishOrder] makes over an order. */
const val MAX_PASSES = 4
