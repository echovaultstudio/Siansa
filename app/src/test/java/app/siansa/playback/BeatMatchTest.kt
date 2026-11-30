package app.siansa.playback

import app.siansa.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Beat-matched blends (issue #646): matching tempos, planning the blend on the bar, keeping in step. */
class BeatMatchTest {
    /** A steady 128 BPM outro with its last downbeat at 300 s (beats 468.75 ms apart, bars 1875 ms). */
    private val outro = BeatEnd(bpm = 128.0, beatMs = 300_000.0, barMs = 300_000.0, rhythm = 0.9f, steady = 0.9f)
    private val intro = BeatEnd(bpm = 126.0, beatMs = 1_000.0, barMs = 1_000.0, rhythm = 0.9f, steady = 0.9f)
    private val pad = BeatEnd(bpm = 120.0, beatMs = 500.0, barMs = null, rhythm = 0.1f, steady = 0.9f)
    private val song = Song(id = "a", title = "A", artist = "x", album = "y", albumId = "al1")

    @Test fun theNextSongSpeedsUpOrSlowsDownToMatchWithinEightPercent() {
        assertEquals(128.0 / 126.0, BeatMatch.speed(outro, intro)!!.toDouble(), 1e-5)
        assertEquals(1f, BeatMatch.speed(outro, intro.copy(bpm = 128.0)))
        // Double and half time count as the same tempo.
        assertEquals(128.0 / 127.0, BeatMatch.speed(outro, intro.copy(bpm = 254.0))!!.toDouble(), 1e-5)
        assertEquals(128.0 / 130.0, BeatMatch.speed(outro, intro.copy(bpm = 65.0))!!.toDouble(), 1e-5)
        assertNull(BeatMatch.speed(outro, intro.copy(bpm = 110.0)))  // 16 % apart
        assertNull(BeatMatch.speed(outro, intro.copy(bpm = 140.0)))
    }

    @Test fun onlySteadyBeatDrivenEndsCount() {
        assertTrue(BeatMatch.bothRhythmic(outro, intro))
        assertFalse(BeatMatch.bothRhythmic(outro, pad))
        assertFalse(BeatMatch.bothRhythmic(outro, intro.copy(steady = 0.2f)))
        assertFalse(BeatMatch.bothRhythmic(null, intro))
        assertNull(BeatMatch.plan(outro, pad, 310_000, 15_000))
    }

    @Test fun theBlendStartsOnABarAndCoversWholeBars() {
        // The song ends at 310 s; 8 bars (15 s) fit a 16 s setting: the blend starts on the last downbeat at or
        // before 310 - 15 = 295 s on the bar grid from 300 s (bars are 1.875 s): 294.375 s, 8 whole bars and a
        // part-bar, since 15.6 s still fits (issue #759; it used to start a bar later and lose one).
        val plan = BeatMatch.plan(outro, intro, endMs = 310_000, maxMs = 16_000)!!
        assertEquals(294_375L, plan.startMs)
        assertEquals(15_625L, plan.overlapMs)
        assertEquals(8, plan.bars)
        assertTrue(plan.onBars)
        assertEquals(1_000L, plan.incomingStartMs)  // the next song comes in on its first downbeat
        assertEquals(128.0 / 126.0, plan.speed.toDouble(), 1e-5)
        assertEquals("beat-matched 126.0 → 128.0 BPM (+1.6 %), 8 bars (15.6 s), bar on bar", plan.why)
    }

    @Test fun aShorterSettingTakesFewerBarsAndBeatsStandInForUnclearBars() {
        // Aimed at 4, 2 and 1 bars; when the downbeat before doesn't fit the setting, the start moves to the next
        // one, so up to one bar less is blended.
        assertTrue(BeatMatch.plan(outro, intro, 310_000, 8_000)!!.overlapMs in 7_500 - 1_875..7_500L)
        assertTrue(BeatMatch.plan(outro, intro, 310_000, 4_000)!!.overlapMs in 3_750 - 1_875..3_750L)
        assertTrue(BeatMatch.plan(outro, intro, 310_000, 2_000)!!.overlapMs in 469..1_875L)
        assertNull(BeatMatch.plan(outro, intro, 310_000, 1_000))  // not even one bar
        val beats = BeatMatch.plan(outro, intro.copy(barMs = null), 310_000, 16_000)!!
        assertFalse(beats.onBars)
        val onGrid = (beats.startMs - 300_000) / 468.75
        assertEquals(onGrid, Math.rint(onGrid), 0.01)  // on the beat grid, within a ms
        assertTrue(beats.overlapMs in 15_000..15_000 + 469)
        assertEquals(1_000L, beats.incomingStartMs)
        assertTrue(beats.why.endsWith("beat on beat"))
    }

    @Test fun whereTheNextSongShouldBeAndHowFarItIsOff() {
        val plan = BeatMatch.plan(outro, intro, 310_000, 16_000)!!
        assertEquals(plan.incomingStartMs, plan.incomingAt(plan.startMs))
        // 10 s into the blend at +1.6 % the next song is 10.159 s past its start.
        assertEquals(plan.incomingStartMs + 10_159, plan.incomingAt(plan.startMs + 10_000))
        assertEquals(40L, plan.error(plan.startMs + 10_000, plan.incomingStartMs + 10_199))
        assertEquals(-40L, plan.error(plan.startMs + 10_000, plan.incomingStartMs + 10_119))
    }

    @Test fun nudgesAreTinyAndEasingIsAStraightLineBack() {
        assertEquals(1f, BeatMatch.nudge(5))
        assertEquals(0.992f, BeatMatch.nudge(20), 1e-4f)  // ahead: slower, 20 ms made up over 2.5 s
        assertEquals(1.008f, BeatMatch.nudge(-20), 1e-4f)
        // Never more than 1 % (issue #773: 3 % was heard as pitch): 90 ms out of step is made up in about 9 s.
        assertEquals(0.99f, BeatMatch.nudge(90), 1e-4f)
        assertEquals(1.01f, BeatMatch.nudge(-200), 1e-4f)
        // A change the time-stretcher would be re-tuned for only when it's worth it (a flutter otherwise).
        assertFalse(BeatMatch.worthChanging(1.0120f, 1.0125f))
        assertTrue(BeatMatch.worthChanging(1.012f, 1.014f))
        assertTrue(BeatMatch.worthChanging(1.012f, 1f))
        assertEquals(1.016f, BeatMatch.eased(1.016f, 0), 1e-5f)
        assertEquals(1.008f, BeatMatch.eased(1.016f, BeatMatch.EASE_MS / 2), 1e-5f)
        assertEquals(1f, BeatMatch.eased(1.016f, BeatMatch.EASE_MS + 1), 1e-5f)
    }

    // ---- In a crossfade plan ----

    private fun profile(id: String, outro: BeatEnd?, intro: BeatEnd?, quietTailMs: Long = 0L, headMs: Long = 0L) =
        TrackProfile(id, -10.0, listOf(RampPoint(-18, headMs)), listOf(RampPoint(-18, quietTailMs)), 310_000, intro = intro, outro = outro)

    @Test fun aSmartFadeIsBeatMatchedWhenAskedAndBothEndsKeepABeat() {
        val next = song.copy(id = "b", albumId = "al2")
        val plan = Crossfade.plan(CrossfadeMode.SMART, 16_000, song, next, 310_000, 300_000,
            profile("a", outro, null), profile("b", null, intro), beatMatch = true)
        assertNotNull(plan)
        assertNotNull(plan!!.beat)
        assertEquals(plan.beat!!.overlapMs, plan.overlapMs)
        assertEquals(plan.overlapMs, plan.fadeInMs)
        assertTrue(plan.why, plan.why.startsWith("beat-matched"))
        // A hard ending into a hard start, which smart mode alone plays as a cold end (no overlap; both keep a beat,
        // so no pause either), still gets the DJ blend.
        val cold = Crossfade.plan(CrossfadeMode.SMART, 16_000, song, next, 310_000, 300_000, profile("a", outro, null), profile("b", null, intro))!!
        assertTrue(cold.why, cold.coldEnd)
        assertEquals(0L, cold.gapMs)
        assertNull(cold.beat)
    }

    @Test fun aBlendHasItsOwnLengthInBarsApartFromTheCrossfadeLength() {
        val next = song.copy(id = "b", albumId = "al2")
        val bar = outro.beatLengthMs * BeatMatch.BEATS_PER_BAR
        // A 6 s crossfade length doesn't shorten an 8-bar blend (issue #759), and 4 or 16 bars give those.
        for (bars in listOf(4, 8, 16)) {
            val plan = Crossfade.plan(CrossfadeMode.SMART, 6_000, song, next, 310_000, 300_000,
                profile("a", outro, null), profile("b", null, intro), beatMatch = true, blendBars = bars)!!
            assertEquals("$bars bars", bars, plan.beat!!.bars)
            assertTrue(plan.why, plan.overlapMs in (bars * bar).toLong()..(bars * bar + bar).toLong())
        }
        assertTrue(BeatMatch.maxMsFor(outro, 8) in (8 * bar + bar - outro.beatLengthMs).toLong()..(9 * bar).toLong())
        // An ordinary fade still keeps to the crossfade length.
        val plain = Crossfade.plan(CrossfadeMode.SMART, 6_000, song, next, 310_000, 300_000,
            profile("a", null, null, quietTailMs = 6_000), profile("b", null, null, headMs = 8_000), beatMatch = true, blendBars = 16)!!
        assertNull(plain.beat)
        assertTrue(plain.why, plain.overlapMs <= 6_000L)
    }

    @Test fun twoBeatsThatCantBeMatchedGetAShortBlendNotALongClash() {
        val next = song.copy(id = "b", albumId = "al2")
        val far = intro.copy(bpm = 110.0)
        val a = profile("a", outro, null, quietTailMs = 6_000)
        val b = profile("b", null, far, headMs = 2_000)
        val plan = Crossfade.plan(CrossfadeMode.SMART, 16_000, song, next, 310_000, 300_000, a, b, beatMatch = true)!!
        assertNull(plan.beat)
        assertEquals(BeatMatch.CLASH_MS, plan.overlapMs)
        assertTrue(plan.why, plan.why.contains("beats would clash"))
        // The same without beat-matching on: the beats would clash just the same, so the short blend too.
        assertEquals(BeatMatch.CLASH_MS, Crossfade.plan(CrossfadeMode.SMART, 16_000, song, next, 310_000, 300_000, a, b)!!.overlapMs)
        // A beatless end keeps the smart blend as it was.
        val calm = Crossfade.plan(CrossfadeMode.SMART, 16_000, song, next, 310_000, 300_000, a, profile("b", null, pad, headMs = 2_000))!!
        assertEquals(8_000L, calm.overlapMs)
        assertFalse(calm.why.contains("clash"))
        assertTrue(Crossfade.whyNoFade(CrossfadeMode.SMART, 16_000, song, next, profile("a", outro, null), profile("b", null, far), beatMatch = true)!!.contains("too far apart"))
    }

    /**
     * Issue #796, from a drum and bass log: an outro read at 106 BPM, beat-driven (0.80) but "steady 0.00" (breaks
     * often read that way), into a 168 BPM intro with a steady beat. Neither can be laid on the other, and the 6.9 s
     * smart blend clashed (skipped 2.6 s in). Two ends that keep a beat now blend short whether or not they're steady;
     * likewise a beat-driven end into a song with no measurements (a 30 s blend, skipped 7 s in).
     */
    @Test fun twoBeatsBlendShortEvenWhenOneIsntSteady() {
        val next = song.copy(id = "b", albumId = "al2")
        val breaks = BeatEnd(bpm = 106.2, beatMs = 300_000.0, barMs = null, rhythm = 0.80f, steady = 0.0f)
        val dnb = BeatEnd(bpm = 168.0, beatMs = 500.0, barMs = null, rhythm = 0.90f, steady = 0.76f, phraseMs = 500.0, phraseBars = 8)
        val plan = Crossfade.plan(CrossfadeMode.SMART, 30_000, song, next, 310_000, 300_000,
            profile("a", breaks, null, quietTailMs = 6_900), profile("b", null, dnb), beatMatch = true)!!
        assertEquals(BeatMatch.CLASH_MS, plan.overlapMs)
        val unknown = Crossfade.plan(CrossfadeMode.SMART, 30_000, song, next, 310_000, 300_000,
            profile("a", breaks.copy(bpm = 86.2, rhythm = 0.90f, steady = 0.09f), null), null, beatMatch = true)!!
        assertEquals(BeatMatch.CLASH_MS, unknown.overlapMs)
        // A beatless end either side keeps the long blend.
        assertEquals(6_900L, Crossfade.plan(CrossfadeMode.SMART, 30_000, song, next, 310_000, 300_000,
            profile("a", breaks.copy(rhythm = 0.22f), null, quietTailMs = 6_900), profile("b", null, dnb))!!.overlapMs)
    }

    @Test fun theProfileAnswerCarriesTheGrids() {
        val profiles = PluginProfiles.parse(
            """{"schema_version":1,"profiles":[{"track_id":"a","ref_lufs":-9.5,"start_ramp":"","end_ramp":"","duration_ms":310000,""" +
                """"intro_bpm":126.0,"intro_beat_ms":1000.0,"intro_bar_ms":1000.0,"intro_rhythm":0.9,"intro_steady":0.88,""" +
                """"outro_bpm":128.0,"outro_beat_ms":300000.0,"outro_rhythm":0.7,"outro_steady":0.9},""" +
                """{"track_id":"b","ref_lufs":-12,"start_ramp":"","end_ramp":"","duration_ms":200000}],"pending":[]}""",
        )
        val a = profiles.first { it.trackId == "a" }
        assertEquals(126.0, a.intro!!.bpm, 1e-9)
        assertEquals(1_000.0, a.intro!!.barMs!!, 1e-9)
        assertEquals(128.0, a.outro!!.bpm, 1e-9)
        assertNull(a.outro!!.barMs)
        assertTrue(a.outro!!.matchable)
        val b = profiles.first { it.trackId == "b" }
        assertNull(b.intro)
        assertNull(b.outro)
    }

    @Test fun theLogSaysWhatWasMeasuredAndWhyABlendWasntBeatMatched() {
        // Issue #744: a report sent after a blend that sounded off shows which case it was.
        assertEquals("128.0 BPM, beat 0.90, steady 0.90, bars found, no phrases", outro.describe())
        assertEquals("128.0 BPM, beat 0.90, steady 0.90, 8-bar phrases found", outro.copy(phraseMs = 300_000.0, phraseBars = 8).describe())
        assertEquals("120.0 BPM, beat 0.10, steady 0.90, no bars found", pad.describe())
        val matched = BeatMatch.note(outro, intro, applies = true)
        assertEquals("out: 128.0 BPM, beat 0.90, steady 0.90, bars found, no phrases · in: 126.0 BPM, beat 0.90, steady 0.90, bars found, no phrases", matched)
        assertTrue(BeatMatch.note(null, intro, true).endsWith("not beat-matched: the plugin hasn't measured the beat at the end of the song going out"))
        assertTrue(BeatMatch.note(outro, null, true).endsWith("not beat-matched: the plugin hasn't measured the beat at the start of the next song"))
        // The pad is steady but has no bars: steady alone isn't enough for a quiet intro to be laid on the beat.
        assertTrue(BeatMatch.note(outro, pad, true).endsWith("not beat-matched: the start of the next song isn't beat-driven and steady enough (steady, but its bars aren't clear)"))
        assertTrue(BeatMatch.note(pad, intro, true).endsWith("not beat-matched: the end of the song going out isn't beat-driven and steady enough"))
        assertTrue(BeatMatch.note(outro, intro.copy(bpm = 110.0), true).endsWith("not beat-matched: 128.0 and 110.0 BPM are too far apart"))
        assertTrue(BeatMatch.note(outro, intro, applies = false).endsWith("not beat-matched: beat-matching is set for DJ radio only"))
    }

    @Test fun aSmartPlanCarriesTheBeatNote() {
        val next = song.copy(id = "b", albumId = "al2")
        // A few seconds of quiet tail and intro, so the blend that isn't beat-matched still has a length.
        val a = profile("a", outro, null, quietTailMs = 3_000)
        val b = profile("b", null, intro, headMs = 2_000)
        val matched = Crossfade.plan(CrossfadeMode.SMART, 16_000, song, next, 310_000, 300_000, a, b, beatMatch = true)!!
        assertNotNull(matched.beat)
        assertFalse(matched.beatNote!!, matched.beatNote!!.contains("not beat-matched"))
        val elsewhere = Crossfade.plan(CrossfadeMode.SMART, 16_000, song, next, 310_000, 300_000, a, b, beatMatch = false)!!
        assertTrue(elsewhere.beatNote!!, elsewhere.beatNote!!.endsWith("beat-matching is set for DJ radio only"))
        // Fixed crossfades don't look at beats outside DJ playback; in it, they're beat-matched over the bars set
        // (the owner, 9 Nov).
        assertNull(Crossfade.plan(CrossfadeMode.FIXED, 16_000, song, next, 310_000, 300_000, a, b)!!.beatNote)
        val fixedDj = Crossfade.plan(CrossfadeMode.FIXED, 16_000, song, next, 310_000, 300_000, a, b, beatMatch = true, blendBars = 4)!!
        assertNotNull(fixedDj.beat)
        assertTrue(fixedDj.beat!!.bars <= 5)
    }

    @Test fun oneReadingOffDoesntMoveTheSong() {
        // The position arrives in pieces: one reading 90 ms off, the next back in step. The middle of the last
        // five decides, so a lone reading can't start a jump (issue #759).
        val s = BeatMatch.SmoothedError()
        assertNull(s.add(4)); assertNull(s.add(-6)); assertNull(s.add(91)); assertNull(s.add(2))
        assertEquals(2L, s.add(-3))
        assertEquals(2L, s.add(95))
        assertEquals(91L, s.add(93))   // three of the last five say it really is off
    }

    @Test fun wholeBarsForgiveATenthOfABeat() {
        assertEquals(4, BeatMatch.wholeBars(7_679.0, 1_920.0))  // 125 BPM: 4 bars, not 3.99
        assertEquals(3, BeatMatch.wholeBars(7_600.0, 1_920.0))
    }

    @Test fun aQuietSteadyIntroWithClearBarsCanBeLaidOnTheBeat() {
        val quiet = intro.copy(rhythm = 0.1f, steady = 0.8f)
        assertTrue(quiet.matchableAsIntro)
        assertFalse(quiet.copy(barMs = null).matchableAsIntro)
        assertFalse(quiet.copy(steady = 0.3f).matchableAsIntro)
        assertNotNull(BeatMatch.plan(outro, quiet, 310_000, 16_000))
        // Not a clash, though: without beat-matching, a drum outro into a quiet build-up keeps the long smart blend.
        assertFalse(BeatMatch.bothRhythmic(outro, quiet))
        val next = song.copy(id = "b", albumId = "al2")
        val plain = Crossfade.plan(CrossfadeMode.SMART, 16_000, song, next, 310_000, 300_000, profile("a", outro, null, quietTailMs = 6_000), profile("b", null, quiet, headMs = 8_000), beatMatch = false)!!
        assertEquals(14_000L, plain.overlapMs)
        assertNotNull(Crossfade.plan(CrossfadeMode.SMART, 16_000, song, next, 310_000, 300_000, profile("a", outro, null, quietTailMs = 6_000), profile("b", null, quiet, headMs = 8_000), beatMatch = true)!!.beat)
        assertTrue(BeatMatch.note(outro, quiet.copy(barMs = null), true).endsWith("(steady, but its bars aren't clear)"))
        assertTrue(BeatMatch.note(outro, quiet.copy(steady = 0.3f), true).endsWith("isn't beat-driven and steady enough"))
    }

    @Test fun keepingInStepIsMeasured() {
        val stats = BeatMatch.StepStats()
        assertEquals("beats not checked", stats.describe())
        listOf(4L, -8L, 12L, -20L).forEach(stats::add)
        assertEquals("beats typically 11 ms apart, at worst 20 ms (4 checks)", stats.describe())
        // The smoothed errors say how far apart the beats mostly were (issue #796).
        listOf(5L, -12L, 30L, 40L, 8L).forEach(stats::addSettled)
        assertEquals("beats typically 11 ms apart, at worst 20 ms (4 checks); smoothed, 12 ms apart, within 20 ms 60 % of the time", stats.describe())
    }

    /**
     * Issue #796: easing back after a blend changed the speed every 200 ms (125 times over 25 s), and every change
     * re-tunes the time-stretcher (issue #773). Now only steps of at least [BeatMatch.NUDGE_STEP] are sent.
     */
    @Test fun easingBackGoesInFewStepsWorthHearing() {
        var playing = 0.968f
        var changes = 0
        for (elapsed in 0L..BeatMatch.EASE_MS + 200 step 200) {
            BeatMatch.easeStep(0.968f, elapsed, playing)?.let { playing = it; changes++ }
        }
        assertEquals(1f, playing, 1e-6f)
        assertTrue("$changes changes", changes in 15..25)
        // Nothing to send when already where it should be, and the listener's own speed is the end point.
        assertNull(BeatMatch.easeStep(0.968f, 0, 0.968f))
        assertEquals(1.25f, BeatMatch.easeStep(0.968f, BeatMatch.EASE_MS, 1.2f, base = 1.25f)!!, 1e-6f)
    }

    // ---- Phrase on phrase (issue #757) ----

    /** The outro's last phrase starts at 300 s (8 bars of 1.875 s: 15 s); the intro's first phrase at 1.875 s. */
    private val phrasedOutro = outro.copy(phraseMs = 300_000.0, phraseBars = 8)
    private val phrasedIntro = intro.copy(phraseMs = 1_875.0, phraseBars = 8)

    @Test fun theNextSongsFirstPhraseStartsOnAPhraseOfTheSongGoingOut() {
        // The song ends 5 s into its last phrase: that part-phrase is left out, and one whole phrase is blended.
        val plan = BeatMatch.plan(phrasedOutro, phrasedIntro, endMs = 305_000, maxMs = 16_000)!!
        assertEquals(8, plan.phraseBars)
        assertEquals(285_000L, plan.startMs)
        assertEquals(15_000L, plan.overlapMs)
        assertEquals(5_000L, plan.cutMs)
        assertEquals(1_875L, plan.incomingStartMs)
        assertEquals(8, plan.bars)
        assertEquals("beat-matched 126.0 → 128.0 BPM (+1.6 %), 8 bars (15.0 s), phrase on phrase (8-bar phrases), let go at the end of its last phrase (5.0 s left out)", plan.why)
    }

    // ---- Which phrases were lined up, in the log (the DJ plan after 12 Nov: "wrong phrase" must be seen) ----

    @Test fun theLogSaysWhichPhrasesMeetAndWhy() {
        // 5 s into the last phrase: left out; one whole phrase fits 16 s.
        assertEquals(
            "the old song's phrase at 4:45.0 meets the new song's first phrase at 0:01.9 " +
                "(1 of up to 4 8-bar phrases fit 16.0 s; its last 5.0 s, under half a phrase, are left out)",
            BeatMatch.plan(phrasedOutro, phrasedIntro, endMs = 305_000, maxMs = 16_000)!!.aligned,
        )
        // 10 s into the last phrase: it plays out; with 30 s, one whole phrase before it too.
        assertEquals(
            "the old song's phrase at 4:45.0 meets the new song's first phrase at 0:01.9 " +
                "(1 of up to 4 8-bar phrases fit 30.0 s; its last 10.0 s after its last phrase start play out)",
            BeatMatch.plan(phrasedOutro, phrasedIntro, endMs = 310_000, maxMs = 30_000)!!.aligned,
        )
        assertEquals(
            "the old song's phrase at 5:00.0 meets the new song's first phrase at 0:01.9 " +
                "(the old song's last 8-bar phrase, to its end; its last 10.0 s after its last phrase start play out)",
            BeatMatch.plan(phrasedOutro, phrasedIntro, endMs = 310_000, maxMs = 16_000)!!.aligned,
        )
        // A short setting: half a phrase.
        assertEquals(
            "the old song's phrase at 4:52.5 meets the new song's first phrase at 0:01.9 " +
                "(half of one 8-bar phrase: a whole one doesn't fit 8.0 s; its last 5.0 s, under half a phrase, are left out)",
            BeatMatch.plan(phrasedOutro, phrasedIntro, 305_000, 8_000)!!.aligned,
        )
    }

    @Test fun theLogSaysWhyABlendIsntPhraseOnPhrase() {
        val bars = BeatMatch.plan(phrasedOutro, intro, endMs = 305_000, maxMs = 16_000)!!
        assertNull(bars.phraseBars)
        assertTrue(bars.aligned, bars.aligned.startsWith("the old song's bar at "))
        assertTrue(bars.aligned, bars.aligned.endsWith("(no phrases found at the new song's start)"))
        assertTrue(BeatMatch.plan(outro, phrasedIntro, 305_000, 16_000)!!.aligned.endsWith("(no phrases found at the old song's end)"))
        assertTrue(BeatMatch.plan(outro, intro, 305_000, 16_000)!!.aligned.endsWith("(no phrases found in either song)"))
        val beats = BeatMatch.plan(outro.copy(barMs = null), intro, 305_000, 16_000)!!
        assertEquals(false, beats.onBars)
        assertTrue(beats.aligned, beats.aligned.startsWith("the old song's beat at "))
        assertTrue(beats.aligned, beats.aligned.endsWith("(no phrases found in either song: and no bars at the old song's end)"))
        // Phrases assumed from a grid are said to be.
        val assumed = BeatMatch.plan(phrasedOutro.copy(assumed = true), phrasedIntro, 305_000, 16_000)!!
        assertTrue(assumed.aligned, assumed.aligned.endsWith("; the old song's phrases are assumed from its grid)"))
        assertEquals("4:45.0", BeatMatch.clock(285_000))
        assertEquals("0:01.9", BeatMatch.clock(1_875))
    }

    @Test fun aLongerLastPartPhraseIsPlayedToTheEnd() {
        // 10 s into the last phrase (more than half of it): the blend starts on that phrase and runs to the end.
        val plan = BeatMatch.plan(phrasedOutro, phrasedIntro, endMs = 310_000, maxMs = 16_000)!!
        assertEquals(300_000L, plan.startMs)
        assertEquals(10_000L, plan.overlapMs)
        assertEquals(0L, plan.cutMs)
        // A longer setting takes a whole phrase before it too.
        val longer = BeatMatch.plan(phrasedOutro, phrasedIntro, endMs = 310_000, maxMs = 30_000)!!
        assertEquals(285_000L, longer.startMs)
        assertEquals(25_000L, longer.overlapMs)
    }

    @Test fun aShortSettingBlendsHalfAPhraseAndALongOneTwo() {
        assertEquals(292_500L, BeatMatch.plan(phrasedOutro, phrasedIntro, 305_000, 8_000)!!.startMs)
        assertEquals(7_500L, BeatMatch.plan(phrasedOutro, phrasedIntro, 305_000, 8_000)!!.overlapMs)
        val two = BeatMatch.plan(phrasedOutro, phrasedIntro, 305_000, 32_000)!!
        assertEquals(270_000L, two.startMs)
        assertEquals(30_000L, two.overlapMs)
        // Not even half a phrase: back to bar on bar.
        assertNull(BeatMatch.plan(phrasedOutro, phrasedIntro, 305_000, 4_000)!!.phraseBars)
    }

    @Test fun withoutPhrasesAtBothEndsItsBarOnBar() {
        assertNull(BeatMatch.plan(phrasedOutro, intro, 310_000, 16_000)!!.phraseBars)
        assertNull(BeatMatch.plan(outro, phrasedIntro, 310_000, 16_000)!!.phraseBars)
        assertEquals(294_375L, BeatMatch.plan(outro, phrasedIntro, 310_000, 16_000)!!.startMs)  // the bar plan: 8 whole bars and a part-bar
    }

    @Test fun aSmartPlanLetsTheSongGoAtTheEndOfItsLastPhrase() {
        val next = song.copy(id = "b", albumId = "al2")
        val a = profile("a", phrasedOutro, null, quietTailMs = 3_000)
        val b = profile("b", null, phrasedIntro, headMs = 2_000)
        val plan = Crossfade.plan(CrossfadeMode.SMART, 16_000, song, next, 305_000, 300_000, a, b, beatMatch = true)!!
        assertEquals(5_000L, plan.cutMs)
        assertEquals(15_000L, plan.overlapMs)
        assertTrue(plan.why, plan.why.contains("phrase on phrase"))
        // Into a short song the blend must fit a third of it (13.3 s of 40 s): it's laid again over half a phrase
        // (issue #796), still letting the song go at the end of its last phrase, rather than blended out of step.
        val short = Crossfade.plan(CrossfadeMode.SMART, 16_000, song, next, 305_000, 40_000, a, b, beatMatch = true)!!
        assertNotNull(short.beat)
        assertEquals(7_500L, short.overlapMs)
        assertEquals(5_000L, short.cutMs)
        assertTrue(short.why, short.why.contains("fewer bars"))
    }

    /**
     * Issue #796, from a report: two 175 BPM drum and bass songs, the next one 21.5 s long. The 16-bar blend didn't
     * fit a third of it, so it was dropped and the two beats blended out of step for 7 s. Now it's laid over the
     * bars that fit.
     */
    @Test fun aBlendIntoAShortSongIsLaidOverFewerBars() {
        val dnbOut = BeatEnd(bpm = 175.0, beatMs = 85_000.0, barMs = 85_000.0, rhythm = 0.87f, steady = 0.88f)
        val dnbIn = BeatEnd(bpm = 175.0, beatMs = 200.0, barMs = 200.0, rhythm = 0.9f, steady = 0.89f)
        val next = song.copy(id = "b", albumId = "al2")
        val plan = Crossfade.plan(
            CrossfadeMode.SMART, 20_000, song, next, 86_848, 21_542,
            profile("a", dnbOut, null), profile("b", null, dnbIn), beatMatch = true, blendBars = 16,
        )!!
        assertNotNull(plan.why, plan.beat)
        assertTrue(plan.why, plan.overlapMs <= 21_542 / 3)
        assertEquals(4, plan.beat!!.bars)  // 4 bars at 175 BPM are 5.5 s; 8 would be 11 s
        assertTrue(plan.why, plan.why.contains("fewer bars"))
    }

    /**
     * Issue #796, from a report: the song going out keeps a steady beat and the next song hasn't been measured, so
     * nothing can be laid on its beat. A 20 s blend clashed all the way; now it's as short as a clash is kept.
     */
    /** Issue #796: a blend got ready without the next song's shape is planned again when it arrives, while there's time. */
    @Test fun aBlendIsPlannedAgainWhenTheNextSongsShapeArrives() {
        assertTrue(Crossfade.planAgainForShape(ready = true, plannedWithNext = false, primed = false, untilFadeMs = 20_000, arrived = true))
        assertFalse(Crossfade.planAgainForShape(ready = true, plannedWithNext = true, primed = false, untilFadeMs = 20_000, arrived = true))
        assertFalse(Crossfade.planAgainForShape(ready = true, plannedWithNext = false, primed = false, untilFadeMs = 20_000, arrived = false))
        assertFalse(Crossfade.planAgainForShape(ready = true, plannedWithNext = false, primed = true, untilFadeMs = 20_000, arrived = true))
        assertFalse(Crossfade.planAgainForShape(ready = true, plannedWithNext = false, primed = false, untilFadeMs = 2_000, arrived = true))
        assertFalse(Crossfade.planAgainForShape(ready = false, plannedWithNext = false, primed = false, untilFadeMs = 20_000, arrived = true))
    }

    @Test fun aSteadyBeatIntoAnUnmeasuredSongBlendsOnlyForAMoment() {
        val next = song.copy(id = "b", albumId = "al2")
        val plan = Crossfade.plan(CrossfadeMode.SMART, 20_000, song, next, 310_000, 300_000, profile("a", outro, null), null, beatMatch = true)!!
        assertEquals(BeatMatch.CLASH_MS, plan.overlapMs)
        assertTrue(plan.why, plan.why.contains("isn't known"))
        // Without a beat going out (a pad, a fade), or with plain crossfades, the full length as before.
        assertEquals(20_000L, Crossfade.plan(CrossfadeMode.SMART, 20_000, song, next, 310_000, 300_000, profile("a", pad, null), null)!!.overlapMs)
        assertEquals(20_000L, Crossfade.plan(CrossfadeMode.FIXED, 20_000, song, next, 310_000, 300_000, profile("a", outro, null), null)!!.overlapMs)
    }

    @Test fun mixedPhraseLengthsUseTheLongerOne() {
        // 4-bar phrases going out, 8-bar coming in: the blend is a whole 8-bar unit, so both end together.
        val fours = outro.copy(phraseMs = 300_000.0, phraseBars = 4)
        val plan = BeatMatch.plan(fours, phrasedIntro, 305_000, 16_000)!!
        assertEquals(8, plan.phraseBars)
        assertEquals(285_000L, plan.startMs)
    }

    @Test fun aJumpAllowsForHowLongJumpingTakesOnThisPhone() {
        // Issue #747: sent 0 ms ahead, the next song settled 85 ms behind: getting there took 85 ms. Averaged with
        // the 60 ms Siansa starts from, the next jump is sent 72 ms ahead.
        assertEquals(72L, BeatMatch.learnedLag(BeatMatch.DEFAULT_SEEK_LAG_MS, leadMs = 0, errorMs = -85))
        // Sent 72 ms ahead and landed 10 ms ahead: it took 62 ms.
        assertEquals(67L, BeatMatch.learnedLag(72, leadMs = 72, errorMs = 10))
        // A stall (the song buffering for seconds) isn't learned as the phone's usual delay: what was known stays.
        assertEquals(67L, BeatMatch.learnedLag(67, leadMs = 60, errorMs = -2_000))
        assertEquals(67L, BeatMatch.learnedLag(67, leadMs = 0, errorMs = -(BeatMatch.MAX_SEEK_LAG_MS + 1)))
        // Issue #773 (the owner's log): sent 178 ms ahead, a reading of -94 taken once the song had drifted said
        // the jump took 272 ms, and the lead grew blend by blend. A lesson that far from what's known isn't one.
        assertEquals(67L, BeatMatch.learnedLag(67, leadMs = 178, errorMs = -94))
        // A jump that landed early can't make the delay negative.
        assertEquals(0L, BeatMatch.learnedLag(0, leadMs = 0, errorMs = 300))
    }

    @Test fun aTempoReadAtHalfTimeIsCountedTheWayADjCounts() {
        // Issue #807: drum and bass read at 87 BPM made "16 bars" a 44 s blend. Doubled into the DJ range, the
        // beat and bar marks stay (every beat is on the doubled grid) and a phrase has twice the bars.
        val dnb = BeatEnd(bpm = 87.0, beatMs = 85_000.0, barMs = 85_000.0, rhythm = 0.9f, steady = 0.8f, phraseMs = 85_000.0, phraseBars = 8)
        val counted = dnb.inDjRange()
        assertEquals(174.0, counted.bpm, 1e-9)
        assertEquals(85_000.0, counted.beatMs, 0.0)
        assertEquals(85_000.0, counted.barMs!!, 0.0)
        assertEquals(16, counted.phraseBars)
        assertEquals(0.9f, counted.rhythm)
        // House read at 63 goes to 126; tempos already in the range are left alone; 200 stays (above would leave the range).
        assertEquals(126.0, dnb.copy(bpm = 63.0).inDjRange().bpm, 1e-9)
        assertEquals(128.0, outro.inDjRange().bpm, 1e-9)
        assertEquals(198.0, dnb.copy(bpm = 99.0).inDjRange().bpm, 1e-9)
        // A blend's bars are now real bars: 16 bars at 174 BPM is 22 s, not 44.
        assertTrue(BeatMatch.maxMsFor(counted, 16) < 25_000)
        assertTrue(BeatMatch.maxMsFor(dnb, 16) > 44_000)
    }

    @Test fun aBigShiftOfTempoGetsAShorterBlend() {
        // Issue #807: 130 into 122 BPM (6 %) over 16 bars was heard as a change of tone for half a minute.
        assertEquals(16, BeatMatch.barsFor(outro, intro, 16))  // 1.6 %: as set
        assertEquals(BeatMatch.BIG_SHIFT_BARS, BeatMatch.barsFor(outro, intro.copy(bpm = 121.0), 16))  // 5.8 %
        assertEquals(4, BeatMatch.barsFor(outro, intro.copy(bpm = 121.0), 4))  // never more than set
        assertEquals(16, BeatMatch.barsFor(outro, intro.copy(bpm = 110.0), 16))  // too far apart to match: no cap
        val next = song.copy(id = "b", albumId = "al2")
        val plan = Crossfade.plan(
            CrossfadeMode.SMART, 30_000, song, next, 310_000, 300_000,
            profile("a", outro, null), profile("b", null, intro.copy(bpm = 121.0)), beatMatch = true, blendBars = 16,
        )!!
        assertEquals(8, plan.beat!!.bars)
    }

    @Test fun aTrackOfAContinuousMixIsNeverBeatMatched() {
        // Issue #807: "(Mixed)" tracks already hold their neighbours blended in; a third song over that clashes.
        assertTrue(Crossfade.continuousMix(song.copy(title = "Remind Me Why (Mixed)")))
        assertTrue(Crossfade.continuousMix(song.copy(title = "Feeling Fades [Mixed]")))
        assertTrue(Crossfade.continuousMix(song.copy(album = "Rezident Live at Anjunadeep Open Air London 2025 (DJ Mix)")))
        assertTrue(Crossfade.continuousMix(song.copy(album = "In Search of Sunrise 17 (mixed by Markus Schulz)")))
        assertFalse(Crossfade.continuousMix(song.copy(title = "Mixed Feelings", album = "Remixed")))
        val mixed = song.copy(title = "Remind Me Why (Mixed)")
        val next = song.copy(id = "b", albumId = "al2")
        val plan = Crossfade.plan(CrossfadeMode.SMART, 20_000, mixed, next, 310_000, 300_000, profile("a", outro, null), profile("b", null, intro), beatMatch = true)!!
        assertNull(plan.beat)
        assertEquals(BeatMatch.CLASH_MS, plan.overlapMs)  // two beats that aren't laid on each other: a short blend
        assertTrue(plan.beatNote, plan.beatNote!!.contains("part of a continuous mix"))
        // The same mix's next track runs straight on, gapless, as before.
        assertNull(Crossfade.plan(CrossfadeMode.SMART, 20_000, mixed.copy(track = 3), mixed.copy(id = "c", track = 4), 310_000, 300_000, profile("a", outro, null), profile("c", null, intro), beatMatch = true))
    }

    @Test fun aBlendsSpeedIsAlwaysResampled() {
        // Issue #816: time-stretching (made for speech) stutters on drums; the pitch follows the speed instead. And
        // there's no Keep the key any more (the owner, 30 Nov: a song held at its matched speed after a blend was
        // stretched from start to end, a stutter on its vocals).
        val resampled = BeatMatch.parameters(1.028f, 1f)
        assertEquals(1.028f, resampled.speed, 0f)
        assertEquals(1.028f, resampled.pitch, 0f)
        // Held after a blend, at 0.8 % slower: the pitch with it, never 1 at another speed (which stretches).
        val held = BeatMatch.parameters(0.992f, 1f)
        assertEquals(0.992f, held.pitch, 0f)
        // A player already at its own faster speed keeps that stretched: only the blend's shift moves the pitch.
        val onTop = BeatMatch.parameters(1.2f * 1.03f, 1.2f)
        assertEquals(1.03f, onTop.pitch, 0.0001f)
        assertEquals(1f, BeatMatch.parameters(1f, 1f).pitch, 0f)
    }

    @Test fun theLogSaysWhyTwoTracksOfOneMixDidntRunStraightOn() {
        // Issue #816: four "(Mixed)" tracks of one album were blended, and the log didn't say why they didn't count as consecutive.
        val mixed = song.copy(title = "Remind Me Why (Mixed)", track = 3, disc = 1)
        val skipped = Crossfade.plan(CrossfadeMode.SMART, 20_000, mixed, mixed.copy(id = "c", track = 5), 310_000, 300_000, profile("a", outro, null), profile("c", null, intro), beatMatch = true)!!
        assertTrue(skipped.why, skipped.why.contains("one album, but track 5 of disc 1 doesn't follow track 3 of disc 1"))
        val noNumbers = Crossfade.plan(CrossfadeMode.SMART, 20_000, mixed.copy(track = null, disc = null), mixed.copy(id = "c", track = null, disc = null), 310_000, 300_000, profile("a", outro, null), profile("c", null, intro), beatMatch = true)!!
        assertTrue(noNumbers.why, noNumbers.why.contains("track ? doesn't follow track ?"))
        val otherAlbum = Crossfade.plan(CrossfadeMode.SMART, 20_000, mixed, mixed.copy(id = "c", albumId = "al2"), 310_000, 300_000, profile("a", outro, null), profile("c", null, intro), beatMatch = true)!!
        assertFalse(otherAlbum.why, otherAlbum.why.contains("one album"))
    }

    // ---- The grid of a track made in a DAW, assumed where the plugin found no bars or phrases (issue #820) ----

    private val beat126 = 60_000.0 / 126
    /** A track at 126 BPM whose first beat is at 500 ms, with no bars found at either end. */
    private val gridStart = BeatEnd(bpm = 126.0, beatMs = 500.0, barMs = null, rhythm = 0.8f, steady = 0.85f)
    private val gridEnd = BeatEnd(bpm = 126.0, beatMs = 500.0 + 600 * beat126 + 0.1 * beat126, barMs = null, rhythm = 0.8f, steady = 0.85f)

    @Test fun barsAndPhrasesAreAssumedFromTheFirstBeatOfATrackOnAGrid() {
        val end = BeatMatch.assumedGrid(gridStart, gridEnd)
        assertTrue(end.assumed)
        // 600 beats after the first: a downbeat (600 is 150 bars), 24 beats into a 32-beat phrase.
        assertEquals(gridEnd.beatMs, end.barMs!!, 1e-6)
        assertEquals(gridEnd.beatMs - 24 * beat126, end.phraseMs!!, 1e-6)
        assertEquals(BeatMatch.ASSUMED_PHRASE_BARS, end.phraseBars)
        assertTrue(end.describe(), end.describe().contains("assumed from the first beat"))
        // A beat later at the end: the downbeat is the beat before it.
        val later = BeatMatch.assumedGrid(gridStart, gridEnd.copy(beatMs = gridEnd.beatMs + beat126))
        assertEquals(gridEnd.beatMs, later.barMs!!, 1e-6)
    }

    @Test fun nothingIsAssumedOffAGrid() {
        assertFalse(BeatMatch.assumedGrid(gridStart, gridEnd.copy(bpm = 126.4)).assumed)  // not a whole number of BPM
        assertFalse(BeatMatch.assumedGrid(gridStart.copy(steady = 0.3f), gridEnd).assumed)  // not steady
        assertFalse(BeatMatch.assumedGrid(gridStart.copy(bpm = 125.0), gridEnd).assumed)  // tempos differ
        assertFalse(BeatMatch.assumedGrid(null, gridEnd).assumed)
        // The end's beat is half a beat off the count from the first: not one grid.
        assertFalse(BeatMatch.assumedGrid(gridStart, gridEnd.copy(beatMs = gridEnd.beatMs + 0.4 * beat126)).assumed)
        // The plugin's downbeat at the end isn't on the counted bars: the first beat wasn't a downbeat.
        val offBar = gridEnd.copy(barMs = gridEnd.beatMs - beat126)
        assertFalse(BeatMatch.assumedGrid(gridStart, offBar).assumed)
        assertNull(BeatMatch.assumedGrid(gridStart, offBar).phraseMs)
        // Nothing missing: untouched.
        assertFalse(BeatMatch.assumedGrid(gridStart, gridEnd.copy(barMs = gridEnd.beatMs, phraseMs = 1.0, phraseBars = 16)).assumed)
    }

    @Test fun phrasesAreAssumedFromADownbeatThePluginFound() {
        // Bars found at the end but no phrases: the phrase is counted from the first beat up to that downbeat.
        val end = BeatMatch.assumedGrid(gridStart, gridEnd.copy(barMs = gridEnd.beatMs))
        assertTrue(end.assumed)
        assertEquals(gridEnd.beatMs - 24 * beat126, end.phraseMs!!, 1e-6)
    }

    @Test fun theNextSongsFirstBeatIsItsDownbeatAndPhraseOnAGrid() {
        val start = BeatMatch.assumedIntro(gridStart)
        assertTrue(start.assumed)
        assertEquals(500.0, start.barMs!!, 0.0)
        assertEquals(500.0, start.phraseMs!!, 0.0)
        assertEquals(8, start.phraseBars)
        assertFalse(BeatMatch.assumedIntro(gridStart.copy(bpm = 126.3)).assumed)
        assertFalse(BeatMatch.assumedIntro(intro.copy(phraseMs = 1_000.0, phraseBars = 16)).assumed)
    }

    @Test fun aBlendBetweenTwoTracksOnAGridIsLaidPhraseOnPhrase() {
        // Issue #820: with no bars found the blend was beat on beat, from wherever the song's end put it.
        val next = song.copy(id = "b", albumId = "al2")
        val length = (gridEnd.beatMs + 2 * beat126).toLong()  // the song ends two beats after its last measured beat
        val plan = Crossfade.plan(
            CrossfadeMode.SMART, 30_000, song, next, length, 300_000,
            TrackProfile("a", -10.0, listOf(RampPoint(-18, 0)), listOf(RampPoint(-18, 0)), length, intro = gridStart, outro = gridEnd),
            TrackProfile("b", -10.0, listOf(RampPoint(-18, 0)), listOf(RampPoint(-18, 0)), 300_000, intro = gridStart.copy(bpm = 128.0)),
            beatMatch = true, blendBars = 16,
        )!!
        val beat = plan.beat!!
        assertEquals(8, beat.phraseBars)
        assertTrue(beat.why, beat.why.contains("phrase on phrase (8-bar phrases, assumed)"))
        // It starts on an assumed phrase start of the song going out (a whole number of 32 beats after its first beat)...
        val fromFirst = (beat.startMs - 500.0) / beat126
        assertEquals(0.0, (fromFirst / 32 - Math.round(fromFirst / 32)) * 32, 0.15)  // the end's beat was measured a tenth of a beat off
        // ...and the next song comes in on its first beat.
        assertEquals(500L, beat.incomingStartMs)
        assertTrue(plan.beatNote, plan.beatNote!!.contains("assumed"))
    }

    @Test fun aGridTrackReadALittleUnsteadyIsBeatMatched() {
        // 0.52.0-dev, a DJ session: house read at 121.9 and 124.1 BPM, steady 0.34 to 0.38, was never matched and got a
        // join of a few seconds. Taken as a grid's, its tempo is the whole number and it counts as steady.
        val out = BeatEnd(bpm = 124.1, beatMs = 300_000.0, barMs = 300_000.0, rhythm = 0.85f, steady = 0.36f)
        val inn = BeatEnd(bpm = 121.9, beatMs = 1_000.0, barMs = 1_000.0, rhythm = 0.9f, steady = 0.34f)
        assertFalse(out.matchable)
        val g = BeatMatch.gridded(out)
        assertTrue(g.grid)
        assertEquals(124.0, g.bpm, 0.0)
        assertTrue(g.matchable)
        assertTrue(BeatMatch.bothRhythmic(g, BeatMatch.gridded(inn)))
        assertTrue(g.describe().contains("124.0 BPM (taken as a grid's)"))
    }

    @Test fun onlyNearlyWholeTempoAndNearlySteadyBeatsAreTakenAsAGrid() {
        val end = BeatEnd(bpm = 170.6, beatMs = 0.0, barMs = null, rhythm = 0.8f, steady = 0.38f)
        assertFalse(BeatMatch.gridded(end).grid)  // 0.6 off a whole number: a real reading, not a grid's
        assertFalse(BeatMatch.gridded(end.copy(bpm = 170.0, steady = 0.2f)).grid)  // a tempo that wanders
        assertTrue(BeatMatch.gridded(end.copy(bpm = 170.1)).grid)
        // Steady already: left as it was.
        assertEquals(124.1, BeatMatch.gridded(end.copy(bpm = 124.1, steady = 0.8f)).bpm, 0.0)
    }

    @Test fun aSmartBlendBetweenTwoGridTracksIsBeatMatched() {
        val a = Song("a", "A", albumId = "A")
        val b = Song("b", "B", albumId = "B")
        val out = BeatEnd(bpm = 124.1, beatMs = 300_000.0, barMs = 300_000.0, rhythm = 0.85f, steady = 0.36f)
        val inn = BeatEnd(bpm = 121.9, beatMs = 1_000.0, barMs = 1_000.0, rhythm = 0.9f, steady = 0.34f)
        val current = TrackProfile("a", -9.0, emptyList(), emptyList(), outro = out)
        val next = TrackProfile("b", -9.0, emptyList(), emptyList(), intro = inn)
        val plan = Crossfade.plan(CrossfadeMode.SMART, 30_000, a, b, 310_000, 300_000, current, next, beatMatch = true, blendBars = 16)!!
        assertNotNull(plan.beat)
        assertEquals(124.0 / 122.0, plan.beat!!.speed.toDouble(), 1e-4)
    }
}
