package app.siansa.playback

import androidx.media3.common.PlaybackParameters
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToLong

/**
 * Beat-matched blends (issue #646), the way a DJ mixes: the blend starts on a bar of the song going out, the
 * next song starts on its first downbeat, and it plays a little faster or slower so its beats keep time with
 * the old song's through the blend. Afterwards it eases back to its own speed, too slowly to hear. The grids
 * come from the Siansa plugin ([BeatEnd]). Two songs that can't be matched but both end and start on a beat
 * get a short blend instead of a long clashing one ([CLASH_MS]). Pure maths; [Crossfader] drives the players.
 */
object BeatMatch {
    /** An end is beat-driven enough to match to at this [BeatEnd.rhythm]… */
    const val MIN_RHYTHM = 0.5f
    /** With Siansa Beats' lock, the rhythm is measured inside it and has to reach this (the owner, 9 Nov). */
    const val MIN_LOCKED_RHYTHM = 0.8f
    /**
     * With Siansa Beats' lock, the share of the end's beats on its grid has to reach this too (the owner's bad blends,
     * 9 Nov: Nomansland's outro, 74 % on its grid, flammed in a 4-bar swap).
     */
    const val MIN_LOCKED_STEADY = 0.8f
    /**
     * A next song whose beat locks in further than this into it starts without its beat (an ambient intro): nothing
     * to drop in on, nothing to clash with until then (the owner's bad blends: an echo out "dropped" Snowflake, whose
     * beat comes in at 1:37).
     */
    const val LATE_LOCK_MS = 8_000.0
    /** …and steady enough at this [BeatEnd.steady]. */
    const val MIN_STEADY = 0.5f
    /** A song is played at most this much faster or slower to match (DJ decks go to ±8 %). */
    const val MAX_SHIFT = 0.08
    /** A shift past this is heard as a change of tone over a long blend (issue #807): the blend is kept to
     *  [BIG_SHIFT_BARS] bars, so the song is back at its own speed sooner. */
    const val BIG_SHIFT = 0.04
    const val BIG_SHIFT_BARS = 8
    /** The tempos a DJ counts in (issue #807): a grid read at half time is doubled into this range ([BeatEnd.inDjRange]). */
    const val DJ_RANGE_LOW = 100.0
    const val DJ_RANGE_HIGH = 200.0
    /** Two rhythmic ends that can't be matched blend over this, so their beats clash only for a moment. */
    const val CLASH_MS = 1_500L
    const val BEATS_PER_BAR = 4
    /** A blend is this many bars, the longest that fits the blend length setting (and the song). */
    val BAR_CHOICES = listOf(32, 16, 8, 4, 2, 1)
    /** The most whole phrases a blend lasts (two 8-bar phrases is the 16-bar blend length, four Smart's long blend). */
    const val MAX_PHRASES = 4

    /**
     * The longest blend of [bars] whole bars at [outgoing]'s tempo: those bars plus the part-bar a song's end
     * rarely falls exactly on (all but half a beat of one more bar).
     */
    fun maxMsFor(outgoing: BeatEnd, bars: Int): Long =
        (outgoing.beatLengthMs * ((bars + 1) * BEATS_PER_BAR - 0.5)).toLong()

    /** The bars a blend from [outgoing] into [incoming] may have within [blendBars]: fewer for a big shift of tempo. */
    fun barsFor(outgoing: BeatEnd, incoming: BeatEnd, blendBars: Int): Int {
        val shift = speed(outgoing, incoming)?.let { abs(it - 1.0) } ?: return blendBars
        return if (shift > BIG_SHIFT) minOf(blendBars, BIG_SHIFT_BARS) else blendBars
    }
    /** Closer than this, the two songs count as in step. */
    const val IN_STEP_MS = 12L
    /** Further apart than this, the next song jumps into step rather than catching up by speed. */
    const val JUMP_MS = 150L
    /** This far behind, the next song stalled loading (issue #807): worth a jump even after the one allowed. */
    const val STALL_MS = 400L
    /** How many step readings go into the smoothed error (at 20 ms ticks, a tenth of a second). */
    const val STEP_READINGS = 5
    /** After the blend, the next song eases to the speed it's held at over this long. */
    const val EASE_MS = 25_000L
    /**
     * After a blend the next song keeps the speed it was matched at (the owner, 25 Nov: the glide back to its own speed
     * was heard as the pitch moving), within this of its own speed: a bigger match eases only that far back, so the next
     * blend never needs more than [MAX_SHIFT] and this together, and a long mix doesn't wander off.
     */
    const val HOLD_MAX = 0.02f

    /** The speed a song is held at after a blend matched it at [matched] (both against its own speed, 1). */
    fun held(matched: Float): Float = matched.coerceIn(1f - HOLD_MAX, 1f + HOLD_MAX)

    /**
     * A speed against a song's own as the log says it, "+1.6 %". Its own format, never a template's: a template with
     * " %," in it crashed Siansa Dev ("Flags = ' ,'", the owner's log, 25 Nov).
     */
    fun percentOff(speed: Float): String = String.format(java.util.Locale.ROOT, "%+.1f", (speed - 1) * 100) + " %"

    /**
     * The speed the next song plays at so its beats keep time with [outgoing]'s (1 = as it is), counting double
     * and half time as the same tempo; null when that would be more than [MAX_SHIFT] off.
     */
    fun speed(outgoing: BeatEnd, incoming: BeatEnd): Float? {
        if (outgoing.bpm <= 0 || incoming.bpm <= 0) return null
        val ratio = listOf(1.0, 2.0, 0.5).map { outgoing.bpm / (incoming.bpm * it) }.minByOrNull { abs(ln(it)) }!!
        return if (abs(ratio - 1) <= MAX_SHIFT) ratio.toFloat() else null
    }

    /**
     * A track made on a grid (issue #820): its tempo is a whole number of BPM (a DAW's), to [GRID_BPM_TOLERANCE],
     * and its beat is steady. Such a track's downbeats and phrases are counted from its first beat, as DJ software
     * assumes, so they're known even where the plugin couldn't hear them.
     */
    fun onAGrid(end: BeatEnd): Boolean =
        end.bpm > 0 && abs(end.bpm - end.bpm.roundToLong()) <= GRID_BPM_TOLERANCE && (end.steady >= MIN_STEADY || end.grid)

    /**
     * [end] taken as a track made on a grid (0.52.0-dev): a tempo read within [GRID_SNAP_BPM] of a whole number, with
     * a beat that keeps to it within about 14 ms ([GRID_MIN_STEADY]), is that whole number, and its beat counts as
     * steady. House and drum and bass read 0.34 to 0.38 steady (beats 12 ms off a straight line, the plugin's reading
     * of busy drums, not a wandering tempo) and 121.9 or 124.1 BPM, so they were never beat-matched and got a join of
     * a few seconds. The new audio engine keeps both songs on one clock and checks the beats through the blend, so
     * the old, stricter bar (two players drifting apart) isn't needed for them. Unchanged otherwise.
     */
    fun gridded(end: BeatEnd): BeatEnd {
        if (end.grid || end.bpm <= 0 || end.steady >= MIN_STEADY || end.steady < GRID_MIN_STEADY) return end
        val whole = end.bpm.roundToLong()
        if (abs(end.bpm - whole) > GRID_SNAP_BPM) return end
        return end.copy(bpm = whole.toDouble(), grid = true)
    }

    /**
     * The end of a song going out with its bars and 8-bar phrases assumed from the song's grid (issue #820), when
     * the plugin found none and the song is [onAGrid] at both ends at one tempo: the first beat (or the first
     * downbeat, when found) is a downbeat and a phrase start, and the beat at the end is a whole number of beats
     * after it, else nothing is assumed. A downbeat the plugin found at the end is kept, and must sit on the
     * counted bars for the phrases to be assumed. Unchanged when nothing is missing or the song isn't on a grid.
     */
    fun assumedGrid(start: BeatEnd?, end: BeatEnd): BeatEnd {
        if (end.barMs != null && end.phraseMs != null) return end
        if (start == null || !onAGrid(end) || !onAGrid(start) || start.bpm.roundToLong() != end.bpm.roundToLong()) return end
        val beat = 60_000.0 / end.bpm.roundToLong()
        val first = start.barMs ?: start.beatMs
        val counted = (end.beatMs - first) / beat
        val beats = counted.roundToLong()
        if (beats < BEATS_PER_BAR || abs(counted - beats) > GRID_BEAT_TOLERANCE) return end
        val phraseBeats = ASSUMED_PHRASE_BARS * BEATS_PER_BAR
        // The last downbeat and phrase start at or before the end's beat, counted from the first.
        val bar = end.barMs ?: (end.beatMs - (beats % BEATS_PER_BAR) * beat)
        val barBeats = ((bar - first) / beat).roundToLong()
        if (barBeats % BEATS_PER_BAR != 0L) return end  // the plugin's downbeat isn't on the counted bars: the first beat wasn't one
        val phrase = end.phraseMs ?: (bar - (barBeats % phraseBeats) * beat)
        return end.copy(barMs = bar, phraseMs = phrase, phraseBars = end.phraseBars ?: ASSUMED_PHRASE_BARS, assumed = true)
    }

    /**
     * The start of the next song with its first downbeat and phrase assumed to be its first beat (issue #820),
     * when the plugin found none and the song is [onAGrid]: as DJ software assumes of a track made on a grid.
     */
    fun assumedIntro(intro: BeatEnd): BeatEnd {
        if (intro.barMs != null && intro.phraseMs != null) return intro
        if (!onAGrid(intro) || intro.beatMs < 0) return intro
        val bar = intro.barMs ?: intro.beatMs
        return intro.copy(barMs = bar, phraseMs = intro.phraseMs ?: bar, phraseBars = intro.phraseBars ?: ASSUMED_PHRASE_BARS, assumed = true)
    }

    /** A tempo this close to a whole number of BPM, steady, is a grid's (issue #820). */
    const val GRID_BPM_TOLERANCE = 0.05
    /** A tempo read this close to a whole number, its beat [GRID_MIN_STEADY] steady, is taken as a grid's ([gridded]). */
    const val GRID_SNAP_BPM = 0.15
    const val GRID_MIN_STEADY = 0.3f
    /** The end's beat must be this close to a whole number of beats from the first for the grid to be assumed. */
    const val GRID_BEAT_TOLERANCE = 0.3
    /** Phrases assumed of a track on a grid: 8 bars, the common unit of house and techno. */
    const val ASSUMED_PHRASE_BARS = 8

    /** Both ends are beat-driven and steady: a blend between them either keeps the beats in step or clashes. */
    /**
     * Siansa Beats has a grid for one song but not the other (the owner's bad blends, 9 Nov): the other's beat is the
     * plugin's own older reading, or a song Siansa Beats found isn't at one tempo, and laid against a Siansa Beats grid
     * it drifted (Palermo at 123 against 125 BPM, 32 s). Such a pair is never beat-matched.
     */
    fun halfKnown(outgoing: BeatEnd?, incoming: BeatEnd?): Boolean =
        (outgoing?.lockMs != null) != (incoming?.lockMs != null)

    /** The next song's beat locks in only after [LATE_LOCK_MS]: it starts without its beat ([LATE_LOCK_MS]). */
    fun startsLate(incoming: BeatEnd?): Boolean = (incoming?.lockMs ?: 0.0) > LATE_LOCK_MS

    fun bothRhythmic(outgoing: BeatEnd?, incoming: BeatEnd?): Boolean = outgoing?.matchable == true && incoming?.matchable == true

    /**
     * The end keeps a beat, steady or not (issue #796): drum and bass breaks often read as unsteady (or at the wrong
     * tempo), so they can't be matched, but two of them laid on each other out of step still clash.
     */
    fun beatDriven(end: BeatEnd?): Boolean = end != null && end.bpm > 0 && end.rhythm >= MIN_RHYTHM

    /** No beat at all at this end (the plugin found none, or barely one): a long blend over it can't clash. */
    fun beatless(end: BeatEnd?): Boolean = end == null || end.bpm <= 0 || end.rhythm < SOME_BEAT

    /** Some beat at this end, if not beat-driven: two of them laid on each other out of step still clash. */
    fun someBeat(end: BeatEnd?): Boolean = !beatless(end)

    /**
     * Below this [BeatEnd.rhythm] an end has no beat to speak of; from it to [MIN_RHYTHM] it has some (a house remix's
     * outro read 0.46: 0.52.0-dev).
     */
    const val SOME_BEAT = 0.25f

    /** Both ends keep a beat, steady or not: an unmatched blend between them clashes, so it's kept short. */
    fun wouldClash(outgoing: BeatEnd?, incoming: BeatEnd?): Boolean = beatDriven(outgoing) && beatDriven(incoming)

    /**
     * One beat-matched blend: it starts at [startMs] of the song going out and lasts [overlapMs] ([bars] whole
     * bars of it), to that song's end; the next song starts at [incomingStartMs] of its own time, at [speed];
     * [onBars] when downbeat meets downbeat, else beat meets beat.
     */
    data class Plan(
        val startMs: Long,
        val overlapMs: Long,
        val incomingStartMs: Long,
        val speed: Float,
        val bars: Int,
        val onBars: Boolean,
        val outgoing: BeatEnd,
        val incoming: BeatEnd,
        /** Phrase on phrase (issue #757): how many bars a phrase is; null when laid bar on bar or beat on beat. */
        val phraseBars: Int? = null,
        /** The end of the song going out that's left out, so it's let go at the end of a phrase (its last part-phrase). */
        val cutMs: Long = 0L,
        /** Why the two were lined up this way (how many phrases and why, or why not phrase on phrase), for [aligned]. */
        val chosen: String? = null,
        /** Laid where the two songs sound most alike, by Siansa Beats' fingerprints ([fingerprinted]). */
        val fingerprinted: Boolean = false,
    ) {
        /**
         * For the log (the plan after the 12 Nov sessions: "wrong phrase" must be seen in the log): which point of
         * the song going out meets which point of the next song, and why. "the old song's phrase at 4:45.0 meets the
         * new song's first phrase at 0:01.9 (2 of up to 4 8-bar phrases fit 32.0 s; its last 5.0 s, under half a
         * phrase, are left out)".
         */
        val aligned: String
            get() {
                val unit = when {
                    phraseBars != null -> "phrase"
                    onBars -> "bar"
                    else -> "beat"
                }
                return "the old song's $unit at ${clock(startMs)} meets the new song's first $unit at ${clock(incomingStartMs)}" +
                    (chosen?.let { " ($it)" } ?: "")
            }

        /** Where the next song should be (its own ms) when the song going out is at [outgoingMs]. */
        fun incomingAt(outgoingMs: Long): Long = incomingStartMs + ((outgoingMs - startMs) * speed.toDouble()).roundToLong()

        /** How far the next song is out of step: its position less where it should be (ms; ahead is positive). */
        fun error(outgoingMs: Long, incomingMs: Long): Long = incomingMs - incomingAt(outgoingMs)

        /** The change of tempo in percent, signed: "+1.3". */
        val shiftPercent: String get() = "%+.1f".format(java.util.Locale.ROOT, (speed - 1) * 100)

        /** For the log: "beat-matched 128.0 → 126.4 BPM (+1.3 %), 7 bars (13.8 s), bar on bar". */
        val why: String
            get() = "beat-matched %.1f → %.1f BPM (%s %%), %d bar%s (%.1f s), %s%s".format(
                java.util.Locale.ROOT, incoming.bpm, outgoing.bpm, shiftPercent, bars, if (bars == 1) "" else "s", overlapMs / 1000.0,
                when {
                    phraseBars != null -> "phrase on phrase ($phraseBars-bar phrases${if (outgoing.assumed || incoming.assumed) ", assumed" else ""})"
                    onBars -> "bar on bar${if (outgoing.assumed || incoming.assumed) " (assumed)" else ""}"
                    else -> "beat on beat"
                },
                if (cutMs > 0) ", let go at the end of its last phrase (%.1f s left out)".format(java.util.Locale.ROOT, cutMs / 1000.0) else "",
            )
    }

    /**
     * Plans the blend from [outgoing]'s end at [endMs] (its length, less any end left out) into [incoming], within
     * [maxMs] (from the blend length setting, [maxMsFor]). Null when the two can't be matched, or when not even one bar fits.
     * The blend aims at the most bars of [BAR_CHOICES] that fit, and starts on the first downbeat (or beat, when
     * the bars of either song aren't clear) of the old song at or after that point, so it stays within the
     * setting; the next song starts on its first downbeat (or beat).
     */
    /** Whole bars in [overlapMs], to within a tenth of a beat (7.68 s at 125 BPM is 4 bars, not 3.99). */
    fun wholeBars(overlapMs: Double, barMs: Double): Int = floor((overlapMs + barMs / BEATS_PER_BAR / 10) / barMs).toInt()

    fun plan(outgoing: BeatEnd, incoming: BeatEnd, endMs: Long, maxMs: Long, meet: MeetPoint? = null): Plan? {
        if (!outgoing.matchable || !incoming.matchableAsIntro || endMs <= 0) return null
        val speed = speed(outgoing, incoming) ?: return null
        val bar = outgoing.beatLengthMs * BEATS_PER_BAR
        meet?.let { fingerprinted(outgoing, incoming, endMs, maxMs, speed, bar, it) }?.let { return it }
        phrased(outgoing, incoming, endMs, maxMs, speed, bar)?.let { return it }
        val bars = BAR_CHOICES.firstOrNull { it * bar <= maxMs } ?: return null
        val onBars = outgoing.barMs != null && incoming.barMs != null
        val step = if (onBars) bar else outgoing.beatLengthMs
        val grid = if (onBars) outgoing.barMs!! else outgoing.beatMs
        val wanted = endMs - bars * bar
        // On the grid at or before [wanted], so the blend has its whole bars, when that still fits [maxMs]; else the
        // grid point after it. A blend that would then be shorter than a bar takes the point before when that
        // nearly fits. At least a beat.
        var start = grid + floor((wanted - grid) / step) * step
        if (endMs - start > maxMs) start += step
        if (endMs - start < bar && endMs - (start - step) <= maxMs + outgoing.beatLengthMs) start -= step
        if (start <= 0 || endMs - start < outgoing.beatLengthMs) return null
        val incomingStart = (if (onBars) incoming.barMs!! else incoming.beatMs).coerceAtLeast(0.0)
        val overlap = endMs - start
        val unphrased = when {
            outgoing.phraseMs == null && incoming.phraseMs == null -> "no phrases found in either song"
            outgoing.phraseMs == null || outgoing.phraseBars == null -> "no phrases found at the old song's end"
            incoming.phraseMs == null || incoming.phraseBars == null -> "no phrases found at the new song's start"
            else -> "not one whole phrase fits %.1f s".format(java.util.Locale.ROOT, maxMs / 1000.0)
        }
        val chosen = unphrased + if (onBars) "" else ": and no bars " + when {
            outgoing.barMs == null && incoming.barMs == null -> "in either"
            outgoing.barMs == null -> "at the old song's end"
            else -> "at the new song's start"
        }
        return Plan(start.roundToLong(), overlap.roundToLong(), incomingStart.roundToLong(), speed, wholeBars(overlap, bar), onBars, outgoing, incoming,
            chosen = chosen)
    }

    /**
     * A track cut from a mixed CD (the owner, 20 Nov: "Giro" into "System (Mixed)" was a mess): its end already holds
     * the CD's own blend into its next record, and its start the tail of the one before, so a 15-bar blend laid four
     * records on each other. Instead the swap is at the very end of the song going out, [MIX_SWAP_BARS] bars long, the
     * next song coming in on its first downbeat on a downbeat of the old one: beat 1 on beat 1, never beat 3.
     *
     * The downbeats are Siansa Beats' (its lock is a bar line of its grid: [BeatEnd.lockMs]) or ones it found
     * ([outBarFound], [inBarFound]); bars only assumed from a song's first beat aren't trusted (a CD's slice rarely starts
     * on bar 1). Without a downbeat at both ends it's a cut on the beat: the old song to its last beat, the next on its
     * first downbeat (or beat) on the very next beat, a beat apart, so there's no gap and no two bars laid on each other.
     * The next song, when it's a CD's slice too, starts at its lock, after the CD's last record. Null when the two can't
     * be matched or not even a beat fits.
     */
    fun mixSwap(outgoing: BeatEnd, incoming: BeatEnd, endMs: Long, outBarFound: Boolean, inBarFound: Boolean, incomingMix: Boolean): Plan? {
        if (!outgoing.matchable || !incoming.matchableAsIntro || endMs <= 0) return null
        val speed = speed(outgoing, incoming) ?: return null
        val beat = outgoing.beatLengthMs
        val bar = beat * BEATS_PER_BAR
        // A downbeat of each song that can be trusted.
        val outBar = (if (outBarFound) outgoing.barMs else null) ?: outgoing.lockMs
        val inBar = when {
            incomingMix && incoming.lockMs != null -> incoming.lockMs
            inBarFound && incoming.barMs != null -> incoming.barMs
            else -> incoming.lockMs
        }
        if (outBar != null && inBar != null) {
            // The last downbeat that leaves [MIX_SWAP_BARS] whole bars to the end (one when two don't fit).
            for (bars in MIX_SWAP_BARS downTo 1) {
                val start = outBar + floor((endMs - bars * bar - outBar) / bar) * bar
                if (start > 0 && endMs - start >= bars * bar - beat / 10) {
                    val overlap = endMs - start
                    return Plan(start.roundToLong(), overlap.roundToLong(), inBar.coerceAtLeast(0.0).roundToLong(), speed, wholeBars(overlap, bar),
                        onBars = true, outgoing, incoming,
                        chosen = "a mixed CD's track: swapped in its last ${if (bars == 1) "bar" else "$bars bars"}, downbeat on downbeat (the CD did the blending)")
                }
            }
            return null
        }
        // A cut on the beat: the old song's last beat, the next song a beat later.
        val start = outgoing.beatMs + floor((endMs - beat - outgoing.beatMs) / beat) * beat
        if (start <= 0 || endMs - start < beat - beat / 10) return null
        val into = (if (inBarFound) incoming.barMs else null) ?: incoming.beatMs
        val overlap = endMs - start
        return Plan(start.roundToLong(), overlap.roundToLong(), into.coerceAtLeast(0.0).roundToLong(), speed, 0, onBars = false, outgoing, incoming,
            chosen = "a mixed CD's track: cut on the beat at its end (no downbeat to trust at ${if (outBar == null) "the old song's end" else "the new song's start"})")
    }

    /**
     * A blend into a track cut from a mixed CD (the song going out a normal one) is kept to at most this many bars, from
     * the new song's lock: fewer when there isn't room. 8 until 16 Nov, when the owner chose to try 16.
     */
    const val MIX_TRACK_BARS = 16

    /** A mixed CD's track swaps in this many bars at its very end ([mixSwap]). */
    const val MIX_SWAP_BARS = 2

    /**
     * Where the end of one song and the start of the next sound most alike, by their neural fingerprints (Siansa Beats
     * 0.78, `POST /api/v1/meet`): the 4-second window of the old song's last half minute starting at [outMs], and the
     * new song's starting at [inMs], both in each song's own time; [score] is how alike (cosine).
     */
    data class MeetPoint(val outMs: Long, val inMs: Long, val score: Double)

    /**
     * Where the blend happens, by the fingerprints ([MeetPoint], the owner, 5 Dec: until now they only chose which song
     * comes next): the two places that sound most alike are laid on each other, each snapped to its song's nearest
     * phrase start (bar, when either has no phrases), so they play together. The blend then starts that many whole
     * phrases (bars) earlier, as many as fit [maxMs], and runs to the old song's end, let go at the end of a phrase as
     * [phrased] does. Where the new song's place is past its first phrase and not all of that fits, it comes in on a
     * later phrase start of its intro: the part before is left out.
     *
     * Null when there's no grid to snap to at both ends, or the old song's place is too far from its end for the blend
     * length: then the blend is planned as before.
     */
    internal fun fingerprinted(outgoing: BeatEnd, incoming: BeatEnd, endMs: Long, maxMs: Long, speed: Float, bar: Double, meet: MeetPoint): Plan? {
        val phrases = outgoing.phraseMs != null && incoming.phraseMs != null && outgoing.phraseBars != null && incoming.phraseBars != null
        val phraseBars = if (phrases) maxOf(outgoing.phraseBars!!, incoming.phraseBars!!) else null
        val gridOut = (if (phrases) outgoing.phraseMs else outgoing.barMs) ?: return null
        val gridIn = (if (phrases) incoming.phraseMs else incoming.barMs) ?: return null
        if (gridOut < 0 || gridIn < 0) return null
        val unit = (phraseBars ?: 1) * bar  // the old song's ms
        val unitIn = unit * speed  // the same stretch in the new song's own ms
        val slack = outgoing.beatLengthMs
        // The old song is let go at the end of a phrase, as [phrased] does (a last part-phrase under half one is left out).
        val last = gridOut + floor((endMs - gridOut) / unit) * unit
        val rest = endMs - last
        val cut = if (phrases && rest < unit / 2) rest else 0.0
        val blendEnd = endMs - cut
        // The two places, on their grids; the old song's inside the blend, the new song's at or after its first phrase.
        var at = gridOut + Math.round((meet.outMs - gridOut) / unit) * unit
        while (at >= blendEnd - bar / 2 && at - unit > 0) at -= unit
        val steps = Math.round((meet.inMs - gridIn) / unitIn).coerceAtLeast(0L)
        val into = gridIn + steps * unitIn
        if (at <= 0 || blendEnd - at > maxMs + slack) return null
        // The most whole units before the two places that fit: the new song from as early in its intro as there's room.
        val back = (steps downTo 0L).firstOrNull { k -> at - k * unit > 0 && blendEnd - (at - k * unit) <= maxMs + slack } ?: return null
        val start = at - back * unit
        val incomingStart = into - back * unitIn
        val overlap = blendEnd - start
        if (overlap < bar - slack) return null
        val unitName = if (phraseBars != null) "$phraseBars-bar phrase" else "bar"
        val skipped = steps - back
        val chosen = "fingerprints: the old song at ${clock(meet.outMs)} sounds most like the new one at ${clock(meet.inMs)} " +
            "(%.2f), laid on each other at ${clock(at.roundToLong())} and ${clock(into.roundToLong())}".format(java.util.Locale.ROOT, meet.score) +
            (if (skipped > 0) "; the new song comes in $skipped ${unitName}${if (skipped == 1L) "" else "s"} into its intro, as the whole of it doesn't fit" else "") +
            (if (cut > 0) "; its last %.1f s, under half a phrase, are left out".format(java.util.Locale.ROOT, cut / 1000.0) else "")
        return Plan(
            start.roundToLong(), overlap.roundToLong(), incomingStart.roundToLong(), speed, wholeBars(overlap, bar), onBars = true,
            outgoing, incoming, phraseBars = phraseBars, cutMs = cut.roundToLong(), chosen = chosen, fingerprinted = true,
        )
    }

    /** A place in a song for the log: "4:45.0". */
    internal fun clock(ms: Long): String = "%d:%04.1f".format(java.util.Locale.ROOT, ms / 60_000, (ms % 60_000) / 1000.0)

    /**
     * Phrase on phrase (issue #757), as a DJ mixes, when the plugin found the phrases at both ends: the next song's
     * first phrase starts on a phrase boundary of the song going out, the blend lasts whole phrases (up to
     * [MAX_PHRASES], as many as [maxMs] allows, or half a phrase of 8 bars when a whole one doesn't fit), and the
     * song going out is let go at the end of a phrase: a last part-phrase shorter than half a phrase is left out
     * ([Plan.cutMs]); a longer one plays to the song's end, still on the grid. Null when there are no phrases, or
     * nothing fits: then bar on bar.
     */
    internal fun phrased(outgoing: BeatEnd, incoming: BeatEnd, endMs: Long, maxMs: Long, speed: Float, bar: Double): Plan? {
        val outPhrase = outgoing.phraseMs ?: return null
        val inPhrase = incoming.phraseMs ?: return null
        val inBars = incoming.phraseBars ?: return null
        // The longer phrase of the two is the unit, so both songs' phrases end together (8-bar ones are two 4-bar).
        val phraseBars = maxOf(outgoing.phraseBars ?: return null, inBars)
        if (outPhrase < 0) return null
        val phrase = phraseBars * bar
        val slack = outgoing.beatLengthMs  // a blend may run a beat over the setting, as the bar plan does
        // The last phrase boundary of the song going out, and what's after it.
        val last = outPhrase + floor((endMs - outPhrase) / phrase) * phrase
        if (last <= 0) return null
        val rest = endMs - last
        val cut = if (rest < phrase / 2) rest else 0.0
        val blendEnd = endMs - cut
        // Whole phrases before [last], plus the rest when it's kept; the most that fit.
        val lengths = ArrayList<Pair<Double, Double>>()  // start, overlap
        for (k in MAX_PHRASES downTo (if (cut > 0) 1 else 0)) {
            val overlap = k * phrase + (blendEnd - last)
            if (overlap <= maxMs + slack && overlap >= bar) lengths += (last - k * phrase) to overlap
        }
        // Half a phrase of 8 bars, when not even one fits (a short crossfade setting).
        if (lengths.isEmpty() && cut > 0 && phraseBars == 8 && 4 * bar <= maxMs + slack) lengths += (last - 4 * bar) to 4 * bar
        val (start, overlap) = lengths.firstOrNull { it.first > 0 } ?: return null
        // Why these phrases, for the log.
        val whole = ((last - start) / phrase).roundToLong()
        val fit = "%.1f s".format(java.util.Locale.ROOT, maxMs / 1000.0)
        val units = "$phraseBars-bar phrase" + if (outgoing.phraseBars != inBars) " (the old song's are ${outgoing.phraseBars}-bar, the new one's $inBars-bar)" else ""
        val length = when {
            last - start > bar / 2 && last - start < phrase - bar / 2 -> "half of one $units: a whole one doesn't fit $fit"
            whole == 0L -> "the old song's last $units, to its end"
            else -> "$whole of up to $MAX_PHRASES ${units}s fit $fit"
        }
        val ending = when {
            cut > 0 -> "; its last %.1f s, under half a phrase, are left out".format(java.util.Locale.ROOT, cut / 1000.0)
            rest >= bar / 2 -> "; its last %.1f s after its last phrase start play out".format(java.util.Locale.ROOT, rest / 1000.0)
            else -> ""
        }
        val assumed = when {
            outgoing.assumed && incoming.assumed -> "; both songs' phrases are assumed from their grids"
            outgoing.assumed -> "; the old song's phrases are assumed from its grid"
            incoming.assumed -> "; the new song's phrases are assumed from its grid"
            else -> ""
        }
        return Plan(
            start.roundToLong(), overlap.roundToLong(), inPhrase.coerceAtLeast(0.0).roundToLong(), speed,
            floor(overlap / bar).toInt(), onBars = true, outgoing, incoming, phraseBars = phraseBars, cutMs = cut.roundToLong(),
            chosen = length + ending + assumed,
        )
    }

    /**
     * What the Siansa plugin measured at the two ends of a blend, and why it wasn't laid beat on beat when it wasn't,
     * for the log (issue #744): so a report sent after a blend that sounded off shows which case it was. [applies]:
     * beat-matching is on for this blend (Settings, and DJ radio when it's set for DJ radio only).
     */
    fun note(outgoing: BeatEnd?, incoming: BeatEnd?, applies: Boolean): String {
        val ends = "out: ${outgoing?.describe() ?: "no beat measured"} · in: ${incoming?.describe() ?: "no beat measured"}"
        val reason = when {
            outgoing == null -> "the plugin hasn't measured the beat at the end of the song going out"
            incoming == null -> "the plugin hasn't measured the beat at the start of the next song"
            halfKnown(outgoing, incoming) -> "Siansa Beats has no grid for ${if (outgoing.lockMs == null) "the song going out" else "the next song"} (not at one tempo, or not analysed yet)"
            !outgoing.matchable -> "the end of the song going out isn't beat-driven and steady enough"
            !incoming.matchableAsIntro -> "the start of the next song isn't beat-driven and steady enough" +
                (if (incoming.steady >= MIN_STEADY && incoming.barMs == null) " (steady, but its bars aren't clear)" else "")
            speed(outgoing, incoming) == null -> "%.1f and %.1f BPM are too far apart".format(java.util.Locale.ROOT, outgoing.bpm, incoming.bpm)
            !applies -> "beat-matching is set for DJ radio only"
            else -> null
        }
        return if (reason == null) ends else "$ends · not beat-matched: $reason"
    }

    /** How well a beat-matched blend kept in step (issue #744): how far apart the two songs' beats were, at each check. */
    class StepStats {
        private var checks = 0
        private var total = 0L
        private var worst = 0L

        /** The smoothed errors ([SmoothedError]), which decide jumps and nudges: single readings can be 90 ms off. */
        private val settled = ArrayList<Long>()

        fun add(errorMs: Long) {
            checks++
            total += abs(errorMs)
            worst = maxOf(worst, abs(errorMs))
        }

        fun addSettled(errorMs: Long) {
            settled += abs(errorMs)
        }

        /**
         * "beats typically 6 ms apart, at worst 18 ms (412 checks)", and from the smoothed errors (issue #796) how far
         * apart they mostly were and how much of the blend they were within [AUDIBLE_MS]: the single readings jump
         * about, so the typical figure alone didn't tell a blend out of step from a noisy one.
         */
        fun describe(): String {
            if (checks == 0) return "beats not checked"
            val raw = "beats typically ${total / checks} ms apart, at worst $worst ms ($checks checks)"
            if (settled.isEmpty()) return raw
            val middle = settled.sorted()[settled.size / 2]
            val within = settled.count { it <= AUDIBLE_MS } * 100 / settled.size
            return "$raw; smoothed, $middle ms apart, within $AUDIBLE_MS ms $within % of the time"
        }
    }

    /** Beats further apart than this are heard as two (a flam): DJs keep within about 10 to 20 ms. */
    const val AUDIBLE_MS = 20L

    /** How long getting the next song to a point takes at first, before Siansa has measured it on this phone (issue
     *  #747). Phones do it in 20 to 70 ms (issue #773: 150 sent the song ahead by a jump's worth). */
    const val DEFAULT_SEEK_LAG_MS = 60L
    /** Longer than this, a measured lag is a stall, not the phone's usual delay. */
    const val MAX_SEEK_LAG_MS = 300L
    /** A lead this far off what the phone actually takes is a bad reading, not a lesson. */
    const val LAG_LESSON_MS = 150L

    /**
     * What a jump costs on this phone, learned from the last one (issue #747): the next song was sent [leadMs] ahead
     * of where it should be and, once settled, was [errorMs] out of step (behind is negative), so the jump took
     * [leadMs] − [errorMs]. Averaged with [previous], so one slow jump doesn't throw the next one off. A jump that
     * took longer than any jump does ([MAX_SEEK_LAG_MS]) was a stall (the song buffering), not the phone's usual
     * delay: [previous] stays.
     */
    fun learnedLag(previous: Long, leadMs: Long, errorMs: Long): Long {
        val took = leadMs - errorMs
        // A stall, or a reading taken once the song had already drifted (issue #773): nothing to learn.
        if (took > MAX_SEEK_LAG_MS || abs(took - previous) > LAG_LESSON_MS) return previous
        return ((previous + took) / 2).coerceIn(0L, MAX_SEEK_LAG_MS)
    }

    /** The most a nudge may change the speed: DJ software syncs within about 1 %, and more is heard as pitch. */
    const val NUDGE_MAX = 0.01f
    /** A nudge brings the song in step over about this long; quicker swings are heard as warble (issue #773). */
    const val NUDGE_OVER_MS = 2_500f

    /** The speed nudge that brings the next song back in step over a couple of seconds: ahead, a touch slower. */
    fun nudge(errorMs: Long): Float =
        if (abs(errorMs) <= IN_STEP_MS) 1f else (1f - errorMs / NUDGE_OVER_MS).coerceIn(1f - NUDGE_MAX, 1f + NUDGE_MAX)

    /**
     * Whether a changed speed is worth sending to the player (issue #773): every change re-tunes the time-stretcher
     * and is heard as a flutter, so a nudge within [NUDGE_STEP] of the one playing is left as it is.
     */
    const val NUDGE_STEP = 0.0015f
    /**
     * How a player plays at [speed] during and after a blend (issue #816): resampled, so the pitch follows the
     * speed like a DJ's pitch fader. Never time-stretched to keep the key (the owner, 30 Nov: a song held at its
     * matched speed was stretched from start to end, a stutter on its vocals; and it stuttered on drums). The
     * player's own speed ([baseSpeed], 1 for music) stays stretched: only the blend's shift moves the pitch, by at
     * most 0.7 of a semitone at 4 %.
     */
    fun parameters(speed: Float, baseSpeed: Float): PlaybackParameters {
        val pitch = if (baseSpeed <= 0f) 1f else speed / baseSpeed
        return PlaybackParameters(speed, pitch)
    }

    fun worthChanging(playing: Float, wanted: Float): Boolean = abs(playing - wanted) >= NUDGE_STEP

    /**
     * The step error that decides a jump or a nudge (issue #759): the middle of the last few readings, as one
     * reading can be 90 ms off and back the next moment (the position arrives in pieces). Null until there are
     * [STEP_READINGS] of them.
     */
    class SmoothedError {
        private val recent = ArrayDeque<Long>()

        fun add(errorMs: Long): Long? {
            recent.addLast(errorMs)
            if (recent.size > STEP_READINGS) recent.removeFirst()
            if (recent.size < STEP_READINGS) return null
            return recent.sorted()[recent.size / 2]
        }
    }

    /**
     * The speed to send while easing after a blend, [elapsedMs] after it ended, from [matched] to [to] ([held]: the
     * same, for a match within [HOLD_MAX]), with the song playing at [playing] (all times [base], the listener's own
     * speed); null when it isn't worth a change yet (issue #796). Every change re-tunes the time-stretcher and is heard
     * (issue #773), so the ease goes in steps of [NUDGE_STEP] at least.
     */
    fun easeStep(matched: Float, elapsedMs: Long, playing: Float, base: Float = 1f, to: Float = 1f): Float? {
        if (elapsedMs >= EASE_MS) return (base * to).takeIf { playing != it }
        val wanted = base * eased(matched, elapsedMs, to)
        return wanted.takeIf { abs(playing - it) >= NUDGE_STEP * base }
    }

    /** The speed [elapsedMs] after the blend ended: from [matched] to [to], a straight line over [EASE_MS]. */
    fun eased(matched: Float, elapsedMs: Long, to: Float = 1f): Float {
        val t = (elapsedMs.toDouble() / EASE_MS).coerceIn(0.0, 1.0)
        return (matched + (to - matched) * t).toFloat()
    }
}
